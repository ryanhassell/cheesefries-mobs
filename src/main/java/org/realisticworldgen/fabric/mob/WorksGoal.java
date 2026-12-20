package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.BeaverForestry;
import org.realisticworldgen.fabric.BeaverPond;
import org.realisticworldgen.fabric.BeaverWorks;

import java.util.EnumSet;

/** R301, R302. THE WORKING HALF OF A BEAVER'S LIFE: carry a log to the works and put it in.
 *
 *  R301 gives a colony four things to build and one thing to keep mended, and every one of them is the same loop --
 *  pick up a cut log, take it to wherever the works needs it, and put it down. So there is one goal, and what it is
 *  building is decided by {@link BeaverWorks} from the state of the world:
 *  <ol>
 *  <li>A HOLE IN THE DAM comes first, always. R301: "it repairs the dam when it is broken, INCLUDING BY A PLAYER." A
 *      breach is just a missing block in a finished course, which is the same question as an unbuilt one, so the
 *      repair needed no separate behaviour -- it fell out of asking the dam what it is short of.</li>
 *  <li>THE NEXT COURSE of the dam, which is what raises the water.</li>
 *  <li>THE LODGE, once the dam holds a pond deep enough to swim under a wall.</li>
 *  <li>THE RAFT beside it, which is the winter store and the last thing built.</li>
 *  </ol>
 *
 *  <h2>The log is a real log out of a real tree</h2>
 *  Nothing is conjured. What the animal carries came off a trunk {@link GnawTreeGoal} felled and left lying, it is
 *  taken out of the world with a set-block when the beaver picks it up, and it goes back into the world as a block of
 *  dam or lodge when it is put down. A player watching a colony work sees the felled trunk get shorter and the dam get
 *  longer, and the wood in between is on a beaver's back.
 *
 *  <h2>Cheap</h2>
 *  One question a tick when it is walking, and the only search -- for the next lying log -- is expanding shells round
 *  a remembered felling, run when a beaver has just put a log down and not otherwise. */
public final class WorksGoal extends Goal {
    /** How close it has to get to pick a log up or put one down, how far it will go for a log, and how often it looks
     *  for work when it has none. */
    public static final int REACH=2,LOG_RANGE=10,THINK_EVERY=40;
    /** How long it works at putting a log in, in ticks: a beaver shoves a log into a dam and packs the mud round it,
     *  and that is three seconds of visible work rather than an instant. */
    public static final int PLACE_TICKS=60;
    /** How far it will go looking for a place to dam when it has no colony. */
    public static final int SITE_RANGE=32;

    /** What the goal needs of the animal: the colony's own memory. Written as an interface so the goal stays in the
     *  shared package and knows nothing about a beaver except that it builds. */
    public interface Works {
        BeaverWorks.Site site();
        void keepSite(BeaverWorks.Site site);
        /** Where the last tree came down, which is where the logs are lying. */
        BlockPos felling();
        void keepFelling(BlockPos pos);
        /** The lodge's floor block once one has been sited. */
        BlockPos lodge();
        void keepLodge(BlockPos pos);
        /** Whether it has a log on its back: the client draws it. */
        boolean carrying();
        void carry(boolean carrying);
        /** The crest the dam has been built to. Cached by the animal, because it is asked every tick and answered by
         *  reading four blocks. */
        int crest();
        /** Whether it is the animal's working hours. A beaver builds dusk to dawn, and it is the hours as much as the
         *  wood that spread a colony's work over days. */
        default boolean working() {return true;}
        /** One log has gone into the works: an animal that goes home to rest between loads counts them. */
        default void delivered() {}
        /** Whether this animal may site a NEW colony (a dam, a pond, a lodge) when it has none. False for the residents of
         *  a lodge a player put down from an item (RL-10): they live there, they do not start building from it. */
        default boolean mayFoundColony() {return true;}
    }

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Works works;
    private final double speed;
    private BlockPos target;
    private boolean placing;
    private int think,timer,walked;
    private long retryAt;

    enum Walk {PATH,WAIT,REST}
    static Walk approach(boolean kit,int ticks) {
        if(kit) return Walk.PATH;
        if(ticks>=StripLogGoal.WALK_TICKS) return Walk.REST;
        return ticks%20==0?Walk.PATH:Walk.WAIT;
    }

    public WorksGoal(PathfinderMob mob,MobBehaviour.Busy busy,Works works,double speed) {
        this.mob=mob;this.busy=busy;this.works=works;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!works.working()) return false;
        // mob_griefing false: a beaver writes no block, so it takes no log and builds nothing (RIVER-LIFE 3.11).
        if(!BeaverWorks.mayBuild(mob.level())) return false;
        if(mob.level().getGameTime()<retryAt||--think>0) return false;
        think=THINK_EVERY;
        var had=works.site();
        var site=siteFor(works,()->BeaverWorks.findSite(mob.level(),mob.blockPosition(),SITE_RANGE));
        if(site==null) return false;
        if(had==null) works.keepSite(site);
        return aim()!=null;
    }

    /** The colony site this animal works at: the one it has; otherwise, only if it may found a colony, the one the finder
     *  sites (a channel this stream can be dammed at: once, and only by a beaver that has none). A tenant of a
     *  player-placed lodge (RL-10) never calls the finder. Pure, so the guard is unit-tested. */
    public static BeaverWorks.Site siteFor(Works works,java.util.function.Supplier<BeaverWorks.Site> finder) {
        var site=works.site();
        if(site!=null) return site;
        if(!works.mayFoundColony()) return null;
        return finder.get();
    }
    /** A log already in its mouth is carried home even if the night is over: nothing is dropped in the wood. */
    @Override public boolean canContinueToUse() {return target!=null&&works.site()!=null&&(works.working()||works.carrying())&&BeaverWorks.mayBuild(mob.level());}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        target=aim();placing=works.carrying();timer=0;walked=0;
        busy.setDoing(works.carrying()?MobBehaviour.Doing.HAUL:MobBehaviour.Doing.GNAW);
    }
    @Override public void stop() {
        target=null;placing=false;timer=0;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    /** BV-3: the cap spot the last {@link #worksAt} chose, or null when it chose anything else. */
    private BlockPos capTarget;

    /** Where it is going: the works if it is carrying, a log if it is not. */
    private BlockPos aim() {
        var level=mob.level();
        if(works.carrying()) return worksAt();
        var from=works.felling()!=null?works.felling():mob.blockPosition();
        // Only logs this colony felled (the forestry ledger) AND stripped (RL-21): a player's lying logs are never taken,
        // and a trunk with its bark on waits for StripLogGoal.
        return BeaverWorks.findLog((ServerLevel)level,from,LOG_RANGE,colonies(from));
    }
    /** The ledger keys this colony felled under: its dam keystone, and the region a beaver without a dam stood in. */
    private long[] colonies(BlockPos from) {
        var site=works.site();
        long wander=BeaverForestry.wanderKey(from),here=BeaverForestry.wanderKey(mob.blockPosition());
        return site==null?new long[]{wander,here}:new long[]{site.keystone().asLong(),wander,here};
    }

    /** WHAT THE WORKS IS SHORT OF, in the order a colony cares: a hole in the dam, then the next course, then the
     *  lodge, then the raft. Null when there is nothing left to build, which is a colony at rest. */
    private BlockPos worksAt() {
        var level=mob.level();
        var site=works.site();
        capTarget=null;
        if(site==null) return null;
        int crest=works.crest();
        // 1 and 2: a hole in a finished course, or the next course. The same question, asked from the bottom up, so a
        // breach low in the wall is always mended before anything is added to the top of it.
        // The height the dam may go to next, asked once: it walks the basin and asks every block of the pond whether it
        // would hold (BeaverPond), which is not a thing to do four times a thought.
        int next=BeaverWorks.nextCrest(level,site,crest);
        for(int course=0;course<=BeaverPond.RAISE_MOST;course++) {
            int y=site.keystone().getY()+course;
            if(y>next) break;
            var at=BeaverWorks.next(level,site,y);
            if(at!=null) return at;
        }
        // 2b (BV-3): the sticks on the finished crest, which are decoration and never a reason to raise anything.
        var cap=BeaverWorks.nextCap(level,site,crest);
        if(cap!=null) {capTarget=cap;return cap;}
        // 3: the lodge, once the pond is deep enough to have one in.
        var lodge=works.lodge();
        if(lodge==null&&crest>=site.keystone().getY()+1) {
            lodge=BeaverWorks.lodgeSite(level,site,crest);
            if(lodge!=null) works.keepLodge(lodge);
        }
        if(lodge!=null&&!BeaverWorks.lodgeDone(level,site,lodge,crest)) return lodge;
        // 4: the winter store beside it.
        if(lodge!=null) {
            var raft=BeaverWorks.raftSite(level,site,lodge,crest);
            if(raft!=null&&!full(raft)) return raft;
        }
        return null;
    }
    private boolean full(BlockPos raft) {
        var state=mob.level().getBlockState(raft);
        return state.getBlock() instanceof org.realisticworldgen.fabric.BranchRaftBlock
                &&state.getValue(org.realisticworldgen.fabric.BranchRaftBlock.BRANCHES)
                >=org.realisticworldgen.fabric.BranchRaftBlock.MOST;
    }

    @Override public void tick() {
        if(target==null) return;
        var level=(ServerLevel)mob.level();
        // Tick can run without a fresh canContinueToUse. Don't pick up or spend a log after a rule change.
        if(!BeaverWorks.mayBuild(level)) {target=null;return;}
        mob.getLookControl().setLookAt(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        if(!mob.blockPosition().closerThan(target,REACH)) {
            var step=approach(mob.isBaby(),walked++);
            if(step==Walk.REST) {
                retryAt=level.getGameTime()+200;
                mob.getNavigation().stop();
                target=null;
                return;
            }
            if(step==Walk.PATH&&mob.getNavigation().isDone())
                mob.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,speed);
            busy.setDoing(works.carrying()?MobBehaviour.Doing.HAUL:MobBehaviour.Doing.IDLE);
            return;
        }
        walked=0;
        mob.getNavigation().stop();
        if(!works.carrying()) {
            // Picking a cut log off the trunk it was felled from.
            if(!BeaverWorks.haulable(level,target,BeaverForestry.forestryRule(level))||!BeaverWorks.listed(BeaverWorks.fellingsOf(level,colonies(target)),target)) {target=null;return;}
            if(!BeaverWorks.tryTake(level,target)) {target=null;return;}
            works.carry(true);
            works.keepFelling(target);
            level.playSound(null,target,SoundEvents.WOOD.breakSound().orElseThrow().value(),SoundSource.NEUTRAL,.7F,1.3F);
            target=worksAt();
            timer=0;
            return;
        }
        // Putting it in. The work has a length, so a player sees the animal shoving and packing rather than a block
        // appearing, and the phase is synced so the client's mud and splash go out on the same tick the block does.
        busy.setDoing(MobBehaviour.Doing.BUILD);
        busy.setDoingPhase(timer/(float)PLACE_TICKS);
        if(timer%10==0) level.playSound(null,target,SoundEvents.MUD.placeSound().orElseThrow().value(),SoundSource.NEUTRAL,.6F,.8F);
        if(++timer<PLACE_TICKS) return;
        timer=0;
        // Another builder may have filled this gap during the three-second animation.
        // Keep the load and approach the new site before spending it.
        var next=worksAt();
        target=finishDelivery(works,target,next,()->deliver(level))?aim():next;
    }

    static boolean finishDelivery(Works works,BlockPos intended,BlockPos current,Runnable place) {
        if(!works.carrying()||!intended.equals(current)) return false;
        place.run();
        works.carry(false);
        works.delivered();
        return true;
    }

    /** One log, into whatever the works is short of. */
    private void deliver(ServerLevel level) {
        var site=works.site();
        if(site==null||target==null) return;
        int crest=works.crest();
        var lodge=works.lodge();
        if(lodge!=null&&target.getX()==lodge.getX()&&target.getZ()==lodge.getZ()) {
            // BV-7 (BEAVER-FAM part 3): a lodge this colony has just finished records its founders as the family.
            if(BeaverWorks.layLodge(level,site,lodge,crest)&&mob instanceof org.realisticworldgen.fabric.Beaver builder)
                org.realisticworldgen.fabric.BeaverLodgeBlockEntity.found(level,new BlockPos(lodge.getX(),crest+3,lodge.getZ()),builder);
            return;
        }
        var state=level.getBlockState(target);
        if(state.getBlock() instanceof org.realisticworldgen.fabric.BranchRaftBlock||raftAt(level,site,lodge,crest,target)) {
            BeaverWorks.stock(level,target);
            return;
        }
        if(capTarget!=null&&capTarget.equals(target)) {BeaverWorks.layCap(level,site,crest,target);return;}
        BeaverWorks.lay(level,site,target.getY());
        bump(level,site);
    }
    private static boolean raftAt(ServerLevel level,BeaverWorks.Site site,BlockPos lodge,int crest,BlockPos at) {
        if(lodge==null) return false;
        var raft=BeaverWorks.raftSite(level,site,lodge,crest);
        return raft!=null&&raft.equals(at);
    }
    /** The keystone's own tally of wood in this course: what a player reads off the dam. */
    private static void bump(ServerLevel level,BeaverWorks.Site site) {
        if(!BeaverWorks.mayBuild(level)) return;
        var at=site.keystone();
        var state=level.getBlockState(at);
        if(!(state.getBlock() instanceof org.realisticworldgen.fabric.BeaverDamBlock)) return;
        int logs=state.getValue(org.realisticworldgen.fabric.BeaverDamBlock.LOGS);
        level.setBlock(at,state.setValue(org.realisticworldgen.fabric.BeaverDamBlock.LOGS,Math.min(15,logs+1)),2);
    }
}
