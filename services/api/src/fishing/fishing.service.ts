import { Injectable, NotFoundException } from '@nestjs/common';
import { and, count, eq, inArray, max, min, ne } from 'drizzle-orm';
import { interval, map, merge, of, Subject } from 'rxjs';
import { AuthenticatedUser } from '../auth/auth-session.service';
import { ADMIN_SIGNUP_EMAIL } from '../auth/auth.util';
import {
	DatabaseService,
	FishCatchRow,
	fishCatches,
	playerProfiles,
	users,
} from '../database/database.service';
import {
	MinecraftIdentityService,
	normalizeMinecraftUuid,
} from '../database/minecraft-identity.service';
import { effectivePlayerColor, playerAvatarUrl } from '../players/player-color';
import { customPlayerEmojis } from '../players/player-emojis';
import { FeatureTogglesService } from '../toggles/feature-toggles.service';
import { FishCatalogService } from './fish-catalog.service';

interface RecordCatchInput {
	minecraftUuid: string;
	minecraftUsername: string;
	fishId: string;
	lengthCm: number;
	rarity: string;
	caughtAtUnixMs: number;
}

@Injectable()
export class FishingService {
	private readonly catchEvents = new Subject<{ data: unknown }>();

	constructor(
		private readonly database: DatabaseService,
		private readonly identities: MinecraftIdentityService,
		private readonly fishCatalog: FishCatalogService,
		private readonly featureToggles: FeatureTogglesService,
	) {}

	caughtFishIds(minecraftUuid: string): string[] {
		const uuid = normalizeMinecraftUuid(minecraftUuid);
		if (!uuid) return [];
		return this.database.connection
			.select({ fishId: fishCatches.fish_id })
			.from(fishCatches)
			.innerJoin(users, eq(fishCatches.user_id, users.id))
			.where(eq(users.minecraft_uuid, uuid))
			.all()
			.map((row) => row.fishId);
	}

	hasFullCompendium(userId: number): boolean {
		const fish = this.fishCatalog.definitions();
		if (fish.length === 0) return false;
		const caught = new Set(
			this.database.connection
				.select({ id: fishCatches.fish_id })
				.from(fishCatches)
				.where(eq(fishCatches.user_id, userId))
				.all()
				.map((row) => row.id),
		);
		return fish.every(({ id }) => caught.has(id));
	}

	recordCatch(input: RecordCatchInput) {
		const visibleFish = this.visibleFish();
		const definition = visibleFish.find((fish) => fish.id === input.fishId);
		const user = this.identities.resolveAndRefresh(
			input.minecraftUuid,
			input.minecraftUsername,
		);
		if (!definition || !user || !Number.isFinite(input.lengthCm) || input.lengthCm <= 0) {
			return this.unrecorded(
				Boolean(user),
				definition ? 'Invalid fish length.' : 'Unknown fish.',
			);
		}

		const caughtAtUnixMs = normalizeUnixMs(input.caughtAtUnixMs);
		const result = this.database.connection.transaction((tx) => {
			const previous =
				tx
					.select()
					.from(fishCatches)
					.where(
						and(
							eq(fishCatches.user_id, user.id),
							eq(fishCatches.fish_id, definition.id),
						),
					)
					.get() ?? null;
			const serverRecords = tx
				.select({
					count: count(),
					largest: max(fishCatches.largest_length_cm),
					smallest: min(fishCatches.smallest_length_cm),
				})
				.from(fishCatches)
				.innerJoin(users, eq(fishCatches.user_id, users.id))
				.where(
					and(
						eq(fishCatches.fish_id, definition.id),
						ne(users.email, ADMIN_SIGNUP_EMAIL),
					),
				)
				.get();

			const firstCatch = previous === null;
			const firstServerCatch = !serverRecords?.count;
			const personalSizeRecord = firstCatch || input.lengthCm > previous.largest_length_cm;
			const personalSmallestRecord =
				firstCatch || input.lengthCm < previous.smallest_length_cm;
			const serverSizeRecord =
				serverRecords?.largest == null || input.lengthCm > serverRecords.largest;
			const serverSmallestRecord =
				serverRecords?.smallest == null || input.lengthCm < serverRecords.smallest;
			const values = {
				user_id: user.id,
				fish_id: definition.id,
				first_length_cm: previous?.first_length_cm ?? input.lengthCm,
				first_caught_at_unix_ms: previous?.first_caught_at_unix_ms ?? caughtAtUnixMs,
				smallest_length_cm: personalSmallestRecord
					? input.lengthCm
					: previous.smallest_length_cm,
				smallest_caught_at_unix_ms: personalSmallestRecord
					? caughtAtUnixMs
					: previous.smallest_caught_at_unix_ms,
				largest_length_cm: personalSizeRecord ? input.lengthCm : previous.largest_length_cm,
				largest_caught_at_unix_ms: personalSizeRecord
					? caughtAtUnixMs
					: previous.largest_caught_at_unix_ms,
			};

			tx.insert(fishCatches)
				.values(values)
				.onConflictDoUpdate({
					target: [fishCatches.user_id, fishCatches.fish_id],
					set: values,
				})
				.run();

			return {
				firstCatch,
				firstServerCatch: user.email !== ADMIN_SIGNUP_EMAIL && firstServerCatch,
				personalSizeRecord,
				personalSmallestRecord,
				serverSizeRecord: user.email !== ADMIN_SIGNUP_EMAIL && serverSizeRecord,
				serverSmallestRecord: user.email !== ADMIN_SIGNUP_EMAIL && serverSmallestRecord,
			};
		});
		const firstServerCatchAnnouncement =
			result.firstServerCatch && ['rare', 'epic'].includes(definition.rarity);
		const announce =
			firstServerCatchAnnouncement || ['legendary', 'mythical'].includes(definition.rarity);
		const counts = this.getCatchCounts(user.id);
		const rarityTotal = visibleFish.filter((fish) => fish.rarity === definition.rarity).length;
		const masteryAdvancementPaths = ['fishing/first_catch', `fishing/${definition.rarity}`];
		if (result.serverSizeRecord) masteryAdvancementPaths.push('fishing/server_largest_record');
		if (result.serverSmallestRecord)
			masteryAdvancementPaths.push('fishing/server_smallest_record');
		if ((counts[definition.rarity] ?? 0) >= rarityTotal) {
			masteryAdvancementPaths.push(`fishing/all_${definition.rarity}`);
		}
		if ((counts.total ?? 0) >= visibleFish.length) {
			masteryAdvancementPaths.push('fishing/full_compendium');
		}

		const response = {
			recorded: true,
			account_linked: true,
			first_catch: result.firstCatch,
			personal_size_record: result.personalSizeRecord,
			personal_smallest_record: result.personalSmallestRecord,
			server_size_record: result.serverSizeRecord,
			server_smallest_record: result.serverSmallestRecord,
			announce,
			first_server_catch_announcement: firstServerCatchAnnouncement,
			first_server_catch: result.firstServerCatch,
			message: 'Fish catch recorded.',
			mastery_advancement_paths: masteryAdvancementPaths,
		};
		if (Object.values(result).some(Boolean)) {
			this.catchEvents.next({
				data: {
					type: 'catch',
					userId: user.id,
					minecraftUsername: user.minecraft_username,
					fishId: definition.id,
					rarity: definition.rarity,
					lengthCm: input.lengthCm,
					caughtAtUnixMs,
					...result,
				},
			});
		}
		return response;
	}

	getCompendium(viewer: AuthenticatedUser, userIdInput?: string) {
		const enabled = this.featureToggles.enabledKeys();
		const netherOpen = enabled.has('nether');
		const visibleFish = this.visibleFish();
		const visibleIds = new Set(visibleFish.map((fish) => fish.id));
		const requestedUserId = Number(userIdInput ?? viewer.id);
		const selectedUserId =
			Number.isInteger(requestedUserId) && requestedUserId > 0 ? requestedUserId : viewer.id;
		const playerRows = this.database.connection
			.select()
			.from(users)
			.all()
			.sort((left, right) =>
				left.minecraft_username.localeCompare(right.minecraft_username, 'en', {
					sensitivity: 'base',
				}),
			);
		const profilesById = new Map(
			this.database.connection
				.select()
				.from(playerProfiles)
				.all()
				.map((profile) => [profile.user_id, profile]),
		);
		if (!playerRows.some((player) => player.id === selectedUserId)) {
			throw new NotFoundException('Player not found');
		}

		const allCatches = this.database.connection.select().from(fishCatches).all();
		const selectedCatches = new Map<string, FishCatchRow>();
		const catchCountByUserId = new Map<number, number>();
		const catchesByFishId = new Map<string, FishCatchRow[]>();
		const playersById = new Map(playerRows.map((player) => [player.id, player]));
		for (const fishCatch of allCatches) {
			if (!visibleIds.has(fishCatch.fish_id)) continue;
			if (fishCatch.user_id === selectedUserId) {
				selectedCatches.set(fishCatch.fish_id, fishCatch);
			}
			catchCountByUserId.set(
				fishCatch.user_id,
				(catchCountByUserId.get(fishCatch.user_id) ?? 0) + 1,
			);
			if (playersById.get(fishCatch.user_id)?.email === ADMIN_SIGNUP_EMAIL) continue;
			const serverRows = catchesByFishId.get(fishCatch.fish_id) ?? [];
			serverRows.push(fishCatch);
			catchesByFishId.set(fishCatch.fish_id, serverRows);
		}

		return {
			netherOpen,
			implementedFishCount: this.fishCatalog.definitions().length,
			currentUserId: viewer.id,
			selectedUserId,
			players: playerRows.map((player) => {
				const color = effectivePlayerColor(
					player.minecraft_uuid,
					profilesById.get(player.id)?.color_hex,
				);
				return {
					id: player.id,
					minecraftUsername: player.minecraft_username,
					pronouns: profilesById.get(player.id)?.pronouns ?? '',
					color,
					avatarUrl: playerAvatarUrl(player.minecraft_uuid),
					caughtTotal: catchCountByUserId.get(player.id) ?? 0,
					isCommittee: player.is_super_admin === 1 || player.is_committee === 1,
					isRanked: player.email !== ADMIN_SIGNUP_EMAIL,
					customEmojis: customPlayerEmojis(
						profilesById.get(player.id)?.custom_emojis_json,
					),
				};
			}),
			fish: visibleFish.map((definition) => {
				const serverRows = catchesByFishId.get(definition.id) ?? [];
				return {
					id: definition.id,
					title: definition.title,
					rarity: definition.rarity,
					tags: definition.tags,
					facts: definition.facts,
					iconUrl: definition.iconUrl,
					animation: definition.animation,
					catch: serializeCatch(selectedCatches.get(definition.id) ?? null),
					serverLargest: serializeServerRecord(
						serverRows,
						playersById,
						profilesById,
						'largest',
					),
					serverSmallest: serializeServerRecord(
						serverRows,
						playersById,
						profilesById,
						'smallest',
					),
				};
			}),
		};
	}

	getCatchCounts(userId: number) {
		return this.getCatchCountsForUsers([userId]).get(userId) ?? emptyCatchCounts();
	}

	getCatchCountsForUsers(userIds: number[]) {
		const rarityByFish = new Map(this.visibleFish().map((fish) => [fish.id, fish.rarity]));
		const countsByUserId = new Map(userIds.map((userId) => [userId, emptyCatchCounts()]));
		if (userIds.length === 0) return countsByUserId;

		const rows = this.database.connection
			.select()
			.from(fishCatches)
			.where(inArray(fishCatches.user_id, userIds))
			.all();
		for (const row of rows) {
			const rarity = rarityByFish.get(row.fish_id);
			if (!rarity) continue;
			const counts = countsByUserId.get(row.user_id);
			if (!counts) continue;
			counts.total = (counts.total ?? 0) + 1;
			counts[rarity] = (counts[rarity] ?? 0) + 1;
		}
		return countsByUserId;
	}

	events() {
		return merge(
			of({ data: { type: 'ready' } }),
			this.catchEvents,
			interval(15_000).pipe(map(() => ({ data: { type: 'ping' } }))),
		);
	}

	getTextureFilePath(fishId: string) {
		if (!this.visibleFish().some((fish) => fish.id === fishId)) {
			throw new NotFoundException('Fish texture not found');
		}
		return this.fishCatalog.textureFilePath(fishId);
	}

	private visibleFish() {
		const enabled = this.featureToggles.enabledKeys();
		return this.fishCatalog
			.definitions()
			.filter(
				(fish) =>
					(enabled.has('nether') || !fish.tags.includes('nether')) &&
					(enabled.has('void') || !fish.tags.includes('end')),
			);
	}

	private unrecorded(accountLinked: boolean, message: string) {
		return {
			recorded: false,
			account_linked: accountLinked,
			first_catch: false,
			personal_size_record: false,
			personal_smallest_record: false,
			server_size_record: false,
			server_smallest_record: false,
			announce: false,
			first_server_catch_announcement: false,
			first_server_catch: false,
			message,
			mastery_advancement_paths: [],
		};
	}
}

function serializeCatch(row: FishCatchRow | null) {
	if (!row) return null;
	return {
		first: { lengthCm: row.first_length_cm, caughtAtUnixMs: row.first_caught_at_unix_ms },
		smallest: {
			lengthCm: row.smallest_length_cm,
			caughtAtUnixMs: row.smallest_caught_at_unix_ms,
		},
		largest: { lengthCm: row.largest_length_cm, caughtAtUnixMs: row.largest_caught_at_unix_ms },
	};
}

function emptyCatchCounts(): Record<string, number> {
	return {
		total: 0,
		common: 0,
		uncommon: 0,
		rare: 0,
		epic: 0,
		legendary: 0,
		mythical: 0,
	};
}

function serializeServerRecord(
	rows: FishCatchRow[],
	players: Map<
		number,
		{
			id: number;
			minecraft_username: string;
			minecraft_uuid: string | null;
			is_member: number;
			is_committee: number;
			is_super_admin: number;
		}
	>,
	profiles: Map<number, { color_hex: string | null; custom_emojis_json: string | null }>,
	kind: 'largest' | 'smallest',
) {
	const row = rows.reduce<FishCatchRow | null>((record, candidate) => {
		if (!record) return candidate;
		return kind === 'largest'
			? candidate.largest_length_cm > record.largest_length_cm
				? candidate
				: record
			: candidate.smallest_length_cm < record.smallest_length_cm
				? candidate
				: record;
	}, null);
	if (!row) return null;
	const player = players.get(row.user_id);
	if (!player) return null;
	const color = effectivePlayerColor(player.minecraft_uuid, profiles.get(player.id)?.color_hex);
	const profile = profiles.get(player.id);
	return {
		lengthCm: kind === 'largest' ? row.largest_length_cm : row.smallest_length_cm,
		caughtAtUnixMs:
			kind === 'largest' ? row.largest_caught_at_unix_ms : row.smallest_caught_at_unix_ms,
		player: {
			id: player.id,
			minecraftUsername: player.minecraft_username,
			color,
			avatarUrl: playerAvatarUrl(player.minecraft_uuid),
			isCommittee: player.is_super_admin === 1 || player.is_committee === 1,
			isRanked: true,
			customEmojis: customPlayerEmojis(profile?.custom_emojis_json),
		},
	};
}

function normalizeUnixMs(value: number) {
	return Number.isFinite(value) && value > 0 ? Math.trunc(value) : Date.now();
}
