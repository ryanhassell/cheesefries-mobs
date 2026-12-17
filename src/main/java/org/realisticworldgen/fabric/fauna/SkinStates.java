package org.realisticworldgen.fabric.fauna;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;

/**
 * SMALL FAUNA 2.0.4 item 6 (SF2-6). One synced byte {@code skin} per entity, and nothing else: the octopus (4 states), the
 * chameleon (4), the ptarmigan coat (3, from {@code SeasonCoat.Coat}) and the pupfish breeding dress (2) all use it.
 *
 * <p>A state change is ONE discrete whole-skin swap on the tick the byte arrives. There is no previous-skin field, no age, no
 * fade and no blend here or in the client helper {@code SkinSwap}: no intermediate texture exists on any UV sheet, and what is
 * drawn is a function of the byte alone. The byte is read through {@link #decode}, so a value outside the enum (a stale
 * packet, a hand-edited save) is the first state, never an index out of range.
 *
 * <p>An entity declares its accessor once: {@code static final EntityDataAccessor<Byte> SKIN = SkinStates.define(Octopus.class)},
 * calls {@link #init} from {@code defineSynchedData}, and reads and writes with {@link #get} and {@link #set}.
 */
public final class SkinStates {
    private SkinStates() {}

    /** The accessor for {@code owner}'s skin byte. Call once, in a static initialiser of {@code owner} itself. */
    public static EntityDataAccessor<Byte> define(Class<? extends Entity> owner) {
        return SynchedEntityData.defineId(owner, EntityDataSerializers.BYTE);
    }

    /** Registers the byte, first state, in {@code defineSynchedData}. */
    public static void init(SynchedEntityData.Builder data, EntityDataAccessor<Byte> accessor) {
        data.define(accessor, (byte) 0);
    }

    /** The state index a raw byte stands for among {@code count} states: itself, or 0 when outside {@code [0, count)}. */
    public static int decode(byte raw, int count) {
        return raw >= 0 && raw < count ? raw : 0;
    }

    /** The byte a state is stored as. A state outside the enum is a bug of the caller, not something to store. */
    public static byte encode(Enum<?> state, int count) {
        int i = state.ordinal();
        if (i < 0 || i >= count) throw new IllegalArgumentException(state + " is outside the " + count + " skin states");
        return (byte) i;
    }

    /** The current state of {@code data} among {@code states}. */
    public static <E extends Enum<E>> E get(SynchedEntityData data, EntityDataAccessor<Byte> accessor, E[] states) {
        return states[decode(data.get(accessor), states.length)];
    }

    /** Sets the state; true when it changed (and so a swap will go out). Writing the same state sends nothing. */
    public static <E extends Enum<E>> boolean set(SynchedEntityData data, EntityDataAccessor<Byte> accessor, E state, E[] states) {
        byte raw = encode(state, states.length);
        if (data.get(accessor) == raw) return false;
        data.set(accessor, raw);
        return true;
    }
}
