package uk.co.httpsmmuminecraftsociety.mainmod.sled;

public final class SleighMotionCheck {
    private SleighMotionCheck() {}

    public static void main(String[] args) {
        assert Sleds.climbCost(0.125D) * 8.0D < Sleds.climbCost(1.0D);
        assert Sleds.dropGain(1.0D, 1) > 0.2D;
        assert Sleds.dropGain(1.0D, 4) > Sleds.dropGain(1.0D, 1);

        double speed = 2.0D;
        for (int tick = 0; tick < 400; tick++) speed = Sleds.approachSpeed(speed, 0.65D);
        assert Math.abs(speed - 0.65D) < 0.0001D;
        for (int tick = 0; tick < 200; tick++) speed = Sleds.approachSpeed(speed, 0.215D);
        assert Math.abs(speed - 0.215D) < 0.0001D;
    }
}
