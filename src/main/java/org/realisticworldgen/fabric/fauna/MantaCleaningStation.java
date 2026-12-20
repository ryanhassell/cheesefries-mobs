package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;
import java.util.WeakHashMap;

/** An existing coral hold can host one visitor. The ray keeps its own patrol and the fish
 * chooses a short swim below panic and player avoidance, above wandering. */
final class MantaCleaningStation {
    static final int SEARCH=20,APPROACH=75,INSPECT=56,LEAVE=28,COOLDOWN=1000;
    private static final double REACH=3.75;
    // Both a ray and a whale shark can invite the same fish. Share one server-side cooldown.
    private static final WeakHashMap<TropicalFish,Integer> restUntil=new WeakHashMap<>();
    private int nextLook;
    private Visit visit;

    boolean occupied() {return visit!=null&&!visit.done;}
    boolean inspecting() {return occupied()&&visit.work>0&&visit.work<=INSPECT;}

    private static boolean atCoral(MantaRay ray) {
        if(ray.state()!=MantaRay.State.IDLE||ray.pup()||ray.isNoAi()||!ray.isAlive()||ray.isPassenger()||ray.isVehicle()
                ||!ray.isInWater()||!ray.isUnderWater()||ray.getAirSupply()<ray.getMaxAirSupply()
                ||ray.fleeing()||ray.breaching()||ray.feedGoal().active()||ray.hurtTime>0||ray.getLastHurtByMob()!=null
                ||ray.getDeltaMovement().lengthSqr()>.03*.03||ray.getScale()<.9F||ray.getScale()>1.1F) return false;
        var run=ray.patrolGoal().run();
        if(run==null||run.phase()!=PatrolWaterGoal.Phase.HOLD||run.target()==null
                ||ray.position().distanceToSqr(run.target())>.75*.75) return false;
        var coral=BlockPos.containing(run.target().add(0,-1-MantaRay.PATROL.stationAbove(),0));
        return ray.level().hasChunkAt(coral)&&SeaSlug.isCoral(ray.level().getBlockState(coral))
                &&ray.level().getFluidState(coral.above()).is(FluidTags.WATER);
    }

    static boolean rested(TropicalFish fish) {return fish.tickCount>=restUntil.getOrDefault(fish,0);}
    static void reserve(TropicalFish fish) {restUntil.put(fish,fish.tickCount+COOLDOWN);}

    static boolean available(TropicalFish fish) {
        return fish.isAlive()&&!fish.isNoAi()&&!fish.isPassenger()&&!fish.isVehicle()
                &&fish.isInWater()&&fish.isUnderWater()&&fish.getAirSupply()>=fish.getMaxAirSupply()
                &&fish.getBbWidth()<=.55&&fish.getBbHeight()<=.46
                &&!fish.fromBucket()&&!fish.isPersistenceRequired()&&WildPrey.ok(fish)
                &&!fish.isFollower()&&!fish.hasFollowers()&&fish.hurtTime<=0&&fish.getLastHurtByMob()==null
                &&fish.getDeltaMovement().lengthSqr()<.11*.11;
    }

    static boolean busy(TropicalFish fish) {
        return fish.getGoalSelector().getAvailableGoals().stream().anyMatch(g->g.isRunning()&&g.getPriority()<=2);
    }

    void tick(MantaRay ray) {
        if(visit!=null) {
            // A pending goal may never tick if panic takes priority. The ray watches the route until acceptance.
            if(!visit.safe()||!visit.started&&(busy(visit.fish)||!visit.clear())) release();
            return;
        }
        if(ray.tickCount<nextLook||ray.state()!=MantaRay.State.IDLE||ray.stateTicks()<8) return;
        nextLook=ray.tickCount+SEARCH;
        if(!atCoral(ray)) return;
        Visit best=null;
        double nearest=REACH*REACH;
        for(var fish:ray.level().getEntitiesOfClass(TropicalFish.class,ray.getBoundingBox().inflate(REACH,1.65,REACH))) {
            double d=ray.distanceToSqr(fish);
            if(d>=nearest||!available(fish)||!rested(fish)) continue;
            if(busy(fish)) continue;
            // Come in from the same side, below the wing. Never ask a fish to cross the disc.
            double side=fish.position().subtract(ray.position()).dot(right(ray.yBodyRot));
            if(Math.abs(side)<1.15*ray.getScale()||fish.getY()+fish.getBbHeight()>ray.getY()) continue;
            var candidate=new Visit(ray,fish,side>0?1:-1);
            if(!candidate.clear()) continue;
            best=candidate;
            nearest=d;
        }
        if(best==null) return;
        visit=best;
        reserve(visit.fish);
        nextLook=ray.tickCount+COOLDOWN;
        visit.fish.getGoalSelector().addGoal(3,visit);
    }

    void release() {
        if(visit==null) return;
        visit.done=true;
        visit.fish.getGoalSelector().removeGoal(visit);
        visit=null;
    }

    private static Vec3 right(float yaw) {
        var forward=Vec3.directionFromRotation(0,yaw);
        return new Vec3(forward.z,0,-forward.x);
    }

    /** Centre of the fish, in blocks. Two small rises below the wing, then a quiet turn out. */
    static Vec3 point(Vec3 ray,float yaw,float scale,int side,int work) {
        double t=Math.clamp(work/(double)INSPECT,0,1);
        double lift=.5-.5*Math.cos(t*4*Math.PI);
        double out=work>INSPECT?2.1:1.12+.08*(1-lift);
        double below=work>INSPECT?.63:.46-.15*lift;
        var lateral=right(yaw);
        var forward=new Vec3(-lateral.z,0,lateral.x);
        return ray.add(lateral.scale(side*out*scale)).add(forward.scale((t-.5)*.46*scale)).add(0,-below*scale,0);
    }

    /** Require the whole swept fish box to be loaded, clear water. Bound the scan before touching the level. */
    static boolean open(Level level,AABB box) {
        if(box.getXsize()>5||box.getZsize()>5||box.getYsize()>3) return false;
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!level.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }

    private static final class Visit extends Goal {
        final MantaRay ray;
        final TropicalFish fish;
        final int side,since,fishSince;
        int work;
        boolean started,done;

        Visit(MantaRay ray,TropicalFish fish,int side) {
            this.ray=ray;
            this.fish=fish;
            this.side=side;
            since=ray.tickCount;
            fishSince=fish.tickCount;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        Vec3 at(int tick) {return point(ray.position(),ray.yBodyRot,ray.getScale(),side,tick);}
        boolean safe() {
            // A chunk boundary can leave one animal ticking alone. Neither partner waits on a frozen clock.
            int elapsed=ray.tickCount-since;
            if(elapsed>(work==0?APPROACH:APPROACH+INSPECT+LEAVE)||Math.abs(fish.tickCount-fishSince-elapsed)>3) return false;
            return !done&&fish.level()==ray.level()&&available(fish)&&atCoral(ray)
                    &&!fish.getBoundingBox().intersects(ray.getBoundingBox())
                    &&fish.distanceToSqr(ray)<REACH*REACH
                    &&fish.position().subtract(ray.position()).dot(right(ray.yBodyRot))*side>.92*ray.getScale();
        }
        boolean clear() {
            double r=fish.getBbWidth()*.5+.05,h=fish.getBbHeight()*.5+.05;
            var from=fish.getBoundingBox().getCenter();
            var to=at(work);
            return open(fish.level(),new AABB(from,to).inflate(r,h,r))
                    &&open(fish.level(),new AABB(to,at(INSPECT+1)).inflate(r,h+.16,r));
        }
        @Override public boolean canUse() {return safe()&&clear();}
        @Override public boolean canContinueToUse() {return safe();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {started=true;fish.getNavigation().stop();}
        @Override public void stop() {done=true;}
        @Override public void tick() {
            if(!safe()||!clear()) {done=true;return;}
            var from=fish.getBoundingBox().getCenter();
            var delta=at(work).subtract(from);
            double d=delta.length();
            if(work>INSPECT&&(d<.18||work>=INSPECT+LEAVE)) {done=true;return;}
            if(work==0&&d<.18) work=1;
            boolean inspecting=work>0&&work<=INSPECT;
            if(inspecting&&d>.48) {done=true;return;}
            var face=inspecting?ray.position().subtract(from):delta;
            float yaw=(float)(Mth.atan2(face.z,face.x)*Mth.RAD_TO_DEG)-90;
            fish.setYRot(Mth.approachDegrees(fish.getYRot(),yaw,16));
            fish.yBodyRot=fish.yHeadRot=fish.getYRot();
            // Turn before swimming away. Vanilla travel still handles water drag and collision.
            double drive=inspecting?1:.5+.5*Math.cos(Math.toRadians(yaw-fish.getYRot()));
            var wanted=delta.scale(drive*Math.min(.32,.079/Math.max(.001,d)));
            fish.setDeltaMovement(fish.getDeltaMovement().lerp(wanted,.32));
            if(inspecting&&d<.18&&(work==INSPECT/4||work==3*INSPECT/4)) {
                var nose=from.add(face.normalize().scale(fish.getBbWidth()*.45));
                ((ServerLevel)fish.level()).sendParticles(ParticleTypes.BUBBLE,nose.x,nose.y,nose.z,2,.025,.015,.025,.006);
            }
            if(work>0) work++;
        }
    }
}
