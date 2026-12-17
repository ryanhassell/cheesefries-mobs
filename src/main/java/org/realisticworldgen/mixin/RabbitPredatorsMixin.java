package org.realisticworldgen.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import org.realisticworldgen.fabric.mob.RabbitHunters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Rabbit.class)
public abstract class RabbitPredatorsMixin {
    /** The same priority as vanilla's own rabbit avoid goals. */
    private static final int AVOID_PRIORITY=4;
    private static final double WALK=1.5,SPRINT=2.0;

    @Inject(method="registerGoals",at=@At("TAIL"))
    private void realisticWorldgen$runFromHunters(CallbackInfo callback) {
        var rabbit=(Rabbit)(Object)this;
        rabbit.getGoalSelector().addGoal(AVOID_PRIORITY,new AvoidEntityGoal<>(rabbit,LivingEntity.class,
                hunter->RabbitHunters.runsFrom(hunter,rabbit.distanceTo(hunter)),RabbitHunters.AVOID_RADIUS,WALK,SPRINT,hunter->true));
    }
}
