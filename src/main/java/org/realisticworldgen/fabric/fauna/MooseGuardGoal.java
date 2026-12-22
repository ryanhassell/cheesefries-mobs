package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** BIG FAUNA BF-B2 (1.3). A COW WITH A CALF ANSWERS A PLAYER WHO COMES TOO NEAR THE CALF. Not a hunt: first a TELL of
 *  {@link Tell#STANDARD} (20) ticks (ears back, head low, hackles; the model reads the synced counter), and only when the tell has
 *  run its whole length a short CHARGE (knockback, {@link #DAMAGE} damage, never farther than {@link #CHARGE_MAX} blocks from where it
 *  stood, one strike, then a cool-down). Never on Peaceful, never at a creative or spectator player, never by a bull or a cow
 *  without a calf. Every strike passes {@link Tell#strike()}.
 *
 *  <p>The whole round is pure ({@link Round}); the goal only reads the world into it. */
public final class MooseGuardGoal extends Goal {
    /** A player within this many blocks of the calf is a threat to it. */
    public static final double PROVOKE=4;
    /** A calf counts as hers when it is within this many blocks of the cow. */
    public static final double CALF_REACH=12;
    /** The charge never carries the cow farther than this from where the tell began. */
    public static final double CHARGE_MAX=6;
    /** The most ticks a rush lasts, and the cool-down after a round. */
    public static final int RUSH_TICKS=50,COOLDOWN=400;
    /** The damage of the strike (the attack attribute is set to it). */
    public static final float DAMAGE=2F;
    /** The ticks between two looks for a threat. */
    public static final int LOOK_EVERY=10;

    /** What a round asks of the animal this tick. */
    public enum Step {NONE,TELL,RUSH,STRIKE,STOP}

    // ---------------------------------------------------------------- the pure rules

    /** Whether this animal ever guards: a grown cow with a calf of her kind near. */
    public static boolean mayGuard(boolean cow,boolean grown,boolean calfNear) {return cow&&grown&&calfNear;}
    /** Whether a player at this distance from the calf is a threat to it. */
    public static boolean provoked(double playerToCalf) {return playerToCalf<=PROVOKE;}
    /** Whether this player counts at all (survival, not spectating). */
    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}

    /** One round: the tell, the rush, the strike. */
    public static final class Round {
        private final Tell tell=new Tell(Tell.STANDARD);
        private boolean rushing,done;
        private int rush;

        public Tell tell() {return tell;}
        public boolean rushing() {return rushing&&!done;}
        public boolean done() {return done;}

        /** Opens the round. Nothing starts on Peaceful or without a reason to guard. */
        public Step begin(boolean mayGuard,boolean provoked,boolean peaceful) {
            if(!mayGuard||!provoked||peaceful) {done=true;return Step.NONE;}
            tell.begin();
            return Step.TELL;
        }
        /** One tick. {@code fromStart}: how far the cow is now from where the tell began; {@code toTarget} and {@code reach}: the
         *  gap to the player and the gap at which the cow connects. */
        public Step tick(boolean mayGuard,boolean stillProvoked,boolean peaceful,double fromStart,double toTarget,double reach) {
            if(done) return Step.STOP;
            if(peaceful||!mayGuard) return stop();
            if(!rushing) {
                if(!stillProvoked) return stop();
                tell.tick();
                if(tell.ready()) {rushing=true;return Step.RUSH;}
                return Step.TELL;
            }
            if(fromStart>CHARGE_MAX||++rush>RUSH_TICKS) return stop();
            if(toTarget<=reach&&tell.strike()) {done=true;return Step.STRIKE;}
            return Step.RUSH;
        }
        private Step stop() {tell.cancel();done=true;return Step.STOP;}
    }

    // ---------------------------------------------------------------- the goal

    private final Moose moose;
    private Round round;
    private Player target;
    private double startX,startZ;
    private int look,cooldown;

    public MooseGuardGoal(Moose moose) {
        this.moose=moose;
        look=moose.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean peaceful() {return moose.level().getDifficulty()==Difficulty.PEACEFUL;}

    @Override public boolean canUse() {
        if(moose.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(peaceful()||!moose.guards()) return false;
        var calf=moose.calfNear(CALF_REACH);
        if(calf==null) return false;
        var level=(ServerLevel)moose.level();
        var player=level.getNearestPlayer(calf.getX(),calf.getY(),calf.getZ(),PROVOKE,
                p->p instanceof Player pl&&counts(pl.isSpectator(),pl.isCreative()));
        if(!GuardTarget.present(moose,player)) return false;
        target=player;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return round!=null&&!round.done()&&!peaceful()&&GuardTarget.present(moose,target);
    }

    @Override public void start() {
        round=new Round();
        startX=moose.getX();startZ=moose.getZ();
        round.begin(true,true,peaceful());
        moose.setTell(round.tell());
    }
    @Override public void stop() {
        if(round==null) return;
        round.tell().cancel();
        moose.setTell(round.tell());
        moose.setCharging(false);
        round=null;target=null;
        cooldown=COOLDOWN;
        GuardTarget.stop(moose);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        var calf=moose.calfNear(CALF_REACH);
        boolean still=calf!=null&&provoked(Math.sqrt(target.distanceToSqr(calf)))&&counts(target.isSpectator(),target.isCreative());
        double fromStart=Math.hypot(moose.getX()-startX,moose.getZ()-startZ);
        double reach=moose.getBbWidth()*.5+target.getBbWidth()*.5+1.2;
        var step=round.tick(moose.guards()&&calf!=null,still,peaceful(),fromStart,moose.distanceTo(target),reach);
        moose.getLookControl().setLookAt(target,30,30);
        switch(step) {
            case TELL->{GuardTarget.stop(moose);moose.setCharging(false);}
            case RUSH->{
                if(!GuardTarget.rush(moose,target)) {stop();return;}
                moose.setCharging(true);
            }
            case STRIKE->{
                moose.setCharging(false);
                GuardTarget.stop(moose);
                if(GuardTarget.exposed(moose,target)) moose.doHurtTarget((ServerLevel)moose.level(),(LivingEntity)target);
            }
            case STOP->{stop();return;}
            default->{}
        }
        moose.setTell(round.tell());
    }
}
