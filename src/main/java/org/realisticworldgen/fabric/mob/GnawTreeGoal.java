package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.BeaverForestry;
import org.realisticworldgen.fabric.BeaverPond;
import org.realisticworldgen.fabric.GnawedStumpBlock;
import org.realisticworldgen.fabric.StreamLife;
import org.realisticworldgen.fabric.WoodChipsBlock;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R301, R302, R334. FELLING A TREE, OVER SEVERAL PASSES, TOWARD THE WATER.
 *
 *  This is the first clause of R301 and the one everything else in the animal depends on: "It fells trees -- gnawing a
 *  trunk over several passes, leaving the pointed stump and the chips, and dropping the tree toward the water -- cuts
 *  the trunk into logs and drags them to the stream."
 *
 *  <h2>Several passes, and the passes are IN THE WORLD</h2>
 *  {@link #PASSES} sittings of {@link #PASS_TICKS} each, and each one leaves its mark: the trunk's bottom block
 *  becomes a {@link GnawedStumpBlock} with a deeper waist, and another layer of {@link WoodChipsBlock} goes down round
 *  its foot. So the work is not an animation with a result at the end of it -- it is a state of the world that a
 *  player can walk up to, read, leave, and come back to. A half-gnawed trunk with a heap of white chips under it says
 *  that a beaver is working here and will be back, which is the single most valuable thing R302 asks for.
 *
 *  <h2>Toward the water, and it LIES THERE</h2>
 *  When the last pass goes through, the standing trunk comes down and is laid out along the ground as a line of logs
 *  running toward the nearest water -- {@link #fell}. That is the requirement's "dropping the tree toward the water",
 *  and it is also the whole of "cuts the trunk into logs and drags them", because the lying trunk IS the pile of logs:
 *  {@link HaulLogGoal} takes them off it one at a time. A player who arrives between the two sees a felled tree lying
 *  pointed at the stream with its crown gone, which is exactly what a beaver's wood looks like.
 *
 *  <h2>Cheap</h2>
 *  The search is expanding shells and happens once per tree, not once per tick; the rest of the goal is a counter and
 *  one set-block a pass. Between trees the goal costs one integer compare. */
public final class GnawTreeGoal extends Goal {
    /** How many sittings it takes to put a tree down, and how long each sitting is in ticks. Eight passes of six
     *  seconds -- most of an in-game minute on ONE tree, and that is the point: R301 asks for a colony that works
     *  "over days", and a day is made of trees. Long enough that a player finds the work half done more often than
     *  they find it finished; short enough that one tree can be watched through from start to finish. */
    public static final int PASSES=8,PASS_TICKS=120;
    /** Ticks between one bite of the teeth and the next. The sound is on this beat, and R378's chips on the client read
     *  the same beat back out of the synchronised phase, so the two cannot drift apart. */
    public static final int BITE_EVERY=9;
    /** How far it will go for a tree, and how close the tree has to be to water to be worth cutting. A beaver does not
     *  work more than a few tens of blocks from the water, because on land it is slow and everything eats it. */
    public static final int RANGE=22,FROM_WATER=14;
    /** The tallest trunk it will take down and the shortest worth taking, in blocks. */
    public static final int TALLEST=14,SHORTEST=4;
    /** How often it looks for a tree when it has none. */
    public static final int THINK_EVERY=80;
    /** How long a refused tree stays refused before it is looked at again: two in-game minutes. */
    private static final int REFUSED_FOR=2400;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    /** Whether the colony wants wood at all: a dam that is finished and a raft that is full stop the cutting, which is
     *  what keeps a colony from stripping a wood it does not need. */
    private final BooleanSupplier wanted;
    /** Told when a tree goes down, with the stump, so the animal remembers where its wood is lying. */
    private final java.util.function.Consumer<BlockPos> felled;
    /** The colony's ledger key (the dam keystone, or a wander key before there is a dam): RIVER-LIFE 3.11. */
    private final java.util.function.LongSupplier colony;
    /** Trees the forestry rules refused, by stump, until a game time: the shy-of scan is about five thousand block reads,
     *  so a refused tree is not re-scanned every eighty ticks. Bounded. */
    private final java.util.HashMap<Long,Long> refused=new java.util.HashMap<>();
    private int think,pass,timer,walked;

    public GnawTreeGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                        BooleanSupplier wanted,java.util.function.Consumer<BlockPos> felled,java.util.function.LongSupplier colony) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.wanted=wanted;this.felled=felled;this.colony=colony;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!wanted.getAsBoolean()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        var tree=keeps.kept();
        if(tree!=null&&gnawable(mob.level().getBlockState(tree)))
            return refused.getOrDefault(tree.asLong(),0L)<=mob.level().getGameTime();
        tree=find();
        if(tree==null) return false;
        keeps.keep(tree);
        pass=0;
        return true;
    }
    @Override public boolean canContinueToUse() {
        var tree=keeps.kept();
        return !gaveUp()&&wanted.getAsBoolean()&&tree!=null&&gnawable(mob.level().getBlockState(tree));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=walked=0;busy.setDoing(MobBehaviour.Doing.GNAW);}
    @Override public void stop() {
        timer=0;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        var tree=keeps.kept();
        if(tree==null||gaveUp()) return;
        var level=(ServerLevel)mob.level();
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so a log that was broken or replaced
        // since must not be overwritten with a gnawed stump.
        if(!gnawable(level.getBlockState(tree))) return;
        mob.getLookControl().setLookAt(tree.getX()+.5,tree.getY()+.5,tree.getZ()+.5);
        if(!mob.blockPosition().closerThan(tree,2)) {
            // A failed path can finish immediately. Don't ask for the same path every tick
            // or block the colony's other goals on a tree across an impassable bank.
            var step=approach(mob.isBaby(),walked++,pass);
            if(step==Approach.OTHER_TREE||step==Approach.PAUSE) {
                remember(tree,level.getGameTime());
                if(step==Approach.OTHER_TREE) keeps.keep(null);
                mob.getNavigation().stop();
                return;
            }
            if(step==Approach.PATH&&mob.getNavigation().isDone())
                mob.getNavigation().moveTo(tree.getX()+.5,tree.getY(),tree.getZ()+.5,speed);
            busy.setDoing(MobBehaviour.Doing.IDLE);
            return;
        }
        walked=0;
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.GNAW);
        busy.setDoingPhase(timer/(float)PASS_TICKS);
        // The teeth, on a beat rather than every tick: the sound IS the behaviour at a distance, and R378 hangs the
        // flying chips off the same phase on the client rather than off a clock of its own.
        if(timer%BITE_EVERY==0) level.playSound(null,tree,org.realisticworldgen.fabric.AtmosphereContent.voice("beaver","gnaw"),
                SoundSource.NEUTRAL,.48F,.92F+mob.getRandom().nextFloat()*.16F);
        if(++timer<PASS_TICKS) return;
        timer=0;
        // The selector can skip canContinueToUse on the very tick a rule or quota changes.
        if(!wanted.getAsBoolean()) return;
        // The pass leaves its mark: a deeper waist and another layer of chips.
        // The waist deepens over the passes but never reaches the FELLED state before the tree is down: FELLED is what
        // ends gnawable(), and the old deeper-per-pass hit it on pass four of eight and dropped the tree.
        var state=level.getBlockState(tree);
        int was=state.getBlock() instanceof GnawedStumpBlock?state.getValue(GnawedStumpBlock.GNAW):0;
        var next=StreamLife.GNAWED_STUMP.defaultBlockState().setValue(GnawedStumpBlock.GNAW,waist(was,pass+1));
        level.setBlock(tree,next,Block.UPDATE_ALL);
        chips(level,tree);
        if(++pass<PASSES) return;
        pass=0;
        keeps.keep(null);
        // The last look before the tree comes down: a player may have built beside it while it was being gnawed, and a
        // sibling may have taken the day's last felling (RIVER-LIFE 3.11).
        long key=colony.getAsLong();
        var way=wayFor(level,tree);
        var verdict=BeaverForestry.judgeAt(level,tree,way);
        if(!verdict.ok()||!BeaverForestry.mayCut(level,key)) {
            remember(tree,level.getGameTime());
            return;
        }
        var felling=BeaverForestry.fell(level,tree,way,level.getGameTime());
        BeaverForestry.ledger(level).record(key,level.getGameTime(),felling);
        felled.accept(tree);
    }

    private boolean gaveUp() {return walked>StripLogGoal.WALK_TICKS&&!mob.isBaby();}

    enum Approach {PATH,WAIT,OTHER_TREE,PAUSE}
    static Approach approach(boolean baby,int walked,int passes) {
        if(baby) return Approach.PATH;
        // A partial stump isn't a fresh log. Keep its location so work can resume after the refusal.
        if(walked>=StripLogGoal.WALK_TICKS) return passes==0?Approach.OTHER_TREE:Approach.PAUSE;
        return walked%20==0?Approach.PATH:Approach.WAIT;
    }

    /** The waist after {@code done} passes (1 to PASSES) of a trunk whose stump is at {@code was} (0 for a bare log):
     *  never backwards, never FELLED before the tree is down. */
    public static int waist(int was,int done) {
        return Math.max(was,Math.min(GnawedStumpBlock.FELLED-1,1+done*(GnawedStumpBlock.FELLED-1)/PASSES));
    }

    /** Way a tree is dropped: toward the nearest water, or any way if there is none. */
    private Direction wayFor(ServerLevel level,BlockPos stump) {
        var water=MobBehaviour.nearestWater(level,stump,FROM_WATER,4,2);
        var way=water==null?Direction.Plane.HORIZONTAL.getRandomDirection(mob.getRandom())
                :Direction.getApproximateNearest(water.getX()-stump.getX(),0,water.getZ()-stump.getZ());
        return way.getAxis().isVertical()?Direction.NORTH:way;
    }
    private void remember(BlockPos stump,long now) {
        if(refused.size()>256) refused.clear();
        refused.put(stump.asLong(),now+REFUSED_FOR);
    }

    /** A litter of chips round the foot of the trunk, deepening with every pass. */
    private void chips(ServerLevel level,BlockPos tree) {
        for(var way:Direction.Plane.HORIZONTAL) {
            var at=tree.relative(way);
            var here=level.getBlockState(at);
            if(!here.isAir()&&!(here.getBlock() instanceof WoodChipsBlock)&&!here.is(Blocks.WATER)) continue;
            if(!level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)) continue;
            // Wet only in STANDING water: a litter laid waterlogged into a running trickle would make a source of it.
            boolean wet=level.getFluidState(at).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
            if(mob.getRandom().nextInt(3)!=0) continue;
            level.setBlock(at,WoodChipsBlock.more(here,wet),Block.UPDATE_ALL);
        }
    }

    /** A trunk the animal is in the middle of, or one it may start on. */
    private static boolean gnawable(BlockState state) {
        return state.is(BlockTags.LOGS)||state.getBlock() instanceof GnawedStumpBlock&&!GnawedStumpBlock.felled(state);
    }

    /** A standing tree within reach of the water: walked as expanding shells, so the tree the animal is already
     *  beside costs a handful of block reads, and done once per tree rather than once per tick. */
    private BlockPos find() {
        var level=mob.level();
        var server=(ServerLevel)level;
        long now=server.getGameTime();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-4;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.getBlockState(cursor).is(BlockTags.LOGS)) continue;
                    // The bottom of a standing tree: ground under it, more wood over it.
                    if(!BeaverPond.naturalFloor(level.getBlockState(cursor.below()))) continue;
                    int tall=0;
                    for(int up=1;up<=TALLEST;up++) if(level.getBlockState(cursor.above(up)).is(BlockTags.LOGS)) tall++; else break;
                    if(tall<SHORTEST-1) continue;
                    var here=cursor.immutable();
                    // Natural trees only, and only where nobody lives (RIVER-LIFE 3.11); refused trees are not re-scanned.
                    if(refused.getOrDefault(here.asLong(),0L)>now) continue;
                    if(MobBehaviour.nearestWater(level,here,FROM_WATER,5,2)==null) continue;
                    if(!BeaverForestry.judgeAt(server,here,wayFor(server,here)).ok()) {remember(here,now);continue;}
                    return here;
                }
            }
        }
        return null;
    }
}
