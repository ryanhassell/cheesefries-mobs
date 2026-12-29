package org.realisticworldgen.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HedgehogShoulder;
import org.realisticworldgen.fabric.fauna.CompanionShoulder;
import org.realisticworldgen.fabric.fauna.WildCompanions;
import org.realisticworldgen.client.mob.MobAnimations;

/** The short meal takes precedence over the stay pose. Both fade back to the species' own motion. */
final class CompanionMotion {
    float phase,rest;
    boolean carried;

    // A tracked owner can teleport before the pending shoulder release reaches this viewer.
    // Use current positions for both decisions, as the server does on the next pet tick.
    static boolean withinReach(Vec3 pet,Vec3 owner) {
        return HedgehogShoulder.inRange(pet.distanceToSqr(owner));
    }

    static boolean hidden(Mob animal) {
        if(!CompanionShoulder.riding(animal))return false;
        var owner=WildCompanions.owner(animal);
        if(owner==null||!withinReach(animal.position(),owner.position()))return false;
        var client=Minecraft.getInstance();
        return client.options.getCameraType().isFirstPerson()&&client.getCameraEntity()==owner;
    }

    // Follow the wearer's interpolated body instead of lagging a packet behind on turns.
    static boolean seat(Mob animal,LivingEntityRenderState state,float partial) {
        if(!CompanionShoulder.riding(animal))return false;
        var owner=WildCompanions.owner(animal);
        if(owner!=null) {
            if(!withinReach(animal.position(),owner.position()))return false;
            var pos=CompanionShoulder.position(animal,owner,partial);
            state.x=pos.x;state.y=pos.y;state.z=pos.z;
            state.bodyRot=Mth.rotLerp(partial,owner.yBodyRotO,owner.yBodyRot);
            state.scale*=owner.getScale();
        }
        state.yRot=state.xRot=state.walkAnimationSpeed=state.walkAnimationPos=0;
        return true;
    }

    void readSeat(Mob animal,LivingEntityRenderState state,float partial) {
        carried=seat(animal,state,partial);
        if(carried) {
            phase=0;
            rest=1;
        } else read(animal,partial);
    }

    void read(Mob animal,float partial) {
        boolean grounded=animal.onGround()&&!animal.isInWater()&&!animal.isPassenger();
        phase=grounded?WildCompanions.treat(animal,partial):0;
        rest=grounded?WildCompanions.rest(animal,partial):0;
    }

    float meal() {
        return MobAnimations.ease(Math.clamp(Math.min(phase*6,(1-phase)*5),0F,1F));
    }

    /** A soft attack and release around a hand-keyed beat of the meal. */
    float beat(float center,float radius) {
        return MobAnimations.ease(Math.max(0,1-Math.abs(phase-center)/radius));
    }
}
