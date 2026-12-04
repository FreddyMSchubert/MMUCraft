package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

public final class VitalityMendingCheck {
    public static void main(String[] args) {
        int cachedXp = 0;
        for (int i = 0; i < 5; i++) {
            var result = VitalityMendingCharm.allocateXp(10, 20, 1, cachedXp, 5);
            assert result.hp() == (i == 4 ? 1 : 0);
            assert result.xpToPlayer() == 0;
            cachedXp = result.cachedXp();
        }
        assert cachedXp == 0;
        var full = VitalityMendingCharm.allocateXp(19, 20, 7, 4, 5);
        assert full.hp() == 1 && full.xpToPlayer() == 6 && full.cachedXp() == 0;
        var upgraded = VitalityMendingCharm.allocateXp(10, 20, 1, 4, 4);
        assert upgraded.hp() == 1 && upgraded.cachedXp() == 1;
        assert VitalityMendingCharm.allocateXp(19, 20, Integer.MAX_VALUE, 4, 1).xpToPlayer()
                == Integer.MAX_VALUE;

        for (int cost = 1; cost <= 5; cost++) {
            for (int missingHp = 1; missingHp <= 20; missingHp++) {
                for (int cached = 0; cached < cost; cached++) {
                    for (int xp = 1; xp <= 30; xp++) {
                        var result = VitalityMendingCharm.allocateXp(20 - missingHp, 20, xp, cached, cost);
                        assert result.hp() >= 0 && result.hp() <= missingHp;
                        assert (long) result.hp() * cost + result.xpToPlayer() + result.cachedXp() == cached + xp;
                        assert result.hp() == missingHp ? result.cachedXp() == 0 : result.xpToPlayer() == 0;
                    }
                }
            }
        }
    }
}
