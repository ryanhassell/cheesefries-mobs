package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.DuckweedBlock;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** BIG FAUNA BF-B2 (1.3). A BIG WADER BROWSES THE WATER WITH ITS HEAD UNDER. It picks a spot where the water over the bed is a
 *  wader's depth (1 to 1.5 blocks, under the {@link WadeControl} wading line of a 2.2-tall body, so it STANDS on the bed), with duckweed
 *  or lily pads within 3, wades in on the bed, dips its head for 3 to 6 seconds and then takes ONE bite:
 *  <ul>
 *  <li>a duckweed block is EATEN (removed, through {@link NaturalSite}; duckweed spreads back by its own random tick);</li>
 *  <li>a lily pad is only NIBBLED (a few green bits and a sound; the pad stays, bobbing, and is never removed).</li>
 *  </ul>
 *  Generic: no animal is named. The animal implements {@link Feeder} (what the model reads) and passes a {@link Mind} for the
 *  hunger it feeds and the meal it counts. The spot is found by ONE ring scan at goal start, picked by softmax and CLAIMED
 *  (capacity 1, {@link #SPOT_FEED}), a jittered point inside it, so a family of waders never wades to one block. All rules
 *  are pure over {@link World}; a test drives them on a fake pond. */
public final class WadeFeedGoal extends Goal {
    /** The claim kind (BF kinds start at 64) and how many animals may hold one feeding cell. */
    public static final byte SPOT_FEED=65;
    public static final int FEED_CAPACITY=1;
    /** The water over the bed at a feeding spot, in blocks: a wader's depth (1 to 1.5). */
    public static final double MIN_DEPTH=1.0,MAX_DEPTH=1.5;
    /** How far from the spot a plant may be (horizontally) for the spot to count, and how far the animal looks for a spot. */
    public static final int FOOD_REACH=3,REACH=12;
    /** The head stays under for this many ticks, at least and at most (3 to 6 s). */
    public static final int DIP_MIN=60,DIP_MAX=120;
    /** The ticks between two looks for a spot (a scan is gated), the share of looks that go on to scan, and the column budget. */
    public static final int LOOK_EVERY=100,LOOK_JITTER=60,COLUMNS=160;
    public static final double LOOK_CHANCE=.5;
    /** The quota of the duckweed it eats: per chunk and per game day (a pond is not stripped). */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("wade_feed",6,24);
    /** The share of a meal a duckweed bite and a lily pad nibble count for in the mind's hunger. */
    public static final float DUCKWEED_SHARE=.35F,PAD_SHARE=.15F;

    /** What the water surface holds at a cell. */
    public enum Food {NONE,DUCKWEED,LILY_PAD}
    /** What one bite does: nothing, removes the plant, or only nibbles it. */
    public enum Bite {NONE,REMOVE,NIBBLE}

    /** The model reads this: the head is under (the dip, 0 to 1 through it) or up. */
    public interface Feeder {
        /** Called each tick of a feeding goal. {@code headUnder} is true from the moment the animal has arrived until the bite is
         *  taken; {@code phase} is 0 to 1 through the dip. Called with (false,0) when the goal ends. */
        void feeding(boolean headUnder,float phase);
    }

    /** What the rules need to know about the water. */
    public interface World {
        /** The depth of the water over the bed at this cell, in blocks: positive only for the LOWEST water cell of a column
         *  (water in the cell, a non-water cell below it); 0 for any other cell. */
        double bedDepth(BlockPos cell);
        /** The plant on the water surface at this cell. */
        Food foodAt(BlockPos cell);
        /** The cells' geometry for the scan and the jitter. */
        Spots.Env env();
    }

    // ---------------------------------------------------------------- the pure rules

    /** What a bite of this plant does. A lily pad is NEVER removed. */
    public static Bite bite(Food food) {
        return switch(food) {case DUCKWEED->Bite.REMOVE;case LILY_PAD->Bite.NIBBLE;case NONE->Bite.NONE;};
    }
    /** Whether this water depth is a feeding depth. */
    public static boolean depthOk(double depth) {return depth>=MIN_DEPTH&&depth<=MAX_DEPTH;}
    /** Whether a spot is worth wading to: a feeding depth and at least one plant within {@link #FOOD_REACH}. */
    public static boolean spotOk(double depth,int plants) {return depthOk(depth)&&plants>0;}
    /** The ticks of one dip, 3 to 6 seconds. */
    public static int dip(RandomSource random) {return DIP_MIN+random.nextInt(DIP_MAX-DIP_MIN+1);}
    /** The score of a candidate spot: nearer is better (blocks). */
    public static double score(BlockPos cell,BlockPos from) {return -Math.sqrt(cell.distSqr(from));}

    /** How many plants lie within {@link #FOOD_REACH} (horizontally) of a feeding cell, on the water surface just above it. */
    public static int plantsNear(World world,BlockPos cell,double depth) {
        int n=0;
        int surface=cell.getY()+(int)Math.ceil(depth);
        for(int dx=-FOOD_REACH;dx<=FOOD_REACH;dx++) for(int dz=-FOOD_REACH;dz<=FOOD_REACH;dz++) {
            if(dx*dx+dz*dz>FOOD_REACH*FOOD_REACH+1) continue;
            for(int dy=-1;dy<=0;dy++) {
                if(world.foodAt(new BlockPos(cell.getX()+dx,surface+dy,cell.getZ()+dz))!=Food.NONE) {n++;break;}
            }
        }
        return n;
    }
    /** The nearest plant to a cell within reach, or null: where the head goes. */
    public static BlockPos nearestPlant(World world,BlockPos cell,double depth) {
        BlockPos best=null;double bestD=Double.MAX_VALUE;
        int surface=cell.getY()+(int)Math.ceil(depth);
        for(int dx=-FOOD_REACH;dx<=FOOD_REACH;dx++) for(int dz=-FOOD_REACH;dz<=FOOD_REACH;dz++) {
            for(int dy=-1;dy<=0;dy++) {
                var p=new BlockPos(cell.getX()+dx,surface+dy,cell.getZ()+dz);
                if(world.foodAt(p)==Food.NONE) continue;
                double d=dx*dx+dz*dz;
                if(d<bestD) {bestD=d;best=p;}
            }
        }
        return best;
    }
    /** Whether a cell is a feeding spot. */
    public static boolean feedingCell(World world,BlockPos cell) {
        double depth=world.bedDepth(cell);
        return depthOk(depth)&&plantsNear(world,cell,depth)>0;
    }

    /** ONE ring scan from {@code from}: up to eight feeding cells, one picked by softmax over the distance and CLAIMED for
     *  {@code who} (capacity {@link #FEED_CAPACITY}), held cells losing score. Null when none is free. The claims may be null (a
     *  test of the scan alone). */
    public static BlockPos findSpot(World world,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        var cells=Spots.scan(world.env(),from,REACH,2,random,c->feedingCell(world,c),Spots.K_DEFAULT,COLUMNS);
        return LooseSpots.pickClaimed(random,cells,claims,SPOT_FEED,FEED_CAPACITY,who,c->score(c,from),MobBehaviour.WATER_TEMP,now);
    }

    /** One bite at a plant. Removes a duckweed through {@code remove}; for a lily pad calls only {@code nibble} (the pad stays).
     *  Returns what happened. */
    public static Bite eat(Food food,java.util.function.Consumer<BlockPos> remove,BlockPos at,Runnable nibble) {
        var bite=bite(food);
        switch(bite) {
            case REMOVE->remove.accept(at);
            case NIBBLE->nibble.run();
            case NONE->{}
        }
        return bite;
    }

    // ---------------------------------------------------------------- the world as a level

    /** The live level read as a {@link World}. */
    public record LevelWorld(ServerLevel level) implements World {
        @Override public double bedDepth(BlockPos cell) {
            if(!level.getFluidState(cell).is(FluidTags.WATER)||level.getFluidState(cell.below()).is(FluidTags.WATER)) return 0;
            if(!level.getBlockState(cell.below()).isSolid()) return 0;
            return WadeControl.columnDepth(level,cell);
        }
        @Override public Food foodAt(BlockPos cell) {
            var state=level.getBlockState(cell);
            if(state.getBlock() instanceof DuckweedBlock) return Food.DUCKWEED;
            if(state.is(Blocks.LILY_PAD)) return Food.LILY_PAD;
            return Food.NONE;
        }
        @Override public Spots.Env env() {return new Spots.LevelEnv(level);}
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Mind mind;
    private final Feeder feeder;
    private final double speed;
    private final Predicate<PathfinderMob> may;
    private int look,dipping,dipFor,ran;
    private BlockPos spot,plant;
    private double spotDepth;
    private Vec3 point;
    private Spots.Approach approach;
    private boolean arrived,gaveUp,bitten;

    /** {@code may}: extra conditions (a calf? the goal stays off when it is already guarding). */
    public WadeFeedGoal(PathfinderMob mob,Mind mind,Feeder feeder,double speed,Predicate<PathfinderMob> may) {
        this.mob=mob;this.mind=mind;this.feeder=feeder;this.speed=speed;this.may=may;
        look=mob.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(LOOK_JITTER);
        if(!may.test(mob)||mind.fear()>.3F) return false;
        // A browse is wanted when there is any appetite; the share keeps the scan cheap and the visits unhurried.
        if(mind.hunger()<.2F&&mob.getRandom().nextFloat()>.2F) return false;
        if(mob.getRandom().nextDouble()>LOOK_CHANCE) return false;
        var level=(ServerLevel)mob.level();
        var world=new LevelWorld(level);
        spot=findSpot(world,Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),mob.getRandom(),level.getGameTime());
        if(spot==null) return false;
        spotDepth=world.bedDepth(spot);
        plant=nearestPlant(world,spot,spotDepth);
        if(plant==null||!depthOk(spotDepth)) {release();spot=null;return false;}
        return true;
    }
    @Override public boolean canContinueToUse() {
        return spot!=null&&!gaveUp&&!bitten&&ran<700&&mind.fear()<.5F;
    }
    @Override public void start() {
        ran=0;dipping=0;arrived=false;gaveUp=false;bitten=false;
        dipFor=dip(mob.getRandom());
        var env=new Spots.LevelEnv(mob.level());
        // A point inside the cell, never the cell's middle: its own, not the one every animal that picks this pond walks to.
        point=Spots.jitter(env,spot,mob.getRandom(),.35);
        approach=Spots.approach(mob,point,speed);
    }
    @Override public void stop() {
        release();
        feeder.feeding(false,0F);
        spot=null;plant=null;approach=null;
        mob.getNavigation().stop();
    }
    private void release() {
        if(spot!=null) Spots.Claims.of(mob.level()).release(spot,SPOT_FEED,mob.getUUID());
    }

    @Override public void tick() {
        ran++;
        var level=(ServerLevel)mob.level();
        if(plant!=null) mob.getLookControl().setLookAt(plant.getX()+.5,plant.getY()+.1,plant.getZ()+.5,20,40);
        if(ran%20==0) Spots.Claims.of(level).refresh(spot,SPOT_FEED,mob.getUUID(),level.getGameTime());
        if(!arrived) {
            if(approach.tick()==Spots.State.GAVE_UP) {gaveUp=true;return;}
            if(approach.state()==Spots.State.ARRIVED||Spots.arrived(mob.position(),new Vec3(point.x,mob.getY(),point.z),.9)) {
                arrived=true;mob.getNavigation().stop();
            }
            return;
        }
        mob.getNavigation().stop();
        feeder.feeding(true,Math.min(1F,dipping/(float)dipFor));
        if(++dipping<dipFor) {
            // bubbles and bits while the head is down
            if(dipping%12==5) level.sendParticles(ParticleTypes.BUBBLE,mob.getX(),mob.getY()+1.1,mob.getZ(),3,.25,.05,.25,.01);
            return;
        }
        take(level);
        bitten=true;
    }

    /** The one bite, at the nearest plant still there. */
    private void take(ServerLevel level) {
        var world=new LevelWorld(level);
        var target=nearestPlant(world,spot,spotDepth);
        if(target==null) return;
        var food=world.foodAt(target);
        var state=level.getBlockState(target);
        var bite=eat(food,p->{
            // The duckweed goes only where the place is natural, and only so many a day: a player's dock keeps its pond.
            if(NaturalSite.claim(level,p,QUOTA).ok()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),p.getX()+.5,p.getY()+.1,p.getZ()+.5,10,.3,.05,.3,.02);
                level.removeBlock(p,false);
                level.playSound(null,p,SoundEvents.GRASS.hitSound().orElseThrow().value(),SoundSource.NEUTRAL,.6F,.7F+mob.getRandom().nextFloat()*.2F);
                mind.ate(p,DUCKWEED_SHARE);
            }
        },target,()->{
            // The pad stays, bobbing: a few green bits and a sound, nothing more.
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),target.getX()+.5,target.getY()+.1,target.getZ()+.5,4,.25,.03,.25,.01);
            level.playSound(null,target,SoundEvents.GRASS.hitSound().orElseThrow().value(),SoundSource.NEUTRAL,.5F,.8F+mob.getRandom().nextFloat()*.2F);
            mind.ate(target,PAD_SHARE);
        });
        if(bite==Bite.NONE) return;
    }
}
