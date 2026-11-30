import { Body, Controller, Get, Headers, Param, Post, Put } from '@nestjs/common';
import { AuthSessionService } from '../auth/auth-session.service';
import { AdventService } from './advent.service';

@Controller('api/advent')
export class AdventController {
	constructor(
		private readonly auth: AuthSessionService,
		private readonly advent: AdventService,
	) {}

	@Get()
	get(@Headers('cookie') cookie: string | undefined) {
		return this.advent.getCalendar(this.auth.requireSession(cookie));
	}

	@Post('mine')
	mine(
		@Headers('cookie') cookie: string | undefined,
		@Body() body: { x?: unknown; y?: unknown } | undefined,
	) {
		return this.advent.mine(this.auth.requireSession(cookie), body?.x, body?.y);
	}

	@Post('secret/claim')
	claimSecret(
		@Headers('cookie') cookie: string | undefined,
		@Body() body: { x?: unknown; y?: unknown } | undefined,
	) {
		return this.advent.claimSecret(this.auth.requireSession(cookie), body?.x, body?.y);
	}

	@Get(':day/reward')
	reward(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		this.auth.requireSession(cookie);
		return this.advent.getRewardPreview(day);
	}

	@Post(':day/cheat')
	cheat(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		return this.advent.penalizeCheater(this.auth.requireSession(cookie), day);
	}

	@Post(':day/claim')
	claim(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		return this.advent.claim(this.auth.requireSession(cookie), day);
	}

	@Post(':day/claim-streak')
	claimStreak(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		return this.advent.claimStreak(this.auth.requireSession(cookie), day);
	}
}

@Controller('api/admin/advent')
export class AdventAdminController {
	constructor(
		private readonly auth: AuthSessionService,
		private readonly advent: AdventService,
	) {}

	@Get()
	get(@Headers('cookie') cookie: string | undefined) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.getAdmin();
	}

	@Put()
	put(
		@Headers('cookie') cookie: string | undefined,
		@Body() body: { layout?: unknown; revision?: unknown } | undefined,
	) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.saveLayout(body?.layout, body?.revision);
	}

	@Post('reset')
	reset(
		@Headers('cookie') cookie: string | undefined,
		@Body() body: { revision?: unknown; confirmation?: unknown; answer?: unknown } | undefined,
	) {
		this.auth.requireSuperAdminSession(cookie);
		return this.advent.resetLayout(body?.revision, body?.confirmation, body?.answer);
	}

	@Post(':day/mine')
	simulateMine(
		@Headers('cookie') cookie: string | undefined,
		@Param('day') day: string,
		@Body() body: { x?: unknown; y?: unknown } | undefined,
	) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.simulateMine(day, body?.x, body?.y);
	}

	@Post(':day/preview-gift')
	previewGift(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.previewGift(day);
	}

	@Post(':day/preview-streak')
	previewStreak(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.previewStreak(day);
	}

	@Post(':day/preview-secret')
	previewSecret(@Headers('cookie') cookie: string | undefined, @Param('day') day: string) {
		this.auth.requireCommitteeSession(cookie);
		return this.advent.previewSecret(day);
	}
}
