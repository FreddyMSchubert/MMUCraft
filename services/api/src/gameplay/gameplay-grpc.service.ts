import { Injectable, OnModuleInit } from '@nestjs/common';
import * as grpc from '@grpc/grpc-js';
import { GrpcServerService } from '../grpc/grpc-server.service';
import { UnaryCallback } from '../grpc/grpc.types';
import { OnlinePlayerPresenceService } from '../players/online-player-presence.service';
import { PlayerMoneyHistoryService } from '../players/player-money-history.service';
import { PlayerStatisticsSynchronizationService } from '../players/player-statistics-synchronization.service';
import { KnowledgeService } from './knowledge/knowledge.service';
import { ShopUnlocksService } from './shop/shop-unlocks.service';
import { FishingService } from '../fishing/fishing.service';
import { ClaimsService, ClaimsSnapshot } from '../claims/claims.service';
import { DailiesService } from './dailies/dailies.service';
import { DiscordService, MinecraftDiscordEvent } from '../discord/discord.service';
import { CommandLogsService } from '../database/command-logs.service';
import { DabloonInteractionsService } from '../database/dabloon-interactions.service';
import { AnnouncementsService } from '../announcements/announcements.service';
import { DucksService } from '../ducks/ducks.service';
import { BigBossService, type BossHeartbeat, type BossKill } from '../big-boss/big-boss.service';
import { PresentsService } from '../presents/presents.service';
import { PerformanceSettingsService } from '../performance/performance-settings.service';
import { VelocityService } from '../velocity/velocity.service';
import {
	FeatureTogglesService,
	type FeatureTogglesSnapshot,
} from '../toggles/feature-toggles.service';
import type {
	DailyTaskUpdateRequest,
	DailyTaskUpdateResponse,
	CommandExecutionRequest,
	DabloonInteractionRequest,
	EmptyGrpcRequest,
	FishCatchRequest,
	FishCatchResponse,
	KnowledgeUnlockRequest,
	KnowledgeUnlockResponse,
	KnowledgeTipRequest,
	KnowledgeTipResponse,
	MoneyEventRequest,
	MoneyEventResponse,
	PlayerStatisticsSyncRequest,
	PlayerStatisticsSyncResponse,
	UnlockAvailabilityRequest,
	UnlockAvailabilityResponse,
	AnnouncementsRequest,
	MarkAnnouncementsReadRequest,
	RecordDuckEventRequest,
	AckDuckDeliveryRequest,
} from './gameplay-grpc-message.types';

interface GameplayProtoRoot {
	mcstack: {
		gameplay: {
			v1: {
				GameplayEvents: grpc.ServiceClientConstructor & {
					service: grpc.ServiceDefinition;
				};
			};
		};
	};
}

@Injectable()
export class GameplayGrpcService implements OnModuleInit {
	constructor(
		private readonly grpcServer: GrpcServerService,
		private readonly knowledge: KnowledgeService,
		private readonly shopUnlocks: ShopUnlocksService,
		private readonly playerMoneyHistory: PlayerMoneyHistoryService,
		private readonly playerStatistics: PlayerStatisticsSynchronizationService,
		private readonly playerPresence: OnlinePlayerPresenceService,
		private readonly fishing: FishingService,
		private readonly claims: ClaimsService,
		private readonly dailies: DailiesService,
		private readonly discord: DiscordService,
		private readonly commandLogs: CommandLogsService,
		private readonly dabloonInteractions: DabloonInteractionsService,
		private readonly featureToggles: FeatureTogglesService,
		private readonly performanceSettings: PerformanceSettingsService,
		private readonly announcements: AnnouncementsService,
		private readonly ducks: DucksService,
		private readonly bigBoss: BigBossService,
		private readonly presents: PresentsService,
		private readonly velocity: VelocityService,
	) {}

	onModuleInit() {
		const gameplayProto = this.grpcServer.loadProto<GameplayProtoRoot>('gameplay.proto');

		this.grpcServer.addService(gameplayProto.mcstack.gameplay.v1.GameplayEvents.service, {
			GetPresentJoinStatus: this.getPresentJoinStatus.bind(this),
			UnlockNextKnowledge: this.unlockNextKnowledge.bind(this),
			GetKnowledgeTip: this.getKnowledgeTip.bind(this),
			GetUnlockAvailability: this.getUnlockAvailability.bind(this),
			SyncPlayerStats: this.syncPlayerStats.bind(this),
			RecordMoneyEvent: this.recordMoneyEvent.bind(this),
			RecordFishCatch: this.recordFishCatch.bind(this),
			GetCaughtFishIds: this.getCaughtFishIds.bind(this),
			GetClaimsSnapshot: this.getClaimsSnapshot.bind(this),
			GetFeatureToggles: this.getFeatureToggles.bind(this),
			GetPerformanceSettings: this.getPerformanceSettings.bind(this),
			GetDailyTasksSnapshot: this.getDailyTasksSnapshot.bind(this),
			UpdateDailyTask: this.updateDailyTask.bind(this),
			PublishDiscordEvent: this.publishDiscordEvent.bind(this),
			RecordCommandExecution: this.recordCommandExecution.bind(this),
			RecordDabloonInteraction: this.recordDabloonInteraction.bind(this),
			GetAnnouncements: this.getAnnouncements.bind(this),
			MarkAnnouncementsRead: this.markAnnouncementsRead.bind(this),
			RecordDuckEvent: this.recordDuckEvent.bind(this),
			AckDuckDelivery: this.ackDuckDelivery.bind(this),
			BigBossHeartbeat: this.bigBossHeartbeat.bind(this),
			BigBossJoin: this.bigBossJoin.bind(this),
			BigBossLeave: this.bigBossLeave.bind(this),
			GetBigBossTarget: this.getBigBossTarget.bind(this),
			RecordBigBossKill: this.recordBigBossKill.bind(this),
			UseAdventBanhammer: this.useAdventBanhammer.bind(this),
		});
	}

	private getPresentJoinStatus(
		call: grpc.ServerUnaryCall<{ minecraft_username: string }, { pending_count: number }>,
		callback: UnaryCallback<{ pending_count: number }>,
	) {
		callback(null, this.presents.joinStatus(call.request.minecraft_username));
	}

	private bigBossHeartbeat(
		call: grpc.ServerUnaryCall<BossHeartbeat, ReturnType<BigBossService['publicState']>>,
		callback: UnaryCallback<Awaited<ReturnType<BigBossService['heartbeat']>>>,
	) {
		void this.bigBoss.heartbeat(call.request).then(
			(result) => {
				callback(null, result);
			},
			(error: unknown) => {
				callback(
					error as grpc.ServiceError,
					{} as Awaited<ReturnType<BigBossService['heartbeat']>>,
				);
			},
		);
	}

	private bigBossJoin(
		call: grpc.ServerUnaryCall<
			{
				minecraft_username: string;
				dimension: string;
				x: number;
				y: number;
				z: number;
				in_claim: boolean;
			},
			object
		>,
		callback: UnaryCallback<Awaited<ReturnType<BigBossService['joined']>>>,
	) {
		void this.bigBoss.joined(call.request).then(
			(result) => {
				callback(null, result);
			},
			(error: unknown) => {
				callback(
					error as grpc.ServiceError,
					{} as Awaited<ReturnType<BigBossService['joined']>>,
				);
			},
		);
	}

	private bigBossLeave(
		call: grpc.ServerUnaryCall<{ minecraft_username: string }, object>,
		callback: UnaryCallback<ReturnType<BigBossService['left']>>,
	) {
		callback(null, this.bigBoss.left(call.request.minecraft_username));
	}

	private getBigBossTarget(
		_call: grpc.ServerUnaryCall<object, object>,
		callback: UnaryCallback<ReturnType<BigBossService['teleportTarget']>>,
	) {
		try {
			callback(null, this.bigBoss.teleportTarget());
		} catch (error) {
			callback(
				error as grpc.ServiceError,
				{} as ReturnType<BigBossService['teleportTarget']>,
			);
		}
	}

	private recordBigBossKill(
		call: grpc.ServerUnaryCall<BossKill, object>,
		callback: UnaryCallback<ReturnType<BigBossService['recordKill']>>,
	) {
		try {
			callback(null, this.bigBoss.recordKill(call.request));
		} catch (error) {
			callback(error as grpc.ServiceError, {} as ReturnType<BigBossService['recordKill']>);
		}
	}

	private useAdventBanhammer(
		call: grpc.ServerUnaryCall<
			{ victim_minecraft_uuid: string; victim_minecraft_username: string },
			{ accepted: boolean }
		>,
		callback: UnaryCallback<{ accepted: boolean }>,
	) {
		callback(
			null,
			this.velocity.useAdventBanhammer(
				call.request.victim_minecraft_uuid,
				call.request.victim_minecraft_username,
			),
		);
	}

	private getAnnouncements(
		call: grpc.ServerUnaryCall<
			AnnouncementsRequest,
			ReturnType<AnnouncementsService['getActiveForPlayer']>
		>,
		callback: UnaryCallback<ReturnType<AnnouncementsService['getActiveForPlayer']>>,
	) {
		callback(
			null,
			this.announcements.getActiveForPlayer(
				call.request.minecraft_uuid ?? '',
				call.request.include_read === true,
			),
		);
	}

	private markAnnouncementsRead(
		call: grpc.ServerUnaryCall<MarkAnnouncementsReadRequest, { marked: number }>,
		callback: UnaryCallback<{ marked: number }>,
	) {
		callback(
			null,
			this.announcements.markRead(
				call.request.minecraft_uuid ?? '',
				call.request.announcement_ids ?? [],
			),
		);
	}

	private recordCommandExecution(
		call: grpc.ServerUnaryCall<CommandExecutionRequest, { accepted: boolean }>,
		callback: UnaryCallback<{ accepted: boolean }>,
	) {
		callback(null, this.commandLogs.record(call.request));
	}

	private recordDabloonInteraction(
		call: grpc.ServerUnaryCall<DabloonInteractionRequest, { accepted: boolean }>,
		callback: UnaryCallback<{ accepted: boolean }>,
	) {
		callback(null, this.dabloonInteractions.record(call.request));
	}

	private getKnowledgeTip(
		call: grpc.ServerUnaryCall<KnowledgeTipRequest, KnowledgeTipResponse>,
		callback: UnaryCallback<KnowledgeTipResponse>,
	) {
		callback(
			null,
			this.knowledge.getRandomTipForMinecraftPlayer(
				call.request.minecraft_uuid ?? '',
				call.request.minecraft_username ?? '',
			),
		);
	}

	private publishDiscordEvent(
		call: grpc.ServerUnaryCall<MinecraftDiscordEvent, { accepted: boolean }>,
		callback: UnaryCallback<{ accepted: boolean }>,
	) {
		this.playerPresence.recordPresenceEvent(call.request);
		void this.discord
			.publish(call.request)
			.then(async (accepted) => {
				if (call.request.type === 'join' || call.request.type === 'first_join')
					await this.ducks.afterDiscordJoin(call.request.minecraft_uuid);
				callback(null, { accepted });
			})
			.catch((error: unknown) => {
				const cause = error instanceof Error ? error : new Error('Discord publish failed');
				const serviceError: grpc.ServiceError = Object.assign(cause, {
					code: grpc.status.UNKNOWN,
					details: cause.message,
					metadata: new grpc.Metadata(),
				});
				callback(serviceError, { accepted: false });
			});
	}

	private getDailyTasksSnapshot(
		_call: grpc.ServerUnaryCall<
			EmptyGrpcRequest,
			ReturnType<DailiesService['getMinecraftSnapshot']>
		>,
		callback: UnaryCallback<ReturnType<DailiesService['getMinecraftSnapshot']>>,
	) {
		callback(null, this.dailies.getMinecraftSnapshot());
	}

	private updateDailyTask(
		call: grpc.ServerUnaryCall<DailyTaskUpdateRequest, DailyTaskUpdateResponse>,
		callback: UnaryCallback<DailyTaskUpdateResponse>,
	) {
		callback(
			null,
			this.dailies.updateTaskFromMinecraft(
				call.request.user_id ?? 0,
				call.request.period_key ?? '',
				call.request.task_json ?? '',
			),
		);
	}

	private getClaimsSnapshot(
		_call: grpc.ServerUnaryCall<EmptyGrpcRequest, ClaimsSnapshot>,
		callback: UnaryCallback<ClaimsSnapshot>,
	) {
		callback(null, this.claims.getSnapshot());
	}

	private getFeatureToggles(
		_call: grpc.ServerUnaryCall<EmptyGrpcRequest, FeatureTogglesSnapshot>,
		callback: UnaryCallback<FeatureTogglesSnapshot>,
	) {
		callback(null, this.featureToggles.getSnapshot());
	}

	private getPerformanceSettings(
		_call: grpc.ServerUnaryCall<
			EmptyGrpcRequest,
			ReturnType<PerformanceSettingsService['getSnapshot']>
		>,
		callback: UnaryCallback<ReturnType<PerformanceSettingsService['getSnapshot']>>,
	) {
		callback(null, this.performanceSettings.getSnapshot());
	}

	private unlockNextKnowledge(
		call: grpc.ServerUnaryCall<KnowledgeUnlockRequest, KnowledgeUnlockResponse>,
		callback: UnaryCallback<KnowledgeUnlockResponse>,
	) {
		const minecraftUsername = call.request.minecraft_username ?? '';
		const minecraftUuid = call.request.minecraft_uuid ?? '';
		const sourceItemId = call.request.source_item_id ?? 'knowledge_book';
		const unlockType = this.resolveUnlockType(call.request.unlock_type ?? '', sourceItemId);
		const result =
			unlockType === 'knowledge'
				? this.knowledge.unlockNextForMinecraftUsername(
						minecraftUuid,
						minecraftUsername,
						sourceItemId,
					)
				: this.shopUnlocks.unlockNextForMinecraftPlayer(
						minecraftUuid,
						minecraftUsername,
						unlockType,
						sourceItemId,
					);
		const availability = this.shopUnlocks.availabilityForMinecraftPlayer(
			minecraftUuid,
			minecraftUsername,
		);
		if (result.unlocked && (unlockType === 'charm' || unlockType === 'cosmetic')) {
			this.ducks.awardShopCompletion(minecraftUuid, minecraftUsername);
		}

		callback(null, {
			...result,
			unlock_type: unlockType,
			unlocked_id:
				'unlocked_id' in result && typeof result.unlocked_id === 'string'
					? result.unlocked_id
					: result.knowledge_id,
			has_knowledge_to_unlock: availability.knowledge,
			has_charms_to_unlock: availability.charms,
			has_cosmetics_to_unlock: availability.cosmetics,
			read_reward_dabloons:
				unlockType === 'knowledge' ? this.knowledge.readRewardDabloons : 0,
			unlocked_count:
				'unlocked_count' in result && typeof result.unlocked_count === 'number'
					? result.unlocked_count
					: 0,
			unlock_total:
				'unlock_total' in result && typeof result.unlock_total === 'number'
					? result.unlock_total
					: 0,
			mastery_advancement_paths:
				'mastery_advancement_paths' in result &&
				Array.isArray(result.mastery_advancement_paths)
					? result.mastery_advancement_paths.filter(
							(path): path is string => typeof path === 'string',
						)
					: [],
		});
	}

	private getUnlockAvailability(
		call: grpc.ServerUnaryCall<UnlockAvailabilityRequest, UnlockAvailabilityResponse>,
		callback: UnaryCallback<UnlockAvailabilityResponse>,
	) {
		const availability = this.shopUnlocks.availabilityForMinecraftPlayer(
			call.request.minecraft_uuid ?? '',
			call.request.minecraft_username ?? '',
		);

		callback(null, {
			account_linked: availability.accountLinked,
			has_knowledge_to_unlock: availability.knowledge,
			has_charms_to_unlock: availability.charms,
			has_cosmetics_to_unlock: availability.cosmetics,
			message: availability.message,
		});
	}

	private syncPlayerStats(
		call: grpc.ServerUnaryCall<PlayerStatisticsSyncRequest, PlayerStatisticsSyncResponse>,
		callback: UnaryCallback<PlayerStatisticsSyncResponse>,
	) {
		const result = this.playerStatistics.synchronizeFromMinecraft(
			call.request.minecraft_uuid ?? '',
			call.request.minecraft_username ?? '',
			call.request.stats ?? [],
			typeof call.request.balance_dabloons === 'number'
				? call.request.balance_dabloons
				: null,
			typeof call.request.unix_ms === 'number' ? call.request.unix_ms : null,
		);
		const playTimeTicks =
			call.request.stats?.find((stat) => stat.key === 'minecraft.custom.minecraft:play_time')
				?.value ?? 0;
		const duckState = this.ducks.onPlayerSync(
			call.request.minecraft_uuid ?? '',
			call.request.minecraft_username ?? '',
			playTimeTicks,
			call.request.duck_login === true,
			result.previousLastPlayedAtUnixMs === 0,
			(call.request.committee_kill_progress ?? []).map((progress) => ({
				username: progress.minecraft_username ?? '',
				obtainedAtUnixMs: progress.obtained_at_unix_ms ?? 0,
			})),
		);

		callback(null, {
			accepted: result.accepted,
			account_linked: result.accountLinked,
			is_member: result.isMember,
			is_committee: result.isCommittee,
			is_external: result.isExternal,
			nickname: result.nickname,
			pronouns: result.pronouns,
			color_hex: result.color,
			show_death_counter: result.showDeathCounter,
			show_nickname_in_nametag: result.showNicknameInNametag,
			show_pronouns_in_nametag: result.showPronounsInNametag,
			show_ducks_in_nametag: result.showDucksInNametag,
			previous_last_played_at_unix_ms: result.previousLastPlayedAtUnixMs,
			first_in_any_statistic: result.firstInAnyStatistic,
			referral_reward_dabloons: result.referralRewardDabloons,
			duck_count: duckState.count,
			duck_new_awards: duckState.newAwards,
			duck_pending_items: duckState.pending,
			surprising_saturday_rewards: [],
			message: result.message,
		});
	}

	private recordDuckEvent(
		call: grpc.ServerUnaryCall<
			RecordDuckEventRequest,
			{ account_linked: boolean; duck_count: number }
		>,
		callback: UnaryCallback<{ account_linked: boolean; duck_count: number }>,
	) {
		void this.ducks
			.recordEvent(
				call.request.minecraft_uuid ?? '',
				call.request.minecraft_username ?? '',
				call.request.duck_id ?? 0,
				call.request.victim_minecraft_uuid ?? '',
				call.request.event_unix_ms ?? 0,
			)
			.then(
				(result) => {
					callback(null, {
						account_linked: result.accountLinked,
						duck_count: result.count,
					});
				},
				(error: unknown) => {
					const message = error instanceof Error ? error.message : String(error);
					callback(
						Object.assign(new Error(message), {
							code: grpc.status.UNKNOWN,
							details: message,
							metadata: new grpc.Metadata(),
						}),
						{ account_linked: false, duck_count: 0 },
					);
				},
			);
	}

	private ackDuckDelivery(
		call: grpc.ServerUnaryCall<AckDuckDeliveryRequest, { marked: boolean }>,
		callback: UnaryCallback<{ marked: boolean }>,
	) {
		callback(null, {
			marked: this.ducks.markDelivered(
				call.request.minecraft_uuid ?? '',
				call.request.minecraft_username ?? '',
				call.request.duck_id ?? 0,
				call.request.awarded_at_unix_ms ?? 0,
			),
		});
	}

	private recordMoneyEvent(
		call: grpc.ServerUnaryCall<MoneyEventRequest, MoneyEventResponse>,
		callback: UnaryCallback<MoneyEventResponse>,
	) {
		const result = this.playerMoneyHistory.recordForMinecraftPlayer(
			call.request.minecraft_uuid ?? '',
			call.request.minecraft_username ?? '',
			call.request.source ?? 'minecraft',
			call.request.amount_dabloons ?? 0,
			typeof call.request.balance_dabloons === 'number'
				? call.request.balance_dabloons
				: null,
			call.request.reference_id ?? '',
			typeof call.request.unix_ms === 'number' ? call.request.unix_ms : null,
		);
		if (call.request.source === 'advancement') {
			this.dailies.notifyAdvancementCompletion(
				result.userId,
				call.request.reference_id ?? '',
			);
		}

		callback(null, {
			recorded: result.recorded,
			duplicate: result.duplicate,
			account_linked: result.accountLinked,
			message: result.message,
		});
	}

	private resolveUnlockType(
		input: string,
		sourceItemId: string,
	): 'knowledge' | 'charm' | 'cosmetic' {
		const explicit = input.trim().toLowerCase();
		if (explicit === 'knowledge' || explicit === 'charm' || explicit === 'cosmetic') {
			return explicit;
		}

		if (sourceItemId === 'charm-magic-book') {
			return 'charm';
		}
		if (sourceItemId === 'charm-fashion-book') {
			return 'cosmetic';
		}

		return 'knowledge';
	}

	private recordFishCatch(
		call: grpc.ServerUnaryCall<FishCatchRequest, FishCatchResponse>,
		callback: UnaryCallback<FishCatchResponse>,
	) {
		const response = this.fishing.recordCatch({
			minecraftUuid: call.request.minecraft_uuid ?? '',
			minecraftUsername: call.request.minecraft_username ?? '',
			fishId: call.request.fish_id ?? '',
			lengthCm: call.request.length_cm ?? 0,
			rarity: call.request.rarity ?? 'common',
			caughtAtUnixMs: call.request.unix_ms ?? Date.now(),
		});
		if (
			!response.recorded ||
			!response.mastery_advancement_paths.includes('fishing/full_compendium')
		) {
			callback(null, response);
			return;
		}
		void this.ducks
			.onFishCatch(call.request.minecraft_uuid ?? '', call.request.minecraft_username ?? '')
			.then(
				() => {
					callback(null, response);
				},
				(error: unknown) => {
					callback(error as grpc.ServiceError, response);
				},
			);
	}

	private getCaughtFishIds(
		call: grpc.ServerUnaryCall<{ minecraft_uuid: string }, { fish_ids: string[] }>,
		callback: UnaryCallback<{ fish_ids: string[] }>,
	) {
		callback(null, { fish_ids: this.fishing.caughtFishIds(call.request.minecraft_uuid) });
	}
}
