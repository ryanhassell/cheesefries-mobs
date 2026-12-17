package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.tags.FluidTags;

import java.util.EnumSet;
import java.util.function.IntConsumer;

/** R319, R333, R366. THE DIVE AND THE BLOW: a lunged animal's whole clock, for any whale in open water.
 *
 *  R364's {@link BreathingHoleGoal} is the version for a sea with a lid on it -- the interesting part there is the HOLE,
 *  which is a block a player finds on top of the ice. In open water there is no hole and the interesting part is the
 *  SPOUT: R319 asks for "a visible spout that can be seen from far off", which is the one thing about a whale a player
 *  standing on a boat a hundred blocks away can actually see. So this goal is built round making that happen on a clock
 *  a watcher can learn:
 *  <ul>
 *  <li>the animal is DOWN for {@link #down} ticks, and down means down -- it holds a depth well under the surface, which
 *      is what makes the surfacing an event rather than a bob;</li>
 *  <li>it RISES, nose up;</li>
 *  <li>it BLOWS, once per breath at the surface, and blows several times in a row before it goes down again, because one
 *      puff is a fish jumping and a string of them read from a distance is a whale;</li>
 *  <li>and it SOUNDS -- goes down again, which for a great whale is the deepest, slowest thing it does.</li>
 *  </ul>
 *
 *  A POD BLOWS TOGETHER. R333 asks for it in as many words ("surfacing to blow together") and a great whale does it too
 *  when it is travelling with others. The synchronising is deliberately NOT a shared timer or a leader election: when
 *  one animal starts to rise it calls {@link #joinRise} on everything of its own kind within {@link #TOGETHER} blocks,
 *  and any of them already more than {@link #JOIN_AFTER} ticks into its own dive comes up with it. An animal that has
 *  just breathed does not, so a pod converges on one rhythm within a few cycles instead of being marched into one.
 *
 *  Cheap: a counter per animal, a box query ONLY on the tick a rise begins, and no world reads at all while it is down.
 *  The spout itself is particles, client side, and only near a player (see the renderer). */
public class BlowGoal extends Goal {
    /** How far a rise carries to the rest of a pod, and how far into its own dive an animal has to be before it will
     *  come up early to join one. A whale that dived four seconds ago does not need air. */
    public static final double TOGETHER=28;
    public static final int JOIN_AFTER=120;

    /** Where the animal is in its breathing cycle. */
    public enum Breath {DOWN,RISING,BLOWING,SOUNDING}

    /** R432. How much of the SOUNDING the animal spends at the surface before it goes: the back rolls over, the stock
     *  arches up after it and the flukes come clear, and all of that happens AT the surface or it is not seen. Only then
     *  is the depth let go. */
    public static final float ARCH=.45F;

    private final PathfinderMob mob;
    private final double speed;
    /** R432. How far under the surface the TOP of the animal's box is held while it is up, in blocks. An animal at the
     *  surface shows its back and its blowhole and nothing else; held with six tenths of its box out of the water, as it
     *  was, a humpback sat on the sea like a boat. The model lifts its own back clear by the amount it rolls (the blow's
     *  roll-over is the model's), so this is where the box floor has to be for the model to be at the waterline. */
    private final double sink;
    /** How long it stays down, how long a rise is allowed to take, how long it stays up, and how many blows it makes. */
    private final int down,rise,up,blows;
    /** Told the phase whenever it changes, so the animal can drive its own animation and its own spout. */
    private final IntConsumer onBreath;
    private final SoundEvent blowSound;

    private Breath breath=Breath.DOWN;
    private int timer,blowsLeft,blowIn;
    private boolean joined;
    /** The animal's own tick count when it last went DOWN. The dive is timed from this and not from a counter the goal
     *  ticks, because WHILE THE ANIMAL IS DOWN THIS GOAL IS NOT RUNNING -- see {@link #canUse}. */
    private int downSince;

    public BlowGoal(PathfinderMob mob,double speed,int down,int rise,int up,int blows,double sink,
                    IntConsumer onBreath,SoundEvent blowSound) {
        this.mob=mob;this.speed=speed;this.down=down;this.rise=rise;this.up=up;this.blows=blows;this.sink=sink;
        this.onBreath=onBreath;this.blowSound=blowSound;
        this.downSince=mob.tickCount-mob.getRandom().nextInt(Math.max(1,down));
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** Where in the cycle it is, for the model and for anything that wants to draw a spout. */
    public Breath breath() {return breath;}
    /** R432. How far through the part of the cycle it is in, 0 to 1: the rise, the time up, or the sounding. The model
     *  is told this, because the surfacing, the roll over the back between breaths and the flukes coming clear are all
     *  a sequence in time, and a flag says only that it is happening. Nought while down. */
    public float progress() {
        return switch(breath) {
            case DOWN->0;
            case RISING,SOUNDING->Math.min(1,timer/(float)Math.max(1,rise));
            case BLOWING->Math.min(1,timer/(float)Math.max(1,up));
        };
    }
    /** Whether this tick is a blow: one tick, true once per puff, which is what a particle burst hangs on. */
    public boolean blowing() {return breath==Breath.BLOWING;}

    /** Another animal of the pod has started up. Come with it, if this one has been down long enough to want air. */
    public void joinRise() {
        if(breath!=Breath.DOWN||mob.tickCount-downSince<JOIN_AFTER) return;
        joined=true;
    }

    /** R349, and a fault on main that R333 and R319 were written round and never saw. This goal used to answer
     *  {@code canUse} with "is it in water" and keep running the whole time the animal was down. It sits at priority 0
     *  and takes MOVE and LOOK, and vanilla's goal selector lets a goal holding a flag be displaced only by a goal of
     *  LOWER priority number -- so for as long as a whale or an orca was in the sea, nothing else it had that moves it
     *  could ever start: not the migration road, not the wandering, not the baitball, not the floe wash, not the
     *  harrying, not even the melee a provoked orca strikes back with. Nothing had been seen in a running game, which is
     *  how it survived. Now the goal holds the animal only while it is actually coming up, blowing and going down again;
     *  while it is down it lets go, the other goals have it, and the dive is timed from {@link #downSince}. */
    @Override public boolean canUse() {
        if(!mob.isInWater()) return false;
        return breath!=Breath.DOWN||joined||mob.tickCount-downSince>=down;
    }
    @Override public boolean canContinueToUse() {return mob.isInWater()&&breath!=Breath.DOWN;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        timer++;
        switch(breath) {
            case DOWN -> {
                if(mob.tickCount-downSince<down&&!joined) break;
                // THE ONE BOX QUERY IN THE WHOLE GOAL, made on the tick a rise starts and never while it is down.
                joined=false;
                for(var other:mob.level().getEntitiesOfClass(mob.getClass(),mob.getBoundingBox().inflate(TOGETHER)))
                    if(other!=mob&&other instanceof Rises rises) rises.blowGoal().joinRise();
                set(Breath.RISING);
                blowsLeft=blows;blowIn=0;
            }
            case RISING -> {
                double held=held(surface());
                ahead(held,4,speed);
                if(mob.getY()>=held-.5||timer>rise) set(Breath.BLOWING);
            }
            case BLOWING -> {
                // STILL GOING SOMEWHERE. A whale blowing does not stop dead: it rolls forward along the surface from one
                // breath to the next, which is what makes the roll over its back read as travel and not as a bob.
                ahead(held(surface()),4,speed*.4);
                if(--blowIn<=0&&blowsLeft>0) {
                    blowsLeft--;
                    blowIn=up/Math.max(1,blows);
                    if(blowSound!=null) mob.playSound(blowSound,1.6F,.85F+mob.getRandom().nextFloat()*.2F);
                    onBreath.accept(-1);
                }
                if(timer>up) set(Breath.SOUNDING);
            }
            case SOUNDING -> {
                // SOUNDING IS THE BEST THING THE ANIMAL DOES and it is worth the two seconds it takes: nose down,
                // the whole body following it under, and the flukes last. The goal only drives the depth; the arc
                // is the model's, and the model is told by the phase.
                // R432: the arch happens AT THE SURFACE -- the depth is held for the first ARCH of it while the model
                // rolls the back over and throws the flukes up -- and only then is the animal let go downward.
                if(timer<rise*ARCH) ahead(held(surface()),4,speed*.5);
                else mob.getMoveControl().setWantedPosition(mob.getX()+forwardX()*3,mob.getY()-6,mob.getZ()+forwardZ()*3,speed*.8);
                if(timer>rise) set(Breath.DOWN);
            }
        }
    }
    /** Where the box floor is held while up: its top {@link #sink} under the surface. */
    private double held(int surface) {return surface-sink-mob.getBbHeight();}
    /** A wanted position this far ahead along the animal's own heading, at this height. */
    private void ahead(double y,double far,double pace) {
        mob.getMoveControl().setWantedPosition(mob.getX()+forwardX()*far,y,mob.getZ()+forwardZ()*far,pace);
    }
    private double forwardX() {return -Math.sin(mob.getYRot()*Math.PI/180);}
    private double forwardZ() {return Math.cos(mob.getYRot()*Math.PI/180);}
    private void set(Breath next) {
        breath=next;timer=0;
        if(next==Breath.DOWN) downSince=mob.tickCount;
        onBreath.accept(next.ordinal());
    }
    /** The water's surface over the animal, found by walking up from where it is. Only asked while it is already
     *  rising or up, which is at most a few dozen ticks in every cycle. */
    private int surface() {
        var pos=new BlockPos.MutableBlockPos(mob.getBlockX(),mob.getBlockY(),mob.getBlockZ());
        int top=mob.level().getMaxY();
        while(pos.getY()<top) {
            FluidState fluid=mob.level().getFluidState(pos);
            if(!fluid.is(FluidTags.WATER)) return pos.getY();
            pos.setY(pos.getY()+1);
        }
        return top;
    }

    /** What an animal driven by this goal has to be, so one can reach another's clock. */
    public interface Rises {BlowGoal blowGoal();}
}
