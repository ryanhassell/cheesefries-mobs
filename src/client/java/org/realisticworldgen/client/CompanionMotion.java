package org.realisticworldgen.client;

import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.fauna.WildCompanions;
import org.realisticworldgen.client.mob.MobAnimations;

/** The short meal takes precedence over the stay pose. Both fade back to the species' own motion. */
final class CompanionMotion {
    float phase,rest;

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
