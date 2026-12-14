package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

final class WingedShoesJumpInput {
    private static final int HOLD_CLIENT_TICKS = 5;
    private int tickEnds = -1;

    boolean isPending() {
        return tickEnds >= 0;
    }

    void press() {
        tickEnds = 0;
    }

    boolean releaseIsTap() {
        boolean tap = isPending() && tickEnds <= HOLD_CLIENT_TICKS;
        clear();
        return tap;
    }

    boolean clientTickEnded() {
        if (!isPending()) return false;
        // The first marker ends the press tick itself. Count five subsequent ticks.
        if (tickEnds <= HOLD_CLIENT_TICKS) tickEnds++;
        return tickEnds > HOLD_CLIENT_TICKS;
    }

    void clear() {
        tickEnds = -1;
    }
}
