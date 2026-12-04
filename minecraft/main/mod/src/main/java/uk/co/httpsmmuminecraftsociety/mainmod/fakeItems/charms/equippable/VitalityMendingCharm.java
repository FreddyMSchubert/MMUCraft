package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import net.minecraft.server.level.ServerPlayer;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.Charm;

import java.util.Map;
import java.util.WeakHashMap;

public class VitalityMendingCharm implements Charm
{
    private static final Map<ServerPlayer, Integer> CACHED_XP = new WeakHashMap<>();

    private static int xpToHealOneHpPerLevel(int level) {
        return Math.max(1, 6 - level);
    }

    record Healing(int hp, int xpToPlayer, int cachedXp) {}

    static Healing allocateXp(float health, float maxHealth, int xp, int cachedXp, int cost) {
        int missingHp = (int) Math.ceil(maxHealth - health);
        long available = (long) cachedXp + xp;
        int healedHp = (int) Math.min(missingHp, available / cost);
        long remaining = available - (long) healedHp * cost;
        return healedHp == missingHp
                ? new Healing(healedHp, (int) Math.min(remaining, Integer.MAX_VALUE), 0)
                : new Healing(healedHp, 0, (int) remaining);
    }

    public static int healIfVitalityMending(ServerPlayer player, int xp) {
        int vitalityMendingLevel = CharmsManager.getPlayerCharmLevel(player, VitalityMendingCharm.class);
        if (vitalityMendingLevel <= 0 || xp <= 0 || !player.isAlive()
                || player.getHealth() >= player.getMaxHealth()) return xp;

        Healing result = allocateXp(player.getHealth(), player.getMaxHealth(), xp,
                CACHED_XP.getOrDefault(player, 0), xpToHealOneHpPerLevel(vitalityMendingLevel));
        if (result.cachedXp() == 0) CACHED_XP.remove(player);
        else CACHED_XP.put(player, result.cachedXp());
        if (result.hp() > 0) player.heal(result.hp());
        return result.xpToPlayer();
    }
}
