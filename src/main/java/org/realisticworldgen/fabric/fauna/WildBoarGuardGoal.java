package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** MORE FAUNA MF-B2 (wild_boar.md 6 "Danger to players, exactly"). A SOW WITH PIGLETS CHARGES, AFTER A TELL. Not a hunt:
 *  <ul>
 *  <li>A SOW with a piglet within {@link #PIGLET_REACH} (8) charges a body that comes within {@link #PROVOKE} (5) of that piglet: a player,
 *      or a wild wolf. A MALE strikes only a player who has HURT HIM (within {@link #GRUDGE_TICKS}).</li>
 *  <li>First a TELL of {@link Tell#STANDARD} (20) ticks (crest up, head low, the stamp and the snort; the model reads the synced
 *      counter), then ONE rush of at most {@link #RUSH_TICKS} ticks that never carries her more than {@link #CHARGE_MAX} (16) blocks from
 *      where the tell began, ONE strike of {@link #DAMAGE} damage through {@link Tell#strike()}, then a {@link #COOLDOWN} and back to the
 *      young.</li>
 *  <li>NEVER on Peaceful, never at a creative or spectator player, never at a player in a boat or riding, never at a player the
 *      sounder knows (fed by his hand: {@code Mind.fedBy}). It never targets any other animal or a villager.</li>
 *  </ul>
 *  The whole round is pure ({@link Round}); the goal only reads the world into it. */
public final class WildBoarGuardGoal extends Goal {
    /** A piglet counts as hers within this many blocks of the sow. */
    public static final double PIGLET_REACH=8;
    /** A body within this many blocks of a piglet is a threat to it. */
    public static final double PROVOKE=5;
    /** The rush never carries the boar farther than this from where the tell began (neither pursues past 16 blocks). */
    public static final double CHARGE_MAX=16;
    /** The most ticks a rush lasts, and the cool-down after a round (wild_boar.md section 5 item 3: a 200-tick cooldown). */
    public static final int RUSH_TICKS=60,COOLDOWN=200;
    /** A male remembers a player who hurt him this long (ticks of {@code tickCount}). */
    public static final int GRUDGE_TICKS=600;
    /** The damage of the strike (the attack attribute is set to it): one and a half hearts. */
    public static final float DAMAGE=3F;
    /** The ticks between two looks for a threat. */
    public static final int LOOK_EVERY=10;

    /** What a round asks of the animal this tick. */
    public enum Step {NONE,TELL,RUSH,STRIKE,STOP}

    // ---------------------------------------------------------------- the pure rules

    /** Whether this animal ever guards: a grown sow with a piglet within reach. */
    public static boolean sowMayGuard(boolean sow,boolean grown,double nearestPiglet) {
        return sow&&grown&&nearestPiglet<=PIGLET_REACH;
    }
    /** Whether a body at this distance from the piglet is a threat to it. */
    public static boolean provoked(double bodyToPiglet) {return bodyToPiglet<=PROVOKE;}
    /** Whether a male answers this player: he HURT him within {@link #GRUDGE_TICKS} ticks and he is within {@link #CHARGE_MAX}. */
    public static boolean maleAnswers(boolean hurtByThatBody,long ticksSinceHurt,double distance) {
        return hurtByThatBody&&ticksSinceHurt>=0&&ticksSinceHurt<=GRUDGE_TICKS&&distance<=CHARGE_MAX;
    }
    /** Whether this body may be charged at all. A player: not a spectator, not creative, not known to the sounder (fed by his hand), and
     *  not in a boat or riding. Anything that is not a player is a wolf the caller has already found wild; the Peaceful rule is the
     *  round's. */
    public static boolean mayTarget(boolean player,boolean spectator,boolean creative,boolean known,boolean riding) {
        if(!player) return true;
        return !spectator&&!creative&&!known&&!riding;
    }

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
        /** One tick. {@code fromStart}: how far the boar is now from where the tell began; {@code toTarget} and {@code reach}: the gap to
         *  the body and the gap at which the boar connects. */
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

    private final WildBoar boar;
    private Round round;
    private LivingEntity target;
    private WildBoar piglet;
    private double startX,startZ;
    private int look,cooldown;

    public WildBoarGuardGoal(WildBoar boar) {
        this.boar=boar;
        look=boar.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean peaceful() {return boar.level().getDifficulty()==Difficulty.PEACEFUL;}

    private boolean mayTarget(Entity e) {
        if(!(e instanceof LivingEntity t)||!GuardTarget.present(boar,t)) return false;
        if(!(e instanceof Player p)) return e instanceof Wolf w&&!w.isTame()&&w.isAlive();
        return mayTarget(true,p.isSpectator(),p.isCreative(),boar.knows(p),p.isPassenger());
    }
    @Override public boolean canUse() {
        if(boar.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(peaceful()||boar.isBaby()) return false;
        var level=(ServerLevel)boar.level();
        if(boar.male()) {
            var hurter=boar.getLastHurtByMob();
            long since=boar.tickCount-boar.getLastHurtByMobTimestamp();
            if(hurter instanceof Player p&&hurter.isAlive()&&mayTarget(p)
                    &&maleAnswers(true,since,Math.sqrt(boar.distanceToSqr(p)))) {target=p;piglet=null;return true;}
            return false;
        }
        piglet=boar.pigletNear(PIGLET_REACH);
        if(piglet==null||!sowMayGuard(true,!boar.isBaby(),Math.sqrt(boar.distanceToSqr(piglet)))) {piglet=null;return false;}
        target=threatTo(level,piglet);
        return target!=null;
    }
    /** The nearest body within {@link #PROVOKE} of the piglet that may be charged: a player first, else a wild wolf. */
    private LivingEntity threatTo(ServerLevel level,WildBoar young) {
        var player=level.getNearestPlayer(young.getX(),young.getY(),young.getZ(),PROVOKE,p->mayTarget(p));
        if(player!=null) return player;
        var wolves=level.getEntitiesOfClass(Wolf.class,young.getBoundingBox().inflate(PROVOKE),w->mayTarget(w));
        LivingEntity best=null;double bestD=Double.MAX_VALUE;
        for(var w:wolves) {double d=w.distanceToSqr(young);if(d<bestD) {bestD=d;best=w;}}
        return best;
    }
    @Override public boolean canContinueToUse() {
        return round!=null&&!round.done()&&!peaceful()&&mayTarget(target);
    }

    @Override public void start() {
        round=new Round();
        startX=boar.getX();startZ=boar.getZ();
        boolean sow=!boar.male();
        round.begin(sow?piglet!=null:true,true,peaceful());
        boar.setTell(round.tell());
    }
    @Override public void stop() {
        if(round==null) return;
        round.tell().cancel();
        boar.setTell(round.tell());
        boar.setCharging(false);
        round=null;target=null;piglet=null;
        cooldown=COOLDOWN;
        GuardTarget.stop(boar);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        boolean sow=!boar.male();
        boolean may,still;
        if(sow) {
            var young=boar.pigletNear(PIGLET_REACH);
            may=young!=null;
            still=may&&provoked(Math.sqrt(target.distanceToSqr(young)));
        } else {
            may=true;
            still=boar.tickCount-boar.getLastHurtByMobTimestamp()<=GRUDGE_TICKS;
        }
        double fromStart=Math.hypot(boar.getX()-startX,boar.getZ()-startZ);
        double reach=boar.getBbWidth()*.5+target.getBbWidth()*.5+1.0;
        var step=round.tick(may,still,peaceful(),fromStart,boar.distanceTo(target),reach);
        boar.getLookControl().setLookAt(target,30,30);
        switch(step) {
            case TELL->{GuardTarget.stop(boar);boar.setCharging(false);}
            case RUSH->{
                if(!GuardTarget.rush(boar,target)) {stop();return;}
                boar.setCharging(true);
            }
            case STRIKE->{
                boar.setCharging(false);
                GuardTarget.stop(boar);
                if(GuardTarget.exposed(boar,target)) boar.doHurtTarget((ServerLevel)boar.level(),target);
            }
            case STOP->{stop();return;}
            default->{}
        }
        boar.setTell(round.tell());
    }
}
