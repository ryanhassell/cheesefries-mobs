package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R287, R331, R366. COMING DOWN TO SALT: an animal that leaves the ground it is safe on to work a mineral face with
 *  its tongue, and stays there long enough to be caught at it.
 *
 *  The behaviour is shared -- every grazer in cold or dry country does it, and R287 says in as many words that a lick
 *  "must actually gather animals" -- but it is written for the ibex first, and the ibex is why the shape is what it
 *  is. R331's animal "stands where a player cannot follow, on ledges a block wide ... coming down to the mineral
 *  licks of R287 to work the salty rock with its tongue -- WHICH IS WHERE IT IS REACHABLE". So the interesting part
 *  of this goal is not the licking. It is that the animal gives up its advantage to do it, and stays given up for a
 *  while: {@link #STAY} is long, deliberately, because a lick an animal touches for two seconds and bolts from is a
 *  lick that never made it reachable at all, which is the whole of what R331 asks the behaviour for.
 *
 *  Where the lick IS is {@link MineralLicks}' business and not this goal's, which is what lets R287 land later
 *  without editing any animal.
 *
 *  <h2>Cheap</h2>
 *  The block search runs at most once every {@link MobBehaviour#SEARCH_EVERY} ticks and only when the animal is
 *  actually hungry for salt, which is a counter that runs for minutes between wants. An animal that has licked
 *  recently costs one decrement a tick. */
public class LickGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    private final int reach,down,up;
    private final java.util.function.Consumer<Boolean> licking;

    /** How long an animal works a face once it reaches it, and how long it is before it wants salt again. Both are
     *  long: a lick is a place an animal visits every so often and settles at, not a thing it does in passing. */
    public static final int STAY=260,WANT_EVERY=2400,WANT_SPREAD=1600;
    /** How close the animal has to be to the face to be working it. */
    public static final double AT=2.2;

    private final boolean band;
    private MineralLicks.Site shelf;
    private long visit=Long.MIN_VALUE;
    private int waitLeft,refreshIn;
    private BlockPos lick;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a standing point beside the face (the ring round it, jittered), not to the block over it. */
    private Spots.Approach approach;
    private int staying,wantIn,search;

    /** @param down how far BELOW itself the animal will look, which is the direction a cliff animal's salt is in.
     *  @param licking told when the animal starts and stops working a face, so the model can draw the head down and
     *                 the tongue going -- R334 asks every named behaviour for an animation of its own, and this is
     *                 one R331 names. */
    public LickGoal(PathfinderMob mob,double speed,int reach,int down,int up,
            java.util.function.Consumer<Boolean> licking) {
        this(mob,speed,reach,down,up,licking,false);
    }

    public LickGoal(PathfinderMob mob,double speed,int reach,int down,int up,
            java.util.function.Consumer<Boolean> licking,boolean band) {
        this.band=band;
        this.mob=mob;this.speed=speed;this.reach=reach;this.down=down;this.up=up;this.licking=licking;
        this.wantIn=mob.getRandom().nextInt(WANT_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static long window(long time) {
        int tick=Math.floorMod(time,24000);
        if(tick>=12000) return Long.MIN_VALUE;
        return Math.floorDiv(time,24000)*2+(tick>=6000?1:0);
    }
    private boolean visitShelf() {
        var level=mob.level();
        long next=window(level.getDefaultClockTime());
        if(next==Long.MIN_VALUE||visit==next||mob.isBaby()) return false;
        shelf=MineralLicks.placed(level,mob.blockPosition(),reach,down,up);
        visit=next;
        if(shelf==null)return false;
        waitLeft=540;
        reserve();
        return true;
    }
    private void reserve() {
        var level=mob.level();
        lick=shelf.reserve(Spots.Claims.of(level),mob.getUUID(),mob.getRandom(),mob.blockPosition(),
                level.getGameTime(),p->shelf.exposed(level,p));
    }
    @Override public boolean requiresUpdateEveryTick() {return band;}
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||mob.getTarget()!=null||mob.isInWater()) return false;
        if(band) return visitShelf();
        if(--wantIn>0) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        // An animal that has already found a lick goes back to THAT PLACE (an area: a free face within a few blocks of it),
        // which is what wears a path to it and what makes a lick a PLACE rather than an event.
        var level=mob.level();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        if(mob instanceof MobBehaviour.Keeps keeps&&keeps.kept()!=null
                &&keeps.kept().closerThan(mob.blockPosition(),reach*2)&&MineralLicks.salty(level.getBlockState(keeps.kept()))) {
            lick=LooseSpots.inArea(claims,LooseSpots.LICK,LooseSpots.LICK_CAPACITY,mob.getUUID(),keeps.kept(),4,mob.getRandom(),
                    c->MineralLicks.isFace(level,c),now);
            if(lick!=null) return true;
        }
        lick=MineralLicks.faceSpot(level,claims,mob.getUUID(),mob.blockPosition(),reach,down,up,mob.getRandom(),now);
        if(lick==null) {
            // Nothing within reach. Wait a while before asking the world again rather than asking every twenty ticks
            // for ever, because on most of this planet the answer is no and will stay no.
            wantIn=WANT_EVERY/4;
            return false;
        }
        if(mob instanceof MobBehaviour.Keeps keeps) keeps.keep(lick);
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(mob.getTarget()!=null||mob.isInWater())return false;
        if(lick==null)return band&&shelf!=null&&waitLeft>0&&shelf.active(p->shelf.exposed(mob.level(),p));
        if(!MineralLicks.isFace(mob.level(),lick)) return false;
        if(band&&(!shelf.exposed(mob.level(),lick)||!shelf.active(p->shelf.exposed(mob.level(),p)))) return false;
        return staying>0||approach!=null&&approach.state()==Spots.State.MOVING;
    }
    @Override public void start() {
        staying=0;
        refreshIn=0;
        if(lick==null) {
            mob.getNavigation().stop();
            return;
        }
        var env=new Spots.LevelEnv(mob.level());
        // The shelf's edge can drop several blocks. Approach the reserved top itself.
        var stand=band?net.minecraft.world.phys.Vec3.atBottomCenterOf(lick.above())
                :LooseSpots.standAt(env,lick,mob.getRandom());
        approach=Spots.approach(mob,stand,speed);
    }
    @Override public void stop() {
        if(lick!=null) Spots.Claims.of(mob.level()).release(lick,LooseSpots.LICK,mob.getUUID());
        lick=null;staying=0;approach=null;shelf=null;
        wantIn=WANT_EVERY+mob.getRandom().nextInt(WANT_SPREAD);
        licking.accept(false);
        mob.getNavigation().stop();
    }
    @Override public void tick() {
        if(lick==null) {
            if(!band||shelf==null)return;
            if(--waitLeft%10!=0)return;
            reserve();
            if(lick==null)return;
            start();
        }
        mob.getLookControl().setLookAt(lick.getX()+.5,lick.getY()+.5,lick.getZ()+.5);
        if(--refreshIn<=0) {
            refreshIn=10;
            if(!Spots.Claims.of(mob.level()).refresh(lick,LooseSpots.LICK,mob.getUUID(),mob.level().getGameTime())) {
                stop();
                return;
            }
        }
        if(staying==0&&approach!=null&&approach.state()==Spots.State.MOVING) approach.tick();
        if(mob.position().distanceToSqr(lick.getX()+.5,lick.getY()+.5,lick.getZ()+.5)>AT*AT) {
            if(staying>0) {
                if(band) {
                    staying=0;
                    licking.accept(false);
                    approach=Spots.approach(mob,net.minecraft.world.phys.Vec3.atBottomCenterOf(lick.above()),speed);
                } else stop();
            }
            return;
        }
        mob.getNavigation().stop();
        if(staying==0) {staying=STAY;licking.accept(true);}
        if(--staying<=0) stop();
    }
    /** Whether the animal is at a face working it right now. */
    public boolean atLick() {return lick!=null&&staying>0;}
    /** Where it is working, for anything that wants to wear the ground bare round it when R287 arrives. */
    public BlockPos lick() {return lick;}
}
