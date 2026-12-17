package org.realisticworldgen.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import org.realisticworldgen.fabric.mob.PackHuntGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** R312, R335. Vanilla's wolf hunts this mod's herds instead of milling about.
 *
 *  R335 sets four rules for touching a vanilla animal, and this mixin is written to be checkable against all four:
 *
 *  <ol>
 *  <li>A MIXIN OR AN ADDED GOAL, never a second copy or a replacement type. This adds ONE goal to the list vanilla has
 *      just finished building, at the tail of {@code registerGoals}, and changes nothing else. No goal of vanilla's is
 *      removed, reordered or wrapped. The spawn egg, the entity type, existing worlds and every other mod's view of a
 *      wolf are untouched.</li>
 *  <li>CONDITIONAL. {@link PackHuntGoal#canUse} asks one question first -- is there anything within twenty-six blocks
 *      that implements this mod's {@code Herd} -- and in the Nether, in a vanilla world, in a superflat test level and
 *      on the ninety-nine per cent of this mod's own planet that is not tundra the answer is no. The goal then costs
 *      one box query every three seconds and does nothing. Outside this mod's herds a wolf behaves EXACTLY as vanilla's
 *      does, because outside this mod's herds this goal never starts.</li>
 *  <li>NOTHING TAKEN AWAY. Drops, breeding, taming, the collar, sitting, armour, anger, the owner and every farm built
 *      on any of them are not read and not written. The one call this goal ever makes on the wolf is
 *      {@link Mob#setTarget}, which is the same call vanilla's own {@code NonTameRandomTargetGoal} makes when a wolf
 *      decides to chase a sheep -- and having made it, this goal stands down and lets vanilla's melee and leap goals do
 *      the running down and the killing at vanilla's damage for vanilla's loot.</li>
 *  <li>CHEAP. See (2): a counter, then one box query, then nothing.</li>
 *  </ol>
 *
 *  It is listed in docs/COMPATIBILITY.md, which is R335's last rule. */
@Mixin(Wolf.class)
public abstract class PlanetWolfMixin {
    /** Where the hunt goal sits in the list. Five is BELOW vanilla's melee attack goal and its leap, which matters:
     *  the two goals would otherwise fight over the navigation, and the hunt's whole design is that it hands the
     *  animal over and gets out of the way. It is above the random stroll, so a pack that has found a herd stops
     *  wandering. */
    private static final int HUNT_PRIORITY=5;
    /** How fast the pack works round a herd while it is testing it, and how fast it runs one down, as speed modifiers
     *  on the wolf's own movement attribute -- so a mod that makes wolves faster makes the hunt faster and nothing
     *  here has to know about it. */
    private static final double TEST_SPEED=1.0,RUN_SPEED=1.3;

    /** R311. Where the meat goal sits: under the hunt, so a pack with a quarry runs it rather than stopping at a kill,
     *  and above the stroll, so a pack goes to a kill it finds. */
    private static final int SCAVENGE_PRIORITY=6;
    /** How far a wolf's own nose finds meat. */
    private static final int NOSE=24;

    @Inject(method="registerGoals",at=@At("TAIL"))
    private void realisticWorldgen$huntTheHerds(CallbackInfo callback) {
        var wolf=(Wolf)(Object)this;
        wolf.getGoalSelector().addGoal(HUNT_PRIORITY,
                new PackHuntGoal(wolf,TEST_SPEED,RUN_SPEED,PlanetWolfMixin::free));
        // R311, R335. THE SECOND ADDED GOAL: a wild wolf comes to meat lying on the ground -- what its own pack's kill
        // dropped -- PICKS IT UP, carries the piece in its mouth where a player can
        // see it, eats it, and gives way to a bear or a player.
        // Same four rules: added, not replacing; conditional on meat being in the index at all, which it never is off
        // this mod's planet; nothing of vanilla's read or written but the navigation; one index read a few times a minute.
        wolf.getGoalSelector().addGoal(SCAVENGE_PRIORITY,
                new org.realisticworldgen.fabric.mob.ScavengeGoal(wolf,1.1,NOSE,true,()->free(wolf),null));
    }

    /** Whether this wolf is in a state to hunt a herd at all. Every clause is a piece of vanilla behaviour being left
     *  alone rather than a rule of this mod's: a tamed wolf is its owner's business, a sitting one has been told to
     *  stay, an angry one is finishing something vanilla started, and a cub does not hunt. */
    private static boolean free(Mob mob) {
        if(!(mob instanceof Wolf wolf)) return false;
        return !wolf.isTame()&&!wolf.isBaby()&&!wolf.isOrderedToSit()&&!wolf.isInSittingPose()
                &&wolf.getPersistentAngerTarget()==null&&wolf.isAlive()&&!wolf.isLeashed();
    }
}
