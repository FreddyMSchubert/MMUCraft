package uk.co.httpsmmuminecraftsociety.mainmod.sled;

public final class SleighMotionCheck {
    private SleighMotionCheck() {}

    public static void main(String[] args) {
        assert Sleds.climbCost(0.125D) * 8.0D < Sleds.climbCost(1.0D);
        assert Sleds.dropGain(1.0D) == 0.10D;

        assert Sleds.approachSpeed(1.5D, 0.42D) == 0.85D;
        double speed = 0.85D;
        for (int tick = 0; tick < 400; tick++) speed = Sleds.approachSpeed(speed, 0.42D);
        assert Math.abs(speed - 0.42D) < 0.0001D;
        for (int tick = 0; tick < 200; tick++) speed = Sleds.approachSpeed(speed, 0.24D);
        assert Math.abs(speed - 0.24D) < 0.0001D;
    }
}
