'use client';

import { useEffect, useState } from 'react';
import { AdventCalendarView } from '@/components/advent-calendar-view';
import { AdventDayDialog } from '@/components/advent-day-dialog';
import type { MinedBlock } from '@/components/advent-grid';
import { useSiteAlert } from '@/components/site-alert';
import type { AdventLayout } from '@/lib/advent';

interface CalendarState {
	layout: AdventLayout;
	revision: number;
	year: number;
	today: number;
	claimedDays: number[];
	streakClaimedDays: number[];
	streakRate: number;
	secretClaimed: boolean;
}

export function AdventTab() {
	const [calendar, setCalendar] = useState<CalendarState | null>(null);
	const [error, setError] = useState('');
	const [busy, setBusy] = useState(false);
	const [busyAction, setBusyAction] = useState<'gift' | 'streak' | null>(null);
	const [openDay, setOpenDay] = useState<number | null>(null);
	const [dialogError, setDialogError] = useState('');
	const [rewardPreviews, setRewardPreviews] = useState<
		Partial<Record<number, { title: string; note: string }>>
	>({});
	const { showAlert } = useSiteAlert();

	useEffect(() => {
		let cancelled = false;
		function refresh() {
			void fetch('/api/advent', { cache: 'no-store' })
				.then(async (response) => {
					if (!response.ok) throw new Error('The Advent calendar is unavailable.');
					return (await response.json()) as CalendarState;
				})
				.then((value) => {
					if (!cancelled) setCalendar(value);
				})
				.catch((cause: unknown) => {
					if (!cancelled)
						setError(
							cause instanceof Error ? cause.message : 'Could not load the calendar.',
						);
				});
		}
		refresh();
		const timer = window.setInterval(refresh, 60_000);
		return () => {
			cancelled = true;
			window.clearInterval(timer);
		};
	}, []);

	function showDay(day: number) {
		setOpenDay(day);
		setDialogError('');
		if (rewardPreviews[day]) return;
		void fetch(`/api/advent/${day}/reward`)
			.then(async (response) =>
				response.ok ? ((await response.json()) as { title: string; note: string }) : null,
			)
			.then((reward) => {
				if (reward) setRewardPreviews((current) => ({ ...current, [day]: reward }));
			})
			.catch(() => undefined);
	}

	async function claim(day: number) {
		if (!calendar || busy || busyAction) return;
		setBusyAction('gift');
		setError('');
		setDialogError('');
		try {
			const response = await fetch(`/api/advent/${day}/claim`, { method: 'POST' });
			const data = (await response.json()) as { message?: string; streakRate?: number };
			if (!response.ok)
				throw new Error(data.message ?? 'The present could not be delivered.');
			setCalendar((current) =>
				current
					? {
							...current,
							claimedDays: [...new Set([...current.claimedDays, day])],
							streakRate: data.streakRate ?? current.streakRate,
						}
					: current,
			);
		} catch (cause) {
			const message =
				cause instanceof Error ? cause.message : 'The present could not be delivered.';
			setError(message);
			setDialogError(message);
		} finally {
			setBusyAction(null);
		}
	}

	async function claimStreak(day: number) {
		if (!calendar || busy || busyAction) return;
		setBusyAction('streak');
		setDialogError('');
		try {
			const response = await fetch(`/api/advent/${day}/claim-streak`, { method: 'POST' });
			const data = (await response.json()) as { message?: string; streakRate?: number };
			if (!response.ok)
				throw new Error(data.message ?? 'The streak boost could not be claimed.');
			setCalendar((current) =>
				current
					? {
							...current,
							streakClaimedDays: [...new Set([...current.streakClaimedDays, day])],
							streakRate: data.streakRate ?? current.streakRate,
						}
					: current,
			);
		} catch (cause) {
			setDialogError(
				cause instanceof Error ? cause.message : 'The streak boost could not be claimed.',
			);
		} finally {
			setBusyAction(null);
		}
	}

	async function mine(x: number, y: number): Promise<MinedBlock> {
		try {
			const response = await fetch('/api/advent/mine', {
				method: 'POST',
				headers: { 'content-type': 'application/json' },
				body: JSON.stringify({ x, y }),
			});
			const result = (await response.json()) as MinedBlock & { message?: string };
			if (!response.ok)
				throw new Error(result.message ?? 'Could not inspect the mined block.');
			return result;
		} catch (cause) {
			setError(cause instanceof Error ? cause.message : 'Could not inspect the mined block.');
			return { secret: false };
		}
	}

	async function claimSecret(x: number, y: number) {
		if (!calendar || busy) return;
		setBusy(true);
		setError('');
		try {
			const response = await fetch('/api/advent/secret/claim', {
				method: 'POST',
				headers: { 'content-type': 'application/json' },
				body: JSON.stringify({ x, y }),
			});
			const result = (await response.json()) as { message?: string; amountDabloons?: number };
			if (!response.ok)
				throw new Error(result.message ?? 'The hidden present could not be claimed.');
			setCalendar({ ...calendar, secretClaimed: true });
			void showAlert({
				title: 'Hidden present found',
				message:
					result.message ?? `You received ${result.amountDabloons} Dabloons in game.`,
				tone: 'success',
			});
		} catch (cause) {
			const message =
				cause instanceof Error ? cause.message : 'The hidden present could not be claimed.';
			setError(message);
			void showAlert({ title: 'Hidden present unavailable', message, tone: 'danger' });
		} finally {
			setBusy(false);
		}
	}

	async function futureDay(day: number) {
		try {
			const response = await fetch(`/api/advent/${day}/cheat`, { method: 'POST' });
			const result = (await response.json()) as { penalized?: boolean; message?: string };
			if (response.ok && result.penalized && result.message)
				void showAlert({
					title: 'Caught mining ahead',
					message: result.message,
					tone: 'danger',
				});
		} catch {
			// A failed request never displays a penalty that was not confirmed.
		}
	}

	if (!calendar) return <p>{error || 'Loading the calendar...'}</p>;
	const daySettings = openDay === null ? null : calendar.layout.days[openDay - 1];
	return (
		<>
			<AdventCalendarView
				streakRate={calendar.streakRate}
				error={error}
				gridKey={`${calendar.today}-${calendar.revision}`}
				grid={{
					layout: calendar.layout,
					today: calendar.today,
					claimedDays: calendar.claimedDays,
					secretClaimed: calendar.secretClaimed,
					onGift: showDay,
					onSecretGift: (x, y) => void claimSecret(x, y),
					onFutureDay: futureDay,
					onFullyMined: mine,
				}}
			/>
			{openDay !== null && daySettings && (
				<AdventDayDialog
					key={openDay}
					day={openDay}
					title={rewardPreviews[openDay]?.title}
					note={rewardPreviews[openDay]?.note}
					streakRate={calendar.streakRate}
					streakIncrease={daySettings.streakIncrease}
					giftClaimed={calendar.claimedDays.includes(openDay)}
					streakClaimed={calendar.streakClaimedDays.includes(openDay)}
					giftAvailable={
						calendar.today >= openDay &&
						calendar.today <= openDay + daySettings.lookbackDays
					}
					streakAvailable={calendar.today === openDay}
					busy={busyAction}
					error={dialogError}
					onClaimGift={() => void claim(openDay)}
					onClaimStreak={() => void claimStreak(openDay)}
					onClose={() => {
						setOpenDay(null);
					}}
				/>
			)}
		</>
	);
}
