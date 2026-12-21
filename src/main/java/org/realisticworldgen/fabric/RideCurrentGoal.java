package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** RL-34. A surface glide, then a run back along a reachable shore. Each adult wins its own MOVE slot. */
final class RideCurrentGoal extends Goal {
    static final int COOLDOWN=1200;
    private enum Leg {ENTER,DRIFT,EXIT,RETURN}
    private final RiverOtter otter;
    private Leg leg;
    private Path path;
    private OtterReach.Run run;
    private BlockPos launch,bank,target;
    private Vec3 start;
    private int left,elapsed,limit;
    private long next,available,last;

    RideCurrentGoal(RiverOtter otter) {
        this.otter=otter;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean willing(float fed,float time,boolean baby,boolean dependent,boolean free,int air) {
        return willing(fed,OtterRhythm.at(time,false),baby,dependent,free,air);
    }

    static boolean willing(float fed,OtterRhythm activity,boolean baby,boolean dependent,boolean free,int air) {
        return fed>RiverOtter.SLIDE_FED&&activity!=OtterRhythm.REST
                &&!baby&&!dependent&&free&&air>=RiverOtter.MAX_AIR/2+80;
    }

    private boolean ready() {
        if(!otter.isAlive()||otter.isNoAi()||otter.isPassenger()||otter.isVehicle()||otter.mayBeLeashed()
                ||otter.isOnFire()||otter.hurtTime>0||otter.getScale()>1.1F||otter.doing()!=Doing.IDLE
                ||!otter.readyToRide()) return false;
        int under=otter.underSince();
        return under<0||otter.tickCount-under+30<otter.diveBudget();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    boolean drifting() {return leg==Leg.DRIFT;}
    boolean busy() {return leg!=null;}

    @Override public boolean canUse() {
        if(!(otter.level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        if(now<available||now<next) return false;
        next=now+40+otter.getRandom().nextInt(41);
        if(!ready()||otter.getDeltaMovement().horizontalDistanceSqr()>.12*.12
                ||Math.abs(otter.getDeltaMovement().y)>.08) return false;
        if(!otter.isInWater()) {
            if(!otter.onGround()) return false;
            bank=otter.blockPosition();
            launch=OtterReach.entry(level,bank,otter.getBbWidth()*.5);
            return launch!=null&&!youngNearby(level);
        }
        // Start where ordinary swimming has already brought us. No idle search for distant river blocks.
        run=OtterReach.plan(otter,12+otter.getRandom().nextInt(5));
        if(run==null) return false;
        launch=otter.blockPosition();
        bank=OtterReach.shore(level,launch);
        return bank!=null&&!youngNearby(level);
    }

    private boolean youngNearby(ServerLevel level) {
        return !level.getEntitiesOfClass(RiverOtter.class,otter.getBoundingBox().inflate(8),
                other->other.isAlive()&&other.isBaby()&&other.distanceToSqr(otter)<=64).isEmpty();
    }

    @Override public void start() {
        left=2+otter.getRandom().nextInt(3);
        last=otter.level().getGameTime();
        otter.getNavigation().stop();
        if(otter.isInWater()) drift();
        else {leg=Leg.ENTER;walk(Leg.ENTER,launch);}
    }

    private void drift() {
        leg=Leg.DRIFT;
        start=otter.position();
        elapsed=0;
        limit=(int)Math.ceil(run.distance()/.03)+25;
        path=null;
        // SwimControl otherwise keeps the previous cruise order even with navigation stopped.
        otter.getMoveControl().setWantedPosition(start.x,start.y,start.z,0);
    }

    @Override public boolean canContinueToUse() {
        return leg!=null&&otter.level().getGameTime()-last<=1&&elapsed<limit&&ready()
                &&(!drifting()||otter.isInWater()&&!otter.horizontalCollision);
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        last=otter.level().getGameTime();
        elapsed++;
        if(drifting()) {floatDown();return;}
        if(otter.getNavigation().getPath()!=path||!otter.level().hasChunkAt(target)) {stop();return;}
        boolean arrived=leg==Leg.ENTER?otter.isInWater()&&otter.blockPosition().equals(target)&&OtterReach.clear(otter.level(),otter.position(),otter.getBbWidth()*.5)
                :otter.onGround()&&otter.position().closerThan(Vec3.atBottomCenterOf(target),.85);
        if(!arrived) {
            if(otter.getNavigation().isDone()) stop();
            return;
        }
        switch(leg) {
            case EXIT -> {
                if(--left==0) {stop();return;}
                walk(Leg.RETURN,bank);
            }
            case RETURN -> walk(Leg.ENTER,launch);
            case ENTER -> {
                if(youngNearby((ServerLevel)otter.level())) {stop();return;}
                run=OtterReach.plan(otter,12+otter.getRandom().nextInt(5));
                if(run==null) {stop();return;}
                otter.getNavigation().stop();
                drift();
                // An invitation only advances the next local check, never a cooldown or another animal's path.
                for(var peer:otter.level().getEntitiesOfClass(RiverOtter.class,otter.getBoundingBox().inflate(8))) {
                    if(peer!=otter&&!peer.isBaby()&&peer.distanceToSqr(otter)<=64&&peer.ride!=null&&!peer.ride.busy())
                        peer.ride.next=Math.min(peer.ride.next,last+12);
                }
            }
        }
    }

    private void floatDown() {
        var point=otter.position();
        var offset=point.subtract(start);
        if(otter.blockPosition().getY()!=launch.getY()||offset.horizontalDistance()>run.distance()+2
                ||otter.getDeltaMovement().horizontalDistanceSqr()>.14*.14) {stop();return;}
        if(offset.dot(run.direction())>=run.distance()) {
            walk(Leg.EXIT,OtterReach.shore(otter.level(),otter.blockPosition()));
            return;
        }
        var u=OtterReach.next(otter,run);
        if(u==null) {stop();return;}
        // RiverOtter opts out of passive fluid pushes. Match the local water speed once, with no swim thrust.
        // Normal swimUnderRoof still resolves collisions, drag and the vertical surface hold.
        float yaw=(float)(Mth.atan2(u.z,u.x)*Mth.RAD_TO_DEG)-90;
        float turn=Mth.approachDegrees(otter.getYRot(),yaw,14);
        otter.setYRot(turn);
        otter.setYHeadRot(turn);
        otter.setYBodyRot(turn);
        otter.setDeltaMovement(u.x,otter.getDeltaMovement().y,u.z);
    }

    private void walk(Leg phase,BlockPos to) {
        if(to==null) {stop();return;}
        var at=otter.blockPosition();
        // PathNavigation#createPath(BlockPos,accuracy,range) pads its region by eight blocks.
        int reach=phase==Leg.RETURN?24:8;
        int pad=reach+8;
        if(!otter.level().hasChunksAt(at.offset(-pad,0,-pad),at.offset(pad,0,pad))) {stop();return;}
        var nav=otter.getNavigation();
        var route=nav.createPath(to,0,reach);
        if(route==null||!route.canReach()||!nav.moveTo(route,phase==Leg.RETURN?1.2:.55)) {stop();return;}
        leg=phase;
        path=nav.getPath();
        target=to;
        elapsed=0;
        limit=phase==Leg.RETURN?220:100;
    }

    @Override public void stop() {
        if(leg==null) return;
        if(path!=null&&otter.getNavigation().getPath()==path) {
            otter.getNavigation().stop();
            otter.getMoveControl().setWantedPosition(otter.getX(),otter.getY(),otter.getZ(),0);
        }
        available=otter.level().getGameTime()+COOLDOWN;
        leg=null;
        path=null;
        run=null;
    }
}
