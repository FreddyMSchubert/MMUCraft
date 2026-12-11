> [!WARNING]
> There are many future plans and secrets to be found about this server. At the same time, we are trying to keep it open source in case anybody is interested. If you leak anything to anyone, you are getting banned.

# MMUCraft

MMUCraft has four main parts. `services/web` is the Next.js website. `services/api` is the NestJS API and owns authentication, application rules, routing, and SQLite data. `services/velocity` is the public Minecraft entry point. It authenticates players and routes them to backend servers. `minecraft/main/mod` is the Fabric server mod. The mod connects gameplay events and commands to the API through gRPC.

Surprising Saturday uses a second Minecraft container with the Killshift mod. It starts 15 minutes before a scheduled event or when committee members turn it on for testing. Players can enter when the event starts. See [the implementation guide](docs/surprising-saturday-implementation.md) for the route, score, image, and log paths.

The main server, waiting room, and proxy target Minecraft Java `26.4`. Surprising Saturday remains on `26.3` until it is used again. The [26.3 migration report](docs/minecraft-26.3-migration.md) is a record of the previous upgrade.

## Emotes

The main server installs [Emotecraft](https://modrinth.com/plugin/emotecraft) and [Player Animation Library](https://modrinth.com/mod/player-animation-library) for Minecraft `26.4`. Install matching `26.4` builds on your client to play emotes and see other players' emotes. Press `B` in game to open the emote wheel. Players without the client mods can still join, but cannot see the emotes. Surprising Saturday still uses its `26.3` versions.

## Chunk Debug

The main server installs [ChunkDebug](https://modrinth.com/mod/chunk-debug) when a `26.4` build is available. Install the matching Fabric mod on your client to use its `F6` map. The server permits operators to use the map.

## Development

Install Docker Compose, Git, GNU Make, Python 3.10 or later, JDK 25, and Node.js 24.14.0.

```sh
git submodule update --init --recursive --depth 1
cp .env.example .env
make
```

The root `.env` supplies local values to Docker Compose and to direct API or website commands. Production uses a different `.env` with real secrets, but it follows the same root `.env.example` schema.

The API uses port `8080`. The website uses port `3000`. Velocity uses port `25565`. The main Minecraft server has no public port. The API and website watch source files. Minecraft and Velocity do not watch files.

Grafana uses `http://localhost:3000/grafana/` with username `admin` and the `GRAFANA_ADMIN_PASSWORD` from the root `.env`. If `.env` does not set the password, local development uses `admin`. Anonymous access and Grafana account creation are disabled. The instance contains the Statistics, Gameplay Admin, and Technical dashboards.

Prometheus retains one day of history in local development and on the development server. Production retains one year. It scrapes MainMod runtime and JVM metrics, API application and Node.js metrics, and its own health. Production also runs cAdvisor for container metrics and node_exporter for VPS metrics. Monitoring configuration and all three password-gated dashboards are in `monitoring/`.

| Command | Result |
| --- | --- |
| `make` | Build and start all services. Follow all service logs. |
| `make restart` | Restart all running services. |
| `make stop` | Stop all services. |
| `make logs SERVICE=mc` | Print all retained Minecraft logs, then follow new logs. Use `api`, `web`, or `velocity` for another service. |
| `make shell SERVICE=mc` | Open a Minecraft container shell. Use `api`, `web`, or `velocity` for another service. |
| `make console` | Attach to the Minecraft server console. |

`make` stages item data, builds the main Minecraft mod, the Velocity and waiting-room plugins, and the main resource pack. It then builds and starts the main services. The event server is outside this build path.

Use `make db-generate`, `make db-check`, and `make db-studio` for database work. Commit generated migration files from `services/api/drizzle/`.

## Voice chat

Simple Voice Chat provides proximity audio up to 48 blocks and whisper audio up to 24 blocks. Players can also create groups for distance-independent chat. Players without the client mod can still join, but cannot send or receive voice audio.

The setup installs Simple Voice Chat Fabric for Minecraft `26.4` on the main server and keeps the `26.3` build on the event server. Velocity uses the `26.4` compatible Voice Chat plugin `2.6.26` and publishes UDP port `24454` to forward voice packets to the private backend. The waiting room's Paper Voice Chat plugin is temporarily omitted until it has a `26.4` build, so voice chat is unavailable there. See the [official proxy setup](https://modrepo.de/minecraft/voicechat/wiki/proxy_setup).

Install [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat) for Minecraft `26.4` and your client mod loader. Join the server, press `V`, and complete the microphone setup. Use push-to-talk or voice activation. Leave your group to use proximity chat.

Run `make` to build the images and start the updated local setup. Allow inbound UDP `24454` in the host firewall and hosting panel. For a home server, forward this UDP port through the router. TCP port `25565` alone does not carry voice audio.

The main and event servers use the backend settings in `minecraft/main/config/voicechat/voicechat-server.properties`. The proxy settings are in `services/velocity/config/plugins/voicechat/voicechat-proxy.properties`. The images copy these files into the server directories at startup. The main server keeps newer local settings. To change its local settings, edit `.dev/minecraft/config/voicechat/voicechat-server.properties` and restart Minecraft. The event server refreshes its settings from the image. To change its settings, edit the source file, rebuild the image, and restart the event server.

The empty proxy `voice_host` uses the address that the player uses to join. If that address does not reach the same host for UDP, set `voice_host` to a reachable host and port, such as `voice.example.com:24454`. Rebuild and restart Velocity after you change its source configuration.

After startup, run `/voicechat test <player>` as an operator with a connected player. Check proximity audio with two modded clients at different distances. A successful Minecraft health check does not verify UDP audio.

## Waiting room joke stations

Put `/joke <station id>` in a command block and power it with redstone. Give each station a distinct ID; the ID may contain spaces. When the command runs, it sends a random dad joke to the nearest player within five blocks of the command block. A station used in the last five successful activations across all players must wait until five other stations have been used. The list resets when the waiting room restarts. Operators can also run `/joke <station id>` directly.

## Tests

Install the test dependency and Chromium once:

```sh
npm ci
npx playwright install chromium
```

Run the production-container tests:

```sh
npm test
```

The command creates a `kubecraft-playwright-network` network and a `kubecraft-playwright-database` volume. It does not use `.dev/api` or the development network. The command removes the test containers, network, and database volume when the run ends.

Playwright keeps traces, screenshots, and video for failed tests in `tests/test-results/`. It writes the HTML report to `tests/playwright-report/`.
