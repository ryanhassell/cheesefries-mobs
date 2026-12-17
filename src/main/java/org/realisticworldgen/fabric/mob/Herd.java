package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** R312, R366. What a herd animal of this mod tells a predator about itself, so that the wolf's hunt names no animal.
 *
 *  R312 asks for ONE hunt that meets TWO herds and comes out differently: "the reindeer scatter and run, the musk oxen
 *  form their ring with the calves inside and hold it, and a pack that cannot break a ring gives up and leaves". The
 *  temptation is to write `if(quarry instanceof MuskOx)` in the wolf, and that is the version that has to be opened
 *  again for the third herd animal and the fourth. So the difference lives on the ANIMALS, as one enum and two numbers,
 *  and the pack asks.
 *
 *  A musk ox answers {@link Answer#RING}; a reindeer answers {@link Answer#SCATTER}; anything else added later answers
 *  for itself and the hunt already works on it. */
public interface Herd {
    /** What this animal's herd does when a pack comes. */
    enum Answer {
        /** Stands, closes round its young and faces out. A pack has to break the ring or go home. */
        RING,
        /** Runs, and the herd comes apart as it goes. A pack has to outrun something. */
        SCATTER
    }

    /** What this animal's kind does about a pack. */
    Answer answer();

    /** How hard this animal is to pull down, 0 upward: what a pack weighs against its own numbers. A bull musk ox is
     *  far past what three wolves will take on; a reindeer calf is under one. This is the animal's own arithmetic and
     *  not the game's attack maths, because what R312 is about is the pack DECIDING, and a pack decides before it
     *  touches anything. */
    double stand();

    /** How fast this animal can actually get away, in blocks a tick, as the animal itself knows it -- which is not its
     *  movement-speed attribute, because a wader, a calf and a hurt animal all move at their attribute and none of them
     *  outruns a wolf. */
    double gallop();

    /** Whether the herd has closed its ring at this moment, so a pack pressing it can tell a wall from a gap. Always
     *  false for an animal that scatters. */
    boolean holding();

    /** Told that a pack is on the herd, so the animal can start its own answer -- close the ring, or run -- before a
     *  wolf has touched anything. Called at most once every {@link MobBehaviour#SEARCH_EVERY} ticks per animal. */
    void tested(Entity by);

    /** The whole of what a pack needs of a candidate, gathered once so the scoring reads as arithmetic rather than as a
     *  pile of instanceof. Null where the entity is not one of this mod's herd animals at all. */
    static Herd of(Entity entity) {return entity instanceof Herd herd&&entity.isAlive()?herd:null;}

    /** Whether this entity is a herd animal a pack of this mod's wolves will hunt. The one cheap question the wolf's
     *  goal asks of everything it finds, before it asks anything expensive. */
    static boolean is(Entity entity) {return entity instanceof Herd&&entity instanceof LivingEntity;}
}
