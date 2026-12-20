package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** A lone wild fish tucks under a passing whale shark, then slips out on the same side. */
final class WhaleSharkShelter extends Goal {
    static final int APPROACH=64,RIDE=84,LEAVE=40;
    private static final double LIMIT=.105;
    private final Pair pair;
    private final int side;
    private int ticks,ride;
    private boolean started,done;

    interface Pair {
        GoalSelector goals();
        boolean safe(boolean started);
        Vec3 shark();
        float heading();
        Vec3 drift();
        Vec3 center();
        boolean clear(Vec3 to);
        void begin();
        void swim(Vec3 desired);
    }

    private static final class Visit implements Pair {
        private final WhaleShark shark;
        private final TropicalFish fish;
        private final int start,joined;
        private int schoolCheck;
        Visit(WhaleShark shark,TropicalFish fish) {
            this.shark=shark;
            this.fish=fish;
            start=shark.tickCount;
            joined=fish.tickCount;
        }
        @Override public GoalSelector goals() {return fish.getGoalSelector();}
        @Override public Vec3 shark() {return shark.position();}
        @Override public float heading() {return shark.yBodyRot;}
        @Override public Vec3 drift() {return shark.getDeltaMovement().multiply(1,0,1);}
        @Override public Vec3 center() {return fish.getBoundingBox().getCenter();}
        @Override public boolean safe(boolean started) {
            int elapsed=shark.tickCount-start;
            if(!inStep(elapsed,fish.tickCount-joined,started)||!started&&MantaCleaningStation.busy(fish)
                    ||shark.level()!=fish.level()||!shark.cruising()||!MantaCleaningStation.available(fish)
                    ||fish.getTarget()!=null||fish.horizontalCollision||fish.verticalCollision) return false;
            // Leave room for vanilla shoaling before a leader has even been picked.
            if(elapsed>=schoolCheck) {
                if(!fish.level().getEntitiesOfClass(TropicalFish.class,fish.getBoundingBox().inflate(5),
                        other->other!=fish&&other.isAlive()).isEmpty()) return false;
                schoolCheck=elapsed+10;
            }
            return true;
        }
        @Override public boolean clear(Vec3 to) {
            double r=fish.getBbWidth()*.5+.11,h=fish.getBbHeight()*.5+.11;
            // Include momentum through the next turn as well as the target.
            var lane=new AABB(center(),to).expandTowards(fish.getDeltaMovement().scale(2)).inflate(r,h,r);
            return MantaCleaningStation.open(fish.level(),lane);
        }
        @Override public void begin() {fish.getNavigation().stop();}
        @Override public void swim(Vec3 desired) {
            float yaw=(float)(Mth.atan2(desired.z,desired.x)*Mth.RAD_TO_DEG)-90;
            fish.setYRot(Mth.approachDegrees(fish.getYRot(),yaw,14));
            fish.yBodyRot=fish.yHeadRot=fish.getYRot();
            fish.setDeltaMovement(steer(fish.getDeltaMovement(),desired,yaw-fish.getYRot()));
        }
    }

    static WhaleSharkShelter invite(WhaleShark shark) {
        var from=shark.position();
        TropicalFish best=null;
        double nearest=3.4*3.4;
        for(var fish:shark.level().getEntitiesOfClass(TropicalFish.class,shark.getBoundingBox().inflate(2.6,2.2,2.6))) {
            var delta=fish.getBoundingBox().getCenter().subtract(from);
            if(delta.lengthSqr()>=nearest||!entry(delta,shark.yBodyRot)||!MantaCleaningStation.rested(fish)
                    ||!MantaCleaningStation.available(fish)||MantaCleaningStation.busy(fish)) continue;
            nearest=delta.lengthSqr();
            best=fish;
        }
        if(best==null) return null;
        var goal=new WhaleSharkShelter(new Visit(shark,best));
        if(!goal.canUse()) return null;
        MantaCleaningStation.reserve(best);
        goal.attach();
        return goal;
    }

    WhaleSharkShelter(Pair pair) {
        this.pair=pair;
        side=across(pair.center().subtract(pair.shark()),pair.heading())>0?1:-1;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    void attach() {pair.goals().addGoal(3,this);}
    void detach() {done=true;pair.goals().removeGoal(this);}

    static double across(Vec3 delta,float yaw) {
        var f=Vec3.directionFromRotation(0,yaw);
        return delta.x*f.z-delta.z*f.x;
    }

    static boolean entry(Vec3 delta,float yaw) {
        double out=Math.abs(across(delta,yaw));
        double ahead=delta.dot(Vec3.directionFromRotation(0,yaw));
        return out>=.9&&out<=2.65&&ahead>=-1.25&&ahead<=1.4&&delta.y<=-.78&&delta.y>=-2;
    }

    static Vec3 aim(Vec3 shark,float yaw,int side,int ride) {
        var f=Vec3.directionFromRotation(0,yaw);
        var right=new Vec3(f.z,0,-f.x);
        double phase=Math.clamp(ride/(double)RIDE,0,1);
        double curve=.5-.5*Math.cos(phase*2*Math.PI);
        double outward=ride>RIDE?2.65:.57-.24*curve;
        return shark.add(right.scale(side*outward)).add(f.scale(-.84+.48*phase))
                .add(0,ride>RIDE?-1.03:-.84+.07*curve,0);
    }

    static Vec3 steer(Vec3 velocity,Vec3 desired,float turn) {
        double drive=.5+.5*Math.cos(Math.toRadians(turn));
        return velocity.lerp(desired.scale(drive),.34);
    }

    static boolean inStep(int elapsed,int fishTicks,boolean started) {
        return elapsed<=(started?APPROACH+RIDE+LEAVE+4:4)&&Math.abs(elapsed-fishTicks)<=3;
    }

    boolean valid() {
        if(done||!pair.safe(started)) return false;
        var delta=pair.center().subtract(pair.shark());
        return delta.y<=-.64&&delta.y>=-2.35&&delta.lengthSqr()<=16&&across(delta,pair.heading())*side>0;
    }

    private Vec3 target() {return aim(pair.shark(),pair.heading(),side,ride);}
    @Override public boolean canUse() {return !started&&valid()&&pair.clear(target());}
    @Override public boolean canContinueToUse() {return valid();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {started=true;pair.begin();}
    @Override public void stop() {done=true;}
    @Override public void tick() {
        // Only the host removes this goal, outside the fish's goal selector iteration.
        if(!valid()) {done=true;return;}
        var to=target();
        var offset=to.subtract(pair.center());
        double distance=offset.length();
        if(!pair.clear(to)||(ride==0&&ticks>=APPROACH)
                ||(ride>RIDE&&(ride>=RIDE+LEAVE||distance<.22))
                ||(ride>0&&ride<=RIDE&&distance>.56)) {done=true;return;}
        // Match the moving shelter and correct a little each tick against water drag.
        var desired=pair.drift().scale(1.32).add(offset.scale(.24));
        pair.swim(desired.scale(Math.min(1,LIMIT/Math.max(.001,desired.length()))));
        if(ride>0||distance<.24) ride++;
        ticks++;
    }
}
