package org.realisticworldgen.mixin;

import net.minecraft.world.entity.animal.fox.Fox;
import org.realisticworldgen.fabric.fauna.HareHuntGoal;
import org.realisticworldgen.fabric.mob.EggRaidGoal;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** R311, R335. Vanilla's fox comes in to meat on the ground.
 *
 *  R311: "foxes come in on the ground". A fox comes to the meat a kill dropped once the wolves have had their
 *  fill, waiting a few blocks off while anything that outranks it is at the meat
 *  ({@link org.realisticworldgen.fabric.mob.Meat#rank}). It picks a piece up and carries it in its mouth -- vanilla's
 *  fox already draws its main hand there -- and worries at it for twice as long as a wolf takes to bolt one.
 *
 *  Checked against R335's four rules:
 *  <ol>
 *  <li>TWO ADDED GOALS at the tail of {@code registerGoals} (the scavenge goal, and BN-10's egg raid); nothing of vanilla's
 *      removed, reordered or wrapped.</li>
 *  <li>CONDITIONAL: the goal's gate is the meat index, which holds nothing off this mod's planet, so in a vanilla
 *      world, another mod's dimension or a superflat the goal asks one empty map a few times a minute.</li>
 *  <li>NOTHING TAKEN AWAY: sleeping, pouncing, trusting a player, berry-eating, the held item, breeding and the drops are
 *      neither read for anything but "is it asleep" nor written. A fox asleep, sitting or pouncing does not scavenge.</li>
 *  <li>LISTED in docs/COMPATIBILITY.md.</li>
 *  </ol> */
@Mixin(Fox.class)
public abstract class PlanetFoxMixin {
    /** Under vanilla's own panic, attack and pounce goals, over its stroll, its berries and its look-about. */
    private static final int SCAVENGE_PRIORITY=10;
    private static final int NOSE=20;
    private static final int HARE_PRIORITY=3;

    @Inject(method="registerGoals",at=@At("TAIL"))
    private void realisticWorldgen$comeToMeat(CallbackInfo callback) {
        var fox=(Fox)(Object)this;
        fox.getGoalSelector().addGoal(SCAVENGE_PRIORITY,new ScavengeGoal(fox,1.0,NOSE,false,
                ()->!fox.isSleeping()&&!fox.isSitting()&&!fox.isPouncing()&&!fox.isBaby(),null));
        // BN-10: at night, one egg from a ground nest the ledger knows (scrape, mound, crevice, burrow), never from a
        // sitting parent, once a day per nest; a parent that comes at it ends the raid. Same priority and same gate.
        fox.getGoalSelector().addGoal(SCAVENGE_PRIORITY,new EggRaidGoal(fox,EggRaidGoal.Raider.FOX,1.0,
                ()->!fox.isSleeping()&&!fox.isSitting()&&!fox.isPouncing()&&!fox.isBaby()));
        // MF-B6: the vanilla fox (and not the fennec, which extends it) sets itself on a snowshoe hare it can pick out.
        if(HareHuntGoal.huntsHares(fox.getType())) fox.getGoalSelector().addGoal(HARE_PRIORITY,new HareHuntGoal(fox,
                ()->!fox.isSleeping()&&!fox.isSitting()&&!fox.isPouncing()&&!fox.isBaby()));
    }
}
