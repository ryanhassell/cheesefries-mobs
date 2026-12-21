package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;

/** The pelagic swim turns seven degrees a tick. Give it room to turn across the
 *  tangent at low speed, and the rig eight ticks to fold at .13 per tick. */
final class SailfishPass {
    private SailfishPass() {}

    static final int LAST_SWEEP=118,LAST_BANK=140,DASH=LAST_BANK+9,LAST_TICK=180;
    static final double REACH=6.4;

    static boolean ready(int elapsed,int bank,double radius,double height,double packed,boolean blocked) {
        return !blocked&&packed>.5&&(elapsed>LAST_BANK||bank!=0)
                &&radius>=.95&&radius<=REACH&&Math.abs(height)<=(elapsed==DASH?.7:1.6);
    }

    static boolean aligned(float yaw,float course,boolean blocked) {
        return !blocked&&Math.abs(Mth.wrapDegrees(course-yaw))<=7F;
    }

    static double speed(int elapsed) {
        return elapsed<=LAST_BANK?.055:elapsed<DASH?.09:.39;
    }
}
