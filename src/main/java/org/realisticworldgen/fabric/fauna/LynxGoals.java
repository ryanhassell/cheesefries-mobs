package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StalkGoal;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

import java.util.EnumSet;

/** MORE FAUNA MF-B5 (lynx.md 5, 6). THE LYNX'S GOALS: the ambush hunt, and the rules it is made of (all pure, so the tests hold
 *  each one with a revert proof).
 *
 *  <p>{@link Hunt} wraps the shared {@link StalkGoal} (the sable's way, {@code SableGoals.Hunt}) and adds four things; {@code StalkGoal}
 *  is not edited. (1) THE GATE: only while hungry and not sated ({@link #sated}). (2) THE COVER: a spot picked through
 *  {@link LooseSpots#nearby} with the {@link LooseSpots#LURK} claim (capacity 1, so twelve lynx never lie in one clump of fern), a
 *  slow walk there, and a wait lying flat ({@link Hunt.Phase#WAIT}, 400 to 1200 ticks, at most {@link #SPOTS_PER_HUNT} spots a hunt).
 *  (3) THE SHORT RUSH: a rush that has run {@link #RUSH_TICKS} ticks is given up (a lynx gives up fast), which hands
 *  {@code StalkGoal} its own cooling after a lost chase. (4) THE MEAL: eaten where it fell; the dropped raw rabbit is taken, the hide
 *  and everything else are left ({@link #eaten}). The lynx takes that drop during the killing hit. */
public final class LynxGoals {
    private LynxGoals() {}

    // ---------------------------------------------------------------- the numbers

    /** No new hunt for this long after a kill: a day after a rabbit or a hare, half a day after a squirrel. The clock starts on a
     *  KILL, never on a start (a missed rush costs only {@code StalkGoal}'s own cooling). */
    public static final long SATED_RABBIT=24000,SATED_SQUIRREL=12000;
    /** A rush is given up after this many ticks (StalkGoal's own cap is 160). */
    public static final int RUSH_TICKS=60;
    /** How far it looks for prey from cover, and how fast it creeps and rushes. */
    public static final int REACH=16;
    public static final double CREEP=.85,RUSH_SPEED=1.25,WALK_TO_COVER=.6;
    /** The wait in one cover spot, in ticks; at most this many spots in a hunt. */
    public static final int WAIT_LOW=400,WAIT_HIGH=1200,SPOTS_PER_HUNT=3;
    /** How far a cover spot is looked for, and how far above or below. */
    public static final int COVER_RADIUS=12,COVER_DY=2;
    /** After a hunt that found nothing it roams for this long before it tries again. */
    public static final int HUNT_REST=2400;
    /** A hiss when hurt: held at least this many ticks, then it runs. */
    public static final int HISS_TICKS=12;
    /** A squirrel higher than this over the lynx is up a tree: not prey. */
    public static final double CLIMBING_DY=1.5;

    // ---------------------------------------------------------------- the pure rules

    /** Whether a lynx that killed at {@code lastKill} (game time; negative: never) is still sated at {@code now}. */
    public static boolean sated(long now,long lastKill,boolean squirrel) {
        if(lastKill<0) return false;
        return now-lastKill<(squirrel?SATED_SQUIRREL:SATED_RABBIT);
    }
    /** A squirrel is prey only on the ground; a climbing one (its feet off the ground, or well over the lynx) is let go. */
    public static boolean squirrelOnGround(boolean onGround,double heightOverLynx) {
        return onGround&&heightOverLynx<CLIMBING_DY;
    }
    /** Whether a hare can be seen at {@code distance}: read through {@link CoatCamo.Wearer}, so the lynx knows nothing of the hare's
     *  class. A still hare in a coat that matches the ground is not targeted beyond {@link CoatCamo#spotRange}. */
    public static boolean hareSeen(CoatCamo.Wearer hare,boolean onSnow,boolean moving,double distance) {
        Coat coat=hare.coat();
        return distance<=CoatCamo.spotRange(coat,onSnow,moving);
    }
    /** What the lynx eats of a kill: the raw rabbit. The hide, the foot and anything else lie where they fell. */
    public static boolean eaten(net.minecraft.world.item.Item item) {return item==Items.RABBIT;}
    /** The rush ends at {@link #RUSH_TICKS}. */
    public static boolean rushOver(int rushTicks) {return rushTicks>=RUSH_TICKS;}

    /** A cover cell: a log or leaves beside it, a step up of a block or more beside it, or a fern, tall grass or berry bush on it. */
    public static boolean coverRule(boolean logOrLeavesBeside,boolean stepUpBeside,boolean plantOn) {
        return logOrLeavesBeside||stepUpBeside||plantOn;
    }
    /** The cover rule read off the world, for a standable cell ({@code feet} has air at it and ground under it). */
    public static boolean isCover(LevelReader level,BlockPos feet) {
        var here=level.getBlockState(feet);
        boolean plant=here.is(Blocks.FERN)||here.is(Blocks.LARGE_FERN)||here.is(Blocks.TALL_GRASS)||here.is(Blocks.SHORT_GRASS)
                ||here.is(Blocks.SWEET_BERRY_BUSH);
        boolean bark=false,step=false;
        for(var way:Direction.Plane.HORIZONTAL) {
            var side=feet.relative(way);
            var state=level.getBlockState(side);
            if(state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)||level.getBlockState(side.above()).is(BlockTags.LEAVES)) bark=true;
            if(!state.getCollisionShape(level,side).isEmpty()&&!level.getBlockState(side.above()).getCollisionShape(level,side.above()).isEmpty()) step=true;
        }
        return coverRule(bark,step,plant);
    }
    /** Whether the cell can be lain in at all: ground under it and room over it. */
    public static boolean standable(LevelReader level,BlockPos feet) {
        return level.getBlockState(feet.below()).isSolid()&&level.getFluidState(feet).isEmpty()
                &&level.getBlockState(feet).getCollisionShape(level,feet).isEmpty()
                &&level.getBlockState(feet.above()).getCollisionShape(level,feet.above()).isEmpty();
    }

    /** MF-B5: a nearby kitten clears the ambush lane on its own side before falling back.
     *  Yaw zero faces +Z. Use the mother's body, not the direction of a passing glance. */
    static Vec3 kittenStep(Vec3 from,Vec3 adult,float yaw) {
        if(from.distanceToSqr(adult)>64||Math.abs(from.y-adult.y)>1) return null;
        double angle=Math.toRadians(yaw),sin=Math.sin(angle),cos=Math.cos(angle);
        double dx=from.x-adult.x,dz=from.z-adult.z;
        double behind=dx*sin-dz*cos,side=dx*cos+dz*sin;
        if(behind>=3) return null;
        if(behind<1&&Math.abs(side)<1.25) {
            double across=Math.copySign(.65,side);
            return from.add(across*cos,0,across*sin);
        }
        return from.add(.65*sin,0,-.65*cos);
    }

    /** Only the swept footprint of this short step. Leave a margin for turning and coasting. */
    static boolean clearStep(LevelReader level,Vec3 from,Vec3 to,float width) {
        double pad=width*.5+.25;
        var low=BlockPos.containing(Math.min(from.x,to.x)-pad,from.y,Math.min(from.z,to.z)-pad);
        var high=BlockPos.containing(Math.max(from.x,to.x)+pad,from.y,Math.max(from.z,to.z)+pad);
        if(!level.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var feet=level.getBlockState(p);
            if(!feet.isAir()&&!feet.is(Blocks.FERN)&&!feet.is(Blocks.SHORT_GRASS)) return false;
            var ground=level.getBlockState(p.below());
            if(!ground.is(Blocks.GRASS_BLOCK)&&!ground.is(Blocks.PODZOL)&&!ground.is(Blocks.DIRT)
                    &&!ground.is(Blocks.COARSE_DIRT)&&!ground.is(Blocks.ROOTED_DIRT)&&!ground.is(Blocks.MOSS_BLOCK)
                    &&!ground.is(Blocks.STONE)&&!ground.is(Blocks.SNOW_BLOCK)) return false;
        }
        return true;
    }

    /** Whether the entity is, right now, wild prey this lynx may take (the card's one filter): a rabbit, a squirrel on the ground or
     *  a snowshoe hare it can still see. Every target is wild ({@link WildPrey#ok}) and not a kept animal. */
    public static boolean isPrey(Lynx lynx,LivingEntity e) {
        if(e==lynx||!e.isAlive()||!WildPrey.ok(e)||FoodWeb.kept(e)) return false;
        String id=FoodWeb.id(e);
        double d=e.distanceTo(lynx);
        if(FoodWeb.takesVanilla(FoodWeb.LYNX,id)) return true;
        if(!FoodWeb.eats(FoodWeb.LYNX,id)||!FoodWeb.allows(lynx,e)) return false;
        if(FoodWeb.SQUIRREL.equals(id)) return squirrelOnGround(e.onGround(),e.getY()-lynx.getY());
        if(e instanceof CoatCamo.Wearer hare) return hareSeen(hare,onSnow(e),e.getDeltaMovement().horizontalDistanceSqr()>.0025,d);
        return true;
    }
    private static boolean onSnow(LivingEntity e) {
        var at=e.blockPosition();
        return e.level().getBlockState(at).is(BlockTags.SNOW)||e.level().getBlockState(at.below()).is(BlockTags.SNOW);
    }

    // ---------------------------------------------------------------- the hunt

    /** THE AMBUSH. Walks to a claimed cover spot, lies flat there while it looks for prey (one box every 40 ticks, {@code StalkGoal}'s
     *  own), and hands over to the shared stalk, rush and meal when something is in reach. */
    public static final class Hunt extends Goal {
        public enum Phase {TO_COVER,WAIT,CHASE}
        private final Lynx lynx;
        private final StalkGoal stalk;
        private Phase phase=Phase.TO_COVER;
        private BlockPos cover;
        private Spots.Approach approach;
        private boolean over=true,ate;
        private int waitLeft,spots,rush;
        private long retryAt;

        public Hunt(Lynx lynx) {
            this.lynx=lynx;
            this.stalk=new StalkGoal(lynx,lynx.mind(),e->isPrey(lynx,e),REACH,CREEP,RUSH_SPEED);
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        public Phase phase() {return phase;}
        /** The cover spot it is walking to or lying in (null between spots). */
        public BlockPos cover() {return cover;}
        public StalkGoal stalk() {return stalk;}
        /** Whether the hunt is on (between {@code start} and {@code stop}). */
        public boolean running() {return !over;}
        public boolean stalking() {return !over&&phase==Phase.CHASE&&stalk.stage()==StalkGoal.Stage.STALK;}
        public boolean waiting() {return !over&&phase==Phase.WAIT;}

        private boolean ready() {
            return lynx.isAlive()&&!lynx.isBaby()&&!lynx.alarmed()&&!lynx.hissing();
        }
        @Override public boolean canUse() {
            if(lynx.level().isClientSide()||!ready()||lynx.level().getGameTime()<retryAt) return false;
            if(sated(lynx.level().getGameTime(),lynx.lastKill(),lynx.lastKillSquirrel())) return false;
            return lynx.mind().wants(Mind.Need.HUNGER);
        }
        @Override public boolean canContinueToUse() {
            if(over||!ready()) return false;
            return phase!=Phase.CHASE||stalk.canContinueToUse();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            over=false;ate=false;spots=0;rush=0;phase=Phase.TO_COVER;cover=null;approach=null;
            nextSpot();
        }
        @Override public void stop() {
            if(over) return;
            over=true;
            if(phase==Phase.CHASE) stalk.stop();
            leaveCover();
            lynx.getNavigation().stop();
            lynx.setDoing(MobBehaviour.Doing.IDLE);
            if(!ate) retryAt=lynx.level().getGameTime()+HUNT_REST;
        }

        private void leaveCover() {
            if(cover!=null) Spots.Claims.of(lynx.level()).release(cover,LooseSpots.LURK,lynx.getUUID());
            cover=null;approach=null;
            lynx.crouch(false);
        }
        private boolean keepCover() {
            var level=lynx.level();
            return cover!=null&&level.hasChunksAt(cover.offset(-1,-1,-1),cover.offset(1,1,1))
                    &&standable(level,cover)&&isCover(level,cover)
                    &&Spots.Claims.of(level).refresh(cover,LooseSpots.LURK,lynx.getUUID(),level.getGameTime());
        }
        private void nextSpot() {
            var level=lynx.level();
            leaveCover();
            if(spots++>=SPOTS_PER_HUNT) {stop();return;}
            var env=new Spots.LevelEnv(level);
            var pick=LooseSpots.nearby(env,Spots.Claims.of(level),LooseSpots.LURK,LooseSpots.LURK_CAPACITY,lynx.getUUID(),
                    lynx.blockPosition(),COVER_RADIUS,COVER_DY,lynx.getRandom(),c->standable(level,c)&&isCover(level,c),level.getGameTime());
            if(pick==null) {stop();return;}
            cover=pick;phase=Phase.TO_COVER;
            approach=Spots.approach(lynx,Spots.jitter(env,pick,lynx.getRandom(),LooseSpots.POINT_R),WALK_TO_COVER);
        }

        @Override public void tick() {
            if(over) return;
            if(!ready()||phase!=Phase.CHASE&&lynx.tickCount%20==0&&!keepCover()) {stop();return;}
            switch(phase) {
                case TO_COVER->{
                    if(approach==null) {nextSpot();return;}
                    if(stalk.canUse()) {chase();return;}
                    var state=approach.tick();
                    if(state==Spots.State.ARRIVED) {
                        if(!keepCover()) {stop();return;}
                        phase=Phase.WAIT;waitLeft=WAIT_LOW+lynx.getRandom().nextInt(WAIT_HIGH-WAIT_LOW+1);
                        lynx.getNavigation().stop();lynx.crouch(true);
                    } else if(state==Spots.State.GAVE_UP) nextSpot();
                }
                case WAIT->{
                    if(!cover.closerToCenterThan(lynx.position(),1.5)) {stop();return;}
                    lynx.getNavigation().stop();
                    if(stalk.canUse()) {chase();return;}
                    if(--waitLeft<=0) nextSpot();
                }
                case CHASE->{
                    stalk.tick();
                    var stage=stalk.stage();
                    if(stage==StalkGoal.Stage.RUSH) {
                        if(rushOver(++rush)) {stop();return;}
                    } else if(stage==StalkGoal.Stage.EAT) {
                        if(!ate) {ate=true;lynx.killed(stalk.quarry());}
                    }
                }
            }
        }
        private void chase() {
            leaveCover();
            phase=Phase.CHASE;rush=0;
            stalk.start();
        }
    }
}
