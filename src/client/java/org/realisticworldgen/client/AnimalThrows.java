package org.realisticworldgen.client;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

/** Entity IDs and action counters are local to a level and its current timeline. */
abstract class AnimalThrows implements AirEffect {
    // Worldgen 0.14.0 only has the Fabric level and disconnect callbacks. The newer Air survey
    // also changes epoch when its context is replaced without a matching level callback.
    private static final VarHandle LEVEL_EPOCH=levelEpoch();
    private static VarHandle levelEpoch() {
        try {
            return MethodHandles.lookup().findVarHandle(Air.State.class,"levelEpoch",long.class);
        } catch(NoSuchFieldException|IllegalAccessException unavailable) {
            return null;
        }
    }

    private long epoch;
    private long lastTick=Long.MIN_VALUE;

    @Override public final double want(Air.State state) {
        long current=LEVEL_EPOCH==null?0L:(long)LEVEL_EPOCH.get(state);
        if(epoch!=current||state.time<lastTick)forget();
        epoch=current;
        lastTick=state.time;
        return survey(state);
    }

    abstract double survey(Air.State state);
    abstract void forget();
}
