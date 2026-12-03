package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

public final class VitalityMendingCheck {
    public static void main(String[] args) {
        float health = 10;
        for (int i = 0; i < 5; i++) {
            int spent = VitalityMendingCharm.xpToSpend(health, 20, 1, 1);
            assert spent == 1;
            health += spent / 5f;
        }
        assert Math.abs(health - 11) < 0.0001f;
        assert VitalityMendingCharm.xpToSpend(19.8f, 20, 5, 1) == 1;
        assert VitalityMendingCharm.xpToSpend(20, 20, 5, 1) == 0;
        assert VitalityMendingCharm.xpToSpend(10, 20, 5, 0) == 0;
        assert VitalityMendingCharm.xpToSpend(10, 20, 5, 5) == 5;
    }
}
