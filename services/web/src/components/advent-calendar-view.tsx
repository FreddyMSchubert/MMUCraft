'use client';

import type { ComponentProps } from 'react';
import { AdventGrid } from '@/components/advent-grid';
import { DabloonAmount } from '@/components/dabloon-amount';

export function AdventCalendarView({
	streakRate,
	error,
	notice,
	gridKey,
	grid,
}: {
	streakRate: number;
	error?: string;
	notice?: string;
	gridKey: string | number;
	grid: ComponentProps<typeof AdventGrid>;
}) {
	return (
		<section className="adventPanel">
			<div className="adventHeader">
				<h3>Advent Calendar</h3>
				<AdventStreak rate={streakRate} />
			</div>
			{error && (
				<p className="authError" role="alert">
					{error}
				</p>
			)}
			{notice && (
				<p className="adventNotice" role="status">
					{notice}
				</p>
			)}
			<AdventGrid key={gridKey} {...grid} />
		</section>
	);
}

export function AdventStreak({ rate }: { rate: number }) {
	return (
		<div className="adventStreak">
			<span>Christmas streak</span>
			<strong>
				<DabloonAmount amount={rate} />
			</strong>
			<small>Resets if you don&apos;t claim your gift every day.</small>
		</div>
	);
}
