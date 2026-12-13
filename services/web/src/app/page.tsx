import { MinecraftHome } from '@/components/landing/minecraft-home';
import { getLandingVisuals } from '@/lib/site-assets';

export const dynamic = 'force-dynamic';

function imageVersion(tag = 'dev') {
	const cleanTag = tag.trim() || 'dev';
	if (cleanTag.toLowerCase() === 'dev') return 'MMU Minecraft dev';
	if (/^[0-9a-f]{40}$/i.test(cleanTag)) return `MMU Minecraft dev ${cleanTag.slice(0, 7)}`;
	const displayTag = cleanTag.replace(/^v(?=\d)/i, '');
	return `MMU Minecraft version ${displayTag}`;
}

export default function HomePage() {
	const { panorama, splash } = getLandingVisuals();
	const version = imageVersion(process.env.SITE_IMAGE_TAG);
	const releaseUrl = process.env.SITE_RELEASE_URL;

	return (
		<MinecraftHome
			panorama={panorama}
			splash={splash}
			discordUrl={process.env.DISCORD_URL ?? ''}
			instagramUrl={process.env.INSTAGRAM_URL ?? ''}
		>
			<footer className="minecraftFooter">
				<div className="minecraftCredits">
					<p>
						{releaseUrl ? (
							<a
								className="minecraftVersion"
								href={releaseUrl}
								target="_blank"
								rel="noreferrer"
							>
								{version}
							</a>
						) : (
							version
						)}
						, made by
					</p>
					<ul>
						<li>
							Frederick Schubert{' '}
							<span>
								[
								<a
									href="https://frederickschubert.com/"
									target="_blank"
									rel="noopener"
								>
									Website
								</a>
								{']'}
							</span>{' '}
							<span>
								[
								<a
									href="https://github.com/FreddyMSchubert"
									target="_blank"
									rel="noopener"
								>
									GitHub
								</a>
								{']'}
							</span>{' '}
							<span>
								[
								<a
									href="https://www.linkedin.com/in/frederick-m-schubert/"
									target="_blank"
									rel="noopener"
								>
									LinkedIn
								</a>
								{']'}
							</span>
						</li>
						<li>
							Edgar Puppin{' '}
							<span>
								[
								<a
									href="https://www.linkedin.com/in/edgar-puppin/"
									target="_blank"
									rel="noopener"
								>
									LinkedIn
								</a>
								{']'}
							</span>
						</li>
					</ul>
				</div>
				<p className="minecraftLegal">
					Not an official Minecraft product. Not approved by or associated with Mojang or
					Microsoft.
				</p>
			</footer>
		</MinecraftHome>
	);
}
