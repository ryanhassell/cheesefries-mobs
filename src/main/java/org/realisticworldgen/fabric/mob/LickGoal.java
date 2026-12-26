package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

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
    private BighornQueue queue;
    private long visit=Long.MIN_VALUE;
    private int waitLeft,refreshIn;
    private long refreshBy;
    private BlockPos lick;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a standing point beside the face (the ring round it, jittered), not to the block over it. */
    private Spots.Approach approach;
    private int landingTicks;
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
    MineralLicks.Site findShelf() {
        return MineralLicks.placed(mob.level(),mob.blockPosition(),reach,down,up);
    }
    boolean exposed(BlockPos face) {
        return shelf.exposed(mob.level(),face)&&(!shelf.pile()||mob.level().getFluidState(face).isEmpty());
    }
    private boolean interrupted() {
        if(mob.getTarget()!=null||mob.isInWater())return true;
        if(!band)return false;
        return !mob.isAlive()||mob.isBaby()||mob.isPassenger()||mob.isLeashed()||mob.isOnFire()
                ||mob.hurtTime>0||mob instanceof Animal animal&&animal.isInLove()
                ||mob instanceof MobBehaviour.Alarmable animal&&animal.alarmed();
    }
    boolean visitShelf(long time) {
        var level=mob.level();
        long next=window(time);
        if(next==Long.MIN_VALUE||visit==next||!mob.onGround()) return false;
        shelf=findShelf();
        visit=next;
        if(shelf==null)return false;
        waitLeft=540;
        reserve();
        if(lick!=null)return true;
        if(!shelf.active(this::exposed))return false;
        queue=BighornQueue.reserve(level,shelf,mob.blockPosition(),Spots.Claims.of(level),
                mob.getUUID(),level.getGameTime(),this::exposed);
        return queue!=null;
    }
    private void reserve() {
        var level=mob.level();
        lick=shelf.reserve(Spots.Claims.of(level),mob.getUUID(),mob.getRandom(),mob.blockPosition(),
                level.getGameTime(),this::exposed);
    }
    @Override public boolean requiresUpdateEveryTick() {return band;}
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||interrupted()) return false;
        if(band) return visitShelf(mob.level().getDefaultClockTime());
        if(--wantIn>0) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        // An animal that has already found a lick goes back to THAT PLACE (an area: a free face within a few blocks of it),
        // which is what wears a path to it and what makes a lick a PLACE rather than an event.
        var level=mob.level();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        if(mob instanceof MobBehaviour.Keeps keeps&&keeps.kept()!=null
                &&keeps.kept().closerThan(mob.blockPosition(),reach*2)&&MineralLicks.ready(level,keeps.kept())
                &&MineralLicks.salty(level.getBlockState(keeps.kept()))) {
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
        if(interrupted())return false;
        if(band&&(shelf==null||!shelf.active(this::exposed)))return false;
        if(lick==null)return queue!=null&&waitLeft>0&&exposed(queue.face())&&queue.safe(mob.level())
                &&approach!=null&&approach.state()!=Spots.State.GAVE_UP
                &&(approach.state()!=Spots.State.ARRIVED||Spots.arrived(mob,queue.target(),.75));
        if(!(band?exposed(lick):MineralLicks.isFace(mob.level(),lick)))return false;
        return staying>0||approach!=null&&(approach.state()==Spots.State.MOVING
                ||band&&!shelf.pile()&&approach.state()==Spots.State.ARRIVED
                &&landing(landingTicks,mob.position(),approach.target()));
    }
    // Spots announces arrival up to one block high. A bighorn is .8 wide and may still
    // stand on the lip, or be falling. Allow a short final step, never a lick in mid-air.
    static boolean landing(int ticks,Vec3 feet,Vec3 top) {
        return ticks<8&&feet.y>=top.y&&Spots.arrived(feet,top,.85);
    }
    @Override public void start() {
        staying=0;
        landingTicks=0;
        refreshIn=0;
        if(lick==null) {
            mob.getNavigation().stop();
            if(queue!=null)approach=Spots.approach(mob,queue.target(),speed);
            return;
        }
        // The shelf's edge can drop several blocks. Approach the reserved top itself.
        var stand=band?Vec3.atBottomCenterOf(shelf.pile()?lick:lick.above())
                :standAtFace();
        approach=Spots.approach(mob,stand,speed);
    }
    private Vec3 standAtFace() {
        // standAt probes all four neighbours. The open cell over the lick is always its first option.
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
            if(!MineralLicks.ready(mob.level(),lick.relative(side))) return Vec3.atBottomCenterOf(lick.above());
        return LooseSpots.standAt(new Spots.LevelEnv(mob.level()),lick,mob.getRandom());
    }
    @Override public void stop() {
        releaseQueue();
        if(lick!=null) Spots.Claims.of(mob.level()).release(lick,LooseSpots.LICK,mob.getUUID());
        lick=null;staying=0;approach=null;shelf=null;
        wantIn=WANT_EVERY+mob.getRandom().nextInt(WANT_SPREAD);
        licking.accept(false);
        mob.getNavigation().stop();
    }
    private void releaseQueue() {
        if(queue==null)return;
        queue.release(Spots.Claims.of(mob.level()),mob.getUUID());
        queue=null;
    }
    private void waitOnLedge() {
        if(queue==null)return;
        if(--waitLeft<=0) {stop();return;}
        if(waitLeft%10==0) {
            var level=mob.level();
            if(!Spots.Claims.of(level).refresh(queue.feet(),BighornQueue.WAIT,mob.getUUID(),level.getGameTime())) {
                stop();
                return;
            }
            reserve();
            if(lick!=null) {
                releaseQueue();
                mob.getNavigation().stop();
                start();
                return;
            }
        }
        if(approach.tick()==Spots.State.ARRIVED) {
            var face=queue.face();
            mob.getLookControl().setLookAt(face.getX()+.5,face.getY()+.5,face.getZ()+.5);
        }
    }
    private boolean withinReach() {
        if(!band)return mob.position().distanceToSqr(lick.getX()+.5,lick.getY()+.5,lick.getZ()+.5)<=AT*AT;
        double dy=mob.getY()-lick.getY(),dx=lick.getX()+.5-mob.getX(),dz=lick.getZ()+.5-mob.getZ();
        if(!mob.onGround())return false;
        if(shelf.pile()) {
            // Reach the layer itself so feet and muzzle sample the same surface.
            if(!mob.blockPosition().equals(lick))return false;
        } else if(Math.abs(dy-1)>.05||dx*dx+dz*dz>.85*.85)return false;
        // Turn the shoulders toward the face while the muzzle lowers.
        if(dx*dx+dz*dz>.04) {
            float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
            mob.setYRot(Mth.approachDegrees(mob.getYRot(),yaw,20));
            mob.setYBodyRot(mob.getYRot());
        }
        return true;
    }
    @Override public void tick() {
        // Running-only selector ticks skip canContinueToUse. A face may be gone
        // between the last step down and the first lick, or while working it.
        if(band&&(interrupted()||lick!=null&&!exposed(lick))) {stop();return;}
        if(lick==null) {waitOnLedge();return;}
        mob.getLookControl().setLookAt(lick.getX()+.5,lick.getY()+.5,lick.getZ()+.5);
        // A loaded but unticked sheep can outlive its claim. Check ownership
        // immediately on return, before showing a lick on someone else's face.
        long now=mob.level().getGameTime();
        if(--refreshIn<=0||band&&now>=refreshBy) {
            refreshIn=10;
            refreshBy=now+10;
            if(!Spots.Claims.of(mob.level()).refresh(lick,LooseSpots.LICK,mob.getUUID(),now)) {
                stop();
                return;
            }
        }
        if(!band&&staying==0&&approach!=null&&approach.state()==Spots.State.MOVING)approach.tick();
        if(!withinReach()) {
            if(staying>0) {
                if(band) {
                    licking.accept(false);
                    start();
                } else stop();
            } else if(band&&approach.tick()==Spots.State.ARRIVED&&!shelf.pile()) {
                var top=approach.target();
                if(mob.onGround()&&mob.getY()>top.y+.05&&landing(landingTicks,mob.position(),top))
                    mob.getMoveControl().setWantedPosition(top.x,top.y,top.z,speed);
                landingTicks++;
            }
            return;
        }
        mob.getNavigation().stop();
        if(staying==0) {
            if(band&&!shelf.active(this::exposed)) {stop();return;}
            staying=STAY;
            licking.accept(true);
        }
        if(--staying<=0) stop();
    }
    /** Whether the animal is at a face working it right now. */
    public boolean atLick() {return lick!=null&&staying>0;}
    /** Where it is working, for anything that wants to wear the ground bare round it when R287 arrives. */
    public BlockPos lick() {return lick;}
}
