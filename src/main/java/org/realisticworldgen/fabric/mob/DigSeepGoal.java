package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.RockContent;
import org.realisticworldgen.planet.PlanetModel;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** BIG FAUNA BF-B6 (1.7, 2.5). THE DRINKING HOLE: in a dry country the matriarch, thirsty, walks to a dry river bed and digs until
 *  water seeps in; then the herd drinks there ({@code NeedGoals.Drink} finds any water). Inert while {@link #BEDS} is false (dry beds are gone from main).
 *
 *  <p><b>When.</b> The leader only ({@link Digger#leads}), an adult, thirsty ({@link #THIRSTY}), once a day ({@link #due}), and only
 *  when the PLANET'S FIELDS show no river or lake water within {@link #DRY_RADIUS} blocks of her column ({@link #dry}: a ray of
 *  field lookups, {@link Fields#water}, never a block scan), looked at no more than once every {@link #FIELD_EVERY} ticks.
 *
 *  <p><b>Where.</b> {@link #findSpot}: a standing cell on a dry bed column ({@link Fields#bed}) whose
 *  floor block is a natural bed material and whose hole is {@link #sealed}, claimed with capacity 1 ({@link #CLAIM}) so a herd that
 *  digs on one morning spreads along the bed.
 *
 *  <p><b>What changes.</b> ONE bed block becomes a water SOURCE, one block down from where she stands. It never flows: the four sides
 *  and the floor of that block are solid, nothing above it but air ({@link #sealed}). Only through {@link NaturalSite} (griefing, the
 *  natural cube, the per-chunk and per-day {@link #QUOTA}) and booked in the {@link SiteLedger}: the bed is put back after
 *  {@link #REVERT} ticks (3 days) if the hole still holds that water. One hole per herd per day.
 *
 *  <p>The pure rules are static (a test calls them); the goal only reads the world into them. Generic over the animal. */
public final class DigSeepGoal extends Goal {
    /** BF claim kinds start at 64; 72 is BF-B6's. */
    public static final byte CLAIM=72;
    /** BF-M0: whether a bed to dig exists. FALSE: main deleted dry-bed rivers, and the dry wash exists only in stony desert while
     *  elephants live on grassland, so {@link Fields#bed} never answers. Off, the goal costs nothing (no field reads, no spot search).
     *  Flip in card BF-SEEP, which rebuilds the bed on shallow groundwater ({@code WaterTable}: a dry column whose ground is within
     *  4 blocks of the head). */
    public static final boolean BEDS=false;
    public static final int CAPACITY=1;
    /** The water test: no water within this many blocks, sampled every {@link #DRY_STEP} along the eight compass rays. */
    public static final int DRY_RADIUS=24,DRY_STEP=4;
    /** Ticks between two reads of the fields (the dry test and the spot search). */
    public static final int FIELD_EVERY=200;
    /** How far a dry bed is looked for, up and down, and the least thirst that sends her. */
    public static final int REACH=24,DY=4;
    public static final float THIRSTY=.3F;
    /** The dig: ticks in all, the tick the water is let in (the key pose before it is at least {@link #KEY_POSE}). */
    public static final int DIG_TICKS=70,HOLE_AT=45,KEY_POSE=20;
    public static final long DAY_TICKS=SiteLedger.DAY_TICKS;
    /** The hole is put back three days after it was dug. */
    public static final long REVERT=3*DAY_TICKS;
    /** Sand is thrown only to players this near. */
    public static final double DUST_NEAR=48;
    /** One hole per chunk per day, three per level per day. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("seep",1,3);
    public static final String LEDGER_KIND="seep";

    /** What the planet is asked, one column at a time. */
    public interface Fields {
        /** Whether river or lake (or sea) water stands in the column. */
        boolean water(int x,int z);
        /** Whether the column is a dry bed to dig (none exists while {@link #BEDS} is false). */
        boolean bed(int x,int z);
    }
    /** What an animal that digs a seep tells the goal and the model. */
    public interface Digger {
        /** Whether it leads its herd (the matriarch): only she digs. */
        boolean leads();
        long nextDig();
        void setNextDig(long time);
        /** The tick of the dig in progress, or -1 when none (the animal syncs it). */
        void setDigTick(int tick);
        boolean calm();
    }

    /** The planet's own fields, for a real animal. */
    public static Fields fieldsOf(PlanetModel planet) {
        return new Fields() {
            @Override public boolean water(int x,int z) {
                var s=planet.column(x,z);
                if(Double.isFinite(s.water())&&s.water()>s.height()-.5) return true;
                return s.channelDistance()<1&&Double.isFinite(s.riverWater());   // BF-M0: main has no dry river bed any more (DryRiver left with the terrain reset), so no channel column is excluded
            }
            @Override public boolean bed(int x,int z) {return false;}   // BF-M0: main has no DryRiver; a dry bed never exists, so the seep never has one to dig
        };
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    private static final int[][] RAYS={{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
    /** Whether the fields show NO water within {@link #DRY_RADIUS} of the column: its own, then eight rays every
     *  {@link #DRY_STEP} blocks (49 reads at most, never a block). Water on the first read ends it. */
    public static boolean dry(Fields fields,int x,int z) {
        if(fields.water(x,z)) return false;
        for(int[] d:RAYS) {
            double unit=d[0]!=0&&d[1]!=0?Math.sqrt(.5):1;
            for(int r=DRY_STEP;r<=DRY_RADIUS;r+=DRY_STEP) {
                if(fields.water(x+(int)Math.round(d[0]*r*unit),z+(int)Math.round(d[1]*r*unit))) return false;
            }
        }
        return true;
    }
    /** The whole of "once a day": due once the game time has reached the animal's own next time. */
    public static boolean due(long now,long nextDig) {return now>=nextDig;}
    /** The next time after a dig at {@code now}: a day, and a little more so a herd drifts apart. */
    public static long next(long now,int jitter) {return now+DAY_TICKS+Math.max(0,jitter);}

    /** The bed material a hole may be cut in: sand, gravel, clay, dirt and the mod's own sands and gravels. */
    public static boolean bedMaterial(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY)
                ||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.DIRT)||state.is(RockContent.SANDS_TAG)||state.is(RockContent.GRAVELS_TAG);
    }
    private static boolean wall(BlockState state) {return state.isSolid()&&state.getFluidState().isEmpty();}
    /** THE SEEP NEVER FLOWS: a source at {@code hole} is held by solid, fluid-free blocks on its four sides and under it, with only air
     *  over it. A water source with a free face beside or under it would run; this refuses any such hole. */
    public static boolean sealed(Function<BlockPos,BlockState> at,BlockPos hole) {
        for(var side:Direction.Plane.HORIZONTAL) if(!wall(at.apply(hole.relative(side)))) return false;
        if(!wall(at.apply(hole.below()))) return false;
        var above=at.apply(hole.above());
        return above.isAir();
    }
    /** The change, pure over the verdict: nothing at all unless the {@link NaturalSite} verdict is OK and the hole is sealed. */
    public static boolean apply(NaturalSite.Verdict verdict,boolean sealed,Runnable letWaterIn) {
        if(verdict==null||!verdict.ok()||!sealed) return false;
        letWaterIn.run();
        return true;
    }
    /** The order of a seep, pure: the revert is booked first and the water goes in only if it was booked. False (and no water) when not. */
    public static boolean seep(java.util.function.BooleanSupplier booked,Runnable setWater) {
        if(!booked.getAsBoolean()) return false;
        setWater.run();
        return true;
    }
    /** Books the hole's revert: {@link #REVERT} ticks out. False when the book is full. */
    public static boolean book(SiteLedger ledger,BlockPos hole,BlockState water,BlockState was,long now) {
        return ledger.schedule(hole,water,was,now+REVERT,LEDGER_KIND);
    }
    /** The water the hole takes: a still source. */
    public static BlockState source() {return Blocks.WATER.defaultBlockState();}

    /** The destination: a standing cell over a diggable dry-bed block, claimed with capacity 1. Null when none. */
    public static BlockPos findSpot(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,CLAIM,CAPACITY,who,from,REACH,DY,random,valid,now);
    }
    /** A standing cell on a bed column whose block under it can be cut and sealed. The cheap block reads come first, the field read last. */
    public static boolean diggable(LevelReader level,BlockPos stand,Fields fields) {
        var hole=stand.below();
        if(!level.getBlockState(stand).isAir()||!bedMaterial(level.getBlockState(hole))) return false;
        if(!sealed(level::getBlockState,hole)) return false;
        return fields.bed(stand.getX(),stand.getZ());
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Digger who;
    private final Mind mind;
    private final double speed;
    private BlockPos spot;
    private int look,tick,walked;
    private boolean digging,done;

    public DigSeepGoal(PathfinderMob mob,Digger who,Mind mind,double speed) {
        this.mob=mob;this.who=who;this.mind=mind;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
        look=mob.getRandom().nextInt(FIELD_EVERY);
    }

    @Override public boolean canUse() {
        if(!BEDS) return false;
        if(mob.level().isClientSide()||mob.isBaby()||!who.leads()) return false;
        // The gate: the fields are read at most once every FIELD_EVERY ticks, whatever else is true.
        if(--look>0) return false;
        look=FIELD_EVERY+mob.getRandom().nextInt(40);
        var level=(ServerLevel)mob.level();
        if(!due(level.getGameTime(),who.nextDig())||mind.thirst()<THIRSTY) return false;
        if(!who.calm()||mob.isInWater()||!mob.onGround()) return false;
        var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(level);
        if(planet==null) return false;
        var fields=fieldsOf(planet);
        if(!dry(fields,mob.getBlockX(),mob.getBlockZ())) return false;
        spot=findSpot(new Spots.LevelEnv(level),Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),mob.getRandom(),
                c->diggable(level,c,fields),level.getGameTime());
        return spot!=null;
    }
    @Override public boolean canContinueToUse() {return spot!=null&&!done&&who.calm()&&(digging||walked<400);}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {tick=0;walked=0;digging=false;done=false;}
    @Override public void stop() {
        if(spot!=null) Spots.Claims.of(mob.level()).release(spot,CLAIM,mob.getUUID());
        // A dig that was interrupted is not made up for the next hour: due again in a quarter of a day.
        if(digging&&!done) who.setNextDig(mob.level().getGameTime()+DAY_TICKS/4);
        who.setDigTick(-1);
        spot=null;digging=false;done=false;tick=0;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        // Guarded at the top: stop() nulls the spot, and this goal asks for every tick.
        var at=spot;
        if(at==null) return;
        var level=(ServerLevel)mob.level();
        if(!digging) {
            walked++;
            double dx=at.getX()+.5-mob.getX(),dz=at.getZ()+.5-mob.getZ();
            if(dx*dx+dz*dz>1.8) {
                if(mob.getNavigation().isDone()||walked%20==0) mob.getNavigation().moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,speed);
                return;
            }
            digging=true;tick=0;
            mob.getNavigation().stop();
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY()-.5,at.getZ()+.5);
        who.setDigTick(tick);
        if(tick==HOLE_AT) cut(level,at.below());
        if(tick%10==5&&tick<HOLE_AT&&level.hasNearbyAlivePlayer(mob.getX(),mob.getY(),mob.getZ(),DUST_NEAR)) {
            var shown=level.getBlockState(at.below());
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,shown),at.getX()+.5,at.getY()+.1,at.getZ()+.5,8,.5,.1,.5,.04);
        }
        if(++tick>=DIG_TICKS) {
            who.setNextDig(next(level.getGameTime(),mob.getRandom().nextInt(2400)));
            done=true;
            who.setDigTick(-1);
        }
    }

    /** The hole: only if the block is still bed material and sealed, only through {@link NaturalSite#claim}, and booked to be put back. */
    private void cut(ServerLevel level,BlockPos hole) {
        boolean ok=bedMaterial(level.getBlockState(hole))&&sealed(level::getBlockState,hole);
        if(!ok) return;
        var verdict=NaturalSite.claim(level,hole,QUOTA);
        var was=level.getBlockState(hole);
        var water=source();
        // Book the revert FIRST: a full ledger refuses it, and then the water must not be let in (it would never be put back).
        apply(verdict,true,()->seep(()->book(SiteLedger.of(level),hole,water,was,level.getGameTime()),()->level.setBlock(hole,water,3)));
    }
}
