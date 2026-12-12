package uk.co.mmuminecraftsociety.velocity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class Messages {
    private static final String DISCORD_URL = "https://discord.gg/pPgZqRS5b2";
    private static final String SUPPORT_EMAIL = "mmuminecraftsociety@gmail.com";
    private static final TextColor GOLD = TextColor.color(0xFFD166);
    private static final TextColor RED = TextColor.color(0xFF6B6B);
    private static final TextColor TEXT = TextColor.color(0xE8EDF2);
    private static final TextColor MUTED = TextColor.color(0xAAB4BE);
    private static final TextColor LINK = TextColor.color(0x7BEBFF);
    private static final ZoneId MANCHESTER_TIME_ZONE = ZoneId.of("Europe/London");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm");

    private Messages() { }

    static Component access(ApiClient.AccessDecision decision, String username) {
        if (decision.status() == null) return authenticationUnavailable();
        return switch (decision.status()) {
            case "SIGNUP_REQUIRED" -> signupRequired(username, decision.websiteUrl());
            case "SIGNUP_CODE" -> decision.code() == null || decision.code().isBlank()
                    ? authenticationUnavailable()
                    : signupCode(decision.code());
            case "BANNED" -> banned();
            case "TIMEOUT" -> timeout(decision.expiresAtUnixMs());
            case "BANHAMMER" -> banhammer(decision.expiresAtUnixMs());
            case "MAINTENANCE" -> maintenance();
            case "DENIED" -> denied();
            default -> authenticationUnavailable();
        };
    }

    static Component maintenance() {
        return heading("Maintenance in progress", GOLD)
                .append(Component.text("The server is temporarily unavailable while we work on it.\n", TEXT))
                .append(Component.text("Please try again later.\n", MUTED))
                .append(discordUpdates());
    }

    static Component full() {
        return heading("Server full", GOLD)
                .append(Component.text("We're very sorry, but the server is full right now.\n", TEXT))
                .append(Component.text("Please try again later.\n", MUTED))
                .append(discordUpdates())
                .append(Component.text("\n\nMembers are prioritised when joining. With a membership, "
                        + "you can join ahead of normal players. For all membership perks and how "
                        + "to get a membership, check the Membership page in the Knowledge section "
                        + "on our website.", TEXT));
    }

    static Component capacityKick() {
        return heading("Disconnected to make room", GOLD)
                .append(Component.text("Your minimum playtime has passed and your place is needed.\n", TEXT))
                .append(Component.text("Reconnect to join the waiting room again.\n", MUTED))
                .append(discordUpdates());
    }

    static Component capacityWarning(String remaining) {
        return Component.text("Sorry but many other players are waiting and you have been playing for a while. To allow everyone to play, you will be disconnected in "
                + remaining + ". Sorry for the interruption.", GOLD);
    }

    static Component capacityCancelled() {
        return Component.text("Your disconnection warning is cancelled. You're fine now and can stay.", GOLD);
    }

    static Component updating(long startedAt, boolean mainOnline) {
        long elapsed = Math.max(0, Instant.now().getEpochSecond() - startedAt);
        if (elapsed > 600) {
            return heading("Server update delayed", RED)
                    .append(Component.text("The update started " + formatDuration(elapsed) + " ago (more than 10 minutes).\n", TEXT))
                    .append(Component.text(mainOnline
                            ? "The main server responds, but deployment checks have not finished.\n\n"
                            : "The main Minecraft server is still not reachable.\n\n", TEXT))
                    .append(support("Please contact the committee"));
        }
        return heading("Server update in progress", GOLD)
                .append(Component.text("The update started " + formatDuration(elapsed) + " ago.\n", TEXT))
                .append(Component.text("Please allow 3 to 5 minutes in total.\n", TEXT))
                .append(Component.text("If it takes more than 10 minutes, please contact the committee.\n", TEXT))
                .append(Component.text("Rejoin to refresh this screen. Thank you for waiting!", MUTED));
    }

    static Component updateStateUnavailable() {
        return heading("Update status unavailable", RED)
                .append(Component.text("We cannot read the server update status.\n\n", TEXT))
                .append(support("Please contact the committee"));
    }

    static Component unavailable() {
        return heading("Server unavailable", RED)
                .append(Component.text("We could not connect you to the selected Minecraft server.\n", TEXT))
                .append(Component.text("Please try again in a moment.\n\n", MUTED))
                .append(support("If this continues, tell the committee"));
    }

    static Component wrongVersion(Component reason) {
        return heading("Wrong Minecraft version", RED)
                .append(Component.text("Select the version below in the Minecraft launcher, then reconnect.\n\n", TEXT))
                .append(reason);
    }

    static Component wrongClientVersion() {
        return heading("Minecraft update required", RED)
                .append(Component.text("This server now runs Minecraft Java Edition 26.4.\n", TEXT))
                .append(Component.text("Select 26.4 in your launcher, update any client mods you use, then reconnect.", TEXT));
    }

    static Component waitingRoomUnavailable() {
        return heading("Waiting room unavailable", RED)
                .append(Component.text("We could not connect you to the waiting room.\n", TEXT))
                .append(Component.text("Please try again in a moment.\n", MUTED));
    }

    static Component transferUnavailable() {
        return heading("Transfer failed", RED)
                .append(Component.text("That server is not available right now. You are still connected here.", TEXT));
    }

    static Component disconnected(Component reason) {
        Component message = heading("Connection closed", RED)
                .append(Component.text("The Minecraft server ended your connection.", TEXT));
        if (reason != null) {
            message = message.append(Component.text("\n\nReason: ", MUTED)).append(reason);
        }
        return message.append(Component.text("\n\n")).append(support("If this looks wrong, tell the committee"));
    }

    static Component authenticationUnavailable() {
        return heading("Login service unavailable", RED)
                .append(Component.text("We could not verify your account right now.\n", TEXT))
                .append(Component.text("Please try again in a moment.\n\n", MUTED))
                .append(support("If this continues, tell the committee"));
    }

    static Component restriction(String status, Long expiresAtUnixMs) {
        if (status == null) return denied();
        return switch (status) {
            case "BANNED" -> banned();
            case "TIMEOUT" -> timeout(expiresAtUnixMs);
            case "BANHAMMER" -> banhammer(expiresAtUnixMs);
            default -> denied();
        };
    }

    private static Component signupRequired(String username, String websiteUrl) {
        String url = websiteUrl == null || websiteUrl.isBlank()
                ? "https://mmuminecraftsociety.co.uk"
                : websiteUrl;
        return heading("Welcome, " + username + "!", GOLD)
                .append(Component.text("Before you can play, we need to keep hackers, demons and the ", TEXT))
                .append(Component.text("chupacabra").decorate(TextDecoration.OBFUSCATED))
                .append(Component.text(" at bay.\n\n", TEXT))
                .append(Component.text("Your Minecraft account is not linked yet.\n", RED)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("Do not worry. This is normal.\n\n", MUTED))
                .append(Component.text("Finish signup here:\n", TEXT))
                .append(Component.text(url))
                .append(Component.text("\n\nWhen the website tells you to log in to the Minecraft server while you sign up, "
                        + "go back to the server list and join the server again.", MUTED));
    }

    private static Component signupCode(String code) {
        String displayCode = code.replace("|", " → ");
        return heading("Almost finished", GOLD)
                .append(Component.text("Choose these items on the website:\n", TEXT))
                .append(Component.text(displayCode, GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("\n\nThen continue signup on the website. :D", MUTED));
    }

    private static Component denied() {
        return heading("Login denied", RED)
                .append(Component.text("We could not accept these Minecraft account details.\n\n", TEXT))
                .append(support("If this looks wrong, tell the committee"));
    }

    private static Component banned() {
        return restriction("You have been banned. This is permanent.",
                "If this looks wrong, contact the committee");
    }

    private static Component timeout(Long unixMs) {
        return unixMs == null
                ? restriction("You have been timed out, but the server cannot determine when it ends. Something is wrong.",
                        "Please contact the committee immediately")
                : restriction("You have been timed out. This lasts until " + formatDate(unixMs) + ".",
                        "If this looks wrong, contact the committee");
    }

    private static Component banhammer(Long expiresAtUnixMs) {
        long seconds = expiresAtUnixMs == null ? 60
                : Math.max(1, (expiresAtUnixMs - System.currentTimeMillis() + 999) / 1000);
        return heading("Advent's Banhammer", GOLD)
                .append(Component.text("You were bonked! You can rejoin in " + seconds
                        + (seconds == 1 ? " second." : " seconds."), TEXT))
                .append(Component.text("\nDon't worry, you didn't do anything wrong, this isn't a disciplinary action, this is just for fun."
                        + "\nRejoin to refresh the countdown.", MUTED));
    }

    private static Component restriction(String explanation, String supportIntroduction) {
        return heading("Access restricted", RED)
                .append(Component.text(explanation, TEXT))
                .append(Component.text("\n\n"))
                .append(support(supportIntroduction));
    }

    private static Component heading(String title, TextColor color) {
        return Component.empty()
                .append(Component.text("MMU MINECRAFT SOCIETY", GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("\n"))
                .append(Component.text(title, color).decorate(TextDecoration.BOLD))
                .append(Component.text("\n\n"));
    }

    private static Component discordUpdates() {
        return Component.text("Check the Discord for updates", LINK)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(DISCORD_URL));
    }

    private static Component support(String introduction) {
        return Component.text(introduction + ":\nDiscord: ", MUTED)
                .append(Component.text(DISCORD_URL))
                .append(Component.text("\nEmail: ", MUTED))
                .append(Component.text(SUPPORT_EMAIL));
    }

    private static String formatDuration(long totalSeconds) {
        if (totalSeconds < 60) return totalSeconds + (totalSeconds == 1 ? " second" : " seconds");
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return minutes + (minutes == 1 ? " minute " : " minutes ")
                + seconds + (seconds == 1 ? " second" : " seconds");
    }

    private static String formatDate(Long unixMs) {
        if (unixMs == null) return "an unknown time";
        return DATE.format(Instant.ofEpochMilli(unixMs).atZone(MANCHESTER_TIME_ZONE));
    }
}
