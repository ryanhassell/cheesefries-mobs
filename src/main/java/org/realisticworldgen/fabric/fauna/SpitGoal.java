package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** SMALL FAUNA 2.14. THE ARCHERFISH'S SHOT. A fish hanging just under the surface looks about, once in {@link ArcherfishTargets#THINK_EVERY}
 *  ticks, for a target above the water ({@link ArcherfishTargets}: a hanging propagule, a face, a leaf), aims for 20 to 40 ticks
 *  (it holds still, its mouth to the surface, the body tilting 30 degrees), spits, and rests 400 to 800 ticks.
 *
 *  <h2>Cost</h2>
 *  Pacing is the level clock, so it holds however seldom the selector asks. A look is ONE pass over a 7 x 3.5 x 7 box of blocks
 *  and one player query in that same box ({@link ArcherfishTargets#search}); between looks, and for the whole rest after a shot,
 *  the goal only counts. Only a propagule shot checks its drop cell before and after the break for the separate nudge.
 *  The first look is staggered once from the fish's own random, so a pond of them does not all look on one
 *  tick. */
public class SpitGoal extends Goal {
    /** The farthest under the surface (blocks) the fish may hang and still take a shot. */
    public static final double HANG_BAND=1.0D;
    /** The rest after a shot that was given up (a face that left). */
    public static final int GIVE_UP_REST=60;
    /** How many ticks the spit shows for. */
    public static final int SPIT_SHOW=6;

    protected final Archerfish fish;
    final ArcherfishNudge nudge;
    private long cooldownUntil,nextLook,nextPropagule=Long.MIN_VALUE;
    private boolean staggered;
    private ArcherfishTargets.Choice choice;
    private int aim,show;
    /** Looks made (a test reads it; the world never does). */
    private int looks;

    public SpitGoal(Archerfish fish) {
        this.fish=fish;
        nudge=new ArcherfishNudge(fish);
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    // ---------------------------------------------------------------- hooks (a test overrides these; the world uses the defaults)

    protected boolean serverSide() {return !fish.level().isClientSide();}
    protected long now() {return fish.level().getGameTime();}
    protected RandomSource random() {return fish.getRandom();}
    /** Y of the water's top surface over the fish, or NaN. */
    protected double surfaceY() {return fish.surfaceY();}
    protected double fishY() {return fish.getY();}
    protected boolean stocked() {return fish.stocked();}
    protected boolean griefing() {return ArcherfishTargets.griefing(fish.level());}
    /** The ONE look: the targets round the fish. */
    protected ArcherfishTargets.Choice look(double surfaceY,boolean propaguleReady) {
        return ArcherfishTargets.search(fish.level(),fish.getX(),fish.getZ(),surfaceY,propaguleReady,now());
    }
    /** Whether the target is still worth the shot (a face that walked away is not). */
    protected boolean stillWorth(ArcherfishTargets.Choice c) {
        if(c.kind()!=ArcherfishTargets.Kind.PLAYER) return true;
        return ArcherfishTargets.isFace(c.player(),fish.getX(),fish.getZ(),surfaceY());
    }
    protected void phase(Archerfish.Phase phase) {fish.setPhase(phase);}
    /** Holds the fish still and turns it to the target. */
    protected void hold(Vec3 at) {
        fish.getNavigation().stop();
        fish.getLookControl().setLookAt(at.x,at.y,at.z,40F,40F);
    }
    protected ArcherfishTargets.Fx effects() {return ArcherfishTargets.Fx.of(fish.level());}
    /** The shot. Returns whether a propagule came down. */
    protected boolean fire(ArcherfishTargets.Choice c) {
        var level=fish.level();
        boolean plant=c.kind()==ArcherfishTargets.Kind.PROPAGULE;
        if((plant&&stocked())||!c.available(level))return false;
        boolean allowed=griefing();
        boolean empty=plant&&allowed&&nudge.drops(c.block()).isEmpty();
        boolean broke=ArcherfishTargets.spit(level,fish,fish.getEyePosition(),c,allowed,
                effects(),ArcherfishTargets.FACES,now());
        if(empty&&broke)nudge.remember(c.block(),now());
        return broke;
    }

    // ---------------------------------------------------------------- pacing

    /** Whether a look is due: not in the rest after a shot, and not before {@link ArcherfishTargets#THINK_EVERY} ticks have passed
     *  since the last, however often the selector asks. */
    boolean lookDue() {
        long now=now();
        if(!staggered) {staggered=true;nextLook=now+1+random().nextInt(ArcherfishTargets.THINK_EVERY);}
        if(now<cooldownUntil||now<nextLook) return false;
        nextLook=now+ArcherfishTargets.THINK_EVERY;
        return true;
    }
    public int looks() {return looks;}
    public int cooldownLeft() {return (int)Math.max(0L,cooldownUntil-now());}
    public int aimLeft() {return aim;}
    public ArcherfishTargets.Choice choice() {return choice;}

    // ---------------------------------------------------------------- the goal

    @Override public boolean canUse() {
        if(!serverSide()) return false;
        if(!lookDue()) return false;
        double surface=surfaceY();
        // Hanging under the surface: within a block of it, and the surface known.
        if(Double.isNaN(surface)||surface-fishY()>HANG_BAND+Archerfish.HEIGHT) return false;
        looks++;
        // A propagule is a target only while the world allows it AND the fish's own rest from the last one is over.
        // A stocked fish is replaced without end and a propagule does not regrow, so it never takes one: it practises on leaves.
        boolean propaguleReady=now()>=nextPropagule&&griefing()&&!stocked();
        choice=look(surface,propaguleReady);
        return choice!=null;
    }
    @Override public boolean canContinueToUse() {return choice!=null&&(aim>0||show>0);}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        aim=ArcherfishTargets.aimTicks(random());show=0;
        phase(Archerfish.Phase.AIM);
    }
    @Override public void stop() {
        choice=null;aim=0;show=0;
        phase(Archerfish.Phase.IDLE);
        if(cooldownUntil<=now()) cooldownUntil=now()+GIVE_UP_REST;
    }

    @Override public void tick() {
        if(choice==null) return;
        if(aim>0) {
            hold(choice.at());
            if(aim%5==0&&!stillWorth(choice)) {aim=0;choice=null;return;}
            if(--aim>0) return;
            boolean broke=fire(choice);
            if(choice.kind()==ArcherfishTargets.Kind.PROPAGULE&&broke) nextPropagule=now()+ArcherfishTargets.PROPAGULE_EVERY;
            cooldownUntil=now()+ArcherfishTargets.restTicks(random());
            show=SPIT_SHOW;
            phase(Archerfish.Phase.SPIT);
            return;
        }
        if(show>0&&--show==0) {choice=null;}
    }
}
