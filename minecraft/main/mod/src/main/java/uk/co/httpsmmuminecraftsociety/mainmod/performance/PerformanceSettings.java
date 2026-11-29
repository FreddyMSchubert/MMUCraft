package uk.co.httpsmmuminecraftsociety.mainmod.performance;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRules;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.PerformanceSettingsSnapshot;

import java.util.HashMap;
import java.util.Map;

public final class PerformanceSettings {
    public static final double DEFAULT_ELYTRA_SPEED_BPS = 20.0;
    public static final int DEFAULT_MINECART_SPEED_BPS = 20;

    private static volatile Map<String, Double> values = Map.of();
    private static volatile long revision;

    private PerformanceSettings() {}

    public static double elytraSpeedBps() {
        return values.getOrDefault("elytra_speed_bps", DEFAULT_ELYTRA_SPEED_BPS);
    }

    public static long revision() {
        return revision;
    }

    public static void reset() {
        values = Map.of();
        revision = 0;
    }

    public static void apply(PerformanceSettingsSnapshot snapshot, MinecraftServer server) {
        Map<String, Double> updated = new HashMap<>();
        snapshot.getSettingsList().forEach(setting -> updated.put(setting.getKey(), setting.getValue()));

        double elytra = updated.getOrDefault("elytra_speed_bps", DEFAULT_ELYTRA_SPEED_BPS);
        double minecart = updated.getOrDefault("minecart_speed_bps", (double) DEFAULT_MINECART_SPEED_BPS);
        if (!Double.isFinite(elytra) || elytra <= 0
                || !Double.isFinite(minecart) || minecart < 1 || minecart > 1000 || minecart != Math.rint(minecart)) {
            throw new IllegalArgumentException("Invalid performance settings snapshot");
        }

        int minecartSpeed = (int) minecart;
        for (var level : server.getAllLevels()) {
            if (level.getGameRules().get(GameRules.MAX_MINECART_SPEED) != minecartSpeed) {
                level.getGameRules().set(GameRules.MAX_MINECART_SPEED, minecartSpeed, server);
            }
        }
        values = Map.copyOf(updated);
        revision++;
    }
}
