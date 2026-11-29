import { Body, Controller, Get, Headers, Param, Patch } from '@nestjs/common';
import { AuthSessionService } from '../auth/auth-session.service';
import { PerformanceSettingsService } from './performance-settings.service';

@Controller('api/admin/performance')
export class PerformanceSettingsController {
	constructor(
		private readonly auth: AuthSessionService,
		private readonly settings: PerformanceSettingsService,
	) {}

	@Get()
	list(@Headers('cookie') cookieHeader: string | undefined) {
		this.auth.requireCommitteeSession(cookieHeader);
		return this.settings.getAdminSettings();
	}

	@Patch(':key')
	set(
		@Headers('cookie') cookieHeader: string | undefined,
		@Param('key') key: string,
		@Body() body: { value?: unknown } | undefined,
	) {
		this.auth.requireCommitteeSession(cookieHeader);
		return this.settings.set(key, body?.value);
	}
}
