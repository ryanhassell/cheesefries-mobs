package org.realisticworldgen.fabric.volcanic;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathType;
import org.realisticworldgen.fabric.WorldgenContent;

/** What the Smoldered and the Embered share that is not a rule of either: their loose, per-individual path costs and
 *  the hiss and steam of a hot body that is wet. Kept in one place so the two mobs cannot drift apart. */
final class VolcanicUndeadFx {
    private VolcanicUndeadFx() {}

    /** Path cost of lava, before the per-individual jitter. The mob avoids lava but crosses it when that is the way to a target. */
    static final float LAVA_COST=8F;
    /** Path cost of water: a heat-lover keeps out of it. */
    static final float WATER_COST=8F;
    /** Fire is its home: no cost for burning cells or the cells beside them. */
    static final float FIRE_COST=0F;

    /** 0 to 1.5 in sixteen steps, from this individual's own uuid, so a group does not all choose one line through the
     *  same lava or the same pool (mobs must not converge on one block). */
    static float jitter(Mob mob) {
        return ((mob.getUUID().getLeastSignificantBits()>>>8)&15L)*.1F;
    }

    static void looseFeet(Mob mob) {
        float j=jitter(mob);
        mob.setPathfindingMalus(PathType.LAVA,LAVA_COST+j);
        mob.setPathfindingMalus(PathType.WATER,WATER_COST+j);
        mob.setPathfindingMalus(PathType.WATER_BORDER,j);
        mob.setPathfindingMalus(PathType.FIRE,FIRE_COST);
        mob.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR,FIRE_COST);
    }

    /** Client only, once a second per individual and only while wet: the cheap checks come first and no scan is made. */
    static void hissWhenWet(Mob mob) {
        // The individual's own uuid staggers it (the entity id is not assigned until the entity is in a level).
        if(Math.floorMod(mob.tickCount+(int)mob.getUUID().getLeastSignificantBits(),20)!=0) return;
        var level=mob.level();
        if(!level.isClientSide()||!mob.isInWaterOrRain()) return;
        var random=mob.getRandom();
        level.playLocalSound(mob.getX(),mob.getY()+mob.getBbHeight()*.5,mob.getZ(),SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE,.2F,1.3F+random.nextFloat()*.4F,false);
        for(int i=0;i<3;i++)
            level.addParticle(WorldgenContent.SPRING_STEAM,mob.getX()+(random.nextDouble()-.5)*mob.getBbWidth(),
                    mob.getY()+mob.getBbHeight()*(.4+random.nextDouble()*.5),mob.getZ()+(random.nextDouble()-.5)*mob.getBbWidth(),
                    0,.03,0);
    }

    /** The soft crackle that rides every ambient sound (D3.4): quiet, high, from the entity. */
    static void crackle(Mob mob) {
        if(mob.isSilent()) return;
        mob.playSound(SoundEvents.CAMPFIRE_CRACKLE,.25F,1.2F+mob.getRandom().nextFloat()*.3F);
    }

    /** The quenched sigh of a death, at .4. */
    static void deathHiss(Mob mob) {
        if(mob.level().isClientSide()||mob.isSilent()) return;
        mob.playSound(SoundEvents.FIRE_EXTINGUISH,.4F,1F);
    }
}
