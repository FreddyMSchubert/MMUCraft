import { Module } from '@nestjs/common';
import { AuthModule } from '../auth/auth.module';
import { DatabaseModule } from '../database/database.module';
import { PerformanceSettingsController } from './performance-settings.controller';
import { PerformanceSettingsService } from './performance-settings.service';

@Module({
	imports: [AuthModule, DatabaseModule],
	controllers: [PerformanceSettingsController],
	providers: [PerformanceSettingsService],
	exports: [PerformanceSettingsService],
})
export class PerformanceSettingsModule {}
