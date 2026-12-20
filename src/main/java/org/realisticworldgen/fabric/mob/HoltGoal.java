package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.BeaverPond;
import org.realisticworldgen.fabric.OtterHoltBlock;
import org.realisticworldgen.fabric.StreamLife;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R365, R302. THE HOLT: a hole under a bank or a root that a family of otters lives in, and goes back to.
 *
 *  R365's last clause -- "they keep a holt under a bank or a root" -- and the word that matters in it is KEEP. An
 *  otter does not dig; it takes over a hollow the river has already undercut, it uses the same one for years, and it
 *  goes back to it to lie up. So this goal does two things and nothing else: it FINDS one (a place in a bank right at
 *  the waterline with earth over it, and better if a tree's roots are holding that earth up), marking it with an
 *  {@link OtterHoltBlock} so it is a thing in the world that a player can find; and it goes HOME to it, which is the
 *  behaviour that makes a family's stretch of river a place rather than a patch.
 *
 *  Going home is on a supplier the animal owns, so the otter decides when -- it lies up by day and fishes at dusk and
 *  dawn -- and the goal never has to know what time is. */
public final class HoltGoal extends Goal {
    /** How far it will look for a bank to hole up in, and how often it thinks about home. */
    public static final int RANGE=18,THINK_EVERY=120;
    /** How close counts as in, and how long it lies up for once it is. */
    public static final int IN=2,LIE_MOST=1200;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private final BooleanSupplier homing;
    private int think,lain;
    private final OtterBank.Approach walk=new OtterBank.Approach();

    public HoltGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,BooleanSupplier homing) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.homing=homing;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()||!OtterBank.free(mob)||!homing.getAsBoolean()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        var holt=keeps.kept();
        var level=(ServerLevel)mob.level();
        if(holt!=null&&!level.isLoaded(holt)) return false;
        if(holt==null||!(level.getBlockState(holt).getBlock() instanceof OtterHoltBlock)) {
            if(!OtterBank.mayAlter(LandStock.stocked(mob),NaturalSite.griefing(level))) return false;
            var found=find();
            if(found==null) return false;
            if(!level.setBlock(found,StreamLife.OTTER_HOLT.defaultBlockState()
                    .setValue(OtterHoltBlock.FACING,mouth(level,found)),Block.UPDATE_ALL)
                    ||!level.getBlockState(found).is(StreamLife.OTTER_HOLT)) return false;
            keeps.keep(found);
        }
        return true;
    }
    @Override public boolean canContinueToUse() {
        return OtterBank.free(mob)&&homing.getAsBoolean()&&keeps.kept()!=null&&lain<LIE_MOST;
    }
    @Override public void start() {lain=0;walk.begin(mob.tickCount);}
    @Override public void stop() {lain=0;busy.setDoing(MobBehaviour.Doing.IDLE);mob.getNavigation().stop();}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void tick() {
        var holt=keeps.kept();
        // Lodging detaches all leads and riders on entry. A player may have attached one mid-trip.
        if(holt==null||!OtterBank.free(mob)||LandStock.stocked(mob)) {lain=LIE_MOST;return;}
        if(!mob.level().isLoaded(holt)||!mob.level().getBlockState(holt).is(StreamLife.OTTER_HOLT)) {
            lain=LIE_MOST;return;
        }
        if(!mob.blockPosition().closerThan(holt,IN)) {
            busy.setDoing(MobBehaviour.Doing.IDLE);
            if(walk.expired(mob.tickCount)) {lain=LIE_MOST;return;}
            if(mob.getNavigation().isDone()&&walk.tryPath(mob.tickCount))
                mob.getNavigation().moveTo(holt.getX()+.5,holt.getY(),holt.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.DEN);
        // R365, from play: "the river otters should do the same beehive like behavior". At the mouth it GOES IN -- out
        // of the world, kept by the holt itself ({@link Lodging}) until its hours come round -- instead of lying down
        // outside the hole, which read as an animal loitering by a wall. A holt that is full, or one whose block
        // entity has not been made yet, leaves it lying up outside exactly as before.
        if(mob.level().getBlockEntity(holt) instanceof HomeGoal.Housing house&&house.room()&&house.take(mob)) return;
        lain++;
    }

    /** Which way the hole looks: out over the water. */
    private static Direction mouth(LevelReader level,BlockPos at) {
        for(var way:Direction.Plane.HORIZONTAL) {
            if(!level.hasChunkAt(at.relative(way))||!level.hasChunkAt(at.relative(way.getOpposite()))) continue;
            if(!level.getFluidState(at.relative(way)).is(FluidTags.WATER)) continue;
            if(!level.getBlockState(at.relative(way.getOpposite())).isSolid()) continue;
            return way;
        }
        return Direction.NORTH;
    }

    /** A bank worth holing up in: soil at the waterline with more soil over it and water in front of it, and by
     *  preference with a tree standing on top -- R365's "under a bank OR A ROOT" -- which is looked for first and
     *  settled for second. */
    private BlockPos find() {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos fallback=null;
        for(int r=1;r<=RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                if(!level.isLoaded(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
                for(int dy=-2;dy<=2;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    var at=cursor.immutable();
                    if(!BeaverPond.naturalFloor(level.getBlockState(at))) continue;
                    if(!level.getBlockState(at.above()).isSolid()) continue;   // earth over the hole
                    boolean water=false;
                    for(var way:Direction.Plane.HORIZONTAL)
                        if(level.isLoaded(at.relative(way))&&level.getFluidState(at.relative(way)).is(FluidTags.WATER)) {water=true;break;}
                    if(!water) continue;
                    // A root over it: a tree standing on the bank, which is the holt R365 names first.
                    for(int up=1;up<=3;up++) if(level.getBlockState(at.above(up)).is(BlockTags.LOGS)) return at;
                    if(fallback==null) fallback=at;
                }
            }
        }
        return fallback;
    }
}
