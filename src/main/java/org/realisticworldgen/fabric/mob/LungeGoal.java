package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R349, R319, R366. THE LUNGE: a rorqual taking a baitball from below.
 *
 *  R349 asks for the great whales to work a ball "from below", and what a humpback does at a ball is the most violent
 *  thing an animal in this sea does: it sinks under the ball, turns its nose up, and comes straight up through it with
 *  its mouth open, its throat pleats ballooning with water and fish, and breaks the surface with its jaws still wide,
 *  taking a third of the ball in one mouthful. That is three shapes, and they are three phases:
 *  <ul>
 *  <li>UNDER -- it goes to a point {@link #UNDER} blocks straight beneath the ball, and the ball, feeling it, packs.</li>
 *  <li>LUNGE -- up, fast, at {@link #SPEED} blocks a tick, and the moment its body reaches the ball it ENGULFS: a share
 *      of the ball's fish, {@link #GULP} of them up to {@link #GULP_MOST}, gone in one bite. It carries on up and out.</li>
 *  <li>SETTLE -- it falls back into the sea it came out of, and rests {@link #REST} ticks before it can lunge again.</li>
 *  </ul>
 *  A ball that meets a whale is a much smaller ball afterwards, which is the point: it is the thing that ENDS a baitball
 *  a player is watching, where the birds and the pod only wear it down.
 *
 *  SF2-40: the same three phases work a second QUARRY when no ball is near: a patch of krill swarms (see
 *  {@code fauna.KrillQuarry}), which a {@link Finder} the animal passes in looks for ONLY when the shoal list has nothing worth
 *  a lunge, so a baitball behaves exactly as before.
 *
 *  Cheap: the shoal list read once a second while the animal is not lunging, and nothing at all otherwise. */
public class LungeGoal extends Goal {
    public enum Phase {NONE,UNDER,LUNGE,SETTLE}

    /** What a lunge is made at: a place in the water with a size, that a mouthful takes from. A {@link Shoal} is one (through
     *  {@link ShoalQuarry}); so is a krill patch. */
    public interface Quarry {
        double x();
        double y();
        double z();
        double radius();
        boolean over();
        /** How much is left in it (fish, or swarms). */
        int size();
        /** The least {@link #size} it may have for an approach to go on. */
        int least();
        /** The most one mouthful takes. */
        int most(PathfinderMob by);
        /** The animal is working it. */
        void hunted(PathfinderMob by);
        /** A mouthful: up to {@code most} of it, nearest to the point within {@code reach}. Returns how many were taken. */
        int take(PathfinderMob by,double x,double y,double z,double reach,int most);
    }
    /** Looks for a second quarry when no ball is worth a lunge: the animal, and how far it hears. Null for none. */
    @FunctionalInterface public interface Finder {
        Quarry find(PathfinderMob mob,double reach);
    }
    /** A baitball as a quarry: every call goes straight to the shoal, so a ball is worked exactly as it always was. */
    public static final class ShoalQuarry implements Quarry {
        private final Shoal shoal;
        public ShoalQuarry(Shoal shoal) {this.shoal=shoal;}
        public Shoal shoal() {return shoal;}
        @Override public double x() {return shoal.x();}
        @Override public double y() {return shoal.y();}
        @Override public double z() {return shoal.z();}
        @Override public double radius() {return shoal.radius();}
        @Override public boolean over() {return shoal.over();}
        @Override public int size() {return shoal.size();}
        @Override public int least() {return Shoal.END;}
        @Override public int most(PathfinderMob by) {return Math.min(GULP_MOST,(int)Math.ceil(shoal.size()*GULP));}
        @Override public void hunted(PathfinderMob by) {shoal.hunted(by);}
        @Override public int take(PathfinderMob by,double x,double y,double z,double reach,int most) {
            return shoal.take(by,x,y,z,reach,most);
        }
    }
    /** How far it hears a krill patch (a patch is a handful of small clouds, and the box query is one a second at most). */
    public static final double KRILL_DRAW=64;

    /** How far a whale hears a ball, how far under it it goes, and the least water under a ball worth lunging from. */
    public static final double DRAW=96,UNDER=9,LEAST_UNDER=5;
    /** How far above the top of its collision box a lunging whale's open mouth is. The box is a cube and the animal
     *  is thirteen blocks long pitched nose up, so the mouth leads the box by this much, and it is the MOUTH that has to
     *  reach the ball. Worked from {@code WhaleModel}: the lunge pitches the spine about .58 rad nose up; the pivot rests
     *  27 units over the box floor and is lifted by the sag, 115 sin .58 = 63; the snout is another 115 sin .58 = 63
     *  above the pivot; 153 units is 9.6 blocks over the floor, 6.2 over the top of a 3.4-block box. */
    public static final double HEAD=6.0;
    /** How fast it comes up. Set every tick against the water's drag, so it is the speed it actually goes. */
    public static final double SPEED=.62;
    /** The share of a ball one mouthful takes, the most fish in it, and how far out from the body the mouth reaches. */
    public static final double GULP=.34,MOUTH=2.4;
    public static final int GULP_MOST=18;
    /** How long it may take to get under the ball, the longest a lunge runs, how long it settles, and the rest after. */
    public static final int APPROACH=600,LUNGE_TICKS=45,SETTLE_TICKS=70,REST=520,RETRY=60;
    /** The fewest fish a ball must still have for a whale to bother with it. */
    public static final int WORTH=Shoal.END+6;

    private final PathfinderMob mob;
    private final double speed;
    private final java.util.function.Consumer<Phase> told;
    private final SoundEvent breakSound;
    private final Finder finder;
    private Quarry quarry;
    private Phase phase=Phase.NONE;
    private int search,timer,rest,taken;
    private boolean gulped;
    /** The bottom of the water under the ball, read once a second while getting under it. */
    private double floor;

    public LungeGoal(PathfinderMob mob,double speed,java.util.function.Consumer<Phase> told,SoundEvent breakSound) {
        this(mob,speed,told,breakSound,null);
    }
    /** With a {@link Finder} for the quarry to try when no ball is worth a lunge (SF2-40: a krill patch). */
    public LungeGoal(PathfinderMob mob,double speed,java.util.function.Consumer<Phase> told,SoundEvent breakSound,Finder finder) {
        this.mob=mob;this.speed=speed;this.told=told;this.breakSound=breakSound;this.finder=finder;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Phase phase() {return phase;}
    /** 0 to 1 through the current phase, for the model. */
    public float progress() {
        return switch(phase) {
            case UNDER->0;
            case LUNGE->Math.min(1,timer/(float)LUNGE_TICKS);
            case SETTLE->Math.min(1,timer/(float)SETTLE_TICKS);
            default->0;
        };
    }
    /** The ball it is working, null when it works none (a krill patch is not a ball). */
    public Shoal shoal() {return quarry instanceof ShoalQuarry ball?ball.shoal():null;}
    /** What it is working, a ball or a krill patch; null when nothing. */
    public Quarry quarry() {return quarry;}
    /** Whether it has swallowed on this lunge yet: the model closes the jaw on it. */
    public boolean gulped() {return gulped;}
    public int taken() {return taken;}

    @Override public boolean canUse() {
        if(!mob.isInWater()) return false;
        if(rest>0) {rest--;return false;}
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        var ball=Shoal.nearest(mob.level(),mob.getX(),mob.getY(),mob.getZ(),DRAW,WORTH);
        quarry=ball!=null?new ShoalQuarry(ball):finder!=null?finder.find(mob,KRILL_DRAW):null;
        if(quarry==null) return false;
        floor=floorUnder(quarry);
        return quarry.y()-quarry.radius()-floor>=mob.getBbHeight()+LEAST_UNDER;
    }
    @Override public boolean canContinueToUse() {
        if(phase==Phase.SETTLE) return timer<SETTLE_TICKS;
        if(phase==Phase.LUNGE) return true;
        return quarry!=null&&!quarry.over()&&quarry.size()>=quarry.least()&&timer<APPROACH&&mob.isInWater();
    }
    @Override public void start() {set(Phase.UNDER);gulped=false;}
    @Override public void stop() {
        // A lunge made rests the animal; an approach broken off -- for a breath, most often, which outranks it -- does
        // not, or a whale that surfaced to blow halfway under a ball would swim off and forget it.
        if(phase==Phase.LUNGE||phase==Phase.SETTLE) rest=REST;
        else if(phase==Phase.UNDER) rest=RETRY;
        quarry=null;
        set(Phase.NONE);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    /** The lowest water under a ball's middle, looking no further down than a lunge would ever start from. */
    private double floorUnder(Quarry ball) {
        var cursor=new BlockPos.MutableBlockPos();
        int x=net.minecraft.util.Mth.floor(ball.x()),y=net.minecraft.util.Mth.floor(ball.y()),z=net.minecraft.util.Mth.floor(ball.z());
        int reach=(int)Math.ceil(UNDER+HEAD+mob.getBbHeight()+ball.radius()),down=0;
        while(down<reach&&mob.level().getFluidState(cursor.set(x,y-down-1,z)).is(FluidTags.WATER)) down++;
        return y-down;
    }

    @Override public void tick() {
        timer++;
        switch(phase) {
            case UNDER->under();
            case LUNGE->lunge();
            case SETTLE->mob.setDeltaMovement(mob.getDeltaMovement().multiply(.9,1,.9));
            default->{}
        }
    }
    private void under() {
        if(quarry==null) return;
        if(timer%20==0) floor=floorUnder(quarry);
        // Under the ball by as much as the water allows, measured from the MOUTH, never into the floor.
        double tx=quarry.x(),ty=Math.max(floor+.1,quarry.y()-quarry.radius()-UNDER*.6-HEAD-mob.getBbHeight()),tz=quarry.z();
        double dx=tx-mob.getX(),dz=tz-mob.getZ(),flat=Math.sqrt(dx*dx+dz*dz);
        if(flat<24) quarry.hunted(mob);
        mob.getMoveControl().setWantedPosition(tx,ty,tz,speed*(flat>8?1.1:.6));
        // Looking where it is GOING, down under the ball, and not at the ball: a swimmer's look control pitches the
        // whole body, and a whale that watched the ball overhead on the way under it swam up toward it and never got
        // below it at all (seen in the smoke, at fifty metres of water).
        mob.getLookControl().setLookAt(tx,ty,tz);
        // Under it, near enough: a thirteen-block animal turning eight degrees a tick will not hold a moving ball to a
        // block, and the lunge steers onto the middle as it rises. Late in the approach, anywhere under it will do.
        // The MOUTH below the ball is what "under it" means.
        boolean under=mob.getY()+mob.getBbHeight()+HEAD<quarry.y()-quarry.radius()-1;
        boolean late=timer>APPROACH/2&&mob.getY()+mob.getBbHeight()<quarry.y()-quarry.radius();
        if(flat<4&&under||late&&flat<10) set(Phase.LUNGE);
    }
    private void lunge() {
        if(quarry!=null&&!quarry.over()) {
            // Straight up through the ball, steering onto its middle as it goes, at a speed held against the drag.
            double dx=quarry.x()-mob.getX(),dz=quarry.z()-mob.getZ();
            mob.setDeltaMovement(dx*.12,SPEED,dz*.12);
            double mouth=mob.getY()+mob.getBbHeight()+HEAD;
            if(!gulped&&mouth>=quarry.y()-quarry.radius()*.3) {
                gulped=true;
                int most=quarry.most(mob);
                taken+=quarry.take(mob,mob.getX(),Math.min(mouth,quarry.y()),mob.getZ(),quarry.radius()+MOUTH,most);
            }
        } else if(mob.isInWater()) mob.setDeltaMovement(mob.getDeltaMovement().x,SPEED,mob.getDeltaMovement().z);
        // The mouth out of the top of the water, jaws still wide: the lunge is over and the animal falls back into its
        // own splash.
        boolean clear=!mob.level().getFluidState(BlockPos.containing(mob.getX(),mob.getY()+mob.getBbHeight()+HEAD*.5,mob.getZ())).is(FluidTags.WATER);
        if(clear||timer>LUNGE_TICKS) {
            if(clear&&breakSound!=null) mob.playSound(breakSound,2.6F,1.05F+mob.getRandom().nextFloat()*.15F);
            if(clear&&mob.level() instanceof ServerLevel server)
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,mob.getX(),mob.getY()+mob.getBbHeight()*.4,mob.getZ(),
                        60,mob.getBbWidth()*.5,.3,mob.getBbWidth()*.5,.4);
            set(Phase.SETTLE);
        }
    }
    private void set(Phase next) {
        phase=next;timer=0;
        told.accept(next);
    }
}
