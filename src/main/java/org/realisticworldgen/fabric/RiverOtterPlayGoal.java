package org.realisticworldgen.fabric;

import java.util.EnumSet;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** A short side-by-side swim. A pup asks once, the adult accepts by winning its
 * own goal selector, and each steers only itself. Never reserve water or persist a partner. */
final class RiverOtterPlayGoal extends Goal {
    static final int ACCEPT=12,TURN=12,STROKES=32,RETRY=80,COOLDOWN=1200;
    static final double MIN=1.50,MAX=2.40,RUN=3.6;
    private final RiverOtter otter;
    private RiverOtterPlayGoal candidate;
    private Pair pair;
    private boolean running;
    private long search,available,lastTick;

    RiverOtterPlayGoal(RiverOtter otter) {
        this.otter=otter;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean airFor(int air,int under,int budget,int remaining) {
        return air>=RiverOtter.MAX_AIR*DiveRhythm.AIR_FLOOR+remaining
                &&(under<0||under+remaining<budget);
    }

    private boolean ready(int remaining) {
        if(!otter.isAlive()||otter.isNoAi()||!otter.isInWater()||otter.isPassenger()||otter.isVehicle()
                ||otter.isLeashed()||otter.isOnFire()||otter.hurtTime>0||otter.getScale()>1.1F
                ||otter.level().getGameTime()<available||!otter.freeToPlay()) return false;
        int under=otter.underSince()<0?-1:otter.tickCount-otter.underSince();
        return airFor(otter.getAirSupply(),under,otter.diveBudget(),remaining)
                &&(otter.doing()==Doing.IDLE||pair!=null&&running&&otter.doing()==Doing.PLAY);
    }

    private boolean free() {
        var v=otter.getDeltaMovement();
        return pair==null&&!running&&v.horizontalDistanceSqr()<.055*.055&&Math.abs(v.y)<.025
                &&ready(ACCEPT+TURN+RiverOtter.PLAY_TICKS);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canUse() {
        candidate=null;
        long now=otter.level().getGameTime();
        if(pair!=null) {
            if(pair.valid(now)) return true;
            release();
            return false;
        }
        if(!otter.isBaby()||now<search||!free()) return false;
        search=now+40+otter.getRandom().nextInt(30);
        double best=Double.MAX_VALUE;
        for(var adult:otter.level().getEntitiesOfClass(RiverOtter.class,otter.getBoundingBox().inflate(MAX,.6,MAX))) {
            if(adult.isBaby()||adult.play==null||!adult.play.free()) continue;
            double d=adult.distanceToSqr(otter);
            if(d>=best||!Course.near(adult.position(),otter.position())) continue;
            best=d;
            candidate=adult.play;
        }
        if(candidate==null) return false;
        if(Course.of(candidate.otter.position(),otter.position()).clear(candidate.otter,otter)) return true;
        candidate=null;
        return false;
    }

    @Override public void start() {
        long now=otter.level().getGameTime();
        if(pair==null) {
            if(candidate==null||!candidate.free()||!free()) {candidate=null;return;}
            pair=candidate.pair=new Pair(candidate,this,now);
            candidate=null;
        } else pair.start=now+TURN;
        running=true;
        lastTick=now;
        otter.getNavigation().stop();
        coast();
    }

    @Override public boolean canContinueToUse() {
        return running&&pair!=null&&pair.valid(otter.level().getGameTime());
    }

    @Override public void tick() {
        if(!canContinueToUse()) {release();return;}
        long now=otter.level().getGameTime();
        lastTick=now;
        if(pair.start<0) return;
        int tick=(int)(now-pair.start);
        if(!pair.clear(now)) {release();return;}
        var course=pair.course;
        if(tick<0) {
            float turn=Mth.approachDegrees(otter.getYRot(),course.yaw(),16);
            otter.setYRot(turn);
            otter.setYHeadRot(turn);
            otter.setYBodyRot(turn);
            otter.setXRot(Mth.approachDegrees(otter.getXRot(),0,5));
            return;
        }

        otter.setDoing(Doing.PLAY);
        otter.setDoingPhase(tick/(float)RiverOtter.PLAY_TICKS);
        double speed=pace(tick);
        if(speed==0) {coast();return;}
        Vec3 to=course.aim(otter.position(),otter.isBaby(),tick);
        otter.getMoveControl().setWantedPosition(to.x,to.y,to.z,speed);
    }

    // SwimControl retains a wanted point until arrival, even after navigation stops.
    private void coast() {
        otter.getMoveControl().setWantedPosition(otter.getX(),otter.getY(),otter.getZ(),0);
    }

    @Override public void stop() {
        release();
        running=false;
        candidate=null;
    }

    private void release() {
        if(pair==null) return;
        var p=pair;
        long now=otter.level().getGameTime();
        long next=nextPlay(now,p.start);
        p.adult.leave(next);
        p.pup.leave(next);
    }

    private void leave(long next) {
        pair=null;
        available=next;
        if(!running||otter.doing()!=Doing.PLAY&&otter.doing()!=Doing.IDLE) return;
        if(otter.doing()==Doing.PLAY) {
            otter.setDoing(Doing.IDLE);
            otter.setDoingPhase(0);
        }
        coast();
    }

    // The far side of a chunk boundary can stop ticking without being removed.
    // Neither animal swims on alone or resumes the same swim when its chunk wakes.
    static int remaining(long now,long invited,long start,long adultTick,long pupTick) {
        if(now<invited||now-pupTick>3) return 0;
        if(start<0) return now-invited<ACCEPT?TURN+RiverOtter.PLAY_TICKS:0;
        if(now-adultTick>3||now>=start+RiverOtter.PLAY_TICKS) return 0;
        return (int)(start+RiverOtter.PLAY_TICKS-now);
    }

    static long nextPlay(long now,long start) {
        return now+(start>=0&&now>=start?COOLDOWN:RETRY);
    }

    private static final class Pair {
        final RiverOtterPlayGoal adult,pup;
        final long invited;
        final Course course;
        long start=-1,nextCheck;

        Pair(RiverOtterPlayGoal adult,RiverOtterPlayGoal pup,long now) {
            this.adult=adult;
            this.pup=pup;
            invited=now;
            course=Course.of(adult.otter.position(),pup.otter.position());
        }

        boolean valid(long now) {
            int remaining=remaining(now,invited,start,adult.lastTick,pup.lastTick);
            if(remaining<=0) return false;
            RiverOtter a=adult.otter,p=pup.otter;
            return a.level()==p.level()&&!a.isBaby()&&p.isBaby()&&adult.ready(remaining)&&pup.ready(remaining)
                    &&course.together(a.position(),p.position());
        }

        boolean clear(long now) {
            if(now<nextCheck) return true;
            nextCheck=now+4;
            return course.clear(adult.otter,pup.otter);
        }
    }

    /** Let the water carry the last strokes away. Never snap position or velocity. */
    static double pace(int tick) {
        return .34*Math.clamp(Math.min((tick+1)/5.0,(STROKES-tick)/6.0),0,1);
    }

    /** The pup starts on the adult's left. Steer down two parallel lanes with
     * a small inward arc on each bank, keeping the heading independent of their drift. */
    record Course(Vec3 adult,Vec3 pup,Vec3 left,Vec3 forward) {
        static boolean near(Vec3 a,Vec3 p) {
            double gap=p.subtract(a).horizontalDistanceSqr();
            return gap>=MIN*MIN&&gap<=MAX*MAX&&Math.abs(a.y-p.y)<.6&&Mth.floor(a.y)==Mth.floor(p.y);
        }
        static Course of(Vec3 a,Vec3 p) {
            Vec3 left=p.subtract(a).multiply(1,0,1).normalize();
            return new Course(a,p,left,new Vec3(-left.z,0,left.x));
        }
        float yaw() {return (float)Math.toDegrees(Math.atan2(-forward.x,forward.z));}
        Vec3 aim(Vec3 pos,boolean young,int tick) {
            Vec3 off=pos.subtract(young?pup:adult);
            double bend=(young?-.16:.16)*RiverOtter.playBank(young,tick/(float)RiverOtter.PLAY_TICKS);
            return pos.add(forward).add(left.scale(bend-off.dot(left))).add(0,-off.y*.5,0);
        }
        private boolean inside(Vec3 pos,Vec3 from) {
            var d=pos.subtract(from);
            double along=d.dot(forward);
            return Math.abs(d.dot(left))<=.36&&along>=-.36&&along<=RUN&&Mth.floor(pos.y)==Mth.floor(from.y);
        }
        boolean together(Vec3 a,Vec3 p) {
            double gap=p.subtract(a).dot(left);
            return gap>=1.15&&gap<=2.65&&Math.abs(p.subtract(a).dot(forward))<.9&&inside(a,adult)&&inside(p,pup);
        }

        private AABB strip() {
            return new AABB(adult,pup).expandTowards(forward.scale(RUN)).inflate(.8,.5,.8);
        }
        boolean clear(RiverOtter a,RiverOtter p) {
            var level=a.level();
            if(!clear(c->level.isLoaded(c)&&level.getBlockState(c).is(Blocks.WATER)
                    &&level.getFluidState(c).isSource()&&level.getBlockState(c.below()).is(Blocks.WATER)
                    &&level.getBlockState(c.above()).isAir())) return false;
            return level.getEntities(a,strip(),e->e!=p&&e.isAlive()&&!e.isSpectator()
                    &&(e instanceof RiverOtter||e.getBbWidth()>=.5F)).isEmpty();
        }

        /** Check the entire strip, including the outer shoulder, the coast and a clear exit for air. */
        boolean clear(Predicate<BlockPos> water) {
            var area=strip();
            int y=Mth.floor(adult.y);
            for(var cell:BlockPos.betweenClosed(Mth.floor(area.minX),y,Mth.floor(area.minZ),
                    Mth.floor(area.maxX),y,Mth.floor(area.maxZ))) if(!water.test(cell)) return false;
            return true;
        }
    }
}
