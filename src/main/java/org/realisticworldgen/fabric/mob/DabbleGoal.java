package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** MORE FAUNA MF-B4. DABBLE: feel, douse, eat. The raccoon's water habit, on one claimed bank lip.
 *
 *  <ul>
 *  <li>THE LIP ({@link #lip}): a standable cell with water beside it that is no more than ONE block deep (a solid bed under the
 *      water block). It is picked ONCE at the start, by {@link LooseSpots#pickClaimed} on the claim kind {@link LooseSpots#LIP}
 *      at capacity 1 (up to {@link Spots#K_DEFAULT} cells of a random-start scan, a softmax over the distance, the cell claimed),
 *      and arrived at on a jittered point, so twelve raccoons on one pond take twelve lips.</li>
 *  <li>FEEL (empty hands, hungry, awake, not sated): {@link #FEEL_MIN} to {@link #FEEL_MAX} ticks, the head turned away, then the
 *      lip is released and a rest ({@link #REST_MIN} to {@link #REST_MAX}) lets the stroll carry it 4 to 10 blocks on.</li>
 *  <li>DOUSE (holding food): {@link #douseTicks} (40 to 80 by the individual) with a small splash, then EAT: {@link #eatTicks}
 *      (50 for a crayfish, {@link Meat#EAT_TICKS} for anything else) with {@link Meat#chew}, and the item is gone. With no lip
 *      within {@link #REACH} it eats at once where it stands, without the douse.</li>
 *  </ul>
 *  Cheap: one lip search at the start (reach 8, at most 4 r^2 columns of cheap block reads), then a countdown a tick and two
 *  block reads at most; the look is a countdown ({@link #LOOK_EVERY}), never a modulo. The pure core ({@link #lip},
 *  {@link #douseTicks}, {@link #eatTicks}, {@link #findLip}, {@link Meals}) is what the tests drive. */
public final class DabbleGoal extends Goal {
    public static final int FEEL_MIN=100,FEEL_MAX=200,DOUSE_MIN=40,DOUSE_MAX=80,REST_MIN=80,REST_MAX=200,LOOK_EVERY=20;
    /** How far a lip is looked for, the crayfish's eat time (the otter's own), and the splash volume near a player. */
    public static final int REACH=8,EAT_CRAYFISH=OtterPrey.EAT_CRAYFISH;
    public static final float SPLASH_VOLUME=.1F;
    /** Three meals and it is sated for a quarter of a day. */
    public static final int MEALS_TO_SATED=3,SATED_TICKS=6000;

    /** What the goal tells the body (the render contract's FEEL, DOUSE and EAT). */
    public enum Mode {NONE,FEEL,DOUSE,EAT}

    /** What the goal needs of its animal. */
    public interface Dabbler {
        /** What it holds in its hands (empty for nothing). */
        ItemStack held();
        /** Whether this stack is still food for this animal. */
        default boolean acceptsFood(ItemStack stack) {return !stack.isEmpty();}
        /** The item is finished: it is gone from the hands and counts as a meal. */
        void eaten(ItemStack item);
        /** Awake now: the goal does nothing while it is not. */
        boolean awake();
        boolean sated(long now);
        boolean hungry();
        float individual();
        void mode(Mode mode);
    }

    /** The count of meals and the sated clock: three meals, then {@link #SATED_TICKS} of no pickup, strike or feel. */
    public static final class Meals {
        private int count;
        private long satedUntil=Long.MIN_VALUE;
        public void meal(long now) {
            if(++count>=MEALS_TO_SATED) {count=0;satedUntil=now+SATED_TICKS;}
        }
        public boolean sated(long now) {return now<satedUntil;}
        public int count() {return count;}
        public long satedUntil() {return satedUntil;}
        public void restore(int count,long satedUntil) {this.count=count;this.satedUntil=satedUntil;}
    }

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** A lip: a cell to stand in, with water beside it that is exactly one block deep (a bed under the water block). Water 2 deep
     *  is out of a hand's reach; a ledge with no water beside it is no lip. */
    public static boolean lip(boolean standable,boolean waterBeside,int waterDepth) {return standable&&waterBeside&&waterDepth==1;}
    /** The douse, in [{@link #DOUSE_MIN}, {@link #DOUSE_MAX}] ticks by the individual (0..1). */
    public static int douseTicks(float individual) {
        return DOUSE_MIN+Math.round(Math.max(0F,Math.min(1F,individual))*(DOUSE_MAX-DOUSE_MIN));
    }
    /** How long the meal takes: the crayfish 50 (the otter's), anything else {@link Meat#EAT_TICKS}. */
    public static int eatTicks(ItemStack stack) {
        return stack.is(org.realisticworldgen.fabric.CrayfishContent.RAW_CRAYFISH)||stack.is(org.realisticworldgen.fabric.CrayfishContent.COOKED_CRAYFISH)
                ?EAT_CRAYFISH:Meat.EAT_TICKS;
    }
    public static int feelTicks(RandomSource random) {return FEEL_MIN+random.nextInt(FEEL_MAX-FEEL_MIN+1);}
    public static int restTicks(RandomSource random) {return REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);}

    /** The lip for an animal at {@code from}: up to {@link Spots#K_DEFAULT} lips of a random-start scan within {@code reach}, one
     *  picked by softmax over the distance, claimed at capacity 1. Null when none is in reach or all are held. */
    public static BlockPos findLip(Spots.Env env,Predicate<BlockPos> isLip,Spots.Claims claims,UUID who,BlockPos from,int reach,
                                   RandomSource random,long now) {
        var cells=Spots.scan(env,from,reach,2,random,isLip,Spots.K_DEFAULT);
        return LooseSpots.pickClaimed(random,cells,claims,LooseSpots.LIP,LooseSpots.LIP_CAPACITY,who,
                c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,now);
    }

    // ---------------------------------------------------------------- the lip on a level

    /** Water, still or flowing (by the fluid itself, so it holds where tags are not loaded). */
    static boolean isWater(net.minecraft.world.level.material.FluidState fluid) {
        return fluid.is(net.minecraft.world.level.material.Fluids.WATER);
    }
    /** Count open water down to a bed, capped at three. A waterlogged obstacle ends the column. */
    public static int waterDepth(LevelReader level,BlockPos water) {
        int depth=0;
        for(var at=water;depth<3;at=at.below()) {
            var state=level.getBlockState(at);
            if(!isWater(state.getFluidState())||!state.getCollisionShape(level,at).isEmpty()) break;
            depth++;
        }
        return depth;
    }
    /** A cell the animal may stand in: nothing solid in it or above it, no fluid, a sturdy dry floor under it. */
    public static boolean standable(LevelReader level,BlockPos cell) {
        if(!level.getFluidState(cell).isEmpty()||!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()) return false;
        if(!level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()) return false;
        var below=cell.below();
        return level.getBlockState(below).isFaceSturdy(level,below,Direction.UP)&&level.getFluidState(below).isEmpty();
    }
    /** The lip rule on a level: standable, with water level with its floor at its side, the shallowest such water one deep. */
    public static boolean isLip(LevelReader level,BlockPos cell) {
        if(!standable(level,cell)) return false;
        for(var side:Direction.Plane.HORIZONTAL) {
            var water=cell.below().relative(side);
            if(!level.hasChunkAt(water)||waterDepth(level,water)!=1) continue;
            var above=water.above();
            if(!level.getFluidState(above).isEmpty()||!level.getBlockState(above).getCollisionShape(level,above).isEmpty()) continue;
            var bed=water.below();
            if(level.getBlockState(bed).isFaceSturdy(level,bed,Direction.UP)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the goal

    public enum Phase {APPROACH,FEEL,DOUSE,EAT,DONE}

    private final PathfinderMob mob;
    private final Dabbler dabbler;
    private final double speed;
    private int look=1;
    private long nextFeel;
    private Phase phase=Phase.DONE;
    private BlockPos lip;
    private Spots.Approach approach;
    private ItemStack item=ItemStack.EMPTY;
    private int left,eatTotal,chewIn;

    public DabbleGoal(PathfinderMob mob,Dabbler dabbler,double speed) {
        this.mob=mob;this.dabbler=dabbler;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    public Phase phase() {return phase;}
    public BlockPos lip() {return lip;}
    public boolean holding() {return !item.isEmpty();}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!dabbler.awake()) return false;
        long now=mob.level().getGameTime();
        // Holding food: finish it now, no countdown. A sated animal still finishes what is in its hands.
        if(!dabbler.held().isEmpty()) return dabbler.acceptsFood(dabbler.held());
        if(--look>0) return false;
        look=LOOK_EVERY;
        return !dabbler.sated(now)&&dabbler.hungry()&&now>=nextFeel;
    }
    @Override public boolean canContinueToUse() {
        if(phase==Phase.DONE||!mob.isAlive()||!dabbler.awake()) return false;
        if(item.isEmpty()) return (phase==Phase.APPROACH||phase==Phase.FEEL)&&dabbler.held().isEmpty();
        return dabbler.held()==item&&dabbler.acceptsFood(item);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        var level=mob.level();
        item=dabbler.held();
        lip=findLip(new Spots.LevelEnv(level),c->isLip(level,c),Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),REACH,
                mob.getRandom(),level.getGameTime());
        if(lip==null) {
            // No lip within reach: a held item is eaten where it stands; with empty hands there is nothing to do.
            if(item.isEmpty()) {phase=Phase.DONE;return;}
            beginEat();
            return;
        }
        var env=new Spots.LevelEnv(level);
        var point=Spots.jitter(env,lip,mob.getRandom(),.3);
        approach=Spots.approach(mob,point,speed);
        phase=Phase.APPROACH;
    }
    @Override public void stop() {
        if(lip!=null) Spots.Claims.of(mob.level()).release(lip,LooseSpots.LIP,mob.getUUID());
        lip=null;approach=null;item=ItemStack.EMPTY;phase=Phase.DONE;
        dabbler.mode(Mode.NONE);
    }

    private void beginEat() {
        phase=Phase.EAT;left=eatTotal=eatTicks(item);chewIn=15;
        dabbler.mode(Mode.EAT);
    }
    private void beginDouse() {
        phase=Phase.DOUSE;left=douseTicks(dabbler.individual());
        dabbler.mode(Mode.DOUSE);
    }

    @Override public void tick() {
        // A hand can change after the selector check, even on the final chew.
        if(!canContinueToUse()) {phase=Phase.DONE;return;}
        var level=mob.level();
        // A drained or obstructed bank cannot be used for washing. A meal already underway can finish on dry land.
        if(lip!=null&&phase!=Phase.EAT&&(!level.hasChunkAt(lip)||!isLip(level,lip))) {
            if(phase==Phase.APPROACH) mob.getNavigation().stop();
            stop();
            return;
        }
        if(lip!=null) Spots.Claims.of(level).refresh(lip,LooseSpots.LIP,mob.getUUID(),level.getGameTime());
        switch(phase) {
            case APPROACH -> {
                var state=approach.tick();
                if(state==Spots.State.MOVING) return;
                if(state==Spots.State.GAVE_UP) {
                    if(item.isEmpty()) {nextFeel=level.getGameTime()+restTicks(mob.getRandom());phase=Phase.DONE;}
                    else beginEat();
                    return;
                }
                if(item.isEmpty()) {phase=Phase.FEEL;left=feelTicks(mob.getRandom());dabbler.mode(Mode.FEEL);}
                else beginDouse();
            }
            case FEEL -> {
                lookAway();
                if(--left<=0) {nextFeel=level.getGameTime()+restTicks(mob.getRandom());phase=Phase.DONE;}
            }
            case DOUSE -> {
                lookAway();
                if(left%20==0&&level instanceof ServerLevel server) splash(server);
                if(--left<=0) beginEat();
            }
            case EAT -> {
                if(--chewIn<=0&&level instanceof ServerLevel server) {
                    chewIn=15;
                    Meat.chew(server,mob,item,crunch());
                }
                if(--left<=0) {
                    var done=item;
                    item=ItemStack.EMPTY;
                    dabbler.eaten(done);
                    phase=Phase.DONE;
                }
            }
            case DONE -> {}
        }
    }
    private net.minecraft.sounds.SoundEvent crunch() {
        return item.is(org.realisticworldgen.fabric.CrayfishContent.RAW_CRAYFISH)?org.realisticworldgen.fabric.AtmosphereContent.voice("crayfish","crunch"):null;
    }
    private void lookAway() {
        mob.getNavigation().stop();
        // Looks away from the water while it feels: along the bank, to its own side.
        double yaw=Math.toRadians(mob.yBodyRot)+(dabbler.individual()<.5F?1:-1)*1.2;
        mob.getLookControl().setLookAt(mob.getX()-Math.sin(yaw)*4,mob.getEyeY()+.4,mob.getZ()+Math.cos(yaw)*4);
    }
    private void splash(ServerLevel level) {
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,SPLASH_VOLUME,1.6F+mob.getRandom().nextFloat()*.3F);
    }

    /** Test seam: the claims this goal holds a lip in. */
    public static List<BlockPos> heldLips(Spots.Claims claims,long now) {return claims.cells(LooseSpots.LIP,now);}
    /** Test seam for the aim point of the approach. */
    public Vec3 target() {return approach==null?null:approach.target();}
}
