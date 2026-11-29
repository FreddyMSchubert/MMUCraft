import {
	BadRequestException,
	Injectable,
	Logger,
	NotFoundException,
	OnModuleDestroy,
} from '@nestjs/common';
import { DatabaseService, performanceSettings } from '../database/database.service';
import { MinecraftGrpcClientService } from '../grpc/minecraft-grpc-client.service';

const SYNC_RETRY_MS = 5_000;

const definitions = {
	elytra_speed_bps: {
		label: 'Elytra speed cap',
		description: 'Maximum flight speed for Elytra and Wings Charm, in blocks per second.',
		unit: 'blocks/s',
		defaultValue: 20,
		min: 0,
		step: 'any',
	},
	minecart_speed_bps: {
		label: 'Minecart speed cap',
		description: 'Maximum minecart speed, in blocks per second.',
		unit: 'blocks/s',
		defaultValue: 20,
		min: 1,
		max: 1000,
		step: 1,
	},
	view_distance_chunks: {
		label: 'View distance',
		description: 'Chunks sent to players around their position.',
		unit: 'chunks',
		defaultValue: 6,
		min: 2,
		max: 32,
		step: 1,
	},
	simulation_distance_chunks: {
		label: 'Simulation distance',
		description: 'Chunks around players that tick entities and blocks.',
		unit: 'chunks',
		defaultValue: 4,
		min: 2,
		max: 32,
		step: 1,
	},
} as const;

type SettingKey = keyof typeof definitions;

@Injectable()
export class PerformanceSettingsService implements OnModuleDestroy {
	private readonly logger = new Logger(PerformanceSettingsService.name);
	private syncChain = Promise.resolve(true);
	private retryTimer: ReturnType<typeof setTimeout> | null = null;

	constructor(
		private readonly database: DatabaseService,
		private readonly minecraft: MinecraftGrpcClientService,
	) {}

	onModuleDestroy() {
		if (this.retryTimer) clearTimeout(this.retryTimer);
	}

	getSnapshot() {
		const stored = new Map(
			this.database.connection
				.select()
				.from(performanceSettings)
				.all()
				.map(({ key, value }) => [key, value]),
		);
		return {
			settings: (
				Object.entries(definitions) as [SettingKey, (typeof definitions)[SettingKey]][]
			).map(([key, definition]) => ({
				key,
				value: stored.get(key) ?? definition.defaultValue,
			})),
		};
	}

	getAdminSettings() {
		return {
			settings: this.getSnapshot().settings.map(({ key, value }) => ({
				key,
				value,
				...definitions[key],
			})),
		};
	}

	async set(key: string, valueInput: unknown) {
		if (!Object.hasOwn(definitions, key))
			throw new NotFoundException('Performance setting not found');
		const definition = definitions[key as SettingKey];
		if (
			typeof valueInput !== 'number' ||
			!Number.isFinite(valueInput) ||
			valueInput <= 0 ||
			valueInput < definition.min ||
			('max' in definition && valueInput > definition.max) ||
			(definition.step === 1 && !Number.isInteger(valueInput))
		) {
			throw new BadRequestException(`Enter a valid value for ${definition.label}.`);
		}

		this.database.connection
			.insert(performanceSettings)
			.values({ key, value: valueInput })
			.onConflictDoUpdate({ target: performanceSettings.key, set: { value: valueInput } })
			.run();
		return { ...this.getAdminSettings(), minecraftSynced: await this.synchronize() };
	}

	private synchronize() {
		const attempt = this.syncChain.then(() => this.pushSnapshot());
		this.syncChain = attempt.catch(() => false);
		return attempt;
	}

	private async pushSnapshot() {
		try {
			const response = await this.minecraft.gameplay<{ applied: boolean }>(
				'ApplyPerformanceSettings',
				this.getSnapshot(),
			);
			if (!response.applied) throw new Error('Minecraft refused the performance settings');
			if (this.retryTimer) clearTimeout(this.retryTimer);
			this.retryTimer = null;
			return true;
		} catch (error) {
			this.logger.warn(
				`Could not synchronize performance settings; retrying: ${String(error)}`,
			);
			this.scheduleRetry();
			return false;
		}
	}

	private scheduleRetry() {
		if (this.retryTimer) return;
		this.retryTimer = setTimeout(() => {
			this.retryTimer = null;
			void this.synchronize();
		}, SYNC_RETRY_MS);
		this.retryTimer.unref();
	}
}
