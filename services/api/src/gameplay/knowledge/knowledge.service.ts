import { BadRequestException, Injectable } from '@nestjs/common';
import { currentDailyPeriodKey } from '../dailies/daily-task-rules';
import { loadDrops } from '../drop-catalog';
import type { SearchResult } from 'minisearch';
import { randomInt } from 'node:crypto';
import { and, desc, eq } from 'drizzle-orm';
import { AuthenticatedUser } from '../../auth/auth-session.service';
import { DatabaseService, knowledgeReads, knowledgeUnlocks } from '../../database/database.service';
import { MinecraftIdentityService } from '../../database/minecraft-identity.service';
import { PlayerMoneyHistoryService } from '../../players/player-money-history.service';
import { CachedSearchIndex } from '../../search/cached-search-index';
import { FeatureTogglesService } from '../../toggles/feature-toggles.service';
import { MinecraftGrpcClientService } from '../../grpc/minecraft-grpc-client.service';
import {
	KnowledgeDocumentCatalogService,
	toSearchContent,
} from './knowledge-document-catalog.service';
import { filterDropGuards } from './knowledge-drop-guards';
import type {
	KnowledgePage,
	KnowledgeSearchPage,
	KnowledgeTreeEntry,
} from './knowledge-document.types';

const KNOWLEDGE_READ_REWARD_DABLOONS = 2;

interface KnowledgeUnlockResponse {
	unlocked: boolean;
	all_unlocked: boolean;
	knowledge_id: string;
	priority: number;
	topic: string;
	message: string;
}

interface KnowledgeTipResponse {
	found: boolean;
	knowledge_id: string;
	tip: string;
	has_unread_knowledge: boolean;
}

type KnowledgeSearchResult =
	{ locked: true } | { locked: false; id: string; title: string; folders: string[] };

interface KnowledgeSearchSnippet {
	before: string;
	match: string;
	after: string;
}

type UnlockedKnowledgeSearchResult = Extract<KnowledgeSearchResult, { locked: false }> & {
	direct: boolean;
	terms: string[];
	snippets: KnowledgeSearchSnippet[];
};

@Injectable()
export class KnowledgeService {
	readonly readRewardDabloons = KNOWLEDGE_READ_REWARD_DABLOONS;
	private searchIndexKey = '';
	private searchIndexVersion = 0;

	private readonly searchIndex = new CachedSearchIndex<KnowledgeSearchPage>(
		{
			fields: ['title', 'folders', 'tags', 'content'],
			searchOptions: {
				boost: { title: 4, tags: 3, folders: 2 },
				combineWith: 'AND',
				fuzzy: 0.2,
				prefix: true,
			},
		},
		50,
	);

	constructor(
		private readonly database: DatabaseService,
		private readonly documents: KnowledgeDocumentCatalogService,
		private readonly identities: MinecraftIdentityService,
		private readonly playerMoneyHistory: PlayerMoneyHistoryService,
		private readonly featureToggles: FeatureTogglesService,
		private readonly minecraft: MinecraftGrpcClientService,
	) {}

	getKnowledgeForUser(userId: number) {
		const document = this.documents.loadDocument();
		const unlockedIds = this.getUnlockedIds(userId);
		const readKnowledgeIds = this.getReadIds(userId);
		const lastUnlockedKnowledgeId = this.getLastUnlockedKnowledgeId(
			userId,
			document.unlockable,
		);

		return {
			contentVersion: document.mtimeMs,
			knowledgeDate: currentDailyPeriodKey(),
			itemDrops: document.itemDrops,
			drops: loadDrops().map(({ id, name, emoji, colors }) => ({ id, name, emoji, colors })),
			enabledDropIds: [...this.featureToggles.enabledKeys()],
			readRewardDabloons: this.readRewardDabloons,
			lastUnlockedKnowledgeId,
			unlockedKnowledgeIds: [...unlockedIds].filter((id) =>
				document.unlockable.some((page) => page.id === id),
			),
			readKnowledgeIds: [...readKnowledgeIds],
			tree: this.applyUnlockState(document.tree, unlockedIds),
		};
	}

	searchForUser(userId: number, queryInput: string | undefined) {
		const query = queryInput?.trim() ?? '';
		if (query.length > 100) throw new BadRequestException('Search query is too long.');
		if (!query) return { query, results: [] };

		const document = this.documents.loadDocument();
		const enabledDrops = this.featureToggles.enabledKeys();
		const knowledgeDate = currentDailyPeriodKey();
		const indexKey = `${document.mtimeMs}:${knowledgeDate}:${[...enabledDrops].sort().join(',')}`;
		if (indexKey !== this.searchIndexKey) {
			this.searchIndexKey = indexKey;
			this.searchIndexVersion += 1;
		}
		const searchPages = document.searchPages.map((page) => ({
			...page,
			content: toSearchContent(
				filterDropGuards(page.markdown, knowledgeDate, enabledDrops, document.itemDrops),
			),
		}));
		const matches = this.searchIndex.searchResults(this.searchIndexVersion, searchPages, query);
		const pagesById = new Map(document.pages.map((page) => [page.id, page]));
		const searchPagesById = new Map(searchPages.map((page) => [page.id, page]));
		const unlockedIds = this.getUnlockedIds(userId);
		return {
			query,
			results: matches.flatMap<KnowledgeSearchResult | UnlockedKnowledgeSearchResult>(
				(match) => {
					const id = String(match.id);
					const page = pagesById.get(id);
					if (!page) return [];
					if (!page.unlockedByDefault && !unlockedIds.has(page.id)) {
						return [{ locked: true as const }];
					}
					const searchPage = searchPagesById.get(id);
					return [
						{
							locked: false as const,
							id: page.id,
							title: page.sidebarTitle,
							folders: page.folders,
							direct: isDirectMatch(match),
							terms: match.terms,
							snippets: searchPage ? searchSnippets(searchPage, match) : [],
						},
					];
				},
			),
		};
	}

	getRandomTipForMinecraftPlayer(
		minecraftUuid: string,
		minecraftUsername: string,
	): KnowledgeTipResponse {
		const document = this.documents.loadDocument();
		const user = this.identities.resolveAndRefresh(minecraftUuid, minecraftUsername);
		const unlockedIds = user ? this.getUnlockedIds(user.id) : new Set<string>();
		const readIds = user ? this.getReadIds(user.id) : new Set<string>();
		const hasUnreadKnowledge = Boolean(
			user &&
			this.enabledUnlockablePages().some(
				(page) => unlockedIds.has(page.id) && !readIds.has(page.id),
			),
		);
		const tips = document.pages
			.filter((page) => page.unlockedByDefault || unlockedIds.has(page.id))
			.flatMap((page) => page.tips.map((tip) => ({ knowledge_id: page.id, tip })));
		const picked = tips.length ? tips[randomInt(tips.length)] : undefined;

		return picked
			? { found: true, ...picked, has_unread_knowledge: hasUnreadKnowledge }
			: {
					found: false,
					knowledge_id: '',
					tip: '',
					has_unread_knowledge: hasUnreadKnowledge,
				};
	}

	async markRead(user: AuthenticatedUser, knowledgeIdInput: string | undefined) {
		const knowledgeId = typeof knowledgeIdInput === 'string' ? knowledgeIdInput.trim() : '';
		const page = this.documents
			.loadDocument()
			.pages.find((candidate) => candidate.id === knowledgeId);
		if (!page) throw new BadRequestException('Knowledge page not found.');
		if (page.unlockedByDefault) {
			throw new BadRequestException('Public knowledge pages cannot be marked as read.');
		}
		if (!this.getUnlockedIds(user.id).has(page.id)) {
			throw new BadRequestException('That knowledge page is locked.');
		}

		const now = Date.now();
		const reserved = this.database.connection
			.insert(knowledgeReads)
			.values({
				user_id: user.id,
				knowledge_id: page.id,
				read_at_unix_ms: now,
			})
			.onConflictDoNothing()
			.run();
		if (reserved.changes !== 1) return { read: true, rewarded: false, amountDabloons: 0 };

		let moneyGranted = false;
		try {
			const result = await this.playerMoneyHistory.grantKnowledgeReadMoney(
				user.minecraftUsername,
				this.readRewardDabloons,
			);
			if (!result.granted)
				throw new BadRequestException(
					result.message || 'You have to be online on the server to receive Dabloons.',
				);
			moneyGranted = true;
			this.playerMoneyHistory.recordForUser(
				user.id,
				'knowledge_read',
				this.readRewardDabloons,
				result.balance_dabloons,
				`knowledge-read:${user.id}:${page.id}`,
				now,
			);
			const readCount = this.getReadIds(user.id).size;
			for (const milestone of [1, 3, 5, 10, 15, 20]) {
				if (readCount >= milestone) {
					void this.minecraft
						.tryGrantAdvancement(
							null,
							user.minecraftUsername,
							`knowledge/read_${milestone}`,
						)
						.catch(() => undefined);
				}
			}
			if (readCount >= this.enabledUnlockablePages().length) {
				void this.minecraft
					.tryGrantAdvancement(null, user.minecraftUsername, 'knowledge/read_all')
					.catch(() => undefined);
			}
			return { read: true, rewarded: true, amountDabloons: this.readRewardDabloons };
		} catch (error) {
			if (!moneyGranted) {
				this.database.connection
					.delete(knowledgeReads)
					.where(
						and(
							eq(knowledgeReads.user_id, user.id),
							eq(knowledgeReads.knowledge_id, page.id),
						),
					)
					.run();
			}
			throw error;
		}
	}

	hasRemainingForUser(userId: number): boolean {
		const unlockable = this.enabledUnlockablePages();
		if (unlockable.length === 0) {
			return false;
		}

		const unlockedIds = this.getUnlockedIds(userId);
		return unlockable.some((page) => !unlockedIds.has(page.id));
	}

	unlockNextForMinecraftUsername(
		minecraftUuidInput: string,
		minecraftUsernameInput: string,
		sourceInput: string,
	): KnowledgeUnlockResponse {
		const minecraftUsername = minecraftUsernameInput.trim();
		const source = sourceInput.trim() || 'knowledge_book';

		if (!minecraftUsername) {
			return this.noUnlock('No Minecraft username was provided.');
		}

		const user = this.identities.resolveAndRefresh(minecraftUuidInput, minecraftUsername);

		if (!user) {
			return this.noUnlock('No website account is linked to this Minecraft username yet.');
		}

		const unlockable = this.enabledUnlockablePages();

		if (unlockable.length === 0) {
			return {
				unlocked: false,
				all_unlocked: true,
				knowledge_id: '',
				priority: 0,
				topic: '',
				message: 'There is no unlockable knowledge configured yet.',
			};
		}

		for (let attempt = 0; attempt < 5; attempt++) {
			const picked = this.database.connection.transaction((tx) => {
				const unlockedIds = this.getUnlockedIds(user.id);
				const remaining = unlockable.filter((page) => !unlockedIds.has(page.id));

				if (remaining.length === 0) {
					return 'all-unlocked' as const;
				}

				const chosen = this.pickRandomLowestOrderPage(remaining);

				const result = tx
					.insert(knowledgeUnlocks)
					.values({
						user_id: user.id,
						knowledge_id: chosen.id,
						unlocked_at_unix_ms: Date.now(),
						source,
					})
					.onConflictDoNothing()
					.run();

				return result.changes === 1 ? chosen : null;
			});

			if (picked === 'all-unlocked') {
				return {
					unlocked: false,
					all_unlocked: true,
					knowledge_id: '',
					priority: 0,
					topic: '',
					message: 'You have already unlocked all available knowledge.',
				};
			}

			if (picked) {
				return {
					unlocked: true,
					all_unlocked: false,
					knowledge_id: picked.id,
					priority: picked.unlockOrder ?? 0,
					topic: picked.sidebarTitle,
					message: picked.chatMessage,
				};
			}
		}

		return this.noUnlock('Knowledge unlock was busy. Try again.');
	}

	private applyUnlockState(
		entries: KnowledgeTreeEntry[],
		unlockedIds: Set<string>,
	): KnowledgeTreeEntry[] {
		return entries.map((entry): KnowledgeTreeEntry => {
			if (entry.type === 'folder') {
				return {
					...entry,
					children: this.applyUnlockState(entry.children, unlockedIds),
				};
			}

			return {
				...entry,
				unlocked: entry.unlockedByDefault || unlockedIds.has(entry.id),
			};
		});
	}

	private getUnlockedIds(userId: number): Set<string> {
		const rows = this.database.connection
			.select({ knowledge_id: knowledgeUnlocks.knowledge_id })
			.from(knowledgeUnlocks)
			.where(eq(knowledgeUnlocks.user_id, userId))
			.all();

		return new Set(rows.map((row) => row.knowledge_id));
	}

	private getReadIds(userId: number): Set<string> {
		return new Set(
			this.database.connection
				.select({ knowledge_id: knowledgeReads.knowledge_id })
				.from(knowledgeReads)
				.where(eq(knowledgeReads.user_id, userId))
				.all()
				.map((row) => row.knowledge_id),
		);
	}

	private pickRandomLowestOrderPage(pages: KnowledgePage[]): KnowledgePage {
		const lowestOrder = Math.min(...pages.map((page) => page.unlockOrder ?? 0));
		const candidates = pages.filter((page) => page.unlockOrder === lowestOrder);

		const selected = candidates[randomInt(candidates.length)];
		if (!selected) throw new Error('No knowledge page is available.');
		return selected;
	}

	private enabledUnlockablePages(): KnowledgePage[] {
		const enabled = this.featureToggles.enabledKeys();
		return this.documents
			.loadDocument()
			.unlockable.filter((page) => !page.gameplayToggle || enabled.has(page.gameplayToggle));
	}

	private getLastUnlockedKnowledgeId(userId: number, unlockable: KnowledgePage[]): string | null {
		const configuredIds = new Set(unlockable.map((page) => page.id));

		const rows = this.database.connection
			.select({ knowledge_id: knowledgeUnlocks.knowledge_id })
			.from(knowledgeUnlocks)
			.where(eq(knowledgeUnlocks.user_id, userId))
			.orderBy(desc(knowledgeUnlocks.unlocked_at_unix_ms))
			.all();

		return rows.find((row) => configuredIds.has(row.knowledge_id))?.knowledge_id ?? null;
	}
	private noUnlock(message: string): KnowledgeUnlockResponse {
		return {
			unlocked: false,
			all_unlocked: false,
			knowledge_id: '',
			priority: 0,
			topic: '',
			message,
		};
	}
}

function isDirectMatch(result: SearchResult) {
	return result.queryTerms.every((queryTerm) =>
		result.terms.some((term) => term === queryTerm || term.startsWith(queryTerm)),
	);
}

function searchSnippets(page: KnowledgeSearchPage, result: SearchResult) {
	const snippets: KnowledgeSearchSnippet[] = [];
	const seen = new Set<string>();
	const matchesByTerm = new Map(
		result.terms.map((term) => [term, [] as KnowledgeSearchSnippet[]]),
	);
	const fields: [keyof Omit<KnowledgeSearchPage, 'id'>, string][] = [
		['content', page.content],
		['title', page.title],
		['tags', page.tags],
		['folders', page.folders],
	];

	for (const [field, source] of fields) {
		const terms = result.terms.filter((term) => result.match[term]?.includes(field));
		for (const term of terms) {
			const expression = new RegExp(
				`(?<![\\p{L}\\p{N}_])${escapeRegExp(term)}(?![\\p{L}\\p{N}_])`,
				'giu',
			);
			for (const found of source.matchAll(expression)) {
				const index = found.index;
				const end = index + found[0].length;
				const beforeStart = Math.max(0, index - 48);
				const afterEnd = Math.min(source.length, end + 48);
				const before = source.slice(beforeStart, index).trimStart();
				const after = source.slice(end, afterEnd).trimEnd();
				matchesByTerm.get(term)?.push({
					before: beforeStart ? `…${before.replace(/^\S+\s*/, '')}` : before,
					match: found[0],
					after: afterEnd < source.length ? `${after.replace(/\s+\S*$/, '')}…` : after,
				});
			}
		}
	}

	for (let occurrence = 0; snippets.length < 5; occurrence += 1) {
		let foundMatch = false;
		for (const matches of matchesByTerm.values()) {
			const snippet = matches[occurrence];
			if (!snippet) continue;
			foundMatch = true;
			const key = `${snippet.before}\0${snippet.match}\0${snippet.after}`;
			if (seen.has(key)) continue;
			seen.add(key);
			snippets.push(snippet);
			if (snippets.length === 5) break;
		}
		if (!foundMatch) break;
	}

	return snippets;
}

function escapeRegExp(value: string) {
	return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}
