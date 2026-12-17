package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA. What every stocked small animal implements, so the stock can mark the ones IT put down and the animal can say
 *  whether a save keeps it.
 *
 *  A stocked animal is not persistent (it despawns behind a player like a fish; {@code Mob.checkDespawn} skips only the
 *  persistent) and is never written to a chunk: {@link #saves} is what the animal's {@code shouldBeSaved()} returns. A
 *  bucketed or name-tagged one asks to stay ({@code persistent}) and is kept. {@code stocked} is a transient flag, never in NBT:
 *  a reloaded animal was not put down by the stock this session. */
public interface SmallFauna {
    /** Whether the stock put this one down this session. */
    boolean stocked();
    void setStocked(boolean stocked);

    /** The whole save rule: a stocked animal is saved only when something asked it to stay (a bucket, a name tag). */
    static boolean saves(boolean stocked,boolean persistent) {return !stocked||persistent;}
}
