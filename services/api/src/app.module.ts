import { Module } from '@nestjs/common';
import { AuthModule } from './auth/auth.module';
import { DatabaseModule } from './database/database.module';
import { GameplayModule } from './gameplay/gameplay.module';
import { GrpcModule } from './grpc/grpc.module';
import { MinecraftCacheAdminController } from './grpc/minecraft-cache-admin.controller';
import { GiftsModule } from './gifts/gifts.module';
import { HealthController } from './health.controller';
import { PlayersModule } from './players/players.module';
import { DiscordModule } from './discord/discord.module';
import { ShutdownModule } from './shutdown';
import { MonitoringModule } from './monitoring/monitoring.module';
import { VelocityModule } from './velocity/velocity.module';
import { FeatureTogglesModule } from './toggles/feature-toggles.module';
import { PerformanceSettingsModule } from './performance/performance-settings.module';
import { AnnouncementsModule } from './announcements/announcements.module';
import { LaunchModule } from './launch/launch.module';
import { BuildEventsModule } from './build-events/build-events.module';
import { AdventModule } from './advent/advent.module';
import { BigBossModule } from './big-boss/big-boss.module';
import { PresentsModule } from './presents/presents.module';

@Module({
	imports: [
		DatabaseModule,
		GrpcModule,
		DiscordModule,
		AuthModule,
		GameplayModule,
		PlayersModule,
		GiftsModule,
		ShutdownModule,
		MonitoringModule,
		VelocityModule,
		FeatureTogglesModule,
		PerformanceSettingsModule,
		AnnouncementsModule,
		LaunchModule,
		BuildEventsModule,
		AdventModule,
		BigBossModule,
		PresentsModule,
	],
	controllers: [HealthController, MinecraftCacheAdminController],
})
export class AppModule {}
