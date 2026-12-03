package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import net.minecraft.server.level.ServerPlayer;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.Charm;

public class VitalityMendingCharm implements Charm
{
    private static int xpToHealOneHpPerLevel(int level) {
        return Math.max(1, 6 - level);
    }

    static int xpToSpend(float health, float maxHealth, int xp, int level) {
        if (level <= 0 || xp <= 0 || health >= maxHealth) return 0;
        // Health is a float, so exact XP boundaries can land just above an integer.
        int needed = Math.max(1, (int) Math.ceil((maxHealth - health) * xpToHealOneHpPerLevel(level) - 0.0001f));
        return Math.min(xp, needed);
    }

    public static int healIfVitalityMending(ServerPlayer player, int xp) {
        int vitalityMendingLevel = CharmsManager.getPlayerCharmLevel(player, VitalityMendingCharm.class);
        int spent = xpToSpend(player.getHealth(), player.getMaxHealth(), xp, vitalityMendingLevel);
        if (spent > 0) player.heal((float) spent / xpToHealOneHpPerLevel(vitalityMendingLevel));
        return xp - spent;
    }
}
