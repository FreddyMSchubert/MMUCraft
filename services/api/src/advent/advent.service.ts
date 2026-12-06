import { randomInt, randomUUID } from 'node:crypto';
import { BadRequestException, ConflictException, Injectable } from '@nestjs/common';
import { and, desc, eq, gte, lte } from 'drizzle-orm';
import type { AuthenticatedUser } from '../auth/auth-session.service';
import {
	adventClaims,
	adventLayouts,
	adventSecretClaims,
	adventSecrets,
	adventStreakClaims,
	DatabaseService,
} from '../database/database.service';
import { MinecraftGrpcClientService } from '../grpc/minecraft-grpc-client.service';
import { PlayerMoneyHistoryService } from '../players/player-money-history.service';
import {
	ADVENT_DAYS,
	ADVENT_YEAR,
	defaultAdventLayout,
	isMineableCell,
	type AdventLayout,
	validateAdventLayout,
} from './advent-layout';

interface GrantResult {
	granted: boolean;
	already_granted: boolean;
	message: string;
	balance_dabloons: number;
}

@Injectable()
export class AdventService {
	constructor(
		private readonly database: DatabaseService,
		private readonly minecraft: MinecraftGrpcClientService,
		private readonly moneyHistory: PlayerMoneyHistoryService,
	) {}

	getLayout() {
		const row = this.database.connection
			.select()
			.from(adventLayouts)
			.where(eq(adventLayouts.id, 1))
			.get();
		return {
			revision: row?.revision ?? 0,
			layout: row ? (JSON.parse(row.layout_json) as AdventLayout) : defaultAdventLayout(),
		};
	}

	async getRewardPreview(dayInput: unknown) {
		const day = Number(dayInput);
		const date = londonDate();
		if (
			!Number.isInteger(day) ||
			day < 1 ||
			day > ADVENT_DAYS ||
			date.year !== ADVENT_YEAR ||
			date.month !== 12 ||
			dayOffset(date) < day - 1
		)
			throw new BadRequestException('This Advent gift is not available yet.');
		const result = await this.minecraft.gameplay<{
			rewards: { day: number; title: string; note: string }[];
		}>('GetAdventRewards', {});
		const reward = result.rewards.find((reward) => reward.day === day) ?? {
			day,
			title: `Advent Day ${day}`,
			note: '',
		};
		return { day, title: reward.title, note: day === 6 ? '' : reward.note };
	}

	getCalendar(user: AuthenticatedUser) {
		const date = londonDate();
		const claims = this.database.connection
			.select({ day: adventClaims.day })
			.from(adventClaims)
			.where(
				and(
					eq(adventClaims.user_id, user.id),
					eq(adventClaims.year, ADVENT_YEAR),
					eq(adventClaims.status, 'delivered'),
				),
			)
			.all();
		const today = date.year === ADVENT_YEAR && date.month === 12 ? date.day : 0;
		const streakClaims = this.database.connection
			.select({ day: adventStreakClaims.day })
			.from(adventStreakClaims)
			.where(
				and(
					eq(adventStreakClaims.user_id, user.id),
					eq(adventStreakClaims.year, ADVENT_YEAR),
					eq(adventStreakClaims.status, 'delivered'),
				),
			)
			.all();
		return {
			...this.getLayout(),
			year: ADVENT_YEAR,
			today,
			claimedDays: claims.map((claim) => claim.day),
			streakClaimedDays: streakClaims.map((claim) => claim.day),
			streakRate: today ? this.streakRateThrough(user.id, today) : 0,
			secretClaimed: !!this.database.connection
				.select({ day: adventSecretClaims.day })
				.from(adventSecretClaims)
				.where(
					and(
						eq(adventSecretClaims.user_id, user.id),
						eq(adventSecretClaims.year, ADVENT_YEAR),
						eq(adventSecretClaims.day, today),
						eq(adventSecretClaims.status, 'delivered'),
					),
				)
				.get(),
		};
	}

	private streakRateThrough(userId: number, day: number) {
		const giftDays = new Set(
			this.database.connection
				.select({ day: adventClaims.day, createdAt: adventClaims.created_at_unix_ms })
				.from(adventClaims)
				.where(
					and(
						eq(adventClaims.user_id, userId),
						eq(adventClaims.year, ADVENT_YEAR),
						eq(adventClaims.status, 'delivered'),
					),
				)
				.all()
				.filter((claim) => this.wasClaimedOnDay(claim.day, claim.createdAt))
				.map((claim) => claim.day),
		);
		let first = day;
		while (first > 1 && giftDays.has(first - 1)) first--;
		return (
			this.database.connection
				.select({ day: adventStreakClaims.day, rate: adventStreakClaims.streak_rate_after })
				.from(adventStreakClaims)
				.where(
					and(
						eq(adventStreakClaims.user_id, userId),
						eq(adventStreakClaims.year, ADVENT_YEAR),
						eq(adventStreakClaims.status, 'delivered'),
						gte(adventStreakClaims.day, first),
						lte(adventStreakClaims.day, day),
					),
				)
				.orderBy(desc(adventStreakClaims.day))
				.get()?.rate ?? 0
		);
	}

	private wasClaimedOnDay(day: number, createdAt: number) {
		const date = londonDate(new Date(createdAt));
		return date.year === ADVENT_YEAR && date.month === 12 && date.day === day;
	}

	private previousGiftKeptStreak(userId: number, day: number) {
		if (day <= 1) return false;
		const gift = this.database.connection
			.select({ createdAt: adventClaims.created_at_unix_ms })
			.from(adventClaims)
			.where(
				and(
					eq(adventClaims.user_id, userId),
					eq(adventClaims.year, ADVENT_YEAR),
					eq(adventClaims.day, day - 1),
					eq(adventClaims.status, 'delivered'),
				),
			)
			.get();
		return !!gift && this.wasClaimedOnDay(day - 1, gift.createdAt);
	}

	mine(user: AuthenticatedUser, xInput: unknown, yInput: unknown) {
		// shortcut: Browser mining is visual. Add server pacing if automated searches become a problem.
		const day = currentAdventDay();
		if (!day) throw new BadRequestException('There is no Advent block to mine today.');
		return this.inspectMinedBlock(day, xInput, yInput, user.id);
	}

	simulateMine(dayInput: unknown, xInput: unknown, yInput: unknown) {
		const day = Number(dayInput);
		if (!Number.isInteger(day) || day < 1 || day > ADVENT_DAYS)
			throw new BadRequestException('Choose a valid Advent day.');
		return this.inspectMinedBlock(day, xInput, yInput);
	}

	private inspectMinedBlock(day: number, xInput: unknown, yInput: unknown, userId?: number) {
		const x = Number(xInput);
		const y = Number(yInput);
		const layout = this.getLayout().layout;
		if (!Number.isInteger(x) || !Number.isInteger(y) || !isMineableCell(layout.rows[y]?.[x]))
			throw new BadRequestException('That block cannot be mined.');
		const secret = this.secretForDay(day, layout);
		if (secret.x === x && secret.y === y) {
			const claimed =
				!!userId &&
				!!this.database.connection
					.select({ day: adventSecretClaims.day })
					.from(adventSecretClaims)
					.where(
						and(
							eq(adventSecretClaims.user_id, userId),
							eq(adventSecretClaims.year, ADVENT_YEAR),
							eq(adventSecretClaims.day, day),
							eq(adventSecretClaims.status, 'delivered'),
						),
					)
					.get();
			return { secret: true, claimed, amountDabloons: Math.max(8, day) };
		}
		const angle = Math.atan2(secret.y - y, secret.x - x);
		const arrows = ['➡️', '↘️', '⬇️', '↙️', '⬅️', '↖️', '⬆️', '↗️'];
		return {
			secret: false,
			arrow: randomInt(20) === 0 ? arrows[(Math.round(angle / (Math.PI / 4)) + 8) % 8] : null,
		};
	}

	async claimSecret(user: AuthenticatedUser, xInput: unknown, yInput: unknown) {
		const day = currentAdventDay();
		if (!day) throw new BadRequestException('There is no hidden present today.');
		const secret = this.secretForDay(day, this.getLayout().layout);
		if (Number(xInput) !== secret.x || Number(yInput) !== secret.y)
			throw new BadRequestException('There is no hidden present in that block.');
		const existing = this.database.connection
			.select()
			.from(adventSecretClaims)
			.where(
				and(
					eq(adventSecretClaims.user_id, user.id),
					eq(adventSecretClaims.year, ADVENT_YEAR),
					eq(adventSecretClaims.day, day),
				),
			)
			.get();
		if (existing?.status === 'delivered')
			throw new ConflictException('You already claimed this secret.');
		if (existing?.status === 'pending' && Date.now() - existing.created_at_unix_ms < 15_000)
			throw new ConflictException('This hidden present is still opening. Try again shortly.');
		const claimId = existing?.claim_id ?? randomUUID();
		if (!existing) {
			const inserted = this.database.connection
				.insert(adventSecretClaims)
				.values({
					user_id: user.id,
					year: ADVENT_YEAR,
					day,
					claim_id: claimId,
					status: 'pending',
					created_at_unix_ms: Date.now(),
				})
				.onConflictDoNothing()
				.run();
			if (inserted.changes !== 1)
				throw new ConflictException('This hidden present is being opened.');
		}
		const amount = Math.max(8, day);
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventSecret', {
			minecraft_username: user.minecraftUsername,
			claim_id: claimId,
			amount_dabloons: amount,
		});
		if (!grant.granted && !grant.already_granted) {
			this.database.connection
				.delete(adventSecretClaims)
				.where(eq(adventSecretClaims.claim_id, claimId))
				.run();
			throw new BadRequestException(
				grant.message || 'Join the Minecraft server and try again.',
			);
		}
		this.database.connection
			.update(adventSecretClaims)
			.set({ status: 'delivered' })
			.where(eq(adventSecretClaims.claim_id, claimId))
			.run();
		this.moneyHistory.recordForUser(
			user.id,
			'advent_secret',
			amount,
			grant.balance_dabloons,
			`advent-secret:${claimId}`,
		);
		return { claimed: true, amountDabloons: amount, message: grant.message };
	}

	async penalizeCheater(user: AuthenticatedUser, dayInput: unknown) {
		const day = Number(dayInput);
		const today = currentAdventDay();
		if (!today || !Number.isInteger(day) || day <= today || day > ADVENT_DAYS)
			throw new BadRequestException('That Advent day is not in the future.');
		const result = await this.minecraft.gameplay<{ penalized: boolean }>(
			'PenalizeAdventCheater',
			{ minecraft_username: user.minecraftUsername },
		);
		return result.penalized
			? {
					penalized: true,
					message:
						"HEY, CHEATER! You're not allowed to open that one yet! Just for that, I just took 1 dabloon off you, and you're not getting it back! Cheaters never prosper.",
				}
			: { penalized: false };
	}

	private secretForDay(day: number, layout: AdventLayout) {
		const eligible = layout.rows
			.flatMap((row, y) => row.map((cell, x) => ({ cell, x, y })))
			.filter(
				({ cell, x, y }) =>
					isMineableCell(cell) &&
					!layout.days.some((entry) => entry.x === x && entry.y === y),
			);
		if (!eligible.length)
			throw new BadRequestException(
				'The calendar needs an unnumbered block for its hidden present.',
			);
		const existing = this.database.connection
			.select()
			.from(adventSecrets)
			.where(and(eq(adventSecrets.year, ADVENT_YEAR), eq(adventSecrets.day, day)))
			.get();
		if (existing && eligible.some((entry) => entry.x === existing.x && entry.y === existing.y))
			return existing;
		const chosen = eligible.at(randomInt(eligible.length));
		if (!chosen) throw new BadRequestException('No hidden block is available.');
		if (existing)
			this.database.connection
				.update(adventSecrets)
				.set({ x: chosen.x, y: chosen.y })
				.where(and(eq(adventSecrets.year, ADVENT_YEAR), eq(adventSecrets.day, day)))
				.run();
		else
			this.database.connection
				.insert(adventSecrets)
				.values({ year: ADVENT_YEAR, day, x: chosen.x, y: chosen.y })
				.onConflictDoNothing()
				.run();
		const stored = this.database.connection
			.select()
			.from(adventSecrets)
			.where(and(eq(adventSecrets.year, ADVENT_YEAR), eq(adventSecrets.day, day)))
			.get();
		if (!stored) throw new ConflictException('The hidden block could not be selected.');
		return stored;
	}

	async getAdmin() {
		let rewards: unknown = null;
		try {
			rewards = await this.minecraft.gameplay('GetAdventRewards', {});
		} catch {
			// The layout editor remains available while Minecraft is offline.
		}
		const streakLocked =
			!!this.database.connection
				.select({ claimId: adventClaims.claim_id })
				.from(adventClaims)
				.where(eq(adventClaims.year, ADVENT_YEAR))
				.limit(1)
				.get() ||
			!!this.database.connection
				.select({ claimId: adventStreakClaims.claim_id })
				.from(adventStreakClaims)
				.where(eq(adventStreakClaims.year, ADVENT_YEAR))
				.limit(1)
				.get();
		return { ...this.getLayout(), year: ADVENT_YEAR, rewards, streakLocked };
	}

	saveLayout(input: unknown, expectedRevision: unknown) {
		const layout = validateAdventLayout(input);
		if (!Number.isInteger(expectedRevision) || (expectedRevision as number) < 0)
			throw new BadRequestException('A valid layout revision is required.');
		return this.database.connection.transaction((tx) => {
			const old = tx.select().from(adventLayouts).where(eq(adventLayouts.id, 1)).get();
			if ((old?.revision ?? 0) !== expectedRevision)
				throw new ConflictException(
					'Another editor saved the calendar. Reload before editing.',
				);
			const previous = old
				? (JSON.parse(old.layout_json) as AdventLayout)
				: defaultAdventLayout();
			const today = currentAdventDay();
			const secret = today
				? tx
						.select()
						.from(adventSecrets)
						.where(
							and(eq(adventSecrets.year, ADVENT_YEAR), eq(adventSecrets.day, today)),
						)
						.get()
				: null;
			if (
				secret &&
				(!isMineableCell(layout.rows[secret.y]?.[secret.x]) ||
					layout.days.some((day) => day.x === secret.x && day.y === secret.y))
			)
				throw new ConflictException(
					'The hidden block for today is already chosen. Keep it unnumbered and mineable.',
				);
			if (
				layout.days.some(
					(day, index) => day.streakIncrease !== previous.days[index]?.streakIncrease,
				) &&
				(tx
					.select({ claimId: adventClaims.claim_id })
					.from(adventClaims)
					.where(eq(adventClaims.year, ADVENT_YEAR))
					.limit(1)
					.get() ||
					tx
						.select({ claimId: adventStreakClaims.claim_id })
						.from(adventStreakClaims)
						.where(eq(adventStreakClaims.year, ADVENT_YEAR))
						.limit(1)
						.get())
			)
				throw new ConflictException('Streak boosts cannot change after the first claim.');
			const revision = (old?.revision ?? 0) + 1;
			if (old)
				tx.update(adventLayouts)
					.set({ revision, layout_json: JSON.stringify(layout) })
					.where(eq(adventLayouts.id, 1))
					.run();
			else
				tx.insert(adventLayouts)
					.values({ id: 1, revision, layout_json: JSON.stringify(layout) })
					.run();
			return { revision, layout };
		});
	}

	resetLayout(expectedRevision: unknown, confirmation: unknown, answer: unknown) {
		if (confirmation !== 'OVERWRITE ADVENT 2026' || answer !== 384)
			throw new BadRequestException('Confirm the layout reset and solve 16 × 24.');
		return this.saveLayout(defaultAdventLayout(), expectedRevision);
	}

	async claim(user: AuthenticatedUser, dayInput: unknown) {
		const day = Number(dayInput);
		if (!Number.isInteger(day) || day < 1 || day > ADVENT_DAYS)
			throw new BadRequestException('Choose a valid Advent day.');
		const date = londonDate();
		if (date.year !== ADVENT_YEAR || date.month !== 12)
			throw new BadRequestException('The Advent calendar opens in December 2026.');
		const offset = dayOffset(date);
		const settings = this.getLayout().layout.days[day - 1];
		if (!settings) throw new BadRequestException('Choose a valid Advent day.');
		if (offset < day - 1 || offset > day - 1 + settings.lookbackDays || settings.x < 0)
			throw new BadRequestException('This Advent present is not available today.');

		const existing = this.database.connection
			.select()
			.from(adventClaims)
			.where(
				and(
					eq(adventClaims.user_id, user.id),
					eq(adventClaims.year, ADVENT_YEAR),
					eq(adventClaims.day, day),
				),
			)
			.get();
		if (existing?.status === 'delivered')
			throw new ConflictException('You already opened this present.');
		if (existing?.status === 'pending' && Date.now() - existing.created_at_unix_ms < 15_000)
			throw new ConflictException(
				'This present is still opening. Try again in a few seconds.',
			);
		const yesterdayGift = this.previousGiftKeptStreak(user.id, day);
		const amount =
			offset === day - 1 && settings.streakIncrease === 0 && yesterdayGift
				? this.streakRateThrough(user.id, day - 1)
				: 0;
		const claimId = existing?.claim_id ?? randomUUID();
		if (!existing) {
			const inserted = this.database.connection
				.insert(adventClaims)
				.values({
					user_id: user.id,
					year: ADVENT_YEAR,
					day,
					claim_id: claimId,
					status: 'pending',
					amount_dabloons: amount,
					streak_rate_after: amount,
					created_at_unix_ms: Date.now(),
				})
				.onConflictDoNothing()
				.run();
			if (inserted.changes !== 1)
				throw new ConflictException('This present is being opened. Try again.');
		}
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventReward', {
			minecraft_username: user.minecraftUsername,
			day,
			claim_id: claimId,
			amount_dabloons: existing?.amount_dabloons ?? amount,
			preview: false,
		});
		if (!grant.granted && !grant.already_granted) {
			this.database.connection
				.delete(adventClaims)
				.where(eq(adventClaims.claim_id, claimId))
				.run();
			throw new BadRequestException(
				grant.message || 'Join the Minecraft server and try again.',
			);
		}
		this.database.connection
			.update(adventClaims)
			.set({ status: 'delivered' })
			.where(eq(adventClaims.claim_id, claimId))
			.run();
		const grantedAmount = existing?.amount_dabloons ?? amount;
		if (grantedAmount > 0)
			this.moneyHistory.recordForUser(
				user.id,
				'advent',
				grantedAmount,
				grant.balance_dabloons,
				`advent:${claimId}`,
			);
		return {
			claimed: true,
			day,
			amountDabloons: grantedAmount,
			streakRate: this.getCalendar(user).streakRate,
			message: grant.message,
		};
	}

	async claimStreak(user: AuthenticatedUser, dayInput: unknown) {
		const day = Number(dayInput);
		const date = londonDate();
		const settings = this.getLayout().layout.days[day - 1];
		if (
			!Number.isInteger(day) ||
			day < 1 ||
			day > ADVENT_DAYS ||
			date.year !== ADVENT_YEAR ||
			date.month !== 12 ||
			dayOffset(date) !== day - 1 ||
			!settings ||
			settings.x < 0 ||
			settings.streakIncrease <= 0
		)
			throw new BadRequestException('There is no Christmas streak boost to claim today.');
		const existing = this.database.connection
			.select()
			.from(adventStreakClaims)
			.where(
				and(
					eq(adventStreakClaims.user_id, user.id),
					eq(adventStreakClaims.year, ADVENT_YEAR),
					eq(adventStreakClaims.day, day),
				),
			)
			.get();
		if (existing?.status === 'delivered')
			throw new ConflictException('You already claimed this Christmas streak boost.');
		if (existing?.status === 'pending' && Date.now() - existing.created_at_unix_ms < 15_000)
			throw new ConflictException('This Christmas streak boost is still being paid.');
		const yesterdayGift = this.previousGiftKeptStreak(user.id, day);
		const rate =
			(yesterdayGift ? this.streakRateThrough(user.id, day - 1) : 0) +
			settings.streakIncrease;
		const claimId = existing?.claim_id ?? randomUUID();
		if (!existing) {
			const inserted = this.database.connection
				.insert(adventStreakClaims)
				.values({
					user_id: user.id,
					year: ADVENT_YEAR,
					day,
					claim_id: claimId,
					status: 'pending',
					amount_dabloons: rate,
					streak_rate_after: rate,
					created_at_unix_ms: Date.now(),
				})
				.onConflictDoNothing()
				.run();
			if (inserted.changes !== 1)
				throw new ConflictException('This Christmas streak boost is being claimed.');
		}
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventReward', {
			minecraft_username: user.minecraftUsername,
			day,
			claim_id: claimId,
			amount_dabloons: existing?.amount_dabloons ?? rate,
			streak_only: true,
			preview: false,
		});
		if (!grant.granted && !grant.already_granted) {
			this.database.connection
				.delete(adventStreakClaims)
				.where(eq(adventStreakClaims.claim_id, claimId))
				.run();
			throw new BadRequestException(
				grant.message || 'Join the Minecraft server and try again.',
			);
		}
		this.database.connection
			.update(adventStreakClaims)
			.set({ status: 'delivered' })
			.where(eq(adventStreakClaims.claim_id, claimId))
			.run();
		const amount = existing?.amount_dabloons ?? rate;
		this.moneyHistory.recordForUser(
			user.id,
			'advent',
			amount,
			grant.balance_dabloons,
			`advent-streak:${claimId}`,
		);
		return {
			claimed: true,
			day,
			amountDabloons: amount,
			streakRate: this.getCalendar(user).streakRate,
			message: grant.message,
		};
	}

	async previewGift(dayInput: unknown) {
		const day = Number(dayInput);
		if (!Number.isInteger(day) || day < 1 || day > ADVENT_DAYS)
			throw new BadRequestException('Choose a valid Advent day.');
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventReward', {
			minecraft_username: 'MMU_Admin',
			day,
			claim_id: randomUUID(),
			amount_dabloons: 0,
			preview: true,
		});
		if (!grant.granted)
			throw new BadRequestException(grant.message || 'MMU_Admin must be online.');
		return { granted: true, message: grant.message };
	}

	async previewStreak(dayInput: unknown) {
		const day = Number(dayInput);
		const increase = this.getLayout().layout.days[day - 1]?.streakIncrease ?? 0;
		if (!Number.isInteger(day) || day < 1 || day > ADVENT_DAYS || increase <= 0)
			throw new BadRequestException('That day has no Christmas streak boost.');
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventReward', {
			minecraft_username: 'MMU_Admin',
			day,
			claim_id: randomUUID(),
			amount_dabloons: increase,
			streak_only: true,
			preview: true,
		});
		if (!grant.granted)
			throw new BadRequestException(grant.message || 'MMU_Admin must be online.');
		return { granted: true, amountDabloons: increase, message: grant.message };
	}

	async previewSecret(dayInput: unknown) {
		const day = Number(dayInput);
		if (!Number.isInteger(day) || day < 1 || day > ADVENT_DAYS)
			throw new BadRequestException('Choose a valid Advent day.');
		const amount = Math.max(8, day);
		const grant = await this.minecraft.gameplay<GrantResult>('GrantAdventSecret', {
			minecraft_username: 'MMU_Admin',
			claim_id: randomUUID(),
			amount_dabloons: amount,
		});
		if (!grant.granted)
			throw new BadRequestException(grant.message || 'MMU_Admin must be online.');
		return { granted: true, amountDabloons: amount, message: grant.message };
	}
}

export function londonDate(now = new Date()) {
	const parts = new Intl.DateTimeFormat('en-GB', {
		timeZone: 'Europe/London',
		year: 'numeric',
		month: '2-digit',
		day: '2-digit',
		hour: '2-digit',
		hourCycle: 'h23',
	}).formatToParts(now);
	const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
	const date = new Date(
		Date.UTC(
			Number(values.year),
			Number(values.month) - 1,
			Number(values.day) - (Number(values.hour) < 4 ? 1 : 0),
		),
	);
	return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() };
}

function dayOffset(date: ReturnType<typeof londonDate>) {
	return Math.round(
		(Date.UTC(date.year, date.month - 1, date.day) - Date.UTC(ADVENT_YEAR, 11, 1)) / 86_400_000,
	);
}

function currentAdventDay() {
	const date = londonDate();
	return date.year === ADVENT_YEAR && date.month === 12 && date.day <= ADVENT_DAYS ? date.day : 0;
}
