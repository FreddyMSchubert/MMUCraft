'use client';

import { useEffect, useState } from 'react';
import { useSiteAlert } from '@/components/site-alert';
import { apiBody, apiMessage, errorMessage, fetchAdmin } from './admin-api';

interface PerformanceSetting {
	key: string;
	label: string;
	description: string;
	unit: string;
	value: number;
	defaultValue: number;
	min: number;
	max?: number;
	step: number | 'any';
}

export function PerformanceAdminSection() {
	const { showAlert } = useSiteAlert();
	const [settings, setSettings] = useState<PerformanceSetting[] | null>(null);
	const [drafts, setDrafts] = useState<Record<string, string>>({});
	const [busyKey, setBusyKey] = useState<string | null>(null);
	const [error, setError] = useState('');

	useEffect(() => {
		let cancelled = false;
		void fetchAdmin<{ settings: PerformanceSetting[] }>(
			'/api/admin/performance',
			'Failed to load performance settings',
		).then(
			(result) => {
				if (cancelled) return;
				setSettings(result.settings);
				setDrafts(
					Object.fromEntries(
						result.settings.map(({ key, value }) => [key, String(value)]),
					),
				);
			},
			(caught: unknown) => {
				if (!cancelled)
					setError(errorMessage(caught, 'Failed to load performance settings'));
			},
		);
		return () => {
			cancelled = true;
		};
	}, []);

	async function save(setting: PerformanceSetting) {
		const input = drafts[setting.key].trim();
		const value = Number(input);
		if (
			!input ||
			!Number.isFinite(value) ||
			value <= 0 ||
			value < setting.min ||
			(setting.max !== undefined && value > setting.max) ||
			(setting.step === 1 && !Number.isInteger(value))
		) {
			setError(`Enter a valid value for ${setting.label}.`);
			return;
		}
		setBusyKey(setting.key);
		setError('');
		try {
			const response = await fetch(
				`/api/admin/performance/${encodeURIComponent(setting.key)}`,
				{
					method: 'PATCH',
					headers: { 'content-type': 'application/json' },
					body: JSON.stringify({ value }),
				},
			);
			const body = await response.json().catch(() => null);
			if (!response.ok) throw new Error(apiMessage(body, 'Failed to update the setting'));
			const result = apiBody<{
				settings: PerformanceSetting[];
				minecraftSynced: boolean;
			}>(body);
			setSettings(result.settings);
			setDrafts(
				Object.fromEntries(result.settings.map(({ key, value }) => [key, String(value)])),
			);
			await showAlert({
				title: result.minecraftSynced
					? 'Performance updated'
					: 'Setting saved; sync pending',
				message: result.minecraftSynced
					? 'The running Minecraft server applied the change.'
					: 'The database saved the change. The API will retry the Minecraft update.',
				tone: result.minecraftSynced ? 'success' : 'danger',
			});
		} catch (caught) {
			await showAlert({
				title: 'Could not update performance',
				message: errorMessage(caught, 'The setting was not changed.'),
				tone: 'danger',
			});
		} finally {
			setBusyKey(null);
		}
	}

	return (
		<section className="adminSection settingsSection">
			<div className="adminSectionHeader">
				<h3>Performance</h3>
				<p>Changes apply live and are saved for the next server start.</p>
			</div>
			{settings ? (
				<div className="settingsList">
					{settings.map((setting) => (
						<form
							className="settingNumber"
							key={setting.key}
							onSubmit={(event) => {
								event.preventDefault();
								void save(setting);
							}}
						>
							<label htmlFor={`performance-${setting.key}`}>
								<strong>{setting.label}</strong>
								<small>{setting.description}</small>
							</label>
							<div className="settingNumberControls">
								<input
									id={`performance-${setting.key}`}
									type="number"
									min={setting.min || undefined}
									max={setting.max}
									step={setting.step}
									required
									value={drafts[setting.key] ?? ''}
									disabled={busyKey !== null}
									onChange={(event) => {
										setDrafts((current) => ({
											...current,
											[setting.key]: event.target.value,
										}));
									}}
								/>
								<span>{setting.unit}</span>
								<button
									disabled={
										busyKey !== null ||
										Number(drafts[setting.key]) === setting.value
									}
								>
									{busyKey === setting.key ? 'Saving...' : 'Save'}
								</button>
							</div>
						</form>
					))}
				</div>
			) : (
				<p>{error || 'Loading performance settings...'}</p>
			)}
			{settings && error && <p className="authError">{error}</p>}
		</section>
	);
}
