package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** MORE FAUNA MF-B11 (beluga.md 5). THE MOULT RUB: in summer a beluga that has not moulted yet goes down to a gravel, sand or clay bed
 *  one to three blocks under the surface, rolls on it for {@link #HOLD} ticks, and comes up white (the {@link Host} sets
 *  {@code moulted}; the skin picks on it). It resets at the start of spring ({@link #nextMoulted}).
 *
 *  <ul>
 *  <li>ASKS at most once in {@link #ASK_EVERY} ticks (a 200-tick back-off after a search that found no bed), and only in summer,
 *      unmoulted, not alarmed, not a calf.</li>
 *  <li>ONE bounded search for a bed cell within {@link #REACH} ({@link LooseSpots#nearby}, claim kind {@link LooseSpots#RUB},
 *      capacity {@link LooseSpots#RUB_CAPACITY}), so a pod does not roll on one block; the arrival is a jittered point
 *      ({@link Spots#jitter}).</li>
 *  <li>The hold starts at flank contact. Losing contact or the claimed bed ends this attempt.</li>
 *  <li>NO BLOCK CHANGE. The rub leaves nothing; the goal never writes to the level.</li>
 *  </ul>
 *  Everything that decides is a static, pure function over predicates, so the tests drive it on a fake sea. */
public final class MoultRubGoal extends Goal {
    /** Ticks between two asks, the back-off after a search that found nothing, the hold on the bed, the search reach, and the water
     *  depth band over the bed. */
    public static final int ASK_EVERY=40,BACK_OFF=200,HOLD=80,REACH=16,DEPTH_LEAST=1,DEPTH_MOST=3,SEARCH_DY=6;
    /** The rub's approach speed and fraction of remaining distance covered while settling. */
    public static final double SPEED=.9,ROLL_DRAG=.5;

    /** What the beluga lends the goal. */
    public interface Host {
        boolean moulted();
        void setMoulted(boolean moulted);
        /** The season where the animal swims. */
        SeasonCalendar.Season season();
        /** Whether it is running from an orca or has been warned of one. */
        boolean alarmed();
        /** A calf does not moult (it is grey, and grows white over years). */
        boolean calf();
        /** 0 to 1 through the roll, and -1 when the goal ends (the state the model draws). */
        void rubbing(float progress);
        /** Leave the last bite, the spyhop and a breath uninterrupted. */
        default boolean freeToRub() {return true;}
    }

    private final PathfinderMob mob;
    private final Host host;
    private BlockPos bed;
    private Spots.Approach approach;
    private int look;
    private Vec3 target;
    private BelugaRub rub;
    private boolean done;

    public MoultRubGoal(PathfinderMob mob,Host host) {
        this.mob=mob;this.host=host;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** Whether it wants to rub at all: summer, not moulted yet, not alarmed, not a calf. */
    public static boolean wants(SeasonCalendar.Season season,boolean moulted,boolean alarmed,boolean calf) {
        return season==SeasonCalendar.Season.SUMMER&&!moulted&&!alarmed&&!calf;
    }
    /** {@code moulted} at the start of a season: spring turns it back to unmoulted (the animal is yellowed again by next summer), every
     *  other season leaves it. */
    public static boolean nextMoulted(boolean moulted,SeasonCalendar.Season season) {
        return season==SeasonCalendar.Season.SPRING?false:moulted;
    }
    /** What a pod mate is rubbed on: gravel, sand (any sand) or clay. */
    public static boolean bedBlock(BlockState state) {
        return state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY)||state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(BlockTags.SAND);
    }
    /** A bed cell: a water cell over a bed block with one to three water cells in the column from it up ({@code water} and {@code bed}
     *  answer for one cell). */
    public static boolean bedCell(Predicate<BlockPos> water,Predicate<BlockPos> bed,BlockPos cell) {
        if(!water.test(cell)||!bed.test(cell.below())) return false;
        int depth=0;
        while(depth<=DEPTH_MOST&&water.test(cell.above(depth))) depth++;
        return depth>=DEPTH_LEAST&&depth<=DEPTH_MOST;
    }
    /** ONE bed cell near {@code from}, chosen loosely and claimed ({@link LooseSpots#RUB}, capacity 2). Null when none is free. */
    public static BlockPos chooseBed(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,
                                     Predicate<BlockPos> water,Predicate<BlockPos> bed,long now) {
        return chooseBed(env,claims,who,from,random,c->bedCell(water,bed,c),now);
    }

    private static BlockPos chooseBed(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,
                                      Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,LooseSpots.RUB,LooseSpots.RUB_CAPACITY,who,from,REACH,SEARCH_DY,random,valid,now);
    }
    /** The hold's clock: one more tick over a bed, or back to nothing. */
    public static int hold(int held,boolean overBed) {return overBed?held+1:0;}
    /** Whether the roll is finished. */
    public static boolean rolled(int held) {return held>=HOLD;}

    // ---------------------------------------------------------------- the goal

    private boolean ready() {
        return wants(host.season(),host.moulted(),host.alarmed(),host.calf())
                &&mob.isAlive()&&mob.isInWater()&&!mob.isNoAi()&&!mob.isPassenger()&&!mob.isVehicle()
                &&mob.hurtTime==0&&mob.getTarget()==null&&host.freeToRub();
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||--look>0) return false;
        look=ASK_EVERY;
        if(!ready())return false;
        var level=mob.level();
        bed=chooseBed(new Spots.LevelEnv(level),Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),mob.getRandom(),
                p->BelugaRub.shallow(level,p),level.getGameTime());
        if(bed==null) {look=BACK_OFF;return false;}
        return true;
    }
    @Override public boolean canContinueToUse() {
        return !done&&bed!=null&&ready()&&mob.level().hasChunkAt(bed)
                &&(approach==null||approach.state()!=Spots.State.GAVE_UP);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        rub=null;done=false;
        target=Spots.jitter(new Spots.LevelEnv(mob.level()),bed,mob.getRandom(),LooseSpots.POINT_R,p->true);
        approach=Spots.approach(mob,target,SPEED);
    }
    @Override public void stop() {
        host.rubbing(-1F);
        if(bed!=null) Spots.Claims.of(mob.level()).release(bed,LooseSpots.RUB,mob.getUUID());
        mob.getNavigation().stop();
        if(approach!=null&&rub==null)mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        bed=null;approach=null;rub=null;target=null;
    }
    @Override public void tick() {
        if(done||bed==null)return;
        var level=mob.level();
        if(!canContinueToUse()||mob.tickCount%20==0&&!Spots.Claims.of(level).refresh(
                bed,LooseSpots.RUB,mob.getUUID(),level.getGameTime())) {
            stop();
            return;
        }
        if(rub==null) {
            // SwimControl stops steering at .35, before Spots' .25 arrival.
            // Let the slow settling movement close that last gap.
            if(!Spots.arrived(mob.position(),target,SwimControl.ARRIVED)) {
                if(approach.tick()==Spots.State.GAVE_UP)stop();
                return;
            }
            mob.getNavigation().stop();
            rub=new BelugaRub(bed,target,mob.getYRot());
        }
        var motion=rub.step(level,bed,mob.position(),mob.getDeltaMovement());
        if(motion==null||!level.noCollision(mob,mob.getBoundingBox().expandTowards(motion))) {
            stop();
            return;
        }
        // Clear the approach input. Beluga.travelInWater still does the only move.
        mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        mob.setDeltaMovement(motion);
        if(rub.held()==0)return;
        host.rubbing(rub.held()/(float)HOLD);
        if(rolled(rub.held())) {host.setMoulted(true);done=true;}
    }
}
