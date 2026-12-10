import {
	BadRequestException,
	ForbiddenException,
	Injectable,
	Logger,
	NotFoundException,
} from '@nestjs/common';
import { asc, eq, sql } from 'drizzle-orm';
import { AuthenticatedUser } from '../auth/auth-session.service';
import { ADMIN_SIGNUP_EMAIL } from '../auth/auth.util';
import { FishingService } from '../fishing/fishing.service';
import { MinecraftGrpcClientService } from '../grpc/minecraft-grpc-client.service';
import {
	DatabaseService,
	UserRow,
	bigBossProgress,
	bigBossState,
	bigBossTransitions,
	dailyClaims,
	duckAwards,
	knowledgeUnlocks,
	playerProfiles,
	playerStats,
	shopUnlocks,
	users,
} from '../database/database.service';
import {
	calculateLoginStreak,
	currentDailyPeriodKey,
	LOGIN_BONUS_TASK_ID,
} from '../gameplay/dailies/daily-task-rules';
import { KnowledgeDocumentCatalogService } from '../gameplay/knowledge/knowledge-document-catalog.service';
import { ShopItemCatalogService } from '../gameplay/shop/shop-item-catalog.service';
import { FeatureTogglesService } from '../toggles/feature-toggles.service';
import { DUCKS, duckRank } from '../ducks/duck-catalog';
import { playerAvatarUrl } from './player-color';
import { customPlayerEmojis, type PlayerEmoji } from './player-emojis';
import {
	normalizeProfileInput,
	type PlayerProfile,
	type PlayerProfileInput,
} from './player-profile';
import { PlayerProfileStorageService } from './player-profile-storage.service';
import {
	buildStatOptions,
	defaultStats,
	normalizeStatsJson,
	type PlayerStats,
} from './player-statistics';
import { PlayerStatisticsSynchronizationService } from './player-statistics-synchronization.service';

const PLAYER_PAGE_SIZE = 42;

interface UnlockProgress {
	charms: { unlocked: number; total: number };
	cosmetics: { unlocked: number; total: number };
	knowledge: { unlocked: number; total: number };
}

export interface PlayerSummary {
	id: number;
	minecraftUsername: string;
	avatarUrl: string | null;
	isCurrentUser: boolean;
	canEditProfile: boolean;
	isMember: boolean;
	isCommittee: boolean;
	isRanked: boolean;
	customEmojis: PlayerEmoji[];
	isExternal: boolean;
	responsibleMinecraftUsername: string | null;
	responsiblePlayerColor: string | null;
	responsibleIsCommittee: boolean;
	responsibleCustomEmojis: PlayerEmoji[];
	profile: PlayerProfile;
	fishing: Record<string, number>;
	streakDuration: number;
	stats: PlayerStats;
	unlocks: UnlockProgress;
	ranks: Record<string, number>;
	ducks: { count: number; total: number; rank: string } | null;
}

@Injectable()
export class PlayersService {
	private readonly logger = new Logger(PlayersService.name);
	constructor(
		private readonly database: DatabaseService,
		private readonly featureToggles: FeatureTogglesService,
		private readonly fishing: FishingService,
		private readonly knowledgeCatalog: KnowledgeDocumentCatalogService,
		private readonly minecraft: MinecraftGrpcClientService,
		private readonly profiles: PlayerProfileStorageService,
		private readonly shopCatalog: ShopItemCatalogService,
		private readonly playerStatistics: PlayerStatisticsSynchronizationService,
	) {}

	listPlayers(
		viewer: AuthenticatedUser,
		pageInput?: string,
		selectedMinecraftUsernameInput?: string,
		all = false,
		selectedOnly = false,
	) {
		const page = all || selectedOnly ? 0 : normalizePage(pageInput);
		const query = this.database.connection
			.select()
			.from(users)
			.orderBy(asc(sql`lower(${users.minecraft_username})`));
		const userRows = selectedOnly
			? []
			: all
				? query.all()
				: query
						.limit(PLAYER_PAGE_SIZE + 1)
						.offset(page * PLAYER_PAGE_SIZE)
						.all();
		const hasMore = !all && !selectedOnly && userRows.length > PLAYER_PAGE_SIZE;
		const pageRows = all ? userRows : userRows.slice(0, PLAYER_PAGE_SIZE);

		const statsContext = this.getStatsContext();
		const catchCounts = this.fishing.getCatchCountsForUsers(pageRows.map((user) => user.id));
		const players = pageRows.map((user) =>
			this.serializePlayer(user, viewer, catchCounts.get(user.id), statsContext),
		);
		const selectedMinecraftUsername = selectedMinecraftUsernameInput?.trim() ?? '';
		const selectedRow = selectedMinecraftUsername
			? (this.database.connection
					.select()
					.from(users)
					.where(
						sql`lower(${users.minecraft_username}) = ${selectedMinecraftUsername.toLowerCase()}`,
					)
					.get() ?? null)
			: null;
		const selectedPlayer = selectedRow
			? (players.find((player) => player.id === selectedRow.id) ??
				this.serializePlayer(selectedRow, viewer, undefined, statsContext))
			: null;
		const stats = selectedPlayer
			? [...players.map((player) => player.stats), selectedPlayer.stats]
			: players.map((player) => player.stats);

		return {
			currentUserId: viewer.id,
			currentUserMinecraftUsername: viewer.minecraftUsername,
			statOptions: buildStatOptions(stats, this.featureToggles.enabledKeys().has('void')),
			players,
			selectedPlayer,
			requestedPlayer: selectedMinecraftUsername || null,
			page,
			pageSize: all || selectedOnly ? pageRows.length : PLAYER_PAGE_SIZE,
			hasMore,
		};
	}

	getPlayer(viewer: AuthenticatedUser, userIdInput: string) {
		const userId = Number(userIdInput);
		if (!Number.isInteger(userId) || userId <= 0) {
			throw new NotFoundException('Player not found');
		}

		const user = this.findUserById(userId);
		if (!user) {
			throw new NotFoundException('Player not found');
		}

		const statsContext = this.getStatsContext();
		return {
			currentUserId: viewer.id,
			statOptions: buildStatOptions(
				[this.playerStatistics.getForUser(user.id)],
				this.featureToggles.enabledKeys().has('void'),
			),
			player: this.serializePlayer(user, viewer, undefined, statsContext),
		};
	}

	async updateOwnProfile(user: AuthenticatedUser, input: PlayerProfileInput) {
		return await this.updateProfile(user, String(user.id), input);
	}

	async getCurrentLocation(viewer: AuthenticatedUser, userIdInput: string) {
		const target = this.requireEditablePlayer(viewer, userIdInput);
		const response = await this.minecraft
			.gameplay<{
				online: boolean;
				block_x: number;
				block_y: number;
				block_z: number;
			}>('GetCurrentClaimChunk', { minecraft_username: target.minecraft_username })
			.catch(() => null);

		if (!response?.online) {
			throw new BadRequestException(
				`${target.minecraft_username} must be online in Minecraft to use their current location.`,
			);
		}

		return { x: response.block_x, y: response.block_y, z: response.block_z };
	}

	async updateProfile(viewer: AuthenticatedUser, userIdInput: string, input: PlayerProfileInput) {
		const target = this.requireEditablePlayer(viewer, userIdInput);

		const now = Date.now();
		const profile = normalizeProfileInput(input, this.profiles.get(target.id));

		const values = {
			user_id: target.id,
			preferred_name: profile.preferredName,
			pronouns: profile.pronouns,
			course_year: profile.courseYear,
			discord_username: profile.discordUsername,
			base_x: profile.base.x,
			base_y: profile.base.y,
			base_z: profile.base.z,
			bio: profile.bio,
			color_hex: profile.customColor,
			show_death_counter: profile.showDeathCounter ? 1 : 0,
			show_nickname_in_nametag: profile.showNicknameInNametag ? 1 : 0,
			show_pronouns_in_nametag: profile.showPronounsInNametag ? 1 : 0,
			show_ducks_in_nametag: profile.showDucksInNametag ? 1 : 0,
			big_boss_opt_out: profile.bigBossOptOut ? 1 : 0,
			updated_at_unix_ms: now,
		};
		this.database.connection
			.insert(playerProfiles)
			.values(values)
			.onConflictDoUpdate({ target: playerProfiles.user_id, set: values })
			.run();

		const savedProfile = this.profiles.get(target.id);
		await this.synchronizePlayerPresentation(target.id);
		if (
			savedProfile.preferredName &&
			savedProfile.pronouns &&
			savedProfile.courseYear &&
			savedProfile.discordUsername &&
			savedProfile.bio &&
			savedProfile.base.x !== null &&
			savedProfile.base.y !== null &&
			savedProfile.base.z !== null
		) {
			void this.minecraft
				.tryGrantAdvancement(
					target.minecraft_uuid,
					target.minecraft_username,
					'social/full_profile',
				)
				.catch(() => undefined);
		}

		return {
			ok: true,
			profile: savedProfile,
		};
	}

	private serializePlayer(
		user: UserRow,
		viewer: AuthenticatedUser,
		fishing = this.fishing.getCatchCounts(user.id),
		statsContext = this.getStatsContext(),
	): PlayerSummary {
		const responsible =
			user.responsible_user_id === null ? null : this.findUserById(user.responsible_user_id);
		const profile = this.profiles.get(user.id);
		return {
			id: user.id,
			minecraftUsername: user.minecraft_username,
			avatarUrl: playerAvatarUrl(user.minecraft_uuid),
			isCurrentUser: user.id === viewer.id,
			canEditProfile: this.canEditProfile(viewer, user),
			isMember: user.is_member === 1,
			isCommittee: user.is_super_admin === 1 || user.is_committee === 1,
			isRanked: user.email !== ADMIN_SIGNUP_EMAIL,
			customEmojis: customPlayerEmojis(profile.customEmojisJson),
			isExternal: user.responsible_user_id !== null,
			responsibleMinecraftUsername: responsible?.minecraft_username ?? null,
			responsiblePlayerColor: responsible ? this.profiles.get(responsible.id).color : null,
			responsibleIsCommittee: Boolean(
				responsible && (responsible.is_super_admin === 1 || responsible.is_committee === 1),
			),
			responsibleCustomEmojis: responsible
				? customPlayerEmojis(this.profiles.get(responsible.id).customEmojisJson)
				: [],
			profile,
			fishing,
			streakDuration: statsContext.streaks.get(user.id) ?? 0,
			stats: statsContext.stats.get(user.id) ?? this.playerStatistics.getForUser(user.id),
			unlocks: statsContext.unlocks.get(user.id) ?? emptyUnlockProgress(),
			ranks: statsContext.ranks.get(user.id) ?? {},
			ducks: statsContext.duckCounts
				? {
						count: statsContext.duckCounts.get(user.id) ?? 0,
						total: DUCKS.length,
						rank: duckRank(statsContext.duckCounts.get(user.id) ?? 0),
					}
				: null,
		};
	}

	private getStatsContext() {
		const userRows = this.database.connection
			.select({
				id: users.id,
				email: users.email,
				isMember: users.is_member,
				username: users.minecraft_username,
			})
			.from(users)
			.all();
		const userIds = userRows.map((user) => user.id);
		const storedStats = new Map(
			this.database.connection
				.select({ userId: playerStats.user_id, json: playerStats.stats_json })
				.from(playerStats)
				.all()
				.map((row) => [row.userId, normalizeStatsJson(row.json)] as const),
		);
		const stats = new Map(userIds.map((id) => [id, storedStats.get(id) ?? defaultStats()]));
		if (this.featureToggles.enabledKeys().has('void')) {
			const bossState = this.database.connection.select().from(bigBossState).limit(1).get();
			const bossProgress = new Map(
				this.database.connection
					.select()
					.from(bigBossProgress)
					.all()
					.map((row) => [row.minecraft_username.toLowerCase(), row]),
			);
			const now = Date.now();
			const bossReigns = new Map(
				this.database.connection
					.select({
						username: sql<string>`lower(${bigBossTransitions.next_username})`,
						count: sql<number>`count(*)`,
						milliseconds: sql<number>`sum(max(0, coalesce((select later.at_unix_ms from big_boss_transitions later where later.id > ${bigBossTransitions.id} and later.reason <> 'defense' order by later.id limit 1), ${now}) - ${bigBossTransitions.at_unix_ms}))`,
					})
					.from(bigBossTransitions)
					.where(
						sql`${bigBossTransitions.next_username} is not null and ${bigBossTransitions.reason} <> 'defense'`,
					)
					.groupBy(sql`lower(${bigBossTransitions.next_username})`)
					.all()
					.map((row) => [row.username, row]),
			);
			for (const user of userRows) {
				const playerStats = stats.get(user.id);
				if (!playerStats) continue;
				const key = user.username.toLowerCase();
				const progress = bossProgress.get(key);
				const reigns = bossReigns.get(key);
				playerStats.bigBoss = {
					isBigBoss: bossState?.holder_username?.toLowerCase() === key,
					reigns: reigns?.count ?? 0,
					wins: progress?.win_count ?? 0,
					timeHeldMs: reigns?.milliseconds ?? 0,
					daysHeld: (reigns?.milliseconds ?? 0) / 86_400_000,
					qualifyingMs: progress?.qualifying_ms ?? 0,
					lastHeldAtUnixMs: progress?.last_held_at_unix_ms ?? null,
				};
			}
		}
		const loginDays = new Map<number, string[]>();
		for (const claim of this.database.connection
			.select({ userId: dailyClaims.user_id, periodKey: dailyClaims.period_key })
			.from(dailyClaims)
			.where(eq(dailyClaims.task_id, LOGIN_BONUS_TASK_ID))
			.all()) {
			const days = loginDays.get(claim.userId) ?? [];
			days.push(claim.periodKey);
			loginDays.set(claim.userId, days);
		}
		const currentPeriod = currentDailyPeriodKey();
		const streaks = new Map(
			userRows.map(
				({ id, isMember }) =>
					[
						id,
						calculateLoginStreak(
							loginDays.get(id) ?? [],
							currentPeriod,
							isMember === 1,
						),
					] as const,
			),
		);
		const unlocks = this.getUnlockProgress(userIds);
		const values = new Map<number, Record<string, number>>();

		for (const { id, email } of userRows) {
			if (email === ADMIN_SIGNUP_EMAIL) continue;
			const playerStats = stats.get(id);
			const progress = unlocks.get(id);
			if (!playerStats || !progress) continue;
			values.set(id, {
				'boss.isBigBoss': Number(playerStats.bigBoss.isBigBoss),
				'boss.reigns': playerStats.bigBoss.reigns,
				'boss.wins': playerStats.bigBoss.wins,
				'boss.timeHeldMs': playerStats.bigBoss.timeHeldMs,
				'boss.daysHeld': playerStats.bigBoss.daysHeld,
				'boss.qualifyingMs': playerStats.bigBoss.qualifyingMs,
				'boss.lastHeldAtUnixMs': playerStats.bigBoss.lastHeldAtUnixMs ?? 0,
				'money.earnedDabloons': playerStats.money.earnedDabloons,
				'dailies.streakDuration': streaks.get(id) ?? 0,
				'minecraft.deathsAndTotemPops':
					(playerStats.minecraft.stats['minecraft.custom.minecraft:deaths']?.value ?? 0) +
					(playerStats.minecraft.stats['minecraft.used.minecraft:totem_of_undying']
						?.value ?? 0),
				'unlocks.charms': progress.charms.unlocked,
				'unlocks.cosmetics': progress.cosmetics.unlocked,
				'unlocks.knowledge': progress.knowledge.unlocked,
				...Object.fromEntries(
					Object.values(playerStats.minecraft.stats).map((stat) => [
						stat.key,
						stat.value,
					]),
				),
			});
		}

		const duckCounts = this.featureToggles.enabledKeys().has('nether')
			? new Map<number, number>()
			: null;
		if (duckCounts) {
			for (const award of this.database.connection
				.select({ userId: duckAwards.user_id })
				.from(duckAwards)
				.all()) {
				duckCounts.set(award.userId, (duckCounts.get(award.userId) ?? 0) + 1);
			}
		}
		return { stats, streaks, unlocks, ranks: rankPlayers(values), duckCounts };
	}

	private getUnlockProgress(userIds: number[]) {
		const enabledToggles = this.featureToggles.enabledKeys();
		const shopItems = this.shopCatalog
			.load()
			.items.filter(
				(item) => !item.gameplayToggle || enabledToggles.has(item.gameplayToggle),
			);
		const charmIds = new Set(
			shopItems.filter((item) => item.type === 'charm').map((item) => item.id),
		);
		const cosmeticIds = new Set(
			shopItems.filter((item) => item.type === 'cosmetic').map((item) => item.id),
		);
		const knowledge = this.knowledgeCatalog.loadDocument();
		const knowledgeIds = new Set(
			knowledge.unlockable
				.filter((page) => !page.gameplayToggle || enabledToggles.has(page.gameplayToggle))
				.map((page) => page.id),
		);
		const publicKnowledge = knowledge.pages.length - knowledge.unlockable.length;
		const unlocked = new Map(userIds.map((id) => [id, emptyUnlockProgress()]));

		for (const row of this.database.connection
			.select({ userId: shopUnlocks.user_id, itemId: shopUnlocks.item_id })
			.from(shopUnlocks)
			.all()) {
			const progress = unlocked.get(row.userId);
			if (!progress) continue;
			if (charmIds.has(row.itemId)) progress.charms.unlocked++;
			if (cosmeticIds.has(row.itemId)) progress.cosmetics.unlocked++;
		}
		for (const row of this.database.connection
			.select({
				userId: knowledgeUnlocks.user_id,
				knowledgeId: knowledgeUnlocks.knowledge_id,
			})
			.from(knowledgeUnlocks)
			.all()) {
			const progress = unlocked.get(row.userId);
			if (progress && knowledgeIds.has(row.knowledgeId)) progress.knowledge.unlocked++;
		}
		for (const progress of unlocked.values()) {
			progress.charms.total = charmIds.size;
			progress.cosmetics.total = cosmeticIds.size;
			progress.knowledge.unlocked += publicKnowledge;
			progress.knowledge.total = publicKnowledge + knowledgeIds.size;
		}
		return unlocked;
	}

	private async applyPlayerPresentation(target: UserRow, profile: PlayerProfile) {
		const response = await this.minecraft.gameplay<{ applied: boolean }>(
			'ApplyPlayerPresentation',
			{
				minecraft_uuid: target.minecraft_uuid,
				nickname: profile.preferredName,
				pronouns: profile.pronouns,
				color_hex: profile.color,
				show_death_counter: profile.showDeathCounter,
				show_nickname_in_nametag: profile.showNicknameInNametag,
				show_pronouns_in_nametag: profile.showPronounsInNametag,
				show_ducks_in_nametag: profile.showDucksInNametag,
				is_member: target.is_member === 1,
				is_committee: target.is_super_admin === 1 || target.is_committee === 1,
				is_external: target.responsible_user_id !== null,
			},
		);
		if (!response.applied) throw new Error('Minecraft server refused the player presentation');
	}

	async synchronizePlayerPresentation(userId: number) {
		const target = this.findUserById(userId);
		if (!target?.minecraft_uuid) return;

		await this.applyPlayerPresentation(target, this.profiles.get(userId)).catch(
			(error: unknown) => {
				this.logger.warn(
					`Could not immediately synchronize player presentation to Minecraft: ${String(error)}`,
				);
			},
		);
	}

	private findUserById(userId: number): UserRow | null {
		return (
			this.database.connection.select().from(users).where(eq(users.id, userId)).get() ?? null
		);
	}

	private requireEditablePlayer(viewer: AuthenticatedUser, userIdInput: string) {
		const userId = Number(userIdInput);
		if (!Number.isInteger(userId) || userId <= 0) {
			throw new NotFoundException('Player not found');
		}
		const target = this.findUserById(userId);
		if (!target) throw new NotFoundException('Player not found');
		if (!this.canEditProfile(viewer, target)) {
			throw new ForbiddenException('You cannot edit this player profile');
		}
		return target;
	}

	private canEditProfile(viewer: AuthenticatedUser, target: UserRow) {
		return (
			target.id === viewer.id ||
			viewer.isSuperAdmin ||
			(viewer.isCommittee && target.is_committee !== 1 && target.is_super_admin !== 1)
		);
	}
}

function emptyUnlockProgress(): UnlockProgress {
	return {
		charms: { unlocked: 0, total: 0 },
		cosmetics: { unlocked: 0, total: 0 },
		knowledge: { unlocked: 0, total: 0 },
	};
}

function rankPlayers(values: Map<number, Record<string, number>>) {
	const byStat = new Map<string, { id: number; value: number }[]>();
	for (const [id, playerValues] of values) {
		for (const [key, value] of Object.entries(playerValues)) {
			const entries = byStat.get(key) ?? [];
			entries.push({ id, value });
			byStat.set(key, entries);
		}
	}
	const ranks = new Map<number, Record<string, number>>([...values.keys()].map((id) => [id, {}]));
	for (const [key, entries] of byStat) {
		entries.sort((left, right) => right.value - left.value);
		let nextRank = entries.length;
		for (let index = entries.length - 1; index >= 0; index--) {
			const entry = entries[index];
			if (!entry) continue;
			const rank = entry.value === entries[index + 1]?.value ? nextRank : index + 1;
			nextRank = rank;
			const playerRanks = ranks.get(entry.id);
			if (rank <= 10 && playerRanks) playerRanks[key] = rank;
		}
	}
	return ranks;
}

function normalizePage(value: string | undefined): number {
	const page = Number(value);
	return Number.isSafeInteger(page) && page >= 0 && Number.isSafeInteger(page * PLAYER_PAGE_SIZE)
		? page
		: 0;
}
