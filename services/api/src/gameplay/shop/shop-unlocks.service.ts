import { Injectable } from '@nestjs/common';
import { randomInt } from 'node:crypto';
import { and, eq } from 'drizzle-orm';
import { DatabaseService, shopUnlocks } from '../../database/database.service';
import { MinecraftIdentityService } from '../../database/minecraft-identity.service';
import { KnowledgeService } from '../knowledge/knowledge.service';
import { FeatureTogglesService } from '../../toggles/feature-toggles.service';
import {
	type CatalogItem,
	ShopItemCatalogService,
	type ShopItemType,
} from './shop-item-catalog.service';

export interface ShopUnlockAvailability {
	knowledge: boolean;
	charms: boolean;
	cosmetics: boolean;
}

interface ShopUnlockResponse {
	unlocked: boolean;
	all_unlocked: boolean;
	knowledge_id: string;
	unlocked_id: string;
	priority: number;
	topic: string;
	message: string;
	unlocked_count: number;
	unlock_total: number;
	mastery_advancement_paths: string[];
}

@Injectable()
export class ShopUnlocksService {
	constructor(
		private readonly database: DatabaseService,
		private readonly minecraftIdentities: MinecraftIdentityService,
		private readonly itemCatalog: ShopItemCatalogService,
		private readonly knowledge: KnowledgeService,
		private readonly featureToggles: FeatureTogglesService,
	) {}

	unlockNextForMinecraftPlayer(
		minecraftUuid: string,
		minecraftUsernameInput: string,
		unlockTypeInput: string,
		sourceInput: string,
	): ShopUnlockResponse {
		const unlockType = normalizeUnlockType(unlockTypeInput);
		if (!unlockType) return noUnlock('That book cannot unlock this kind of reward.');

		const minecraftUsername = minecraftUsernameInput.trim();
		if (!minecraftUsername) return noUnlock('No Minecraft username was provided.');

		const user = this.minecraftIdentities.resolveAndRefresh(minecraftUuid, minecraftUsername);
		if (!user) {
			return noUnlock('No website account is linked to this Minecraft username yet.');
		}

		const candidates = this.unlockableItems(unlockType);
		if (!candidates.length) {
			return {
				...noUnlock(`There are no unlockable ${unlockType}s configured yet.`),
				all_unlocked: true,
			};
		}

		const source = sourceInput.trim() || `${unlockType}_book`;
		const latestDropId =
			unlockType === 'cosmetic' ? this.featureToggles.latestEnabledDropId() : null;
		for (let attempt = 0; attempt < 5; attempt++) {
			const picked = this.database.connection.transaction((transaction) => {
				const unlockedIds = this.unlockedItemIdsForUser(user.id, unlockType);
				const remaining = candidates.filter((item) => !unlockedIds.has(item.id));
				if (!remaining.length) return 'all-unlocked' as const;

				const chosen = pickFashionBookItem(remaining, latestDropId);
				const inserted = transaction
					.insert(shopUnlocks)
					.values({
						user_id: user.id,
						item_id: chosen.id,
						unlock_type: chosen.type,
						unlocked_at_unix_ms: Date.now(),
						source,
					})
					.onConflictDoNothing()
					.run();
				return inserted.changes === 1 ? chosen : null;
			});

			if (picked === 'all-unlocked') {
				return {
					...noUnlock(`You have already unlocked all available ${unlockType}s.`),
					all_unlocked: true,
					unlocked_count: candidates.length,
					unlock_total: candidates.length,
				};
			}
			if (picked) {
				const unlockedIds = this.unlockedItemIdsForUser(user.id, unlockType);
				const unlockMessage =
					picked.unlockMessage ??
					`You've unlocked ${picked.title}. Visit the website shop to see it.`;
				return {
					unlocked: true,
					all_unlocked: false,
					knowledge_id: picked.id,
					unlocked_id: picked.id,
					priority: picked.unlockWeight,
					topic: picked.title,
					message:
						picked.type === 'cosmetic' &&
						(picked.animated || picked.dyeable) &&
						user.is_member !== 1
							? `${unlockMessage} (Warning: Members-only)`
							: unlockMessage,
					unlocked_count: unlockedIds.size,
					unlock_total: candidates.length,
					mastery_advancement_paths:
						unlockType === 'cosmetic'
							? cosmeticMasteryPaths(picked, unlockedIds, candidates)
							: [],
				};
			}
		}
		return noUnlock('Unlock was busy. Try again.');
	}

	availabilityForMinecraftPlayer(minecraftUuid: string, minecraftUsernameInput: string) {
		const minecraftUsername = minecraftUsernameInput.trim();
		if (!minecraftUsername) return unavailableAccount('No Minecraft username was provided.');
		const user = this.minecraftIdentities.resolveAndRefresh(minecraftUuid, minecraftUsername);
		if (!user) {
			return unavailableAccount(
				'No website account is linked to this Minecraft username yet.',
			);
		}
		return { accountLinked: true, ...this.availabilityForUser(user.id), message: '' };
	}

	availabilityForUser(userId: number): ShopUnlockAvailability {
		return {
			knowledge: this.knowledge.hasRemainingForUser(userId),
			charms: this.hasRemainingForUser(userId, 'charm'),
			cosmetics: this.hasRemainingForUser(userId, 'cosmetic'),
		};
	}

	hasUnlockedAllAvailableCollectibles(userId: number): boolean {
		const charms = this.unlockableItems('charm');
		const cosmetics = this.unlockableItems('cosmetic');
		if (!charms.length || !cosmetics.length) return false;
		const unlockedIds = this.unlockedItemIdsForUser(userId);
		return [...charms, ...cosmetics].every((item) => unlockedIds.has(item.id));
	}

	unlockedItemIdsForUser(userId: number, type?: ShopItemType): Set<string> {
		const rows = this.database.connection
			.select({ itemId: shopUnlocks.item_id })
			.from(shopUnlocks)
			.where(
				type
					? and(eq(shopUnlocks.user_id, userId), eq(shopUnlocks.unlock_type, type))
					: eq(shopUnlocks.user_id, userId),
			)
			.all();
		return new Set(rows.map((row) => row.itemId));
	}

	private hasRemainingForUser(userId: number, type: 'charm' | 'cosmetic'): boolean {
		const items = this.unlockableItems(type);
		if (!items.length) return false;
		const unlockedIds = this.unlockedItemIdsForUser(userId, type);
		return items.some((item) => !unlockedIds.has(item.id));
	}

	private unlockableItems(type: 'charm' | 'cosmetic'): CatalogItem[] {
		const enabled = this.featureToggles.enabledKeys();
		return this.itemCatalog
			.load()
			.items.filter(
				(item) =>
					item.type === type &&
					(!item.gameplayToggle || enabled.has(item.gameplayToggle)),
			);
	}
}

function normalizeUnlockType(value: string): 'charm' | 'cosmetic' | null {
	const normalized = value.trim().toLowerCase();
	if (normalized === 'charm' || normalized === 'charms') return 'charm';
	if (normalized === 'cosmetic' || normalized === 'cosmetics') return 'cosmetic';
	return null;
}

function pickWeightedRandomItem(items: CatalogItem[]): CatalogItem {
	let remainingWeight = randomInt(items.reduce((total, item) => total + item.unlockWeight, 0));
	for (const item of items) {
		remainingWeight -= item.unlockWeight;
		if (remainingWeight < 0) return item;
	}
	const fallback = items.at(-1);
	if (!fallback) throw new Error('Cannot select from an empty shop catalog.');
	return fallback;
}

function pickFashionBookItem(items: CatalogItem[], latestDropId: string | null): CatalogItem {
	if (!latestDropId) return pickWeightedRandomItem(items);
	const latest = items.filter((item) => item.drop === latestDropId);
	const other = items.filter((item) => item.drop !== latestDropId);
	const latestWeight = latest.reduce((total, item) => total + item.unlockWeight, 0);
	const otherWeight = other.reduce((total, item) => total + item.unlockWeight, 0);
	if (!latestWeight || latestWeight >= otherWeight) return pickWeightedRandomItem(items);
	return pickWeightedRandomItem(randomInt(2) === 0 ? latest : other);
}

function noUnlock(message: string): ShopUnlockResponse {
	return {
		unlocked: false,
		all_unlocked: false,
		knowledge_id: '',
		unlocked_id: '',
		priority: 0,
		topic: '',
		message,
		unlocked_count: 0,
		unlock_total: 0,
		mastery_advancement_paths: [],
	};
}

function cosmeticMasteryPaths(
	item: CatalogItem,
	unlockedIds: Set<string>,
	catalog: CatalogItem[],
): string[] {
	const paths = [`cosmetics/unlock_${item.rarity}`];
	for (const milestone of [1, 5, 10, 20, 30, 40, 50, 75, 100]) {
		if (unlockedIds.size >= milestone) paths.push(`cosmetics/unlock_${milestone}`);
	}
	if (unlockedIds.size >= catalog.length) paths.push('cosmetics/unlock_all');
	const villagerIds = catalog
		.map((candidate) => candidate.id)
		.filter(
			(id) =>
				(id.startsWith('cosmetic-villager-') && id !== 'cosmetic-villager-nose') ||
				id === 'cosmetic-witch-hat',
		);
	if (villagerIds.every((id) => unlockedIds.has(id))) paths.push('cosmetics/all_villager_hats');
	return paths;
}

function unavailableAccount(message: string) {
	return {
		accountLinked: false,
		knowledge: false,
		charms: false,
		cosmetics: false,
		message,
	};
}
