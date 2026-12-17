package org.realisticworldgen.fabric.mob;

/** GoalSelector can skip alternate ticks or suspend this goal while another owns MOVE.
 * Measure the search interval in animal ticks, including time spent on the approach. */
final class MoundSearchClock {
    private int start,interval;

    boolean due(int tick) {
        return interval==0||tick-start>=interval;
    }

    void started(int tick) {
        start=tick;
        interval=OpenMoundGoal.LOOK_EVERY;
    }

    void pending() {
        interval=OpenMoundGoal.LOOK_EVERY/6;
    }
}
