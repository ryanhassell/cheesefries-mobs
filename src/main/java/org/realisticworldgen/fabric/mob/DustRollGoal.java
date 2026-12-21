package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** MORE FAUNA MF-B10 (design/more-fauna/vicuna.md 5). THE DUST ROLL: once a day, by day, an animal walks to a bare patch near it,
 *  lies onto its side, rolls and kicks for 40 to 60 ticks, and gets up to snort. It is the no-change cousin of a wallow: the ground
 *  is read and never written, so there is no {@code NaturalSite}, no revert and no {@code mobGriefing} question.
 *
 *  <p>The patch is a cell of open air over bare sand, red sand, gravel, coarse dirt or plain dirt (never grass, which is a
 *  different block, so a meadow is never a roll), claimed under {@link LooseSpots#BED} (one animal to a cell, the bed's own
 *  capacity) so a family never rolls in one block. Dust is a few particles of the floor's own block, sent only when a player is
 *  near. The animal's synced pose is the {@link Roller}'s: it is told when the roll starts and stops, and when to snort.
 *
 *  <p>Cheap: a look for a patch at most once every {@link #LOOK_EVERY} ticks and only when the day's roll is due; the rest of the
 *  time {@code canUse} is a countdown. */
public final class DustRollGoal extends Goal {
    public static final int SEARCH=8,DY=2,ROLL_MIN=40,ROLL_MAX=60,PERIOD=24000,LOOK_EVERY=40,WALK_LIMIT=200,RETRY=600;

    /** What the animal does with the goal's state: it draws the roll while {@link #rolling} is on and snorts at the end. */
    public interface Roller {
        void rolling(boolean on);
        default void snort() {}
    }

    private final PathfinderMob mob;
    private final double speed;
    private final BooleanSupplier wants,disturbed;
    private final Roller roller;
    private long next=-1;
    private int look,roll,rollFor,walked;
    private BlockPos cell;
    private Spots.Claims claims;
    private Spots.Approach approach;
    private boolean rolling,finished;

    /** @param wants whether the animal is in a state to roll (a grown animal, calm, awake)
     *  @param disturbed whether it should get up at once (afraid, hurt) */
    public DustRollGoal(PathfinderMob mob,double speed,BooleanSupplier wants,BooleanSupplier disturbed,Roller roller) {
        this.mob=mob;this.speed=speed;this.wants=wants;this.disturbed=disturbed;this.roller=roller;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    // ---------------------------------------------------------------- the rules (pure)

    /** The floors a roll is on: bare ground only. Grass block is not one of them. */
    public static boolean bare(BlockState floor) {
        return floor.is(Blocks.SAND)||floor.is(Blocks.RED_SAND)||floor.is(Blocks.GRAVEL)||floor.is(Blocks.COARSE_DIRT)||floor.is(Blocks.DIRT);
    }
    /** Whether a cell is a place to roll: bare floor, the cell and the one above it open air, and no fluid in it. */
    public static boolean rollable(BlockState floor,boolean cellAir,boolean headAir,boolean dry) {
        return bare(floor)&&cellAir&&headAir&&dry;
    }
    /** Whether the day's roll is due: the clock has reached the time set after the last one. */
    public static boolean due(long now,long next) {return next>=0&&now>=next;}

    // A ticket can exist before the surface is ready. All three reads share one column.
    private static BlockGetter ready(Level level,BlockPos pos) {
        if(level instanceof ServerLevel server)
            return server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return level.hasChunkAt(pos)?level:null;
    }

    static BlockState dustFloor(BlockGetter blocks,BlockPos cell) {
        if(blocks==null)return null;
        var floor=blocks.getBlockState(cell.below());
        if(!bare(floor))return null;
        var feet=blocks.getBlockState(cell);
        return rollable(floor,feet.isAir(),blocks.getBlockState(cell.above()).isAir(),feet.getFluidState().isEmpty())?floor:null;
    }

    static boolean atPatch(Vec3 feet,BlockPos cell) {
        // Allow the jittered point and the approach's arrival tolerance.
        double limit=LooseSpots.POINT_R+Spots.ARRIVED+.01;
        return Math.abs(feet.x-cell.getX()-.5)<=limit&&Math.abs(feet.z-cell.getZ()-.5)<=limit
                &&Math.abs(feet.y-cell.getY())<.5;
    }

    // ---------------------------------------------------------------- the goal

    /** Whether it is rolling now (not walking to the patch). */
    public boolean rolling() {return rolling;}

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||--look>0) return false;
        look=LOOK_EVERY;
        var level=mob.level();
        long now=level.getGameTime();
        // The first roll of an animal that has never rolled falls somewhere in the first half-day, so a herd does not roll together.
        if(next<0) next=now+mob.getRandom().nextInt(PERIOD/2);
        if(!due(now,next)||!mob.isAlive()||mob.isPassenger()||!wants.getAsBoolean()||disturbed.getAsBoolean())return false;
        var local=Spots.Claims.of(level);
        cell=LooseSpots.nearby(new Spots.LevelEnv(level),local,LooseSpots.BED,LooseSpots.BED_CAPACITY,mob.getUUID(),
                mob.blockPosition(),SEARCH,DY,mob.getRandom(),c->dustFloor(ready(level,c),c)!=null,now);
        if(cell!=null)claims=local;
        return cell!=null;
    }
    @Override public boolean canContinueToUse() {return !finished&&cell!=null&&mob.isAlive()&&!mob.isPassenger()&&!disturbed.getAsBoolean();}

    @Override public void start() {
        finished=false;rolling=false;roll=0;walked=0;
        rollFor=ROLL_MIN+mob.getRandom().nextInt(ROLL_MAX-ROLL_MIN+1);
        if(!canContinueToUse()||claims!=Spots.Claims.of(mob.level())||dustFloor(ready(mob.level(),cell),cell)==null) {
            cancel(mob.level().getGameTime());
            return;
        }
        var env=new Spots.LevelEnv(mob.level());
        approach=Spots.approach(mob,Spots.jitter(env,cell,mob.getRandom(),LooseSpots.POINT_R),speed);
    }
    @Override public void stop() {
        if(cell==null)return;
        claims.release(cell,LooseSpots.BED,mob.getUUID());
        claims=null;
        if(rolling) roller.rolling(false);
        rolling=false;cell=null;approach=null;
        mob.getNavigation().stop();
    }

    private void cancel(long now) {
        finished=true;
        next=now+RETRY;
        stop();
    }

    @Override public void tick() {
        // A running-only selector tick can follow completion or skip a continuation check.
        if(cell==null||finished)return;
        var level=mob.level();
        long now=level.getGameTime();
        if(!canContinueToUse()||claims!=Spots.Claims.of(level)
                ||!claims.refresh(cell,LooseSpots.BED,mob.getUUID(),now)) {cancel(now);return;}
        var floor=dustFloor(ready(level,cell),cell);
        if(floor==null) {cancel(now);return;}
        if(!rolling) {
            walked++;
            var state=approach==null?Spots.State.ARRIVED:approach.tick();
            if(state==Spots.State.GAVE_UP||walked>WALK_LIMIT) {cancel(now);return;}
            if(state==Spots.State.MOVING) return;
        }
        if(!atPatch(mob.position(),cell)) {cancel(now);return;}
        if(!rolling) {rolling=true;roller.rolling(true);}
        mob.getNavigation().stop();
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
        if(roll%10==0&&level instanceof ServerLevel server&&server.getNearestPlayer(mob,48)!=null)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,floor),mob.getX(),mob.getY()+.1,mob.getZ(),6,.3,.05,.3,.02);
        if(++roll>=rollFor) {
            finished=true;
            next=now+PERIOD+mob.getRandom().nextInt(PERIOD/4);
            roller.snort();
        }
    }
}
