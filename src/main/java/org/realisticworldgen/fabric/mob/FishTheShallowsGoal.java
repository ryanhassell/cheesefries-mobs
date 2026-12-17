package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;

/** R304, R310, R366. STANDING IN THE SHALLOWS AT A RAPID OR THE FOOT OF A FALL AND TAKING A FISH WITH A SWIPE.
 *
 *  Shared, because it is the shape of several animals: R304's bear, and everything else that works a river's shallows
 *  for a fish that has to come past it. The goal owns the shape -- find a station where fast water shallows out, stand
 *  in it, WAIT, and strike at what comes within reach -- and the animal owns the pose and what it does with the fish.
 *
 *  <h2>The station, and why it is not "the nearest water"</h2>
 *  R304 is specific: "stands in the shallows AT A RAPID OR THE FOOT OF A WATERFALL". That is not a decoration, it is
 *  the whole reason the behaviour works -- fish are concentrated where the water is fast and shallow and they cannot
 *  get past, which is exactly where {@link org.realisticworldgen.fabric.mob.SalmonRunGoal} stacks them up. So the goal
 *  looks for a block that is BOTH standable shallow water AND has falling or fast water beside it, and refuses a quiet
 *  pond. A bear at a still lake would be a bear fishing in the wrong place, and a player would see that it was wrong.
 *
 *  <h2>The wait</h2>
 *  Most of this behaviour is standing still, as most of a heron is ({@link org.realisticworldgen.fabric.Heron}). That
 *  is the behaviour, not dead air, and it is also what makes it cost nothing: the fish query runs once every
 *  {@link #LOOK_EVERY} ticks over {@link #REACH} blocks, and everything else is a counter. */
public final class FishTheShallowsGoal extends Goal {
    /** How often it may look for a station, and how far it will go to one. */
    public static final int STATION_EVERY=160,STATION_RANGE=20;
    /** How often it looks for a fish within reach while it is standing there. */
    public static final int LOOK_EVERY=10;
    /** How far a swipe reaches, in blocks. An arm's length: it does not chase. */
    public static final double REACH=2.4;
    /** How long a swipe takes, and how long it stands at the station with nothing happening before it gives up. */
    public static final int SWIPE_TICKS=14,PATIENCE=900;
    /** How deep the water it will stand in. Shallows: it stands, it does not swim. */
    public static final int WADEABLE=2;
    /** How many blocks round a candidate are checked for fast water. */
    public static final int FAST_LOOK=3;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    private final java.util.function.Consumer<AbstractFish> took;
    /** R397. What it turned over when there was no fish coming past, or null where the animal does not eat eggs. */
    private final java.util.function.Consumer<BlockPos> robbed;
    private BlockPos station;
    private AbstractFish prey;
    private int look,station_look,swipe,waited,walking;
    /** How long it will walk at a station it cannot reach before it gives the station up: a station across a gap a big
     *  animal cannot path through was walked at for ever, which is the fault that left a bear doing one thing all day. */
    public static final int WALK_LIMIT=300;

    /** @param took the fish it caught, handed to the animal: a bear eats it where it stands and gorges on it. */
    public FishTheShallowsGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                               java.util.function.BooleanSupplier hungry,java.util.function.Consumer<AbstractFish> took) {
        this(mob,busy,speed,hungry,took,null);
    }
    /** R397. The same goal for an animal that will also take EGGS.
     *
     *  A bear standing in a rapid with nothing coming past it turns the gravel over, and what it finds there is a
     *  redd. That is the requirement's own sentence -- "a bear (R304) turns them over" -- and it goes here rather than
     *  in a goal of its own because this goal is ALREADY the animal standing in the shallows of a spawning stream
     *  waiting for food; a second goal would be a second way to stand in the same water.
     *
     *  @param robbed the nest it turned over, or null for an animal that does not eat eggs. */
    public FishTheShallowsGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                               java.util.function.BooleanSupplier hungry,java.util.function.Consumer<AbstractFish> took,
                               java.util.function.Consumer<BlockPos> robbed) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.hungry=hungry;this.took=took;this.robbed=robbed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(--station_look>0) return false;
        station_look=STATION_EVERY;
        if(!hungry.getAsBoolean()) return false;
        station=findStation();
        return station!=null;
    }
    @Override public boolean canContinueToUse() {return station!=null&&waited<PATIENCE&&walking<WALK_LIMIT&&hungry.getAsBoolean();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {waited=0;walking=0;swipe=0;prey=null;busy.setDoing(MobBehaviour.Doing.FISH);}
    @Override public void stop() {
        station=null;prey=null;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(station==null) return;
        var level=(ServerLevel)mob.level();
        if(!mob.blockPosition().closerThan(station,1.6)) {
            walking++;
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(station.getX()+.5,station.getY(),station.getZ()+.5,speed);
            busy.setDoing(MobBehaviour.Doing.FISH);
            return;
        }
        mob.getNavigation().stop();
        waited++;
        if(swipe>0) {
            busy.setDoing(MobBehaviour.Doing.SWIPE);
            busy.setDoingPhase(1-swipe/(float)SWIPE_TICKS);
            // The fish is taken at the BOTTOM of the swipe, not when it starts: a swipe that connected on its first
            // frame would land before the paw had moved, which is the thing that makes a strike read as a strike.
            if(--swipe==0) land(level);
            return;
        }
        busy.setDoing(MobBehaviour.Doing.FISH);
        // The wait. A look every half second over two and a half blocks, and nothing else at all.
        if(--look>0) return;
        look=LOOK_EVERY;
        prey=nearestFish();
        if(prey==null) {rob(level);return;}
        MobBehaviour.face(mob,prey);
        swipe=SWIPE_TICKS;
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.7F,.8F);
    }

    /** The paw comes down. It misses unless the fish is still in reach, which is what makes a fish that is moving hard
     *  to catch and a pool packed with them easy. */
    private void land(ServerLevel level) {
        busy.setDoing(MobBehaviour.Doing.FISH);
        if(prey==null||!prey.isAlive()||prey.distanceToSqr(mob)>REACH*REACH*1.4) {prey=null;return;}
        var caught=prey;prey=null;
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH_HIGH_SPEED,SoundSource.NEUTRAL,.9F,1.1F);
        took.accept(caught);
    }

    /** R397. Nothing came past, so it turns the gravel over instead. The nest has to be within a paw's reach of where
     *  the animal is already standing, and it has to be UNGUARDED -- a hen over her own redd sees this animal off, and
     *  {@link org.realisticworldgen.fabric.Redds#rob} asks that before it takes anything. Costs nothing at all on a
     *  river with no redds in it, because the only thing it does then is read a few blocks it is standing in. */
    private void rob(ServerLevel level) {
        if(robbed==null||station==null) return;
        var nest=org.realisticworldgen.fabric.Redds.rob(level,station,org.realisticworldgen.fabric.Redds.ROB_REACH);
        if(nest==null) return;
        mob.getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.5,nest.getZ()+.5);
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.6F,.7F);
        robbed.accept(nest);
    }

    /** A live fish the bear may take: a giant catfish is too big and lies on the bed, nothing in the mod takes it. */
    public static boolean takeable(AbstractFish fish) {
        return fish.isAlive()&&!(fish instanceof org.realisticworldgen.fabric.fauna.Catfish c&&c.isGiant());
    }

    private AbstractFish nearestFish() {
        AbstractFish best=null;double closest=REACH*REACH;
        for(var fish:mob.level().getEntitiesOfClass(AbstractFish.class,mob.getBoundingBox().inflate(REACH))) {
            if(!takeable(fish)) continue;
            double d=fish.distanceToSqr(mob);
            if(d<closest) {closest=d;best=fish;}
        }
        return best;
    }

    /** Shallow water to stand in with fast or falling water beside it: a rapid's tail or the foot of a fall, never a
     *  pond. Walked as expanding shells so the usual case -- an animal already on the bank -- is a few block reads. */
    private BlockPos findStation() {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=STATION_RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-4;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                    // Standable: water at the feet, air at the head, solid under it.
                    if(level.getFluidState(cursor.above(WADEABLE)).is(FluidTags.WATER)) continue;
                    if(!level.getBlockState(cursor.below()).isSolid()) continue;
                    if(fastBeside(cursor)) return cursor.immutable();
                }
            }
        }
        return null;
    }
    /** Falling water within a few blocks: the mod's own falls are columns of water standing above the river's surface,
     *  so a block of water with water above it and air beside that is a sheet. This is also what tells a rapid from a
     *  pool without asking the model, which matters because a bear is standing in the river and not reading a map. */
    private boolean fastBeside(BlockPos at) {
        var level=mob.level();
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-FAST_LOOK;dx<=FAST_LOOK;dx++) for(int dz=-FAST_LOOK;dz<=FAST_LOOK;dz++) {
            for(int dy=0;dy<=4;dy++) {
                cursor.set(at.getX()+dx,at.getY()+dy+1,at.getZ()+dz);
                if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                // Water standing a block or more above the station's own surface is falling or heaped: fast water.
                if(dy>=1) return true;
                // Or water that is visibly flowing rather than a still source.
                if(!level.getFluidState(cursor).isSource()) return true;
            }
        }
        return false;
    }

    /** Where it is standing, for an animal that wants to draw itself in the water or remember a good pool. */
    public BlockPos station() {return station;}
}
