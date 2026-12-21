package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.WhaleFallBlocks;

import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** R293, R319, R366. WALKING TO SOMETHING DEAD AND STAYING THERE.
 *
 *  A scavenger is not a wanderer that happens to eat. What makes one read as a scavenger is that it CONVERGES: a dozen
 *  animals spread over a hundred metres of floor all turn the same way at once and arrive, and then they stay, which is
 *  the only reason a player ever sees more than one of them together. So the goal is a walk to a place and a long stop
 *  at it, and the interesting part is not the walk.
 *
 *  <h2>Where the dead thing comes from</h2>
 *  Two sources, asked in this order:
 *  <ol>
 *  <li>a WHALE FALL within reach ({@link WhaleFallBlocks#nearestFall}): arithmetic over the sited falls and a short list
 *      of the ones made in play, never a block scan. A fall answers every mouthful for as long as its flesh or bone
 *      stands, which is R319's "a feast that lasts";</li>
 *  <li>a dropped stack of FOOD lying within reach -- the meat a death drops (R311's dropped meat), or a raw cod a player
 *      lets go of on the deep floor, which has every isopod within {@link #REACH} blocks walking at him inside a few
 *      seconds. Each mouthful takes one item off the stack, and the stack despawns on vanilla's own item clock.</li>
 *  </ol>
 *
 *  <h2>Cheap by construction</h2>
 *  The item query is a box the size of {@link #REACH}, made at most once every {@link MobBehaviour#SEARCH_EVERY} ticks
 *  and ONLY while the animal is not already at something -- an animal that has found a body does no searching at all
 *  until it has finished with it. Nothing walks a chunk and nothing runs every tick. */
public class GatherGoal extends Goal {
    /** How far a scavenger smells a body: far enough that a drop draws a crowd, near enough that it is a local event. */
    public static final int REACH=16;
    /** How close it has to be to be AT the thing, in blocks, and how long one animal feeds before it takes a bite. */
    public static final double AT=1.4;
    public static final int BITE=60;

    private final PathfinderMob mob;
    private final double speed;
    private final int reach;
    private BlockPos body;
    /** Where it walks to and stands at: {@link #aim} of the body (the body itself unless an animal says otherwise). */
    private BlockPos target;
    private ItemEntity bait;
    private int search,bite,stay;
    /** How long it will stand at a body it cannot consume before it gives up on it, so nothing is stuck for ever. */
    private static final int STAY=400;

    public GatherGoal(PathfinderMob mob,double speed) {this(mob,speed,REACH);}
    public GatherGoal(PathfinderMob mob,double speed,int reach) {
        this.mob=mob;this.speed=speed;this.reach=reach;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        return look();
    }
    /** The two sources, cheapest first. */
    private boolean look() {
        var at=mob.blockPosition();
        body=WhaleFallBlocks.nearestFall(MobBehaviour.serverLevel(mob),at,reach);
        if(body!=null) {bait=null;return true;}
        bait=nearestBait(reach);
        if(bait==null) return false;
        body=bait.blockPosition();
        return true;
    }
    /** The nearest dropped stack of something the animal {@link #wants}. Food by default, not any item: a scavenger walks to a
     *  dead thing and not to a player's spilled cobblestone. */
    protected final ItemEntity nearestBait(double vertical) {
        return nearest(mob.level().getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(reach,vertical,reach),this::wants),
                entity->entity.distanceToSqr(mob),reach*reach,this::wants);
    }
    /** Pure: the nearest of {@code found} that {@code wants} accepts and that is closer than the square root of
     *  {@code closest}; the first of equals. */
    static <T> T nearest(List<? extends T> found,ToDoubleFunction<T> distSqr,double closest,Predicate<T> wants) {
        T best=null;
        for(T entity:found) {
            if(!wants.test(entity)) continue;
            double d=distSqr.applyAsDouble(entity);
            if(d<closest) {closest=d;best=entity;}
        }
        return best;
    }

    // ---------------------------------------------------------------- the hooks (MORE FAUNA MF-G0g)
    // Three protected hooks, whose defaults are exactly what this goal did before they existed, so the giant isopod is bit for
    // bit the same. An animal that wants more (the hagfish's CarcassGoal, the reef shark's ChumGoal) overrides them instead of
    // writing a second finder of dropped food.

    /** Where to walk to and stand at for {@code body}: the body by default. An animal that spreads over a body (a claimed cell
     *  within a block or two of it) answers that cell. Asked when a body is first chosen and again whenever a dropped stack
     *  moves to another block, never every tick, so an answer that claims a cell is not claimed again each tick. */
    protected BlockPos aim(BlockPos body) {return body;}
    /** Whether {@code body} still has something to feed on when there is no dropped stack: a whale fall with flesh or bone on it
     *  by default. */
    protected boolean feedsAt(ServerLevel level,BlockPos body) {return WhaleFallBlocks.isFall(level,body);}
    /** Whether a dropped stack is something this animal comes to: anything with a food component by default
     *  ({@link #edible}). The hagfish takes meat, the reef shark raw fish only. */
    protected boolean wants(ItemEntity item) {return edible(item);}

    /** Pure: what one mouthful comes to. {@code bait} is a dropped stack being worked, {@code baitAlive} whether it still exists,
     *  {@code fallFeeds} whether the fall it stands at still has flesh or bone. */
    enum Mouthful {FED,DONE,NONE}
    static Mouthful mouthful(boolean bait,boolean baitAlive,boolean fallFeeds) {
        if(!bait) return fallFeeds?Mouthful.FED:Mouthful.DONE;
        return baitAlive?Mouthful.FED:Mouthful.NONE;
    }

    /** Whether a dropped stack is something dead. Vanilla says so itself: an item with a food component is something
     *  that was alive, and asking the component rather than a list of items means anything any mod calls food works. */
    public static boolean edible(ItemEntity entity) {
        return entity.isAlive()&&entity.getItem().has(net.minecraft.core.component.DataComponents.FOOD);
    }

    @Override public boolean canContinueToUse() {
        if(body==null||!mob.isAlive()) return false;
        if(bait!=null&&(!bait.isAlive()||bait.level()!=mob.level())) return false;
        return stay>0;
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        stay=STAY;bite=BITE;
        target=aim(body);
        mob.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,speed);
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.SCAVENGE);
    }
    @Override public void tick() {
        stay--;
        if(bait!=null&&!bait.blockPosition().equals(body)) {body=bait.blockPosition();target=aim(body);}
        if(!positioned(bait)) {
            if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(0);
            return;
        }
        stay=STAY;
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(1-bite/(float)BITE);
        if(--bite>0) return;
        bite=BITE;
        // The item can outlive the food it held. Recheck the animal and its own bait rules at the bite.
        if(bait!=null&&(!canContinueToUse()||bait.hasPickUpDelay()||bait.getItem().isEmpty()||!wants(bait))) {
            stay=0;
            return;
        }
        // R319. A whale fall answers every mouthful for as long as its flesh or bone stands, which is "a feast that
        // lasts"; a fall with nothing left on it lets the crowd go.
        var mouthful=mouthful(bait!=null,bait!=null&&bait.isAlive(),bait==null&&feedsAt(MobBehaviour.serverLevel(mob),body));
        if(bait==null) {
            if(mouthful==Mouthful.FED) fed();
            else stay=0;
            return;
        }
        if(mouthful==Mouthful.FED) consumeBait(bait);
    }
    /** True once the animal is in position for its next bite. A feeding cell
     * alone suffices for a large body. Small scavengers can close on a drop. */
    protected boolean positioned(ItemEntity food) {
        if(mob.distanceToSqr(target.getX()+.5,target.getY(),target.getZ()+.5)>AT*AT) {
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,speed);
            return false;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(body.getX()+.5,body.getY(),body.getZ()+.5);
        return true;
    }
    protected final boolean followingDrop() {return bait!=null;}
    protected final void resetBite() {bite=BITE;}

    /** Call only after the final validation. Publish a copy so clients see the reduced count. */
    protected final void consumeBait(ItemEntity item) {
        var stack=remainder(item.getItem());
        if(stack.isEmpty()) item.discard();
        else item.setItem(stack);
        fed();
    }
    static ItemStack remainder(ItemStack stack) {
        return stack.getCount()<=1?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-1);
    }
    /** What one mouthful does. Empty here; an animal that heals, grows or drops something says so by overriding it. */
    protected void fed() {}

    @Override public void stop() {
        body=null;target=null;bait=null;stay=0;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Busy busy) {busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);}
    }
    /** Whether the animal is standing at a body right now, which a model reads to draw it feeding. */
    public boolean gathering() {return body!=null&&target!=null&&mob.distanceToSqr(target.getX()+.5,target.getY(),target.getZ()+.5)<=AT*AT;}
}
