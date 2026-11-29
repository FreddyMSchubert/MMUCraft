'use client';

import { AdminSectionNavigation } from './admin/admin-section-navigation';
import { ClaimAdministrationSection } from './admin/claim-administration-section';
import { CountdownAdminSection } from './admin/countdown-admin-section';
import { DailyRefreshAdminSection } from './admin/daily-refresh-admin-section';
import { CommandHistoryAdminSection } from './admin/command-history-admin-section';
import { DabloonHistoryAdminSection } from './admin/dabloon-history-admin-section';
import { SigninAttemptHistoryAdminSection } from './admin/signin-attempt-history-admin-section';
import { EmailWhitelistAdminSection } from './admin/email-whitelist-admin-section';
import { GiftCodeAdminSection } from './admin/gift-code-admin-section';
import { MemberAccessAdminSection } from './admin/member-access-admin-section';
import { PlayerBanAdminSection } from './admin/player-ban-admin-section';
import { PlayerEmojiAdminSection } from './admin/player-emoji-admin-section';
import { ServerClaimAdministrationSection } from './admin/server-claim-administration-section';
import { useAdminTabController } from './admin/use-admin-tab-controller';
import { VelocityAdminSection } from './admin/velocity-admin-section';
import { FeatureToggleAdminSection } from './admin/feature-toggle-admin-section';
import { PerformanceAdminSection } from './admin/performance-admin-section';
import { AnnouncementAdminSection } from './admin/announcement-admin-section';
import { LaunchAdminSection } from './admin/launch-admin-section';
import { DropAnalyticsAdminSection } from './admin/drop-analytics-admin-section';
import { MinecraftCacheAdminSection } from './admin/minecraft-cache-admin-section';
import { DucksAdminSection } from './admin/ducks-admin-section';
import { BuildEventsAdminSection } from './admin/build-events-admin-section';
import { AdventAdminSection } from './admin/advent-admin-section';
import { BigBossAdminSection } from './admin/big-boss-admin-section';
import { PresentsAdminSection } from './admin/presents-admin-section';

export function AdminTab({
	isSuperAdmin,
	section,
	subroute,
	ducksEnabled,
	bossEnabled,
}: {
	isSuperAdmin: boolean;
	section?: string;
	subroute?: string[];
	ducksEnabled: boolean;
	bossEnabled: boolean;
}) {
	const controller = useAdminTabController({ isSuperAdmin, section });

	return (
		<div className="adminPanel">
			<AdminSectionNavigation
				activeSection={controller.activeSection}
				ducksEnabled={ducksEnabled}
				bossEnabled={bossEnabled}
			/>
			{controller.activeSection === 'drops' && <DropAnalyticsAdminSection />}
			{controller.activeSection === 'big-boss' && bossEnabled && (
				<BigBossAdminSection players={controller.players} />
			)}
			{controller.activeSection === 'advent' && (
				<AdventAdminSection isSuperAdmin={isSuperAdmin} />
			)}
			{controller.activeSection === 'presents' && <PresentsAdminSection />}
			{controller.activeSection === 'build-events' && (
				<BuildEventsAdminSection subroute={subroute ?? []} />
			)}
			{controller.activeSection === 'ducks' && ducksEnabled && <DucksAdminSection />}
			<AnnouncementAdminSection activeSection={controller.activeSection} />
			<LaunchAdminSection activeSection={controller.activeSection} />
			<DailyRefreshAdminSection controller={controller} />
			<CountdownAdminSection controller={controller} />
			<CommandHistoryAdminSection controller={controller} />
			<DabloonHistoryAdminSection controller={controller} />
			<SigninAttemptHistoryAdminSection controller={controller} />
			<MemberAccessAdminSection controller={controller} />
			<PlayerEmojiAdminSection controller={controller} />
			<ClaimAdministrationSection controller={controller} />
			<ServerClaimAdministrationSection controller={controller} />
			<EmailWhitelistAdminSection controller={controller} />
			<PlayerBanAdminSection controller={controller} />
			<GiftCodeAdminSection controller={controller} />
			{controller.activeSection === 'toggles' && <FeatureToggleAdminSection />}
			{controller.activeSection === 'performance' && <PerformanceAdminSection />}
			{(controller.activeSection === 'servers' ||
				controller.activeSection === 'maintenance') && (
				<VelocityAdminSection section={controller.activeSection} />
			)}
			{controller.activeSection === 'maintenance' && <MinecraftCacheAdminSection />}
			{controller.error && <p className="authError">{controller.error}</p>}
		</div>
	);
}
