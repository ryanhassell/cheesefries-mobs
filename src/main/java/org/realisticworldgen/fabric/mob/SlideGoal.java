package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.GreyMudBlock;
import org.realisticworldgen.fabric.WorldgenContent;

import java.util.EnumSet;

/** R365, R302. An otter remembers a bank and slides down it repeatedly for play.
 *  The slide follows existing soil and leaves the bank and plants intact. */
public final class SlideGoal extends Goal {
    /** Navigation range for a remembered bank and interval between fresh searches. */
    public static final int RANGE=14,THINK_EVERY=140;
    /** How often it feels like a slide, in ticks: often, because R365 says again and again, and an otter that slid
     *  once an hour would not read as an animal that does this for fun. */
    public static final int WANT_EVERY=420;
    /** The bank: how far it drops and how far that drop is spread over. Steeper than this and an otter falls; shallower
     *  and it is a beach. */
    public static final int DROP_LEAST=1,DROP_MOST=5,RUN_MOST=7;
    /** How many times it goes down in one session, and how long one run down takes. */
    public static final int RUNS=3,RUN_TICKS=26;
    /** The push down the chute, in blocks a tick. */
    public static final double SHOVE=.36;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private OtterSlide lane;
    private Path path;
    private long lastTick;
    private int think,since,run,timer;
    private final OtterBank.Approach walk=new OtterBank.Approach();
    /** OTTER-SWIM 2.3. An animal's own say on whether it feels like a slide now, and the least gap between two sessions in
     *  ticks. Both off by default (every other user of this goal is unchanged). */
    private java.util.function.BooleanSupplier gate;
    private int gap;
    private long lastEnd=Long.MIN_VALUE/2;
    public SlideGoal gated(java.util.function.BooleanSupplier gate,int gapTicks) {this.gate=gate;this.gap=gapTicks;return this;}
    /** Pure: whether the least gap since the last session has passed. */
    public static boolean gapPassed(long now,long lastEnd,int gap) {return now-lastEnd>=gap;}

    public SlideGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    private boolean free() {
        return OtterBank.free(mob)&&!mob.isNoAi()&&!mob.isOnFire()&&mob.hurtTime==0
                &&mob.getBbWidth()<=.83F&&!LandStock.stocked(mob)
                &&(gate==null||gate.getAsBoolean());
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!gapPassed(mob.tickCount,lastEnd,gap)||!free())return false;
        if(since<WANT_EVERY)since++;
        if(since<WANT_EVERY||!mob.getNavigation().isDone()||--think>0)return false;
        think=THINK_EVERY;
        var top=keeps.kept();
        lane=top!=null&&top.closerThan(mob.blockPosition(),RANGE)
                ?OtterSlide.find(mob.level(),top):null;
        if(lane==null)lane=find();
        if(lane==null)return false;
        keeps.keep(lane.top());
        return true;
    }

    @Override public boolean canContinueToUse() {
        return lane!=null&&lane.top().equals(keeps.kept())&&run<RUNS&&free()
                &&mob.level().getGameTime()-lastTick<=1;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        run=timer=0;
        lastTick=mob.level().getGameTime();
        walk.begin(mob.tickCount);
    }

    private void releasePath() {
        if(path!=null&&mob.getNavigation().getPath()==path)mob.getNavigation().stop();
        path=null;
    }

    @Override public void stop() {
        if(lane==null)return;
        lastEnd=mob.tickCount;
        since=run=timer=0;
        lane=null;
        releasePath();
        if(busy.doing()==MobBehaviour.Doing.SLIDE) {
            busy.setDoing(MobBehaviour.Doing.IDLE);
            busy.setDoingPhase(0);
        }
    }

    static boolean pathLoaded(LevelReader level,BlockPos at) {
        int pad=RANGE+8;
        return level.hasChunksAt(at.offset(-pad,0,-pad),at.offset(pad,0,pad));
    }

    /** Return under the otter's own power. Keep pathfinding's padded region in loaded chunks. */
    private void approach(ServerLevel level) {
        var at=mob.blockPosition();
        var top=lane.top();
        if(walk.expired(mob.tickCount)||!at.closerThan(top,RANGE+1)) {stop();return;}
        if(mob.onGround()&&at.getX()==top.getX()&&at.getZ()==top.getZ()
                &&Math.abs(mob.getY()-top.getY()-1)<=.14) {
            releasePath();
            if(!lane.intact(level)) {stop();return;}
            // Navigation finishes anywhere in the block. Centre on the checked strip before pushing off.
            var offset=Vec3.atBottomCenterOf(top.above()).subtract(mob.position());
            mob.setDeltaMovement(offset.x*.32,0,offset.z*.32);
            return;
        }
        var nav=mob.getNavigation();
        if(!nav.isDone()||!walk.tryPath(mob.tickCount))return;
        if(!pathLoaded(level,at)||!lane.intact(level)) {stop();return;}
        var route=nav.createPath(top.above(),0,RANGE);
        if(route==null||!route.canReach()||!nav.moveTo(route,speed)) {stop();return;}
        path=nav.getPath();
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        var level=(ServerLevel)mob.level();
        lastTick=level.getGameTime();
        var nav=mob.getNavigation();
        if((!nav.isDone()&&nav.getPath()!=path)||!level.hasChunkAt(lane.top())) {stop();return;}
        if(timer>0&&mob.isInWater()) {
            busy.setDoing(MobBehaviour.Doing.IDLE);
            busy.setDoingPhase(0);
            timer=0;
            if(++run==RUNS) {stop();return;}
            walk.begin(mob.tickCount);
            return;
        }
        if(timer==0&&(!mob.onGround()||mob.isInWater()||!lane.aligned(mob.position()))) {
            approach(level);
            return;
        }
        if(timer>=RUN_TICKS||mob.horizontalCollision||!lane.intact(level)) {stop();return;}
        var glide=lane.glide(mob.position(),mob.getDeltaMovement(),mob.getBbWidth());
        if(glide==null) {stop();return;}
        if(timer==0) {
            releasePath();
            float yaw=lane.way().toYRot();
            mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
            level.playSound(null,lane.top(),org.realisticworldgen.fabric.AtmosphereContent.voice("river_otter","slide"),
                    SoundSource.NEUTRAL,.9F,.95F+mob.getRandom().nextFloat()*.1F);
        }
        busy.setDoing(MobBehaviour.Doing.SLIDE);
        busy.setDoingPhase(++timer/(float)RUN_TICKS);
        mob.setDeltaMovement(glide);
    }

    public static boolean wearable(BlockState state) {
        // #substrate_overworld and not #dirt: on 26.3 a grass bank is not dirt, and a grass bank is where an otter slides.
        return state.is(net.minecraft.tags.BlockTags.SUBSTRATE_OVERWORLD)||state.is(Blocks.MUD)
                ||state.is(Blocks.CLAY)||state.is(net.minecraft.tags.BlockTags.SAND)
                ||state.is(WorldgenContent.CHURNED_EARTH)||state.getBlock() instanceof GreyMudBlock;
    }

    /** Try nearby terraces on the existing think interval. No terrain search during the run. */
    private OtterSlide find() {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=RUN_MOST;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
                cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz);
                if(!level.hasChunkAt(cursor))continue;
                for(int dy=DROP_MOST;dy>=-1;dy--) {
                    cursor.setY(from.getY()+dy);
                    if(level.getBlockState(cursor).isAir())continue;
                    var found=OtterSlide.find(level,cursor.immutable());
                    if(found!=null)return found;
                }
            }
        }
        return null;
    }
}
