import Link from 'next/link';
import { useSyncExternalStore } from 'react';
import type { AdminSection } from './admin-data.types';

const ADMIN_SECTIONS: { section: AdminSection; label: string }[] = [
	{ section: 'members', label: 'Member list' },
	{ section: 'pending-memberships', label: 'Pending memberships' },
	{ section: 'membership-import', label: 'Import memberships' },
	{ section: 'launch', label: 'Launch' },
	{ section: 'announcements', label: 'Announcements' },
	{ section: 'big-boss', label: 'Big Boss' },
	{ section: 'emojis', label: 'Emojis' },
	{ section: 'claims', label: 'Player claims' },
	{ section: 'ducks', label: 'Ducks' },
	{ section: 'server-claims', label: 'Server claims' },
	{ section: 'whitelist', label: 'External invites' },
	{ section: 'gifts', label: 'Gift codes' },
	{ section: 'countdowns', label: 'Countdowns' },
	{ section: 'commands', label: 'Command log' },
	{ section: 'dabloons', label: 'Dabloon log' },
	{ section: 'signin-attempts', label: 'Sign-in attempts' },
	{ section: 'dailies', label: 'Dailies' },
	{ section: 'advent', label: 'Advent Calendar' },
	{ section: 'presents', label: 'Christmas presents' },
	{ section: 'drops', label: 'Drops' },
	{ section: 'toggles', label: 'Gameplay toggles' },
	{ section: 'performance', label: 'Performance' },
	{ section: 'bans', label: 'Ban / timeout' },
	{ section: 'servers', label: 'Servers' },
	{ section: 'build-events', label: 'Build events' },
	{ section: 'maintenance', label: 'Maintenance' },
];

export function AdminSectionNavigation({
	activeSection,
	ducksEnabled,
	bossEnabled,
}: {
	activeSection: AdminSection;
	ducksEnabled: boolean;
	bossEnabled: boolean;
}) {
	const hostname = useSyncExternalStore(
		() => () => undefined,
		() => window.location.hostname,
		() => '',
	);
	const isDev = hostname.startsWith('dev.');

	return (
		<nav className="adminSubTabs" aria-label="Admin sections">
			{ADMIN_SECTIONS.filter(
				({ section }) =>
					(section !== 'ducks' || ducksEnabled) &&
					(section !== 'big-boss' || bossEnabled),
			).map(({ section, label }) => (
				<Link
					key={section}
					className={activeSection === section ? 'active' : ''}
					href={`/play/admin/${section}`}
				>
					{label}
				</Link>
			))}
			<a href="/grafana/" target="_blank" rel="noopener noreferrer">
				Statistics
			</a>
			<a
				href={
					isDev
						? 'https://mmuminecraftsociety.co.uk'
						: 'https://dev.mmuminecraftsociety.co.uk'
				}
				target="_blank"
				rel="noopener noreferrer"
			>
				{isDev ? 'go to prod' : 'go to dev'}
			</a>
		</nav>
	);
}
