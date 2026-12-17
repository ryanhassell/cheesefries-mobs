package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.Entity;

/** Server timing. Each animal has its own phase without consuming any of the AI's random numbers. */
final class SavannaCalls {
    private SavannaCalls() {}

    static boolean due(Entity animal,int interval) {
        return Math.floorMod(animal.tickCount + (long)animal.getUUID().hashCode(),interval)==0;
    }

    static boolean night(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=13000&&t<22500;
    }

    // Dawn spans midnight on the level clock. Attribute both halves to the same morning.
    static long morning(long clock) {
        return Math.floorDiv(clock+1500,24000L);
    }

    static boolean canCall(Entity animal) {
        return !animal.level().isClientSide()&&animal.isAlive()&&!animal.isSilent()&&!animal.isUnderWater();
    }

    static void play(Entity animal,BigFaunaCall call,float gain) {
        if(canCall(animal)) {
            float pitch=.96F+(animal.getUUID().hashCode()&255)*(.08F/255);
            animal.playSound(call.event(),gain,pitch);
        }
    }

    /** One answer, never a relay. Reservations expire on alarm, on submersion or when the animal leaves. */
    static final class Reply {
        private int ticks;

        void invite(int delay) {
            if(ticks==0) ticks=delay;
        }

        boolean pending() {return ticks>0;}

        boolean tick(boolean calm) {
            if(!calm) ticks=0;
            return ticks>0&&--ticks==0;
        }
    }
}
