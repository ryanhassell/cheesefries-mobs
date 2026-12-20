package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BreathingHoleGoal;
import org.realisticworldgen.fabric.mob.SwimControl;

import java.util.EnumSet;

/** A short, straight swim through one expanding ring. No target entity, saved timer or new client state. */
final class BelugaBubbleRingGoal extends Goal {
    static final int POINTS=14,REFRESH=8,LIMIT=32,COOLDOWN=900;
    private final Beluga whale;
    private int nextTry,age;
    private Ring ring;

    BelugaBubbleRingGoal(Beluga whale) {
        this.whale=whale;
        nextTry=60+Math.floorMod(whale.getId()*37,100);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // The adult beak ends 30.5 model units forward. The second rim follows the first
    // as it spreads and rises. Leave the ring in the water, independent of later turns.
    record Ring(Vec3 feet,Vec3 forward,double scale) {
        Vec3 at(double ahead,double height) {return feet.add(forward.scale(ahead*scale)).add(0,height*scale,0);}
        Vec3 center(boolean spread) {return spread?at(2.25,.44):at(2.06,.36);}
        Vec3 radial(int i,boolean spread) {
            double a=(i+(spread?.5:0))*Math.PI*2/POINTS;
            return new Vec3(forward.z*Math.cos(a),Math.sin(a),-forward.x*Math.cos(a));
        }
        Vec3 point(int i,boolean spread) {
            return center(spread).add(radial(i,spread).scale(scale*(spread?.82:.51)));
        }
        Vec3 impulse(int i,boolean spread) {
            return forward.scale(spread?.035:.185).add(radial(i,spread).scale(spread?.035:.32)).scale(scale);
        }
        AABB lane() {
            // Include the nose after coasting, and room for the lower and upper rim.
            return new AABB(at(0,.5),at(5.9,.5)).inflate(1.04*scale,1.2*scale,1.04*scale);
        }
        double along(Vec3 position) {return position.subtract(feet).dot(forward)/scale;}
    }

    @Override public boolean canUse() {
        if(whale.tickCount<nextTry) return false;
        nextTry=whale.tickCount+40+whale.getRandom().nextInt(41);
        if(!whale.freeToPlay()||whale.getScale()<.8||whale.getScale()>1.2||Math.abs(whale.getXRot())>25
                ||Math.abs(Mth.wrapDegrees(whale.yBodyRot-whale.getYRot()))>10) return false;
        var forward=Vec3.directionFromRotation(0,whale.getYRot());
        var velocity=whale.getDeltaMovement();
        double speed=velocity.dot(forward);
        // A turn or strong sideways current would carry the animal across the edge of its own ring.
        if(speed<-.02||speed>.16||velocity.subtract(forward.scale(speed)).lengthSqr()>.03*.03) return false;
        var plan=new Ring(whale.position(),forward,whale.getScale());
        if(!clear(plan)) return false;
        ring=plan;
        return true;
    }

    private boolean clear(Ring plan) {
        var level=whale.level();
        var box=plan.lane();
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!level.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        if(!level.getEntitiesOfClass(LivingEntity.class,box,e->e!=whale&&e.isAlive()&&!e.isSpectator()).isEmpty()) return false;
        return openAbove(plan.feet)&&openAbove(plan.at(2.25,0))&&openAbove(plan.at(4,0));
    }

    private boolean openAbove(Vec3 at) {
        var lid=BreathingHoleGoal.lid(whale.level(),BlockPos.containing(at));
        return lid==null||whale.level().getBlockState(lid).isAir();
    }

    @Override public boolean canContinueToUse() {return ring!=null&&whale.freeToPlay();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        whale.getNavigation().stop();
        age=0;
        nextTry=whale.tickCount+COOLDOWN+whale.getRandom().nextInt(COOLDOWN+1);
    }
    @Override public void tick() {
        if(ring==null) return;
        double along=ring.along(whale.position());
        if(!whale.freeToPlay()||age>=LIMIT||along>=2.65||whale.getScale()!=ring.scale
                ||whale.position().distanceToSqr(ring.at(along,0))>.4*.4||!clear(ring)) {
            finish();
            return;
        }
        if(age==0||age==REFRESH) release((ServerLevel)whale.level(),age==REFRESH);
        var target=ring.at(3.25,.16);
        SwimControl.steer(whale,target.x,target.y,target.z,.96);
        age++;
    }
    private void release(ServerLevel level,boolean spread) {
        for(int i=0;i<POINTS;i++) {
            var p=ring.point(i,spread);
            var v=ring.impulse(i,spread);
            // A zero count sends one directed vanilla particle with no random position spread.
            level.sendParticles(ParticleTypes.BUBBLE,p.x,p.y,p.z,0,v.x,v.y,v.z,1);
        }
    }

    @Override public void stop() {finish();}
    private void finish() {
        if(ring!=null) whale.getMoveControl().setWantedPosition(whale.getX(),whale.getY(),whale.getZ(),0);
        ring=null;
    }
}
