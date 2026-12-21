package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

/** BF-B4. A short dry approach to the near flank of an already hauled-out cow.
 *  Part of the pup's haul-out goal, so breath, refuge, fear and following can interrupt it. */
final class SealNursing {
    static final int APPROACH=100,DRINK=96,REST=1200;
    // Cow half-width 5.5 * .9 / 16 and pup nose nearly 9 / 16 ahead of its centre.
    static final double FLANK=.88;
    private final GreySeal pup,cow;
    final BlockPos pad;
    private final Vec3 target;
    private final float inward;
    private int approach,drinking;
    private long last;

    private SealNursing(GreySeal pup,GreySeal cow,Vec3 target,long now) {
        this.pup=pup;
        this.cow=cow;
        this.target=target;
        pad=BlockPos.containing(target);
        inward=bearing(cow.position().subtract(target));
        last=now;
    }

    static Vec3 flank(Vec3 mother,float yaw,Vec3 young) {
        if(Math.abs(young.y-mother.y)>.05||young.distanceToSqr(mother)>9)return null;
        double a=Math.toRadians(yaw),x=Math.cos(a),z=Math.sin(a);
        double side=(young.x-mother.x)*x+(young.z-mother.z)*z;
        if(Math.abs(side)<.73)return null; // Never walk through the head, tail or torso.
        double offset=Math.copySign(FLANK,side);
        return mother.add(x*offset,0,z*offset);
    }

    static float bearing(Vec3 vector) {
        return (float)Math.toDegrees(Math.atan2(-vector.x,vector.z));
    }

    static boolean dry(LevelReader shore,BlockPos at) {
        if(!shore.hasChunkAt(at)||!shore.getBlockState(at).isAir())return false;
        var below=at.below();
        var floor=shore.getBlockState(below);
        return !floor.is(Blocks.MAGMA_BLOCK)&&floor.getFluidState().isEmpty()
                &&floor.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,below);
    }

    /** Conservative swept footprint for a flat, unobstructed approach of at most three blocks. */
    static boolean clear(LevelReader shore,Vec3 from,Vec3 to) {
        if(Math.abs(from.y-to.y)>.05||from.distanceToSqr(to)>9)return false;
        double r=GreySeal.PUP_WIDE/2;
        for(int x=Mth.floor(Math.min(from.x,to.x)-r);x<=Mth.floor(Math.max(from.x,to.x)+r);x++)
            for(int z=Mth.floor(Math.min(from.z,to.z)-r);z<=Mth.floor(Math.max(from.z,to.z)+r);z++)
                if(!dry(shore,new BlockPos(x,Mth.floor(to.y),z)))return false;
        return true;
    }

    /** Ease off before the last step, especially on ice. The horizontal velocity
     *  still to dissipate contributes v / (1 - drag) blocks without further input. */
    static double pace(Vec3 offset,Vec3 velocity,double friction) {
        double distance=offset.horizontalDistance();
        if(distance<.001)return 0;
        double toward=(offset.x*velocity.x+offset.z*velocity.z)/distance;
        double coast=Math.max(0,toward)/(1-.91*Math.clamp(friction,0,1));
        return .4*Math.clamp((distance-coast)/.22,0,1);
    }

    static SealNursing begin(GreySeal pup) {
        var level=pup.level();
        long now=level.getGameTime();
        if(now<pup.nextNursing||!pup.nursingSafe()||pup.mind().hunger()<.15F)return null;
        var cow=pup.nursingMother();
        if(cow==null||cow.nextNursing>now)return null;
        var target=flank(cow.position(),cow.yBodyRot,pup.position());
        if(target==null||!clear(level,pup.position(),target)||!clear(level,target,cow.position()))return null;
        var visit=new SealNursing(pup,cow,target,now);
        if(!Spots.Claims.of(level).claim(visit.pad,SealHaulOutGoal.CLAIM,pup.getUUID(),1,now))return null;
        cow.nextNursing=now+4;
        return visit;
    }

    boolean tick() {
        var level=pup.level();
        long now=level.getGameTime();
        if(now-last>2||now<last||pup.nursingMother()!=cow||cow.level()!=level||pup.horizontalCollision
                ||!level.hasChunkAt(pad)||!level.hasChunkAt(cow.blockPosition()))return false;
        last=now;
        var side=flank(cow.position(),cow.yBodyRot,pup.position());
        if(side==null||side.distanceToSqr(target)>.08*.08)return false;
        if(((approach+drinking)%5==0||drinking==DRINK-1)&&(!clear(level,pup.position(),target)||!clear(level,target,cow.position())
                ||!Spots.Claims.of(level).refresh(pad,SealHaulOutGoal.CLAIM,pup.getUUID(),now)))return false;
        cow.nextNursing=now+4;
        boolean near=pup.position().distanceToSqr(target)<=.04*.04;
        if(drinking==0&&++approach>APPROACH)return false;
        if(!near) {
            if(drinking>0)return false;
            var feet=pup.blockPosition();
            if(!level.hasChunkAt(feet))return false;
            double friction=level.getBlockState(feet.below()).getBlock().getFriction();
            double speed=pace(target.subtract(pup.position()),pup.getDeltaMovement(),friction);
            pup.getMoveControl().setWantedPosition(target.x,target.y,target.z,speed);
            return true;
        }
        pup.getLookControl().setLookAt(cow,20,20);
        float yaw=Mth.approachDegrees(pup.getYRot(),inward,18);
        pup.setYRot(yaw);
        pup.setYHeadRot(yaw);
        pup.yBodyRot=yaw;
        if(Math.abs(Mth.wrapDegrees(inward-yaw))>5||pup.getDeltaMovement().horizontalDistanceSqr()>.01*.01)
            return drinking==0;
        pup.nursingUntil=cow.nursingUntil=now+1;
        if(++drinking<DRINK)return true;
        pup.mind().ate(null,.30F);
        pup.nextNursing=cow.nextNursing=now+REST;
        return false;
    }

    void stop() {
        long now=pup.level().getGameTime();
        Spots.Claims.of(pup.level()).release(pad,SealHaulOutGoal.CLAIM,pup.getUUID());
        pup.nursingUntil=-1;
        if(drinking>0&&now-last<=2&&cow.level()==pup.level())cow.nursingUntil=-1;
        pup.nextNursing=Math.max(pup.nextNursing,now+100);
        var move=pup.getMoveControl();
        if(move.hasWanted()&&move.getWantedX()==target.x&&move.getWantedY()==target.y&&move.getWantedZ()==target.z)
            move.setWantedPosition(pup.getX(),pup.getY(),pup.getZ(),0);
    }
}
