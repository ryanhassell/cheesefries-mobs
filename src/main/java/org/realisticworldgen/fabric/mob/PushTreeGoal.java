package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** BIG FAUNA BF-B6 (1.7, 2.5). THE PUSHED TREE: now and then an elephant leans on a SMALL natural tree until it goes over.
 *
 *  <p><b>Which tree.</b> {@link #analyse}: a tree is the logs connected to the one it leans on (one block, 26 neighbours) and the leaves
 *  held by them. It is pushed only when it is {@link Verdict#OK}: standing on ground, AT MOST {@link #MAX_LOGS} logs in all (the vanilla
 *  acacia is a bent trunk and one or two branches), every leaf {@code persistent=false} (a hedge a player planted is not a tree), and every
 *  block within {@link NaturalSite#RADIUS} of its base natural (a plank, a cobblestone, a brick, a torch or a stripped log refuses it).
 *
 *  <p><b>What changes.</b> Only through {@link NaturalSite} (griefing, the natural cube, the per-chunk and per-day {@link #QUOTA}) and
 *  {@link TreePushes} (two per chunk EVER). The logs are laid on their side as ONE trunk on the ground, away from the elephant
 *  ({@link #layout}); the leaves are broken with vanilla drops. A herd pushes one tree a day: every elephant near the one that pushed is held
 *  off for a day ({@link Pusher#setNextPush}).
 *
 *  <p>The pure rules are static (a test calls them); the goal only reads the world into them. Generic over the animal. */
public final class PushTreeGoal extends Goal {
    /** BF claim kinds start at 64; 77 is BF-B6's second. */
    public static final byte CLAIM=77;
    public static final int CAPACITY=1;
    /** The most logs a pushable tree may have, and the most leaves it may hold. */
    public static final int MAX_LOGS=10,MAX_LEAVES=160;
    /** A leaf belongs to the tree only within this many blocks of one of its logs (a neighbouring crown is not this tree's). */
    public static final int LEAF_REACH=4;
    /** How far a tree is looked for, up and down, and the ticks between two looks. */
    public static final int REACH=14,DY=3,LOOK_EVERY=60;
    /** A look finds a tree to push with this chance (1 in n): "now and then". */
    public static final int ONE_IN=4;
    /** The push: ticks in all, and the tick the tree goes over (the lean is the key pose before it). */
    public static final int PUSH_TICKS=70,FALL_AT=45;
    public static final long DAY_TICKS=SiteLedger.DAY_TICKS;
    /** Every elephant within this many blocks of the one that pushed is held off for a day (one tree per herd per day). */
    public static final double HERD=24;
    /** One push per chunk per day, three per level per day. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("tree_push",1,3);

    public enum Verdict {OK,NOT_A_TREE,TOO_BIG,PERSISTENT_LEAF,UNNATURAL;public boolean ok() {return this==OK;}}
    public record Tree(Verdict verdict,BlockPos base,List<BlockPos> logs,List<BlockPos> leaves) {}

    /** What an animal that pushes trees tells the goal and the model. */
    public interface Pusher {
        long nextPush();
        void setNextPush(long time);
        /** The tick of the push in progress, or -1 when none (the animal syncs it). */
        void setPushTick(int tick);
        boolean calm();
        /** Whether it is the kind that pushes (an adult). */
        boolean mayPush();
        /** Only cells actually laid by this push. No search of nearby builds. */
        default void treeDown(List<BlockPos> laid,BlockState trunk,long now) {}
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    private static boolean plainLog(BlockState state) {return state.is(BlockTags.LOGS)&&NaturalSite.natural(state);}

    /** The tree that includes the log at {@code start}, and whether it may be pushed. */
    public static Tree analyse(Function<BlockPos,BlockState> at,BlockPos start) {
        var first=at.apply(start);
        if(!plainLog(first)) return fail(Verdict.NOT_A_TREE,start);
        var logs=new ArrayList<BlockPos>();
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        queue.add(start.immutable());seen.add(start.immutable());
        while(!queue.isEmpty()) {
            var p=queue.poll();
            logs.add(p);
            if(logs.size()>MAX_LOGS) return fail(Verdict.TOO_BIG,start);
            for(int dx=-1;dx<=1;dx++) for(int dy=-1;dy<=1;dy++) for(int dz=-1;dz<=1;dz++) {
                if(dx==0&&dy==0&&dz==0) continue;
                var q=p.offset(dx,dy,dz);
                if(seen.contains(q)) continue;
                if(at.apply(q).is(first.getBlock())) {seen.add(q);queue.add(q);}
            }
        }
        BlockPos base=logs.get(0);
        for(var p:logs) if(p.getY()<base.getY()) base=p;
        var below=at.apply(base.below());
        if(!below.isSolid()||below.is(BlockTags.LOGS)) return fail(Verdict.NOT_A_TREE,base);
        // The leaves: those beside a log, and every leaf joined to them within reach of a log.
        var leaves=new ArrayList<BlockPos>();
        var leafSeen=new HashSet<BlockPos>();
        var leafQueue=new ArrayDeque<BlockPos>();
        for(var p:logs) for(int dx=-1;dx<=1;dx++) for(int dy=-1;dy<=1;dy++) for(int dz=-1;dz<=1;dz++) {
            var q=p.offset(dx,dy,dz);
            if(!leafSeen.contains(q)&&at.apply(q).is(BlockTags.LEAVES)) {leafSeen.add(q);leafQueue.add(q);}
        }
        while(!leafQueue.isEmpty()) {
            var p=leafQueue.poll();
            leaves.add(p);
            if(leaves.size()>MAX_LEAVES) return fail(Verdict.TOO_BIG,base);
            for(var d:Direction.values()) {
                var q=p.relative(d);
                if(leafSeen.contains(q)||!at.apply(q).is(BlockTags.LEAVES)||!nearLog(logs,q)) continue;
                leafSeen.add(q);leafQueue.add(q);
            }
        }
        for(var p:leaves) {
            var s=at.apply(p);
            if(s.hasProperty(BlockStateProperties.PERSISTENT)&&s.getValue(BlockStateProperties.PERSISTENT)) return fail(Verdict.PERSISTENT_LEAF,base);
        }
        for(int dx=-NaturalSite.RADIUS;dx<=NaturalSite.RADIUS;dx++) for(int dy=-NaturalSite.RADIUS;dy<=NaturalSite.RADIUS;dy++)
            for(int dz=-NaturalSite.RADIUS;dz<=NaturalSite.RADIUS;dz++) {
                if(!NaturalSite.natural(at.apply(base.offset(dx,dy,dz)))) return fail(Verdict.UNNATURAL,base);
            }
        return new Tree(Verdict.OK,base,List.copyOf(logs),List.copyOf(leaves));
    }
    private static Tree fail(Verdict v,BlockPos base) {return new Tree(v,base,List.of(),List.of());}
    private static boolean nearLog(List<BlockPos> logs,BlockPos q) {
        for(var l:logs) {
            if(Math.abs(l.getX()-q.getX())<=LEAF_REACH&&Math.abs(l.getY()-q.getY())<=LEAF_REACH&&Math.abs(l.getZ()-q.getZ())<=LEAF_REACH) return true;
        }
        return false;
    }

    /** The cells the fallen trunk lies on: {@code count} cells in a row from the cell beside the base, away along {@code away}, at the
     *  base's height. */
    public static List<BlockPos> layout(BlockPos base,Direction away,int count) {
        var cells=new ArrayList<BlockPos>(count);
        for(int i=1;i<=count;i++) cells.add(base.relative(away,i));
        return cells;
    }
    /** The whole of "one a day": due once the game time has reached the animal's next time. */
    public static boolean due(long now,long nextPush) {return now>=nextPush;}
    public static long next(long now,int jitter) {return now+DAY_TICKS+Math.max(0,jitter);}

    /** A standing cell beside the foot of a pushable tree: a horizontal neighbour that is the base of an {@link Verdict#OK} tree. */
    public static boolean besideTree(Function<BlockPos,BlockState> at,BlockPos stand) {
        for(var side:Direction.Plane.HORIZONTAL) {
            var n=stand.relative(side);
            if(!plainLog(at.apply(n))||at.apply(n.below()).is(BlockTags.LOGS)) continue;
            var tree=analyse(at,n);
            if(tree.verdict().ok()&&tree.base().equals(n)) return true;
        }
        return false;
    }
    /** The destination: a standing cell beside a pushable tree, claimed with capacity 1. Null when none. */
    public static BlockPos findStand(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,CLAIM,CAPACITY,who,from,REACH,DY,random,valid,now);
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Pusher who;
    private final double speed;
    private BlockPos stand;
    private int look,tick,walked;
    private boolean pushing,done;

    public PushTreeGoal(PathfinderMob mob,Pusher who,double speed) {
        this.mob=mob;this.who=who;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
        look=mob.getRandom().nextInt(LOOK_EVERY);
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!who.mayPush()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(20);
        var level=(ServerLevel)mob.level();
        if(!due(level.getGameTime(),who.nextPush())||!who.calm()||mob.isInWater()||!mob.onGround()) return false;
        if(mob.getRandom().nextInt(ONE_IN)!=0) return false;
        stand=findStand(new Spots.LevelEnv(level),Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),mob.getRandom(),
                c->level.getBlockState(c).isAir()&&besideTree(level::getBlockState,c),level.getGameTime());
        return stand!=null;
    }
    @Override public boolean canContinueToUse() {return stand!=null&&!done&&who.calm()&&(pushing||walked<400);}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {tick=0;walked=0;pushing=false;done=false;}
    @Override public void stop() {
        if(stand!=null) Spots.Claims.of(mob.level()).release(stand,CLAIM,mob.getUUID());
        if(pushing&&!done) who.setNextPush(mob.level().getGameTime()+DAY_TICKS/4);
        who.setPushTick(-1);
        stand=null;pushing=false;done=false;tick=0;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        // Guarded at the top: stop() nulls the stand, and this goal asks for every tick.
        var at=stand;
        if(at==null) return;
        var level=(ServerLevel)mob.level();
        if(!pushing) {
            walked++;
            double dx=at.getX()+.5-mob.getX(),dz=at.getZ()+.5-mob.getZ();
            if(dx*dx+dz*dz>1.8) {
                if(mob.getNavigation().isDone()||walked%20==0) Spots.Mover.of(mob).pathTo(at,speed);
                return;
            }
            pushing=true;tick=0;
            mob.getNavigation().stop();
        }
        mob.getNavigation().stop();
        who.setPushTick(tick);
        if(tick==FALL_AT) fell(level,at);
        if(++tick>=PUSH_TICKS) {
            who.setNextPush(next(level.getGameTime(),mob.getRandom().nextInt(2400)));
            done=true;
            who.setPushTick(-1);
        }
    }

    /** The tree beside {@code stand} goes over: re-read, then capped, then laid. */
    private void fell(ServerLevel level,BlockPos stand) {
        BlockPos base=null;
        for(var side:Direction.Plane.HORIZONTAL) {
            var n=stand.relative(side);
            if(plainLog(level.getBlockState(n))&&!level.getBlockState(n.below()).is(BlockTags.LOGS)) {base=n;break;}
        }
        if(base==null) return;
        var tree=analyse(level::getBlockState,base);
        if(!tree.verdict().ok()) return;
        long chunk=NaturalSite.chunk(tree.base());
        var pushes=TreePushes.of(level);
        if(!pushes.mayPush(chunk)) return;
        if(!NaturalSite.claim(level,tree.base(),QUOTA).ok()) return;
        pushes.count(chunk);
        var log=level.getBlockState(tree.base());
        var away=Direction.getApproximateNearest(tree.base().getX()-mob.getX(),0,tree.base().getZ()-mob.getZ());
        for(var p:tree.logs()) level.removeBlock(p,false);
        var trunk=log.hasProperty(BlockStateProperties.AXIS)?log.setValue(BlockStateProperties.AXIS,away.getAxis()):log;
        var fresh=new ArrayList<BlockPos>();
        int laid=0;
        for(var cell:layout(tree.base(),away,tree.logs().size())) {
            var here=level.getBlockState(cell);
            if(!(here.isAir()||here.canBeReplaced()&&here.getFluidState().isEmpty())||!level.getBlockState(cell.below()).isSolid()) break;
            if(level.setBlock(cell,trunk,3)) fresh.add(cell);
            laid++;
        }
        // A log with no room to lie is dropped where the tree stood.
        for(int i=laid;i<tree.logs().size();i++) Block.popResource(level,tree.base(),new ItemStack(log.getBlock().asItem()));
        for(var leaf:tree.leaves()) level.destroyBlock(leaf,true);
        long now=level.getGameTime();
        for(var other:level.getEntitiesOfClass(PathfinderMob.class,mob.getBoundingBox().inflate(HERD),e->e instanceof Pusher)) {
            var member=(Pusher)other;
            member.setNextPush(next(now,0));
            if(!fresh.isEmpty()) member.treeDown(fresh,trunk,now);
        }
    }
}
