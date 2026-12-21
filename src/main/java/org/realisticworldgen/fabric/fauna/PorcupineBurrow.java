package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Porcupine.Work;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** A short daytime rest at an empty aardvark-shaped tunnel. No digging, adoption or change to its expiry. */
final class PorcupineBurrow extends Goal {
    private final Porcupine animal;
    private Entrance site;
    private int retry,deadline,folded,wake;

    PorcupineBurrow(Porcupine animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    static boolean sheltering(Work work) {return work==Work.TUCK||work==Work.REVERSE||work==Work.DOZE;}

    record Entrance(BlockPos mouth,Direction out) {
        BlockPos chamber() {return mouth.relative(out.getOpposite(),2);}
        Vec3 outside(double distance) {
            return Vec3.atBottomCenterOf(mouth).add(out.getStepX()*distance,0,out.getStepZ()*distance);
        }
        // The quills reach into the tunnel. The hitbox stays entirely outside even if the bank fills back in.
        Vec3 rest() {return outside(.89);}
        Vec3 turn() {return outside(1.55);}
        boolean aligned(Vec3 feet) {
            var d=feet.subtract(Vec3.atBottomCenterOf(mouth));
            double along=d.x()*out.getStepX()+d.z()*out.getStepZ();
            double across=d.x()*out.getStepZ()-d.z()*out.getStepX();
            // Leave room for the entire .66-wide maximum footprint over the two checked floor blocks.
            return Math.abs(d.y())<.035&&along>=.84&&along<=2.15&&Math.abs(across)<=.16;
        }

        private static boolean bank(Level level,BlockPos p) {
            if(!level.isLoaded(p))return false;
            var s=level.getBlockState(p);
            return s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.COARSE_DIRT)
                    ||s.is(Blocks.CLAY)||s.is(Blocks.STONE)||s.is(Blocks.SANDSTONE)||s.is(Blocks.RED_SANDSTONE);
        }
        private static boolean clear(Level level,BlockPos p) {
            return level.isLoaded(p)&&level.getBlockState(p).isAir();
        }
        boolean fits(Level level) {
            // Three dry cells with both walls and a closed end, as in DigBurrowGoal.Shape.AARDVARK.
            var side=out.getClockWise();
            for(int i=0;i<3;i++) {
                var p=mouth.relative(out.getOpposite(),i);
                if(!bank(level,p.above())||!clear(level,p)||!bank(level,p.below())
                        ||!bank(level,p.relative(side))||!bank(level,p.relative(side.getOpposite())))return false;
            }
            if(!bank(level,chamber().relative(out.getOpposite())))return false;
            for(int i=1;i<=2;i++) {
                var p=mouth.relative(out,i);
                if(!clear(level,p)||!clear(level,p.above())||!bank(level,p.below())
                        ||!clear(level,p.relative(side))||!clear(level,p.relative(side.getOpposite())))return false;
            }
            return true;
        }

        boolean empty(Porcupine visitor) {
            var space=new AABB(chamber()).minmax(new AABB(mouth.relative(out,2)));
            return visitor.level().getEntities(visitor,space,e->e instanceof LivingEntity&&e.isAlive()&&!e.isSpectator()).isEmpty();
        }
    }

    private boolean safe() {
        return animal.isAlive()&&!animal.isNoAi()&&!animal.isPassenger()&&!animal.isVehicle()&&!animal.isLeashed()
                &&animal.getBbWidth()<=.66F&&animal.onGround()&&!animal.isInWater()&&!animal.isOnFire()
                &&animal.hurtTime==0&&animal.getTarget()==null&&animal.getDeltaMovement().horizontalDistanceSqr()<.0144
                &&Lion.daylight(animal.level().getDefaultClockTime());
    }

    @Override public boolean canUse() {
        if(animal.level().isClientSide()||animal.tickCount<retry||animal.work()!=Work.CALM)return false;
        retry=animal.tickCount+45;
        if(!safe()||!animal.getNavigation().isDone())return false;
        // Only straight, local approaches. No path through walls or distant search.
        for(var out:Direction.Plane.HORIZONTAL)for(int i=1;i<=2;i++) {
            var entry=new Entrance(animal.blockPosition().relative(out.getOpposite(),i),out);
            if(entry.aligned(animal.position())&&entry.fits(animal.level())&&entry.empty(animal)
                    &&Spots.Claims.of(animal.level()).claim(entry.chamber(),LooseSpots.BURROW,animal.getUUID(),1,
                            animal.level().getGameTime())) {
                site=entry;
                return true;
            }
        }
        return false;
    }

    @Override public void start() {
        animal.getNavigation().stop();
        deadline=animal.tickCount+195;
        folded=0;
        wake=0;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return site!=null&&animal.tickCount<deadline&&safe()&&site.aligned(animal.position())
                &&(animal.work()==Work.CALM||sheltering(animal.work()));
    }

    private boolean alone() {
        var claims=Spots.Claims.of(animal.level());
        long now=animal.level().getGameTime();
        return claims.holders(site.chamber(),LooseSpots.BURROW,animal.getUUID(),now)==0
                &&claims.refresh(site.chamber(),LooseSpots.BURROW,animal.getUUID(),now)
                &&site.fits(animal.level())&&site.empty(animal);
    }

    private boolean turn(float yaw) {
        float angle=Mth.approachDegrees(animal.getYRot(),yaw,22);
        animal.setYRot(angle);
        animal.setYBodyRot(angle);
        animal.setYHeadRot(angle);
        return Math.abs(Mth.wrapDegrees(angle-yaw))<1;
    }

    // Leave braking room on ordinary soil even if the selector cancels the reverse step mid-stride.
    static double speed(double remaining,boolean reversing) {
        return Math.min(.092,reversing?.36*remaining:remaining);
    }

    private boolean walk(Vec3 point,boolean faceTravel) {
        var delta=point.subtract(animal.position()).multiply(1,0,1);
        double d=delta.length();
        if(d<.025)return true;
        if(faceTravel&&!turn((float)(Mth.atan2(delta.z(),delta.x())*Mth.RAD_TO_DEG)-90))return false;
        double stride=speed(d,animal.work()==Work.REVERSE);
        animal.setDeltaMovement(delta.scale(stride/d).add(0,animal.getDeltaMovement().y(),0));
        return false;
    }

    @Override public void tick() {
        if(!canContinueToUse()||!alone()) {stop();return;}
        animal.setDeltaMovement(0,animal.getDeltaMovement().y(),0);
        if(animal.work()==Work.CALM) {
            if(walk(site.turn(),true))animal.show(Work.TUCK);
            return;
        }
        if(!turn(site.out().toYRot()))return;
        if(wake>0) {
            if(animal.position().distanceToSqr(site.rest())>.0064&&animal.tickCount<wake) {stop();return;}
            if(animal.tickCount>=wake)animal.show(Work.TUCK);
            if(animal.tickCount>=wake+14&&walk(site.turn(),false))stop();
        } else if(animal.work()==Work.TUCK) {
            if(++folded>=9)animal.show(Work.REVERSE);
        } else if(walk(site.rest(),false)) {
            animal.show(Work.DOZE);
            wake=animal.tickCount+96;
        }
    }

    @Override public void stop() {
        if(site==null)return;
        Spots.Claims.of(animal.level()).release(site.chamber(),LooseSpots.BURROW,animal.getUUID());
        site=null;
        if(sheltering(animal.work()))animal.show(Work.CALM);
        retry=animal.tickCount+600+animal.getRandom().nextInt(201);
    }
}
