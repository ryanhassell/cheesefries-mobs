package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.WadeControl;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Supplier;

/** BIG FAUNA BF-B7 (1.8). THE HIPPO'S THREE WALKS, each to a CLAIMED, JITTERED cell, never the nearest:
 *  <ul>
 *  <li>{@link Trip#IN}, at dawn (the hippo is ashore when {@link HippoDay#inPool} says water): to a pool cell of the bed, the water
 *      over it {@link #POOL_MIN} to {@link #POOL_MAX} deep and the nearer to {@link #POOL_IDEAL} the better (the top of the body
 *      shows at about that depth);</li>
 *  <li>{@link Trip#OUT}, at dusk: from the pool to a bank cell, the pod using two or three EXITS (a cell holds
 *      {@link #BANK_CAPACITY} animals, so a trail forms where they climb out);</li>
 *  <li>{@link Trip#GRAZE}, in the night: to a grass cell within {@link HippoDay#RANGE} of the pool (capacity {@link #GRAZE_CAPACITY});
 *      the shared {@link GrazeGoal} then crops it.</li>
 *  </ul>
 *  Every finder is one bounded ring scan ({@link Spots#scan}) and a softmax pick over the claims ({@link LooseSpots#pickClaimed}),
 *  pure over {@link World}; a goal looks at most every {@link #LOOK_EVERY} ticks. */
public final class HippoTripGoal extends Goal {
    /** Claim kinds (BIG FAUNA 73, and 78 for the second): the bank cells of a pod, and the night's grazing cells. */
    public static final byte BANK=73,GRAZE_SPOT=78;
    public static final int BANK_CAPACITY=2,GRAZE_CAPACITY=1;
    /** How far each walk looks, and how far up and down. */
    public static final int POOL_REACH=40,BANK_REACH=24,GRAZE_REACH=14,DY=4;
    /** The depth of a pool cell, and the one the score prefers (blocks of water over the bed). */
    public static final double POOL_MIN=.85,POOL_MAX=3.2,POOL_IDEAL=1.4;
    /** The ticks between two looks, the jitter on them, the most a walk takes, and the column budget of a scan. */
    public static final int LOOK_EVERY=60,LOOK_JITTER=40,GIVE_UP=1200,COLUMNS=220;
    /** A grazing walk is begun on one look in this many (the rest of the night it stays where it grazes). */
    public static final int GRAZE_ONE_IN=3;
    /** A grazing cell holds one hippo, so a look keeps sixteen candidates: a pod of twelve at one place all find a cell. */
    public static final int GRAZE_K=16;

    public enum Trip {IN,OUT,GRAZE}

    // Reaching the point may precede water contact or landing by a few ticks.
    static final int SETTLE_TICKS=10;

    /** What the finders need to know about the world. */
    public interface World {
        /** The depth of the water over the bed at this cell, positive only for the LOWEST water cell of a column (else 0). */
        double bedDepth(BlockPos cell);
        /** A standing cell on the bank: free to stand in, solid ground under it, water within two blocks. */
        boolean bank(BlockPos cell);
        /** A standing cell with grass to crop. */
        boolean grass(BlockPos cell);
        Spots.Env env();
    }

    // ---------------------------------------------------------------- the pure rules

    public static boolean poolCell(World world,BlockPos cell) {
        double depth=world.bedDepth(cell);
        return depth>=POOL_MIN&&depth<=POOL_MAX;
    }
    static boolean usable(World world,Trip trip,BlockPos spot) {
        if(!world.env().loaded(spot))return false;
        return switch(trip) {
            case IN -> poolCell(world,spot);
            case OUT -> world.bank(spot);
            case GRAZE -> world.grass(spot);
        };
    }
    /** The score of a pool cell: near the ideal depth, then near. */
    public static double poolScore(double depth,BlockPos cell,BlockPos from) {
        return -Math.abs(depth-POOL_IDEAL)*3-Math.sqrt(cell.distSqr(from))*.25;
    }
    /** The trip a hippo takes now, or null: water by day (it is ashore), land by night (it is in the water), a graze walk when it is ashore at night. */
    public static Trip wanted(boolean ashoreTime,boolean inWater,boolean dawdling) {
        if(!ashoreTime) return inWater?null:Trip.IN;
        if(inWater) return Trip.OUT;
        return dawdling?Trip.GRAZE:null;
    }

    /** A pool cell for {@code who} near {@code from}: the claim is held, or null. */
    public static BlockPos findPool(World world,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        var cells=Spots.scan(world.env(),from,POOL_REACH,DY,random,c->poolCell(world,c),Spots.K_DEFAULT,COLUMNS);
        return LooseSpots.pickClaimed(random,cells,claims,BANK,BANK_CAPACITY,who,c->poolScore(world.bedDepth(c),c,from),MobBehaviour.WATER_TEMP,now);
    }
    /** A bank cell (an exit) for {@code who} near {@code from}. */
    public static BlockPos findBank(World world,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        var cells=Spots.scan(world.env(),from,BANK_REACH,DY,random,world::bank,Spots.K_DEFAULT,COLUMNS);
        return LooseSpots.pickClaimed(random,cells,claims,BANK,BANK_CAPACITY,who,c->-Math.sqrt(c.distSqr(from)),MobBehaviour.WATER_TEMP,now);
    }
    /** A grazing cell near {@code from} and within {@link HippoDay#RANGE} of the pool {@code anchor}. */
    public static BlockPos findGraze(World world,Spots.Claims claims,UUID who,BlockPos from,BlockPos anchor,RandomSource random,long now) {
        var cells=Spots.scan(world.env(),from,GRAZE_REACH,DY,random,
                c->HippoDay.inRange(c.getX()-anchor.getX(),c.getZ()-anchor.getZ())&&world.grass(c),GRAZE_K,COLUMNS);
        return LooseSpots.pickClaimed(random,cells,claims,GRAZE_SPOT,GRAZE_CAPACITY,who,c->-Math.sqrt(c.distSqr(from)),MobBehaviour.WATER_TEMP,now);
    }
    /** The claim kind a trip holds. */
    public static byte kindOf(Trip trip) {return trip==Trip.GRAZE?GRAZE_SPOT:BANK;}

    /** The live level read as a {@link World}. */
    public record LevelWorld(ServerLevel level) implements World {
        @Override public double bedDepth(BlockPos cell) {
            if(!level.getFluidState(cell).is(FluidTags.WATER)||level.getFluidState(cell.below()).is(FluidTags.WATER)) return 0;
            if(!level.getBlockState(cell.below()).isSolid()) return 0;
            return WadeControl.columnDepth(level,cell);
        }
        @Override public boolean bank(BlockPos cell) {
            if(!standing(cell)) return false;
            for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
                if(dx*dx+dz*dz>5) continue;
                var p=cell.offset(dx,0,dz);
                if(!level.hasChunkAt(p))continue;
                if(level.getFluidState(p).is(FluidTags.WATER)||level.getFluidState(p.below()).is(FluidTags.WATER)) return true;
            }
            return false;
        }
        @Override public boolean grass(BlockPos cell) {
            return standing(cell)&&level.getBlockState(cell.below()).is(Blocks.GRASS_BLOCK);
        }
        private boolean standing(BlockPos cell) {
            var at=level.getBlockState(cell);
            if(!(at.isAir()||at.canBeReplaced())||!level.getFluidState(cell).isEmpty()) return false;
            if(!level.getBlockState(cell.above()).isAir()) return false;
            var under=level.getBlockState(cell.below());
            return under.isSolid()&&under.getFluidState().isEmpty();
        }
        @Override public Spots.Env env() {return new Spots.LevelEnv(level);}
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Mind mind;
    private final double speed;
    private final java.util.function.IntSupplier jitter;
    private final Supplier<BlockPos> anchor;
    private final java.util.function.Consumer<BlockPos> anchored;
    private int look,ran,idle,settling;
    private Trip trip;
    private BlockPos spot;
    private Spots.Approach approach;
    private boolean arrived;

    /** @param jitter the animal's own edge of the day ({@link HippoDay#jitter}); @param anchor where its pool is, or null; @param anchored told each pool cell it settles in. */
    public HippoTripGoal(PathfinderMob mob,Mind mind,double speed,java.util.function.IntSupplier jitter,Supplier<BlockPos> anchor,
                         java.util.function.Consumer<BlockPos> anchored) {
        this.mob=mob;this.mind=mind;this.speed=speed;this.jitter=jitter;this.anchor=anchor;this.anchored=anchored;
        look=mob.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(LOOK_JITTER);
        if(mob.isPassenger()||mind.fear()>.5F) return false;
        var level=(ServerLevel)mob.level();
        boolean ashoreTime=HippoDay.ashore(level.getDefaultClockTime(),jitter.getAsInt());
        boolean dawdle=mob.onGround()&&(mind.hunger()>.25F||mob.getRandom().nextInt(GRAZE_ONE_IN)==0)&&anchor.get()!=null;
        var want=wanted(ashoreTime,mob.isInWater(),dawdle);
        if(want==null) return false;
        var world=new LevelWorld(level);
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        BlockPos found=switch(want) {
            case IN->findPool(world,claims,mob.getUUID(),mob.blockPosition(),mob.getRandom(),now);
            case OUT->findBank(world,claims,mob.getUUID(),mob.blockPosition(),mob.getRandom(),now);
            case GRAZE->findGraze(world,claims,mob.getUUID(),mob.blockPosition(),anchor.get(),mob.getRandom(),now);
        };
        if(found==null) return false;
        trip=want;spot=found;
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(spot==null||trip==null||arrived&&idle<=0||ran>GIVE_UP||!mob.isAlive()||mob.isPassenger()||mind.fear()>.6F) return false;
        if(!mob.level().hasChunkAt(spot))return false;
        var level=(ServerLevel)mob.level();
        boolean ashoreTime=HippoDay.ashore(level.getDefaultClockTime(),jitter.getAsInt());
        return switch(trip) {
            case IN->!ashoreTime;
            case OUT->ashoreTime;
            case GRAZE->ashoreTime;
        };
    }
    @Override public void start() {
        ran=0;arrived=false;idle=settling=0;
        if(spot==null||!mob.level().hasChunkAt(spot)) {stop();return;}
        var env=new Spots.LevelEnv(mob.level());
        Vec3 point=Spots.jitter(env,spot,mob.getRandom(),.35);
        approach=Spots.approach(mob,point,speed);
    }
    @Override public void stop() {
        if(spot==null||trip==null)return;
        Spots.Claims.of(mob.level()).release(spot,kindOf(trip),mob.getUUID());
        spot=null;trip=null;approach=null;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(approach==null)return;
        if(!canContinueToUse()) {stop();return;}
        ran++;
        var level=(ServerLevel)mob.level();
        boolean near=mob.distanceToSqr(spot.getX()+.5,spot.getY(),spot.getZ()+.5)<2.5;
        // ARRIVED is terminal. There is no steering left to recover from a shove.
        if(!near&&approach.state()==Spots.State.ARRIVED) {stop();return;}
        // Check the chosen cell before committing and at each claim refresh along the way.
        if((!arrived&&near||ran%20==0)&&!usable(new LevelWorld(level),trip,spot)) {stop();return;}
        if(ran%20==0&&!Spots.Claims.of(level).refresh(spot,kindOf(trip),mob.getUUID(),level.getGameTime())) {
            stop();
            return;
        }
        if(arrived) {
            idle--;
            mob.getNavigation().stop();
            return;
        }
        if(approach.tick()==Spots.State.GAVE_UP) {ran=GIVE_UP+1;return;}
        boolean there=approach.state()==Spots.State.ARRIVED;
        switch(trip) {
            case IN->{
                // Settled once it is in the water over the pool's bed; the pool becomes its anchor.
                if(mob.isInWater()&&near) {
                    anchored.accept(spot);arrived=true;idle=0;
                }
            }
            case OUT->{
                if(!mob.isInWater()&&mob.onGround()&&near) {arrived=true;idle=0;}
            }
            case GRAZE->{
                if(there) {arrived=true;idle=40+mob.getRandom().nextInt(80);}
            }
        }
        if(there&&!arrived&&++settling>=SETTLE_TICKS)stop();
    }
}
