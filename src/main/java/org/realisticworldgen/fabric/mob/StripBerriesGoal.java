package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/** R304, R366. STRIPPING A BERRY BUSH, IN LATE SEASON.
 *
 *  R304: "it strips berries from bushes IN LATE SEASON", and the two halves are equally the requirement. The stripping
 *  is what a player watches -- a bush that was loaded is bare, and the animal is standing in it; the late season is
 *  what makes it mean something, because an animal that ate berries all year would be an animal with no year.
 *
 *  This is where a bear puts on the fat it dens with, so the goal reports what it ate and the animal decides what that
 *  is worth: see {@link org.realisticworldgen.fabric.BrownBear}, where berries in autumn are most of a year's
 *  condition and berries in spring are a snack.
 *
 *  Shared rather than the bear's own because every animal that eats fruit wants exactly this, and because the SEASON
 *  gate is the part everybody gets wrong -- it is supplied as a question the animal answers, so the goal never has to
 *  know what a year is. */
public final class StripBerriesGoal extends Goal {
    public static final int LOOK_EVERY=160,RANGE=14,REACH=2;
    /** How long a bush takes to strip, and how many in a row before it moves on. A bush is a mouthful; a patch is a
     *  meal, and R304's bear works a whole patch. */
    public static final int STRIP_TICKS=50,IN_A_ROW=6;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    /** Whether the animal wants berries at all right now: the animal's own hunger AND its own season. */
    private final java.util.function.BooleanSupplier wants;
    /** How many berries it got, so the animal can put on condition for it. */
    private final java.util.function.IntConsumer ate;
    private java.util.function.Predicate<BlockPos> nearKeeper;
    private BlockPos bush;
    private int look,timer,stripped,walking;
    /** How long it will walk at one bush it cannot reach before it gives the patch up. */
    public static final int WALK_LIMIT=200;
    // A search is spaced in selector calls. Allow another search even at one call per three ticks.
    private static final int RETRY_TICKS=4*LOOK_EVERY;
    private final Map<BlockPos,Integer> retryAt=new HashMap<>();

    public StripBerriesGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                            java.util.function.BooleanSupplier wants,java.util.function.IntConsumer ate) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.wants=wants;this.ate=ate;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    /** Companions check a smaller patch more often and take only one mouthful per outing. */
    public StripBerriesGoal nearKeeper(java.util.function.Predicate<BlockPos> inRange) {
        nearKeeper=inRange;
        return this;
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(!(mob.level() instanceof ServerLevel level)) return false;
        if(--look>0) return false;
        if(nearKeeper==null) look=LOOK_EVERY;
        if(!wants.getAsBoolean()||!NaturalSite.griefing(level)) return false;
        if(nearKeeper!=null) look=30;
        bush=find(level);
        return bush!=null;
    }
    @Override public boolean canContinueToUse() {
        return bush!=null&&stripped<IN_A_ROW&&walking<WALK_LIMIT&&wants.getAsBoolean()&&!LandStock.stocked(mob)
                &&mob.level() instanceof ServerLevel level&&NaturalSite.griefing(level)&&level.hasChunkAt(bush)
                &&(nearKeeper==null||nearKeeper.test(bush)&&ripe(level.getBlockState(bush)));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;stripped=0;walking=0;busy.setDoing(MobBehaviour.Doing.BROWSE);}
    @Override public void stop() {
        if(bush!=null&&walking>=WALK_LIMIT) retryAt.put(bush,mob.tickCount+RETRY_TICKS);
        bush=null;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(bush==null) return;
        if(nearKeeper!=null&&!canContinueToUse()) {stop();return;}
        var level=(ServerLevel)mob.level();
        mob.getLookControl().setLookAt(bush.getX()+.5,bush.getY()+.5,bush.getZ()+.5);
        if(!mob.blockPosition().closerThan(bush,REACH)) {
            if(walking++%10==0&&mob.getNavigation().isDone())
                mob.getNavigation().moveTo(bush.getX()+.5,bush.getY(),bush.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.BROWSE);
        busy.setDoingPhase(timer/(float)STRIP_TICKS);
        if(++timer<STRIP_TICKS) return;
        // The rule or the animal's ownership can change between the selector check and this bite.
        if(!canContinueToUse()||!mayPick(level,bush)||!clearBite(level,bush)) {stop();return;}
        timer=0;stripped++;walking=0;
        var state=level.getBlockState(bush);
        if(ripe(state)) {
            int age=state.getValue(SweetBerryBushBlock.AGE);
            // The bush is STRIPPED, not broken: it is left bare and it grows back, which is what makes a patch a place
            // an animal comes back to rather than a resource it destroys.
            if(!level.setBlockAndUpdate(bush,state.setValue(SweetBerryBushBlock.AGE,1))) {stop();return;}
            level.playSound(null,bush,SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,SoundSource.NEUTRAL,.8F,.9F);
            ate.accept(age);
        }
        bush=nearKeeper==null?find(level):null;
        if(bush==null) stripped=IN_A_ROW;
    }

    /** A bush with berries on it. Age 2 is a few and age 3 is loaded; age 1 and 0 are bare and not worth walking to. */
    public static boolean ripe(BlockState state) {
        return state.is(Blocks.SWEET_BERRY_BUSH)&&state.hasProperty(BlockStateProperties.AGE_3)
                &&state.getValue(SweetBerryBushBlock.AGE)>=2;
    }

    private boolean mayPick(ServerLevel level,BlockPos pos) {
        return (nearKeeper==null||nearKeeper.test(pos))
                &&level.getWorldBorder().isWithinBounds(pos)&&!RaidNestGoal.protectedSpawn(level,pos)
                &&mob.mayInteract(level,pos)&&level.mayInteract(mob,pos);
    }

    private boolean clearBite(ServerLevel level,BlockPos pos) {
        // A diagonal neighbour can be behind a solid corner, even within two blocks.
        return NaturalSite.loaded(level,pos)&&level.clip(new ClipContext(mob.getEyePosition(),Vec3.atCenterOf(pos),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob)).getType()==HitResult.Type.MISS;
    }

    private BlockPos find(ServerLevel level) {
        retryAt.values().removeIf(tick->mob.tickCount>=tick);
        var from=mob.blockPosition();
        if(level.hasChunkAt(from)&&ripe(level.getBlockState(from))&&mayPick(level,from)&&clearBite(level,from)) return from;
        var cursor=new BlockPos.MutableBlockPos();
        int radius=nearKeeper==null?RANGE:8;
        for(int r=1;r<=radius;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                if(!level.hasChunk((from.getX()+dx)>>4,(from.getZ()+dz)>>4)) continue;
                for(int dy=-3;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!ripe(level.getBlockState(cursor))) continue;
                    // A failed walk need not prevent a bite if the animal got close by another route.
                    boolean close=from.closerThan(cursor,REACH);
                    if(!close&&retryAt.containsKey(cursor)) continue;
                    if(mayPick(level,cursor)&&(!close||clearBite(level,cursor))) return cursor.immutable();
                }
            }
        }
        return null;
    }
}
