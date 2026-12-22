package org.realisticworldgen.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.fauna.Moose;
import org.realisticworldgen.fabric.fauna.RedDeer;
import org.realisticworldgen.fabric.fauna.Vicuna;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Both the herd and its sentry assess each person before ranking threats. Never clear an existing alarm. */
@Mixin(value=Mind.class,remap=false)
abstract class HeldSaltMindMixin {
    @ModifyReturnValue(method="threatening",at=@At("RETURN"))
    private boolean cheesefries$saltOffer(boolean threat,Mob mob,Entity other) {
        if(threat&&other instanceof Player player
                &&(mob instanceof RedDeer||mob instanceof Vicuna||mob instanceof Moose||mob instanceof Bison))
            return !HeldSaltGoal.offered(mob,player);
        return threat;
    }
}
