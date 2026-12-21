package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.EnumSet;
import java.util.function.BiFunction;

/** R304, R305, R366. MARKING A TREE, AND COMING BACK TO THE SAME ONE.
 *
 *  R304: "it rakes claw marks down a tree at the edge of its range AND RETURNS TO THE SAME TREE". The second half is
 *  the whole requirement. A bear that clawed a different trunk every time would leave scratches scattered through a
 *  wood and mean nothing; a bear that keeps ONE tree leaves a landmark, and a player who finds a marked trunk has found
 *  a bear's range and can wait there. R305's boar rubbing the mud off on the same tree beside its wallow is the same
 *  behaviour with a different animal on it, which is why this is shared.
 *
 *  <h2>Remembering</h2>
 *  The tree is the animal's, through {@link MobBehaviour.Keeps}, so it survives the goal stopping and starting and is
 *  saved with the animal. Choosing one is done once: a big trunk at the EDGE of where the animal has been, standing
 *  clear, tall enough to mark. After that it walks back to it however far it has wandered.
 *
 *  <h2>What it leaves</h2>
 *  A mark block on the side of the trunk, placed by a function the animal supplies, so a bear leaves claw rakes and
 *  something else could leave a rub or a scent. Marking again DEEPENS the mark rather than replacing it, so an old
 *  bear's tree is visibly older than a young one's. */
public final class MarkTreeGoal extends Goal {
    /** How often it thinks about its tree, how far it will look for one, and how close it works. */
    public static final int THINK_EVERY=600,RANGE=28,REACH=2;
    /** How long a marking takes, and how tall the trunk must be to be worth marking. */
    public static final int MARK_TICKS=90,TRUNK=4;
    /** How often it comes back, in ticks: about every four minutes of being nearby. A landmark is visited, not lived
     *  at, and an animal that stood at its tree all day would never do anything else R304 asks for. */
    public static final int RETURN_EVERY=4800;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    /** Given the trunk and the side the animal is on, the mark to place, or null for nothing. */
    private final BiFunction<BlockPos,Direction,BlockState> mark;
    private int think,timer,since,walking;
    /** How long it will walk at its tree before it gives the visit up. */
    public static final int WALK_LIMIT=300;

    /** Whether the animal would mark a tree at all right now -- a cub has no tree of its own and an animal lying up
     *  does not get up to visit one. Asked AFTER the goal's own clock, so the clock keeps running while the answer is
     *  no and the animal does not have to wait out a whole RETURN_EVERY once it is grown. */
    private final java.util.function.BooleanSupplier wants;

    public MarkTreeGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                        java.util.function.BooleanSupplier wants,BiFunction<BlockPos,Direction,BlockState> mark) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.wants=wants;this.mark=mark;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    /** Called with the strike number (0-4) on every strike of the claw sharpening: the animal supplies its scratch sound. */
    private java.util.function.IntConsumer onRake=strike->{};
    public MarkTreeGoal onRake(java.util.function.IntConsumer onRake) {this.onRake=onRake;return this;}

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(!(mob.level() instanceof ServerLevel)) return false;
        since++;
        if(--think>0) return false;
        think=THINK_EVERY;
        if(!wants.getAsBoolean()) return false;
        if(since<RETURN_EVERY) return false;
        var tree=keeps.kept();
        // A saved tree can be far behind the animal. Don't load it to check the trunk or forget it on unload.
        if(tree!=null&&!ready(tree)) return false;
        if(tree==null||!trunk(mob.level().getBlockState(tree))) {
            tree=find();
            if(tree==null) return false;
            keeps.keep(tree);
        }
        return tree.closerThan(mob.blockPosition(),RANGE);
    }
    private boolean ready(BlockPos pos) {
        return mob.level().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }
    private boolean visitable(BlockPos tree) {
        return tree!=null&&tree.closerThan(mob.blockPosition(),RANGE)&&ready(tree);
    }
    @Override public boolean canContinueToUse() {return timer<MARK_TICKS&&walking<WALK_LIMIT&&visitable(keeps.kept());}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;walking=0;busy.setDoing(MobBehaviour.Doing.MARK);}
    @Override public void stop() {
        since=0;timer=0;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        var tree=keeps.kept();
        // A reduced selector tick may run after a teleport or unload without another continuation check.
        if(!visitable(tree)) {mob.getNavigation().stop();return;}
        var level=(ServerLevel)mob.level();
        mob.getLookControl().setLookAt(tree.getX()+.5,tree.getY()+1.5,tree.getZ()+.5);
        if(!mob.blockPosition().closerThan(tree,REACH)) {
            walking++;
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(tree.getX()+.5,tree.getY(),tree.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.MARK);
        busy.setDoingPhase(timer/(float)MARK_TICKS);
        // The visit plays the claw-sharpening animation squeezed into MARK_TICKS, so its five strikes land at the same
        // fractions of it: chips and the animal's scratch on each, the bark off the log on the third (BarkStrip).
        int from=timer*BarkStrip.RAKE_LENGTH/MARK_TICKS,to=(timer+1)*BarkStrip.RAKE_LENGTH/MARK_TICKS;
        int strike=BarkStrip.rakeBetween(from,to);
        if(strike>=0) {
            double hx=tree.getX()+.5+(mob.getX()-(tree.getX()+.5))*.45,hz=tree.getZ()+.5+(mob.getZ()-(tree.getZ()+.5))*.45;
            BarkStrip.rake(level,tree,strike,hx,hz);
            onRake.accept(strike);
        }
        if(++timer<MARK_TICKS) return;
        // The side the animal is standing on, so the rakes face the way it reared up.
        var side=Direction.getApproximateNearest(mob.getX()-(tree.getX()+.5),0,mob.getZ()-(tree.getZ()+.5));
        if(side.getAxis().isVertical()) side=Direction.NORTH;
        // Marked a metre or two up the trunk: a bear rears to do it, so the marks are above head height on the ground.
        for(int up=1;up<=2;up++) {
            var face=tree.above(up).relative(side);
            if(!ready(face)) continue;
            if(!level.getBlockState(face).isAir()&&!level.getBlockState(face).canBeReplaced()) continue;
            if(!trunk(level.getBlockState(tree.above(up)))) continue;
            var state=mark.apply(tree.above(up),side);
            if(state!=null) level.setBlock(face,state,3);
        }
    }

    /** A trunk worth marking: a log or a stem with wood above and below it, so it is a standing tree and not a fence
     *  post or a single decorative log. */
    private boolean trunk(BlockState state) {return state.is(BlockTags.LOGS);}

    /** A big clear trunk within range: walked as expanding shells, so a tree the animal is standing beside is found in
     *  a handful of block reads. Called once and then remembered for the rest of the animal's life. */
    private BlockPos find() {
        var level=mob.level();
        var from=mob.blockPosition();
        // Keep the ring order, but query each chunk just once. A ticket alone doesn't mean terrain is ready.
        int x0=(from.getX()-RANGE)>>4,z0=(from.getZ()-RANGE)>>4;
        int x1=(from.getX()+RANGE)>>4,z1=(from.getZ()+RANGE)>>4;
        var chunks=new LevelChunk[x1-x0+1][z1-z0+1];
        for(int cx=x0;cx<=x1;cx++) for(int cz=z0;cz<=z1;cz++)
            chunks[cx-x0][cz-z0]=level.getChunkSource().getChunkNow(cx,cz);
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=3;r<=RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                int x=from.getX()+dx,z=from.getZ()+dz;
                var chunk=chunks[(x>>4)-x0][(z>>4)-z0];
                if(chunk==null) continue;
                for(int dy=-3;dy<=2;dy++) {
                    cursor.set(x,from.getY()+dy,z);
                    if(!trunk(chunk.getBlockState(cursor))) continue;
                    if(!chunk.getBlockState(cursor.below()).isSolid()) continue;
                    int tall=0;
                    for(int up=0;up<TRUNK;up++) if(trunk(chunk.getBlockState(cursor.above(up)))) tall++; else break;
                    if(tall<TRUNK) continue;
                    return cursor.immutable();
                }
            }
        }
        return null;
    }
}
