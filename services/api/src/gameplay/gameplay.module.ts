import { Module } from '@nestjs/common';
import { KnowledgeModule } from './knowledge/knowledge.module';
import { GameplayGrpcService } from './gameplay-grpc.service';
import { DailiesModule } from './dailies/dailies.module';
import { ShopModule } from './shop/shop.module';
import { PlayersModule } from '../players/players.module';
import { FishingModule } from '../fishing/fishing.module';
import { ClaimsModule } from '../claims/claims.module';
import { DiscordModule } from '../discord/discord.module';
import { FeatureTogglesModule } from '../toggles/feature-toggles.module';
import { PerformanceSettingsModule } from '../performance/performance-settings.module';
import { DatabaseModule } from '../database/database.module';
import { AnnouncementsModule } from '../announcements/announcements.module';
import { DropAnalyticsModule } from './drop-analytics/drop-analytics.module';
import { VelocityModule } from '../velocity/velocity.module';
import { DucksModule } from '../ducks/ducks.module';
import { BigBossModule } from '../big-boss/big-boss.module';
import { PresentsModule } from '../presents/presents.module';

@Module({
	imports: [
		KnowledgeModule,
		DailiesModule,
		ShopModule,
		PlayersModule,
		FishingModule,
		ClaimsModule,
		DiscordModule,
		FeatureTogglesModule,
		PerformanceSettingsModule,
		DatabaseModule,
		AnnouncementsModule,
		DropAnalyticsModule,
		VelocityModule,
		DucksModule,
		BigBossModule,
		PresentsModule,
	],
	providers: [GameplayGrpcService],
})
export class GameplayModule {}
