package uk.co.httpsmmuminecraftsociety.mainmod.sled;

public final class SleighMotionCheck {
    private SleighMotionCheck() {}

    public static void main(String[] args) {
        assert Sleds.climbCost(0.125D) * 8.0D < Sleds.climbCost(1.0D);
        assert Sleds.dropGain(1.0D) == 0.09D;

        assert Sleds.approachSpeed(1.5D, 0.35D) == 0.75D;
        double speed = 0.75D;
        for (int tick = 0; tick < 400; tick++) speed = Sleds.approachSpeed(speed, 0.35D);
        assert Math.abs(speed - 0.35D) < 0.0001D;
        for (int tick = 0; tick < 200; tick++) speed = Sleds.approachSpeed(speed, 0.215D);
        assert Math.abs(speed - 0.215D) < 0.0001D;
    }
}
