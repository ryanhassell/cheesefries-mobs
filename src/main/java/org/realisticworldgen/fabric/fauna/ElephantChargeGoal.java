package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** BIG FAUNA BF-B6 (1.7). THE MOCK CHARGE: a cow with a calf near answers a player who comes within {@link #PROVOKE} blocks of the calf with
 *  a TELL of {@link Tell#STANDARD} (20) ticks (ears out, trunk up; the model reads the synced counter) and then a short rush that STOPS
 *  SHORT, {@link #STOP_SHORT} blocks from the player, doing no harm. Only an elephant the player has HIT (within {@link #HIT_MEMORY} ticks)
 *  rushes home: then, and only then, the strike lands, through {@link Tell#strike()}. Never on Peaceful, never at a creative or spectator
 *  player, never by a bull or a cow without a calf.
 *
 *  <p>The whole round is pure ({@link Round}); the goal only reads the world into it. */
public final class ElephantChargeGoal extends Goal {
    /** A player within this many blocks of the calf is a threat to it. */
    public static final double PROVOKE=5;
    /** A calf counts as hers when it is within this many blocks of the cow. */
    public static final double CALF_REACH=14;
    /** The rush never carries the cow farther than this from where the tell began. */
    public static final double CHARGE_MAX=8;
    /** The mock charge stops this far from the player. */
    public static final double STOP_SHORT=3.5;
    /** The most ticks a rush lasts, the cool-down after a round, and how long a hit is remembered. */
    public static final int RUSH_TICKS=60,COOLDOWN=600,HIT_MEMORY=600,LOOK_EVERY=10;

    public enum Step {NONE,TELL,RUSH,STOP_SHORT,STRIKE,STOP}

    // ---------------------------------------------------------------- the pure rules

    public static boolean mayGuard(boolean cow,boolean grown,boolean calfNear) {return cow&&grown&&calfNear;}
    public static boolean provoked(double playerToCalf) {return playerToCalf<=PROVOKE;}
    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}
    /** Whether a hit at {@code hitAt} still counts at {@code now}. */
    public static boolean hitCounts(long hitAt,long now) {return hitAt>=0&&now-hitAt<=HIT_MEMORY;}

    /** One round: the tell, the rush, then the stop short, or (after a hit) the strike. */
    public static final class Round {
        private final Tell tell=new Tell(Tell.STANDARD);
        private boolean rushing,done;
        private int rush;

        public Tell tell() {return tell;}
        public boolean rushing() {return rushing&&!done;}
        public boolean done() {return done;}

        public Step begin(boolean mayGuard,boolean provoked,boolean peaceful) {
            if(!mayGuard||!provoked||peaceful) {done=true;return Step.NONE;}
            tell.begin();
            return Step.TELL;
        }
        /** One tick. {@code hit}: the player has hit this elephant; {@code reach}: the gap at which a real charge connects. */
        public Step tick(boolean mayGuard,boolean stillProvoked,boolean peaceful,double fromStart,double toTarget,double reach,boolean hit) {
            if(done) return Step.STOP;
            if(peaceful||!mayGuard) return stop();
            if(!rushing) {
                if(!stillProvoked) return stop();
                tell.tick();
                if(tell.ready()) {rushing=true;return Step.RUSH;}
                return Step.TELL;
            }
            if(fromStart>CHARGE_MAX||++rush>RUSH_TICKS) return stop();
            if(hit) {
                if(toTarget<=reach&&tell.strike()) {done=true;return Step.STRIKE;}
                return Step.RUSH;
            }
            if(toTarget<=STOP_SHORT) {tell.cancel();done=true;return Step.STOP_SHORT;}
            return Step.RUSH;
        }
        private Step stop() {tell.cancel();done=true;return Step.STOP;}
    }

    // ---------------------------------------------------------------- the goal

    private final Elephant elephant;
    private Round round;
    private Player target;
    private double startX,startZ;
    private int look,cooldown;

    public ElephantChargeGoal(Elephant elephant) {
        this.elephant=elephant;
        look=elephant.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    private boolean peaceful() {return elephant.level().getDifficulty()==Difficulty.PEACEFUL;}

    @Override public boolean canUse() {
        if(elephant.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(peaceful()||!elephant.guards()) return false;
        var calf=elephant.calfNear(CALF_REACH);
        if(calf==null) return false;
        var level=(ServerLevel)elephant.level();
        var player=level.getNearestPlayer(calf.getX(),calf.getY(),calf.getZ(),PROVOKE,
                p->p instanceof Player pl&&counts(pl.isSpectator(),pl.isCreative()));
        if(player==null) return false;
        target=player;
        return true;
    }
    @Override public boolean canContinueToUse() {return round!=null&&!round.done()&&target!=null&&target.isAlive();}

    @Override public void start() {
        round=new Round();
        startX=elephant.getX();startZ=elephant.getZ();
        round.begin(true,true,peaceful());
        elephant.setTell(round.tell());
    }
    @Override public void stop() {
        if(round!=null) round.tell().cancel();
        elephant.setTell(round==null?null:round.tell());
        elephant.setCharging(false);
        round=null;target=null;
        cooldown=COOLDOWN;
        elephant.getNavigation().stop();
    }
    @Override public void tick() {
        // Guarded at the top: stop() nulls both, and this goal asks for every tick.
        var r=round;var player=target;
        if(r==null||player==null) return;
        var calf=elephant.calfNear(CALF_REACH);
        boolean still=calf!=null&&provoked(Math.sqrt(player.distanceToSqr(calf)))&&counts(player.isSpectator(),player.isCreative());
        double fromStart=Math.hypot(elephant.getX()-startX,elephant.getZ()-startZ);
        double reach=elephant.getBbWidth()*.5+player.getBbWidth()*.5+1.2;
        boolean hit=hitCounts(elephant.hitAt(player),elephant.level().getGameTime());
        var step=r.tick(elephant.guards()&&calf!=null,still,peaceful(),fromStart,elephant.distanceTo(player),reach,hit);
        elephant.getLookControl().setLookAt(player,30,30);
        switch(step) {
            case TELL->{elephant.getNavigation().stop();elephant.setCharging(false);}
            case RUSH->{elephant.setCharging(true);elephant.getNavigation().moveTo(player,1.5);}
            case STOP_SHORT->{elephant.setCharging(false);elephant.getNavigation().stop();}
            case STRIKE->{
                elephant.setCharging(false);
                elephant.doHurtTarget((ServerLevel)elephant.level(),(LivingEntity)player);
            }
            default->{}
        }
        elephant.setTell(r.tell());
    }
}
