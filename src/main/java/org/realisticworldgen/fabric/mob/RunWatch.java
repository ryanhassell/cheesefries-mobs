package org.realisticworldgen.fabric.mob;

import java.util.function.BooleanSupplier;

/** Whether the salmon are running where an animal can see them, asked cheaply. The block under the animal's feet is the
 *  free check and is asked every time; the wider look (a run reach or a school within sight, which is an entity query)
 *  is only made once per {@link #EVERY} ticks and its answer kept in between. A bear on the bank 18 blocks from the
 *  water it fishes used to ask only the first question and so never noticed the run. */
public final class RunWatch {
    /** How far, in blocks, an animal notices a run, and how often the wider look is made. */
    public static final double LOOK=24;
    public static final int EVERY=40;
    private long checkedAt=Long.MIN_VALUE/2;
    private boolean nearby;

    /** @param underFoot the free test (the column the animal stands on is a run reach)
     *  @param wider the costly test, run at most once every {@link #EVERY} ticks and only when the free one is false */
    public boolean noticed(long now,boolean underFoot,BooleanSupplier wider) {
        if(underFoot) return true;
        if(now-checkedAt>=EVERY||now<checkedAt) {checkedAt=now;nearby=wider.getAsBoolean();}
        return nearby;
    }
}
