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

/** An adult's short side-by-side swim or two pups taking turns in pursuit. The invited partner accepts by winning its
 * own goal selector, and each steers only itself. Never reserve water or persist a partner. */
final class RiverOtterPlayGoal extends Goal {
    static final int ACCEPT=12,TURN=12,STROKES=32,RETRY=80,COOLDOWN=1200;
    static final double MIN=1.50,MAX=2.40,RUN=3.6;
    private final RiverOtter otter;
    private RiverOtterPlayGoal candidate;
    private Pair pair;
    private boolean running,pursuing;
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
                ||otter.mayBeLeashed()||otter.isOnFire()||otter.hurtTime>0||otter.getScale()>1.1F
                ||otter.level().getGameTime()<available||!otter.freeToPlay()) return false;
        int under=otter.underSince()<0?-1:otter.tickCount-otter.underSince();
        return airFor(otter.getAirSupply(),under,otter.diveBudget(),remaining)
                &&(otter.doing()==Doing.IDLE||pair!=null&&running&&otter.doing()==(pursuing?Doing.CHASE:Doing.PLAY));
    }

    private boolean free() {
        var v=otter.getDeltaMovement();
        return pair==null&&!running&&v.horizontalDistanceSqr()<.055*.055&&Math.abs(v.y)<.025
                &&ready(ACCEPT+TURN+RiverOtter.PLAY_TICKS);
    }

    // Keep the residual glide through the turn well inside the lane.
    private boolean tagReady() {
        return otter.getDeltaMovement().horizontalDistanceSqr()<.012*.012
                &&ready(ACCEPT+TURN+RiverOtterTag.TICKS);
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
        // Reuse the original, staggered invitation lookup. Prefer an adult as before.
        RiverOtterPlayGoal peer=null;
        for(var other:otter.level().getEntitiesOfClass(RiverOtter.class,otter.getBoundingBox().inflate(MAX,.6,MAX))) {
            if(other==otter||other.play==null||!Course.near(other.position(),otter.position())||!other.play.free()) continue;
            if(other.isBaby()) {
                if(peer==null&&other.play.tagReady()) peer=other.play;
                continue;
            }
            double d=other.distanceToSqr(otter);
            if(d>=best) continue;
            best=d;
            candidate=other.play;
        }
        if(candidate==null&&peer!=null&&tagReady()) candidate=peer;
        if(candidate==null) return false;
        var course=Course.of(candidate.otter.position(),otter.position());
        var tag=candidate.otter.isBaby()?RiverOtterTag.of(course):null;
        if(course.clear(candidate.otter,otter,tag)) return true;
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

        if(pair.tag!=null) {
            boolean outer=this==pair.pup;
            pursuing=RiverOtterTag.chasing(outer,tick);
            otter.setDoing(pursuing?Doing.CHASE:Doing.PLAY);
            otter.setDoingPhase(pursuing?0:(tick%RiverOtterTag.LEG)/(float)RiverOtterTag.LEG);
            var push=pair.tag.push(outer,tick,otter.position(),otter.getDeltaMovement());
            double force=push.length();
            if(force<1E-5) {coast();return;}
            var aim=otter.position().add(push.scale(1/force));
            otter.getMoveControl().setWantedPosition(aim.x,aim.y,aim.z,RiverOtterTag.speed(force));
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
        long next=nextPlay(now,p.start,p.tag!=null);
        p.partner.leave(next);
        p.pup.leave(next);
    }

    private void leave(long next) {
        pair=null;
        available=next;
        Doing own=pursuing?Doing.CHASE:Doing.PLAY;
        pursuing=false;
        if(!running||otter.hunting()||otter.doing()!=own&&otter.doing()!=Doing.IDLE) return;
        if(otter.doing()==own) {
            otter.setDoing(Doing.IDLE);
            otter.setDoingPhase(0);
        }
        coast();
    }

    // The far side of a chunk boundary can stop ticking without being removed.
    // Neither animal swims on alone or resumes the same swim when its chunk wakes.
    static int remaining(long now,long invited,long start,long adultTick,long pupTick) {
        return remaining(now,invited,start,adultTick,pupTick,RiverOtter.PLAY_TICKS);
    }

    static int remaining(long now,long invited,long start,long adultTick,long pupTick,int length) {
        if(now<invited||now-pupTick>3) return 0;
        if(start<0) return now-invited<ACCEPT?TURN+length:0;
        if(now-adultTick>3||now>=start+length) return 0;
        return (int)(start+length-now);
    }

    static long nextPlay(long now,long start) {
        return nextPlay(now,start,false);
    }

    static long nextPlay(long now,long start,boolean tag) {
        int rest=tag?RiverOtterTag.REST:COOLDOWN;
        return now+(start>=0&&now>=start?rest:RETRY);
    }

    private static final class Pair {
        final RiverOtterPlayGoal partner,pup;
        final long invited;
        final Course course;
        final RiverOtterTag tag;
        long start=-1,nextCheck;

        Pair(RiverOtterPlayGoal partner,RiverOtterPlayGoal pup,long now) {
            this.partner=partner;
            this.pup=pup;
            invited=now;
            course=Course.of(partner.otter.position(),pup.otter.position());
            tag=partner.otter.isBaby()?RiverOtterTag.of(course):null;
        }

        boolean valid(long now) {
            int length=tag!=null?RiverOtterTag.TICKS:RiverOtter.PLAY_TICKS;
            int remaining=remaining(now,invited,start,partner.lastTick,pup.lastTick,length);
            if(remaining<=0) return false;
            RiverOtter a=partner.otter,p=pup.otter;
            return a.level()==p.level()&&a.isBaby()==(tag!=null)&&p.isBaby()&&partner.ready(remaining)&&pup.ready(remaining)
                    &&(tag==null?course.together(a.position(),p.position()):
                    !a.horizontalCollision&&!p.horizontalCollision&&tag.together(a.position(),p.position()));
        }

        boolean clear(long now) {
            if(now<nextCheck) return true;
            nextCheck=now+(tag==null?4:8);
            return course.clear(partner.otter,pup.otter,tag);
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
        boolean clear(RiverOtter a,RiverOtter p,RiverOtterTag tag) {
            var level=a.level();
            var area=tag==null?strip():tag.pool();
            if(!clear(area,c->level.isLoaded(c)&&level.getBlockState(c).is(Blocks.WATER)
                    &&level.getFluidState(c).isSource()&&level.getBlockState(c.below()).is(Blocks.WATER)
                    &&level.getBlockState(c.above()).isAir())) return false;
            return level.getEntities(a,area,e->e!=p&&e.isAlive()&&!e.isSpectator()
                    &&(e instanceof RiverOtter||e.getBbWidth()>=.5F)).isEmpty();
        }

        /** Check the entire strip, including the outer shoulder, the coast and a clear exit for air. */
        boolean clear(Predicate<BlockPos> water) {
            return clear(strip(),water);
        }
        boolean clear(AABB area,Predicate<BlockPos> water) {
            int y=Mth.floor(adult.y);
            for(var cell:BlockPos.betweenClosed(Mth.floor(area.minX),y,Mth.floor(area.minZ),
                    Mth.floor(area.maxX),y,Mth.floor(area.maxZ))) if(!water.test(cell)) return false;
            return true;
        }
    }
}
