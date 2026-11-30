'use client';

import { useEffect, useState } from 'react';
import { AdventCalendarView } from '@/components/advent-calendar-view';
import { AdventDayDialog } from '@/components/advent-day-dialog';
import { AdventGrid, type MinedBlock } from '@/components/advent-grid';
import { useSiteAlert } from '@/components/site-alert';
import { ASSETS } from '@/lib/assets';
import { perfectStreakTotal, type AdventLayout, type AdventRewardPreview } from '@/lib/advent';

interface AdminCalendar {
	layout: AdventLayout;
	revision: number;
	rewards: { rewards: AdventRewardPreview[] } | null;
	streakLocked: boolean;
}

const NEW_LAYER = { url: `${ASSETS.minecraft.vanilla}/textures/block/stone.png`, rotation: 0 };

export function AdventAdminSection({ isSuperAdmin }: { isSuperAdmin: boolean }) {
	const [server, setServer] = useState<AdminCalendar | null>(null);
	const [layout, setLayout] = useState<AdventLayout | null>(null);
	const [selected, setSelected] = useState<{ x: number; y: number }>({ x: 5, y: 3 });
	const [mode, setMode] = useState<'edit' | 'simulate'>('edit');
	const [simulatedDay, setSimulatedDay] = useState(1);
	const [error, setError] = useState('');
	const [notice, setNotice] = useState('');
	const [busyDay, setBusyDay] = useState<number | null>(null);
	const [saving, setSaving] = useState(false);
	const [resetOpen, setResetOpen] = useState(false);
	const [resetPhrase, setResetPhrase] = useState('');
	const [resetAnswer, setResetAnswer] = useState('');
	const [resetAcknowledged, setResetAcknowledged] = useState(false);
	const [resetting, setResetting] = useState(false);
	const [simulatedClaims, setSimulatedClaims] = useState<number[]>([]);
	const [simulatedStreakClaims, setSimulatedStreakClaims] = useState<number[]>([]);
	const [simulatedStreakRate, setSimulatedStreakRate] = useState(0);
	const [simulatedSecretClaimed, setSimulatedSecretClaimed] = useState(false);
	const [openDay, setOpenDay] = useState<number | null>(null);
	const [dialogError, setDialogError] = useState('');
	const [busyAction, setBusyAction] = useState<'gift' | 'streak' | null>(null);
	const { showAlert } = useSiteAlert();

	useEffect(() => {
		let cancelled = false;
		void fetch('/api/admin/advent', { cache: 'no-store' })
			.then(async (response) => {
				if (!response.ok) throw new Error('The Advent editor is unavailable.');
				return (await response.json()) as AdminCalendar;
			})
			.then((value) => {
				if (!cancelled) {
					setServer(value);
					setLayout(value.layout);
				}
			})
			.catch((cause: unknown) => {
				if (!cancelled)
					setError(cause instanceof Error ? cause.message : 'Could not load Advent.');
			});
		return () => {
			cancelled = true;
		};
	}, []);

	function edit(change: (draft: AdventLayout) => void) {
		setLayout((current) => {
			if (!current) return current;
			const draft = structuredClone(current);
			change(draft);
			return draft;
		});
		setNotice('');
	}

	function moveRow(y: number, direction: -1 | 1) {
		if (!layout || y + direction < 0 || y + direction >= layout.rows.length) return;
		edit((draft) => {
			[draft.rows[y], draft.rows[y + direction]] = [draft.rows[y + direction], draft.rows[y]];
			for (const day of draft.days) {
				if (day.y === y) day.y = y + direction;
				else if (day.y === y + direction) day.y = y;
			}
		});
		setSelected({
			...selected,
			y: selected.y === y ? y + direction : selected.y === y + direction ? y : selected.y,
		});
	}

	function removeRow(y: number) {
		if (!layout || layout.rows.length <= 1) return;
		edit((draft) => {
			draft.rows.splice(y, 1);
			for (const day of draft.days) {
				if (day.y === y) {
					day.x = -1;
					day.y = -1;
				} else if (day.y > y) day.y--;
			}
		});
		setSelected({ x: 0, y: Math.min(y, layout.rows.length - 2) });
	}

	function editLayer(
		group: 'background' | 'foreground',
		index: number,
		field: 'url' | 'rotation',
		value: string,
	) {
		edit((draft) => {
			const cell = draft.rows[selected.y][selected.x];
			if (cell) {
				if (field === 'rotation') cell[group][index].rotation = Number(value);
				else cell[group][index].url = value;
			}
		});
	}

	function assignDay(value: number) {
		edit((draft) => {
			const old = draft.days.find((day) => day.x === selected.x && day.y === selected.y);
			if (old) {
				old.x = -1;
				old.y = -1;
			}
			if (value) {
				const day = draft.days[value - 1];
				day.x = selected.x;
				day.y = selected.y;
			}
		});
	}

	async function save() {
		if (!layout || !server || resetting) return;
		setSaving(true);
		setError('');
		try {
			const response = await fetch('/api/admin/advent', {
				method: 'PUT',
				headers: { 'content-type': 'application/json' },
				body: JSON.stringify({ layout, revision: server.revision }),
			});
			const data = (await response.json()) as { revision?: number; message?: string };
			if (!response.ok) throw new Error(data.message ?? 'Could not save the calendar.');
			setServer({ ...server, layout, revision: data.revision ?? server.revision + 1 });
			setSimulatedClaims([]);
			setSimulatedStreakClaims([]);
			setSimulatedStreakRate(0);
			setSimulatedSecretClaimed(false);
			setNotice('Calendar layout saved for everyone.');
		} catch (cause) {
			setError(cause instanceof Error ? cause.message : 'Could not save the calendar.');
		} finally {
			setSaving(false);
		}
	}

	async function resetLayout() {
		if (!server || !isSuperAdmin || saving || resetting) return;
		if (resetPhrase !== 'OVERWRITE ADVENT 2026' || resetAnswer !== '384' || !resetAcknowledged)
			return;
		if (!window.confirm('Final warning: replace the live Advent layout for every player?'))
			return;
		setResetting(true);
		setError('');
		setNotice('');
		try {
			const response = await fetch('/api/admin/advent/reset', {
				method: 'POST',
				headers: { 'content-type': 'application/json' },
				body: JSON.stringify({
					revision: server.revision,
					confirmation: resetPhrase,
					answer: Number(resetAnswer),
				}),
			});
			const data = (await response.json()) as {
				revision?: number;
				layout?: AdventLayout;
				message?: string;
			};
			if (!response.ok || !data.layout || data.revision === undefined)
				throw new Error(data.message ?? 'Could not reset the calendar.');
			setServer({ ...server, layout: data.layout, revision: data.revision });
			setLayout(data.layout);
			setSelected({ x: 7, y: 25 });
			setSimulatedClaims([]);
			setSimulatedStreakClaims([]);
			setSimulatedStreakRate(0);
			setSimulatedSecretClaimed(false);
			setResetOpen(false);
			setResetPhrase('');
			setResetAnswer('');
			setResetAcknowledged(false);
			setNotice('The live Advent layout now uses the code defaults.');
		} catch (cause) {
			setError(cause instanceof Error ? cause.message : 'Could not reset the calendar.');
		} finally {
			setResetting(false);
		}
	}

	async function giveToAdmin(day: number, kind: 'gift' | 'streak' = 'gift', simulated = false) {
		if (busyDay !== null) return;
		setBusyDay(day);
		setBusyAction(kind);
		setError('');
		setNotice('');
		setDialogError('');
		try {
			const response = await fetch(`/api/admin/advent/${day}/preview-${kind}`, {
				method: 'POST',
			});
			const data = (await response.json()) as { message?: string };
			if (!response.ok) throw new Error(data.message ?? 'Could not deliver the preview.');
			if (simulated) {
				if (kind === 'gift')
					setSimulatedClaims((current) => [...new Set([...current, day])]);
				else {
					setSimulatedStreakClaims((current) => [...new Set([...current, day])]);
					setSimulatedStreakRate(
						(current) => current + (server?.layout.days[day - 1]?.streakIncrease ?? 0),
					);
				}
			}
			setNotice(data.message ?? `Day ${day} was delivered to MMU_Admin.`);
		} catch (cause) {
			const message =
				cause instanceof Error ? cause.message : 'Could not deliver the preview.';
			setError(message);
			setDialogError(message);
		} finally {
			setBusyDay(null);
			setBusyAction(null);
		}
	}

	async function simulateMine(x: number, y: number): Promise<MinedBlock> {
		try {
			const response = await fetch(`/api/admin/advent/${simulatedDay}/mine`, {
				method: 'POST',
				headers: { 'content-type': 'application/json' },
				body: JSON.stringify({ x, y }),
			});
			const result = (await response.json()) as MinedBlock & { message?: string };
			if (!response.ok) throw new Error(result.message ?? 'Could not inspect the block.');
			return result;
		} catch (cause) {
			setError(cause instanceof Error ? cause.message : 'Could not inspect the block.');
			return { secret: false };
		}
	}

	function simulateGift(day: number) {
		setOpenDay(day);
		setDialogError('');
	}

	async function simulateSecret() {
		try {
			const response = await fetch(`/api/admin/advent/${simulatedDay}/preview-secret`, {
				method: 'POST',
			});
			const data = (await response.json()) as { message?: string };
			if (!response.ok) throw new Error(data.message ?? 'Could not pay the hidden present.');
			setSimulatedSecretClaimed(true);
			void showAlert({
				title: 'Hidden present found',
				message: data.message ?? 'Paid to MMU_Admin.',
				tone: 'success',
			});
		} catch (cause) {
			void showAlert({
				title: 'Hidden present unavailable',
				message:
					cause instanceof Error ? cause.message : 'Could not pay the hidden present.',
				tone: 'danger',
			});
		}
	}

	if (!layout)
		return (
			<section className="adminSection">
				<h2>Advent Calendar</h2>
				<p>{error || 'Loading the calendar editor...'}</p>
			</section>
		);
	const cell = layout.rows[selected.y]?.[selected.x] ?? null;
	const tileDay =
		layout.days.find((day) => day.x === selected.x && day.y === selected.y)?.day ?? 0;
	const perfectTotal = perfectStreakTotal(layout.days);
	const dialogSettings = openDay === null ? null : server?.layout.days[openDay - 1];
	const dialogReward = server?.rewards?.rewards.find((reward) => reward.day === openDay);

	return (
		<section className="adminSection adventAdmin">
			<div className="adventAdminHeading">
				<div>
					<h2>Advent Calendar</h2>
					<p>
						Edit the shared world and preview any December day. Public claims use the
						saved layout.
					</p>
				</div>
				<button type="button" onClick={() => void save()} disabled={saving || resetting}>
					{saving ? 'Saving...' : 'Save layout'}
				</button>
			</div>
			{isSuperAdmin && (
				<div className="adventReset">
					<button
						type="button"
						className="adventResetTrigger"
						disabled={saving || resetting}
						onClick={() => {
							setResetOpen((open) => !open);
						}}
					>
						Overwrite database layout with code defaults
					</button>
					{resetOpen && (
						<form
							className="adventResetForm"
							onSubmit={(event) => {
								event.preventDefault();
								void resetLayout();
							}}
						>
							<strong>Reset the live calendar</strong>
							<ul>
								<li>
									Every player will see the code default blocks and day numbers.
								</li>
								<li>
									Saved block edits, day positions, and grace periods will be
									lost.
								</li>
								<li>Unsaved changes in this editor will also be lost.</li>
								<li>Existing claims and Minecraft gift definitions will stay.</li>
								<li>
									A locked streak schedule or active hidden gift can block this
									reset.
								</li>
							</ul>
							<label>
								Type OVERWRITE ADVENT 2026
								<input
									value={resetPhrase}
									onChange={(event) => {
										setResetPhrase(event.target.value);
									}}
									autoComplete="off"
								/>
							</label>
							<label>
								What is 16 × 24?
								<input
									inputMode="numeric"
									value={resetAnswer}
									onChange={(event) => {
										setResetAnswer(event.target.value);
									}}
								/>
							</label>
							<label className="adventResetAcknowledgement">
								<input
									type="checkbox"
									checked={resetAcknowledged}
									onChange={(event) => {
										setResetAcknowledged(event.target.checked);
									}}
								/>
								I understand this overwrites the shared layout now.
							</label>
							<button
								type="submit"
								className="adventResetConfirm"
								disabled={
									saving ||
									resetting ||
									resetPhrase !== 'OVERWRITE ADVENT 2026' ||
									resetAnswer !== '384' ||
									!resetAcknowledged
								}
							>
								{resetting ? 'Replacing layout...' : 'Replace live layout'}
							</button>
						</form>
					)}
				</div>
			)}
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
			<div className="adventAdminToolbar">
				<button
					type="button"
					className={mode === 'edit' ? 'active' : ''}
					onClick={() => {
						setMode('edit');
						setOpenDay(null);
					}}
				>
					Edit blocks
				</button>
				<button
					type="button"
					className={mode === 'simulate' ? 'active' : ''}
					onClick={() => {
						setMode('simulate');
					}}
				>
					Simulate a day
				</button>
				{mode === 'simulate' && (
					<label>
						December day{' '}
						<input
							type="number"
							min="1"
							max="24"
							value={simulatedDay}
							onChange={(event) => {
								setSimulatedDay(
									Math.max(1, Math.min(24, Number(event.target.value) || 1)),
								);
								setSimulatedClaims([]);
								setSimulatedStreakClaims([]);
								setSimulatedStreakRate(0);
								setSimulatedSecretClaimed(false);
								setOpenDay(null);
							}}
						/>
					</label>
				)}
				<span>Perfect streak: {perfectTotal} / 400 Dabloons</span>
			</div>
			{mode === 'simulate' ? (
				<AdventCalendarView
					gridKey={`${simulatedDay}-${server?.revision ?? 0}`}
					streakRate={simulatedStreakRate}
					grid={{
						layout: server?.layout ?? layout,
						mode: 'simulate',
						today: simulatedDay,
						claimedDays: simulatedClaims,
						secretClaimed: simulatedSecretClaimed,
						onGift: simulateGift,
						onSecretGift: simulateSecret,
						onFutureDay: () =>
							showAlert({
								title: 'Caught mining ahead',
								message:
									"HEY, CHEATER! You're not allowed to open that one yet! Just for that, I just took 1 dabloon off you, and you're not getting it back! Cheaters never prosper. Simulation only: no Dabloon was taken.",
								tone: 'danger',
							}).then(() => undefined),
						onFullyMined: simulateMine,
					}}
				/>
			) : (
				<AdventGrid
					key="edit"
					layout={layout}
					mode="edit"
					today={simulatedDay}
					selected={selected}
					onSelect={(x, y) => {
						setSelected({ x, y });
					}}
				/>
			)}
			{mode === 'simulate' && openDay !== null && dialogSettings && (
				<AdventDayDialog
					key={`${simulatedDay}-${openDay}`}
					day={openDay}
					title={dialogReward?.title}
					note={dialogReward?.note}
					previewRecipient="MMU_Admin"
					streakRate={simulatedStreakRate}
					streakIncrease={dialogSettings.streakIncrease}
					giftClaimed={simulatedClaims.includes(openDay)}
					streakClaimed={simulatedStreakClaims.includes(openDay)}
					giftAvailable={
						simulatedDay >= openDay &&
						simulatedDay <= openDay + dialogSettings.lookbackDays
					}
					streakAvailable={simulatedDay === openDay}
					busy={busyAction}
					error={dialogError}
					onClaimGift={() => void giveToAdmin(openDay, 'gift', true)}
					onClaimStreak={() => void giveToAdmin(openDay, 'streak', true)}
					onClose={() => {
						setOpenDay(null);
					}}
				/>
			)}
			{mode === 'edit' && (
				<div className="adventEditorPanel">
					<h3>
						Block {selected.x + 1}, {selected.y + 1}
					</h3>
					<div className="adventEditorActions">
						<label>
							Day on this block{' '}
							<select
								value={tileDay}
								disabled={!cell?.foreground.length}
								onChange={(event) => {
									assignDay(Number(event.target.value));
								}}
							>
								<option value="0">No day</option>
								{layout.days.map((day) => (
									<option key={day.day} value={day.day}>
										{day.day}
									</option>
								))}
							</select>
						</label>
						{cell ? (
							<button
								type="button"
								onClick={() => {
									edit((draft) => {
										draft.rows[selected.y][selected.x] = null;
										const day = draft.days.find(
											(candidate) =>
												candidate.x === selected.x &&
												candidate.y === selected.y,
										);
										if (day) {
											day.x = -1;
											day.y = -1;
										}
									});
								}}
							>
								Delete block
							</button>
						) : (
							<button
								type="button"
								onClick={() => {
									edit((draft) => {
										draft.rows[selected.y][selected.x] = {
											background: [],
											foreground: [{ ...NEW_LAYER }],
										};
									});
								}}
							>
								Add block
							</button>
						)}
					</div>
					{cell &&
						(['foreground', 'background'] as const).map((group) => (
							<div key={group} className="adventLayerGroup">
								<h4>
									{group === 'foreground'
										? 'Foreground (first layer opens)'
										: 'Background (darker)'}
								</h4>
								{cell[group].map((layer, index) => (
									<div className="adventLayerRow" key={index}>
										<input
											aria-label={`${group} layer ${index + 1} texture URL`}
											value={layer.url}
											onChange={(event) => {
												editLayer(group, index, 'url', event.target.value);
											}}
										/>
										<input
											aria-label={`${group} layer ${index + 1} rotation`}
											type="number"
											min="-360"
											max="360"
											value={layer.rotation}
											onChange={(event) => {
												editLayer(
													group,
													index,
													'rotation',
													event.target.value,
												);
											}}
										/>
										<button
											type="button"
											aria-label={`Move ${group} layer ${index + 1} forward`}
											disabled={index === 0}
											onClick={() => {
												edit((draft) => {
													const current =
														draft.rows[selected.y]?.[selected.x];
													if (!current) return;
													const layers = current[group];
													[layers[index - 1], layers[index]] = [
														layers[index],
														layers[index - 1],
													];
												});
											}}
										>
											↑
										</button>
										<button
											type="button"
											aria-label={`Move ${group} layer ${index + 1} backward`}
											disabled={index === cell[group].length - 1}
											onClick={() => {
												edit((draft) => {
													const current =
														draft.rows[selected.y]?.[selected.x];
													if (!current) return;
													const layers = current[group];
													[layers[index + 1], layers[index]] = [
														layers[index],
														layers[index + 1],
													];
												});
											}}
										>
											↓
										</button>
										<button
											type="button"
											aria-label={`Remove ${group} layer ${index + 1}`}
											onClick={() => {
												edit((draft) => {
													const current =
														draft.rows[selected.y]?.[selected.x];
													if (!current) return;
													current[group].splice(index, 1);
													if (
														group === 'foreground' &&
														current.foreground.length === 0
													) {
														const day = draft.days.find(
															(candidate) =>
																candidate.x === selected.x &&
																candidate.y === selected.y,
														);
														if (day) {
															day.x = -1;
															day.y = -1;
														}
													}
												});
											}}
										>
											×
										</button>
									</div>
								))}
								<button
									type="button"
									onClick={() => {
										edit((draft) => {
											const current = draft.rows[selected.y]?.[selected.x];
											if (current) current[group].push({ ...NEW_LAYER });
										});
									}}
								>
									Add {group} layer
								</button>
							</div>
						))}
				</div>
			)}
			<div className="adventRows">
				<h3>Rows</h3>
				<button
					type="button"
					onClick={() => {
						edit((draft) => {
							draft.rows.push(
								Array.from({ length: draft.rows[0]?.length ?? 16 }, () => null),
							);
						});
					}}
				>
					Add row at bottom
				</button>
				<div>
					{layout.rows.map((_, y) => (
						<span key={y}>
							Row {y + 1}{' '}
							<button
								type="button"
								aria-label={`Move row ${y + 1} up`}
								disabled={y === 0}
								onClick={() => {
									moveRow(y, -1);
								}}
							>
								↑
							</button>
							<button
								type="button"
								aria-label={`Move row ${y + 1} down`}
								disabled={y === layout.rows.length - 1}
								onClick={() => {
									moveRow(y, 1);
								}}
							>
								↓
							</button>
							<button
								type="button"
								aria-label={`Remove row ${y + 1}`}
								disabled={layout.rows.length === 1}
								onClick={() => {
									removeRow(y);
								}}
							>
								×
							</button>
						</span>
					))}
				</div>
			</div>
			<div className="adventDayList">
				<h3>Days and gifts</h3>
				<p>
					Set a late-claim window per day. Late claims give the same gift and no streak
					money. Use the grid to move a day number.
				</p>
				{server?.streakLocked && (
					<p>
						Streak increases are locked because a player has claimed a present or boost.
					</p>
				)}
				<div className="adventDayCards">
					{layout.days.map((day) => {
						const reward = server?.rewards?.rewards.find(
							(item) => item.day === day.day,
						);
						return (
							<article key={day.day} className="adventDayCard">
								<div className="adventDayCardHead">
									<strong>Day {day.day}</strong>
									<span>
										{day.x < 0
											? 'Unplaced'
											: `Column ${day.x + 1}, row ${day.y + 1}`}
									</span>
								</div>
								<p>
									{reward?.title ??
										'Reward preview unavailable while Minecraft is offline.'}
								</p>
								{reward && (
									<>
										<p>{reward.note}</p>
										{reward.alternate_note && (
											<p>Alternate: {reward.alternate_note}</p>
										)}
									</>
								)}
								<div className="adventDayFields">
									<label>
										Late days{' '}
										<input
											type="number"
											min="0"
											max="31"
											value={day.lookbackDays}
											onChange={(event) => {
												edit((draft) => {
													draft.days[day.day - 1].lookbackDays = Number(
														event.target.value,
													);
												});
											}}
										/>
									</label>
									<label>
										Streak increase{' '}
										<input
											type="number"
											min="0"
											max="100"
											disabled={server?.streakLocked}
											value={day.streakIncrease}
											onChange={(event) => {
												edit((draft) => {
													draft.days[day.day - 1].streakIncrease = Number(
														event.target.value,
													);
												});
											}}
										/>
									</label>
								</div>
								<button
									type="button"
									disabled={busyDay !== null}
									onClick={() => void giveToAdmin(day.day)}
								>
									{busyDay === day.day ? 'Sending...' : 'Give to MMU_Admin'}
								</button>
								<small>
									Repeatable. MMU_Admin must be online. No streak money.
								</small>
							</article>
						);
					})}
				</div>
			</div>
		</section>
	);
}
