package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** R363, R366. GOING DOWN TO THE BOTTOM AND PLOUGHING IT: an animal that feeds by driving its face through the sea
 *  floor, and leaves the floor showing where it went.
 *
 *  {@link DigForageGoal} is the land half of this and is deliberately not reused. It wants air over the ground, walks
 *  to the patch on a path, and leaves churned earth; every one of those is wrong under water, where the animal has to
 *  DIVE to the floor, the floor is sediment rather than soil, and what is left behind is a shallow furrow with a
 *  cloud of silt over it rather than a hole. What the two share is the idea worth sharing -- work near the LAST piece
 *  of work, so the marks come as a TRAIL a player can follow rather than a scatter -- and that is copied deliberately
 *  and not by accident.
 *
 *  <h2>The furrow is the animal</h2>
 *  R363 asks for the rooting "leaving furrows in the sea floor and a cloud of silt", and R302 asks that an animal's
 *  work be left AT BLOCK SCALE so that "a player who never watches the animal still finds what it did". So the furrow
 *  is a real block, it persists, it deepens where the same patch is worked twice, and it runs in a line. A player
 *  swimming a frozen coast who finds a lane of ploughed sea bed has found a walrus herd without seeing one, which is
 *  the whole point of the thing being a block.
 *
 *  <h2>The silt is client-side and near</h2>
 *  A cloud of sediment is the loudest visual the behaviour has and it costs nothing: block particles thrown from the
 *  floor the animal is actually working, sent by the server only while the work is going on.
 *
 *  <h2>Cheap</h2>
 *  The search runs at most once every {@link #LOOK_EVERY} ticks and only when the animal is hungry; the descent is
 *  the navigation's problem; and the work itself is a counter with two block writes at the end of it. */
public final class RootSeabedGoal extends Goal {
    /** How often it may look for a bed, how far it looks, and how close it has to be to be working one. */
    public static final int LOOK_EVERY=120,RANGE=14,REACH=3;
    /** How long one furrow takes to plough and how many it ploughs before it goes up for air. A walrus works the
     *  bottom for a minute at a time and this is deliberately slow: it is the animal's WORK and not a block change. */
    public static final int ROOT_TICKS=64,IN_A_ROW=3;
    /** How far from the last furrow the next is looked for, so a fed animal leaves a LANE and not a patchwork. */
    public static final int TRAIL=4;

    private final PathfinderMob mob;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    private final Predicate<BlockState> floor;
    private final Supplier<BlockState> furrow;
    private final java.util.function.BiConsumer<BlockPos,Integer> rooted;
    private final java.util.function.Consumer<Float> working;
    private final SoundEvent snuffle;

    private BlockPos at,last;
    private int look,timer,made,walking;
    /** What the animal would rather root under: the furrows its herd has already worked, so it feeds on its own
     *  ground. Null for none. */
    private Predicate<BlockState> worked;
    /** How long it will swim at a patch it cannot get to before it gives the dive up. */
    public static final int WALK_LIMIT=300;
    /** Prefer floor under blocks this accepts: a herd's own furrows. Returns this goal, for building. */
    public RootSeabedGoal preferring(Predicate<BlockState> worked) {this.worked=worked;return this;}
    /** What the animal will not root beside: a hot vent, a fire. A floor with one of these within two blocks is never
     *  chosen -- measured, walruses rooting a bed with a magma vent in it lay on the vent and died of it. */
    private Predicate<BlockState> hazard;
    public RootSeabedGoal avoiding(Predicate<BlockState> hazard) {this.hazard=hazard;return this;}
    private boolean hazardous(net.minecraft.world.level.LevelReader level,BlockPos floor) {
        if(hazard==null) return false;
        var near=new BlockPos.MutableBlockPos();
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) for(int dy=-1;dy<=1;dy++)
            if(hazard.test(level.getBlockState(near.set(floor.getX()+dx,floor.getY()+dy,floor.getZ()+dz)))) return true;
        return false;
    }

    /** @param floor   what the animal will push its face into: sand, gravel, clay -- the caller's own list, because a
     *                 walrus and a grey whale disagree about mud.
     *  @param furrow  what is left on top of the worked floor.
     *  @param rooted  called with each finished furrow and how many it has made this dive, so the animal can eat,
     *                 leave a shell, or remember the lane.
     *  @param working 0 to 1 through the current furrow, for the model: R334 asks every named behaviour for its own
     *                 animation and this is the one R363 spends a clause on. */
    public RootSeabedGoal(PathfinderMob mob,double speed,java.util.function.BooleanSupplier hungry,
            Predicate<BlockState> floor,Supplier<BlockState> furrow,
            java.util.function.BiConsumer<BlockPos,Integer> rooted,java.util.function.Consumer<Float> working,
            SoundEvent snuffle) {
        this.mob=mob;this.speed=speed;this.hungry=hungry;this.floor=floor;this.furrow=furrow;
        this.rooted=rooted;this.working=working;this.snuffle=snuffle;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()||!mob.isInWater()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!hungry.getAsBoolean()) return false;
        at=find();
        return at!=null;
    }
    @Override public boolean canContinueToUse() {return at!=null&&made<IN_A_ROW&&walking<WALK_LIMIT&&mob.isInWater();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;made=0;walking=0;}
    @Override public void stop() {at=null;timer=0;working.accept(0F);mob.getNavigation().stop();}

    @Override public void tick() {
        if(at==null||!(mob.level() instanceof ServerLevel level)) return;
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY(),at.getZ()+.5);
        if(!mob.blockPosition().closerThan(at,REACH)) {
            walking++;
            working.accept(0F);
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(at.getX()+.5,at.getY()+1,at.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        working.accept(timer/(float)ROOT_TICKS);
        // The silt goes up the WHOLE time it is rooting. A cloud that appeared at the end would say "a block changed"
        // instead of "an animal is ploughing that patch", which is the difference R363 is actually asking for.
        if(timer%5==0) {
            var state=level.getBlockState(at);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),
                    at.getX()+.5,at.getY()+1.1,at.getZ()+.5,7,.45,.25,.45,.01);
            if(snuffle!=null&&timer%20==0)
                level.playSound(null,at,snuffle,SoundSource.NEUTRAL,.5F,.7F+mob.getRandom().nextFloat()*.2F);
        }
        if(++timer<ROOT_TICKS) return;
        timer=0;made++;walking=0;
        var over=at.above();
        // Only into STANDING water: the furrow is laid waterlogged, and laid into a running block it would make a source.
        // A furrow already there is its herd's own work and is the animal's to keep working: it is fed from it and the
        // block is left for the caller's rooted() to deepen, never flattened back to a first furrow.
        boolean already=worked!=null&&worked.test(level.getBlockState(over));
        if(floor.test(level.getBlockState(at))&&(already||level.getFluidState(over).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER))) {
            if(!already) level.setBlock(over,furrow.get(),3);
            rooted.accept(at,made);
            last=at;
        }
        at=find();
        if(at==null) made=IN_A_ROW;
    }

    /** Floor to plough, looked for near the LAST furrow first so the marks come as a lane. The scan is an expanding
     *  shell so the common case -- soft ground directly under the animal -- costs a handful of block reads. */
    private BlockPos find() {
        var level=mob.level();
        boolean onTrail=last!=null&&last.closerThan(mob.blockPosition(),RANGE);
        var from=onTrail?last:mob.blockPosition();
        int range=onTrail?TRAIL:RANGE;
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos fallback=null;
        for(int r=1;r<=range;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            for(int dy=-RANGE;dy<=1;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!floor.test(level.getBlockState(cursor))) continue;
                // The floor has to have water directly over it, or this is a beach and not a sea bed.
                if(!level.getFluidState(cursor.above()).is(FluidTags.WATER)) continue;
                if(hazardous(level,cursor)) continue;
                // Its own herd's furrows first: a bed under worked ground is taken at once; anything else is
                // remembered and taken only if nothing worked turns up in the rest of the shell.
                if(worked==null||worked.test(level.getBlockState(cursor.above()))) return cursor.immutable();
                if(fallback==null) fallback=cursor.immutable();
                break;
            }
        }
        if(fallback!=null) return fallback;
        if(last!=null) {last=null;return null;}
        return null;
    }
    /** How far through one furrow it is, 0 to 1, for anything that wants to watch rather than be told. */
    public float phase() {return at==null?0:timer/(float)ROOT_TICKS;}
    /** Whether it is down on the bottom working, which the model draws as the head down and the whiskers going. */
    public boolean rooting() {return at!=null&&mob.blockPosition().closerThan(at,REACH);}
}
