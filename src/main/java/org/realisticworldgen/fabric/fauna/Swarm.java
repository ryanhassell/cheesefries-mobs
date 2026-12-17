package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA 2.15. What a swarm entity (the freshwater shrimp, ONE body) tells the client so ONE renderer can draw its
 *  members: how many, how scared, and a seed for each member's own path. The members are parts of one model, not bodies:
 *  the client draws at most {@link SmallFaunaBudget#SWARM_MEMBERS} of them and none beyond {@link SmallFaunaBudget#SWARM_DRAW}
 *  blocks, whatever the count. */
public interface Swarm {
    /** How many are in the swarm (4 to 12). */
    int swarmCount();
    /** 0 at rest to 1 in a scatter. */
    float swarmFlee();
    /** A per-swarm number the members' paths are cut from. */
    int swarmSeed();
}
