'use client';

import { useEffect, useRef } from 'react';
import { AdventStreak } from '@/components/advent-calendar-view';
import { DabloonAmount } from '@/components/dabloon-amount';

export function AdventDayDialog({
	day,
	title,
	note,
	previewRecipient,
	streakRate,
	streakIncrease,
	giftClaimed,
	streakClaimed,
	giftAvailable,
	streakAvailable,
	busy,
	error,
	onClaimGift,
	onClaimStreak,
	onClose,
}: {
	day: number;
	title?: string;
	note?: string;
	previewRecipient?: string;
	streakRate: number;
	streakIncrease: number;
	giftClaimed: boolean;
	streakClaimed: boolean;
	giftAvailable: boolean;
	streakAvailable: boolean;
	busy: 'gift' | 'streak' | null;
	error: string;
	onClaimGift: () => void;
	onClaimStreak: () => void;
	onClose: () => void;
}) {
	const dialog = useRef<HTMLDialogElement>(null);
	useEffect(() => {
		dialog.current?.showModal();
	}, []);

	return (
		<dialog
			ref={dialog}
			className="adventGiftDialog"
			aria-labelledby="advent-gift-title"
			onCancel={(event) => {
				event.preventDefault();
				onClose();
			}}
			onClick={(event) => {
				if (event.target === dialog.current) onClose();
			}}
		>
			<div className="adventGiftDialogInner">
				<button
					className="adventGiftClose"
					type="button"
					onClick={onClose}
					aria-label="Close day details"
				>
					×
				</button>
				<span className="adventGiftEyebrow">December {day}</span>
				<h2 id="advent-gift-title">{title ?? `Your day ${day} present`}</h2>
				<AdventStreak rate={streakRate} />
				{previewRecipient && (
					<p className="adventGiftRecipient">
						Test claims deliver to {previewRecipient} while online.
					</p>
				)}
				<div className="adventGiftOptions">
					<section className="adventGiftOption">
						<span className="adventGiftOptionIcon" aria-hidden="true">
							🎁
						</span>
						<div>
							<h3>
								Daily gift{' '}
								{giftClaimed && <span className="adventGiftCheck">✓</span>}
							</h3>
							<p>
								{note?.trim()
									? note
									: 'Your gift will be delivered directly to your Minecraft inventory.'}
							</p>
						</div>
						<button
							type="button"
							disabled={giftClaimed || !giftAvailable || busy !== null}
							onClick={onClaimGift}
						>
							{giftClaimed
								? 'Claimed'
								: busy === 'gift'
									? 'Delivering…'
									: giftAvailable
										? 'Claim gift'
										: 'Not available today'}
						</button>
					</section>
					{streakIncrease > 0 && (
						<section className="adventGiftOption adventGiftBoost">
							<span className="adventGiftOptionIcon" aria-hidden="true">
								✦
							</span>
							<div>
								<h3>
									Christmas streak{' '}
									{streakClaimed && <span className="adventGiftCheck">✓</span>}
								</h3>
								<p>
									Increase your daily rate by{' '}
									<DabloonAmount amount={streakIncrease} />.
								</p>
							</div>
							<button
								type="button"
								disabled={streakClaimed || !streakAvailable || busy !== null}
								onClick={onClaimStreak}
							>
								{streakClaimed
									? 'Claimed'
									: busy === 'streak'
										? 'Claiming…'
										: streakAvailable
											? 'Claim streak boost'
											: 'Available on this day only'}
							</button>
						</section>
					)}
				</div>
				{error && (
					<p className="adventGiftError" role="alert">
						{error}
					</p>
				)}
			</div>
		</dialog>
	);
}
