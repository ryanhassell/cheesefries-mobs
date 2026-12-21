package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** One arm's reach from the existing forage stop. Bamboo shoots have a random horizontal offset. */
public record GorillaShoot(BlockPos block,Vec3 tip) {
    static final int CONTACT=13,DURATION=50;

    static GorillaShoot at(Gorilla ape,BlockPos block) {
        var level=ape.level();
        if(!level.hasChunkAt(block)) return null;
        var plant=level.getBlockState(block);
        if(!plant.is(Blocks.BAMBOO_SAPLING)) return null;
        var shape=plant.getShape(level,block);
        if(shape.isEmpty()) return null;
        Vec3 middle=shape.bounds().getCenter().add(block.getX(),block.getY(),block.getZ());
        return new GorillaShoot(block.immutable(),middle);
    }

    static boolean reaches(Vec3 feet,double scale,Vec3 tip) {
        double d=tip.subtract(feet).horizontalDistance();
        return scale>0&&d>=.83*scale&&d<=1.14*scale&&Math.abs(tip.y-feet.y-.40*scale)<.20*scale;
    }

    boolean ready(Gorilla ape) {
        return ape.isAlive()&&!ape.isNoAi()&&!ape.isBaby()&&!ape.isVehicle()&&!ape.isPassenger()
                &&ape.onGround()&&!ape.isInWater()&&!ape.isInLava()&&!ape.isOnFire()
                &&ape.hurtTime==0&&ape.getTarget()==null&&!ape.isInLove()
                &&ape.blockPosition().distManhattan(block)==1&&ape.blockPosition().getY()==block.getY()
                &&reaches(ape.position(),ape.getScale(),tip);
    }

    /** At full extension the fingertips of the +X arm sit 5.56 units across and 14.82 forward. */
    float heading(Vec3 feet) {
        return (float)Math.toDegrees(Math.atan2(feet.x-tip.x,tip.z-feet.z)+Math.atan2(5.56,14.82));
    }

    private static float ease(float t,float a,float b) {
        float u=Math.clamp((t-a)/(b-a),0F,1F);
        return u*u*(3-2*u);
    }
    public static float reach(float t) {return ease(t,0,12)-ease(t,15,25);}
    public static float cup(float t) {return ease(t,15,25)-ease(t,36,48);}
}
