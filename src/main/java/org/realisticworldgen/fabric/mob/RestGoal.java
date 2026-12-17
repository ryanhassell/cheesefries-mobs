package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** LYING UP FOR A SPELL, IN A BED THE ANIMAL KEEPS.
 *
 *  Every large animal spends a third of its day or more lying down, and an animal that never does reads as a machine
 *  walking between jobs. A bear beds down in the heat of the day and for part of the night, usually under cover at the
 *  foot of a tree, and comes back to the same beds; a walrus hauled out does little else. This is that: the animal walks
 *  to its bed -- kept through {@link MobBehaviour.Keeps} and chosen under cover where there is any -- lies down, and stays
 *  down for as long as the animal says, holding MOVE, LOOK and JUMP so nothing lesser can stir it. It gets up when it is
 *  disturbed (hurt, or whatever the animal counts as a disturbance) and when its time is up, and then will not lie down
 *  again for a while.
 *
 *  <h2>Cheap</h2>
 *  A bed is looked for only when there is none within reach, as a small square of heightmap reads for a spot with a roof
 *  of leaves over it. Lying down costs one counter a tick. */
public final class RestGoal extends Goal {
    /** How far a bed may be to walk back to, and how far to look for a new one under cover. */
    public static final int KEEP=24,LOOK=8;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps bed;
    private final double speed;
    private final BooleanSupplier wants,disturbed;
    private final java.util.function.IntSupplier length;
    private final int rest;
    private BlockPos at;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a jittered point of the bed (null when it is already there). */
    private Spots.Approach approach;
    private boolean down;
    private int timer,spell,walking;
    private long last=Long.MIN_VALUE/2;
    /** A countdown between looks, never {@code tickCount % n}: the goal selector only asks canUse on every other
     *  tick, on a parity fixed by the entity id, so a modulo of an even number never came round for half the animals
     *  in a world -- measured: every odd-numbered bear never lay down. */
    private int look;

    /** @param bed where it keeps its bed, or null to lie down wherever it is
     *  @param length how long this spell lasts, asked as it lies down
     *  @param rest ticks between spells, from the end of the last one */
    public RestGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps bed,double speed,
                    BooleanSupplier wants,BooleanSupplier disturbed,java.util.function.IntSupplier length,int rest) {
        this.mob=mob;this.busy=busy;this.bed=bed;this.speed=speed;this.wants=wants;this.disturbed=disturbed;
        this.length=length;this.rest=rest;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    /** Whether it is lying down now, rather than walking to its bed. */
    public boolean lying() {return down;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(mob.tickCount-last<rest) return false;
        if(--look>0) return false;
        look=5;
        if(!wants.getAsBoolean()||disturbed.getAsBoolean()) return false;
        at=choose();
        return at!=null;
    }
    @Override public boolean canContinueToUse() {
        return at!=null&&!disturbed.getAsBoolean()&&(down?timer<spell:walking<300)&&mob.getLastHurtByMob()==null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        down=false;timer=0;walking=0;spell=Math.max(40,length.getAsInt());
        approach=mob.blockPosition().closerThan(at,1.5)?null:Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(mob.level()),at,mob.getRandom(),LooseSpots.POINT_R),speed);
    }
    @Override public void stop() {
        if(at!=null) Spots.Claims.of(mob.level()).release(at,LooseSpots.BED,mob.getUUID());
        last=mob.tickCount;down=false;at=null;approach=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(at==null) return;
        if(!down) {
            var walk=approach==null?Spots.State.ARRIVED:approach.tick();
            if(walk!=Spots.State.MOVING||walking>200&&mob.getNavigation().isDone()) {
                down=true;
                mob.getNavigation().stop();
            } else {
                walking++;
                return;
            }
        }
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(at,LooseSpots.BED,mob.getUUID(),mob.level().getGameTime());
        busy.setDoing(MobBehaviour.Doing.REST);
        busy.setDoingPhase(timer/(float)spell);
        timer++;
    }

    /** The bed: the kept one if it is near (an AREA of two and a half blocks round it: a free cell, so two bears that share a
     *  favourite tree lie side by side), else a covered spot close by (a random-phase grid, softmax over the distance, one animal to
     *  a bed), else right here. */
    private BlockPos choose() {
        var level=mob.level();
        var here=mob.blockPosition();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        if(bed!=null) {
            var kept=bed.kept();
            if(kept!=null&&kept.closerThan(here,KEEP)&&standable(kept)) {
                var again=LooseSpots.inArea(claims,LooseSpots.BED,LooseSpots.BED_CAPACITY,mob.getUUID(),kept,2.5,mob.getRandom(),this::standable,now);
                if(again!=null) return again;
            }
        }
        BlockPos best=LooseSpots.bed(here,LOOK,mob.getRandom(),col->{
            int x=col.getX(),z=col.getZ();
            int ground=Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            int roof=Heights.free(level,Heightmap.Types.MOTION_BLOCKING,x,z);
            if(roof<ground+3||Math.abs(ground-here.getY())>2) return null;
            var pos=new BlockPos(x,ground,z);
            return standable(pos)?pos:null;
        },claims,mob.getUUID(),now);
        if(best==null) best=standable(here)?here:null;
        if(best!=null&&bed!=null) bed.keep(best);
        return best;
    }
    private boolean standable(BlockPos pos) {
        var level=mob.level();
        return level.getBlockState(pos.below()).isSolid()&&level.getFluidState(pos).isEmpty()
                &&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()
                &&level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty();
    }
}
