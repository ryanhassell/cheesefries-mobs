package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** BIG FAUNA BF-B3 (1.4). WHEN IT IS HIT AND CANNOT GET AWAY: a HISS of {@link #HISS_TICKS} (12, over {@link Tell#MIN}) with the
 *  mouth open, and then ONE swipe, at the animal that hit it, if that animal is still within reach. A snow leopard never attacks a
 *  player: a player who has not hit it, however near, gets nothing from this goal ({@link #mayStrike}); a player who has hit it
 *  gets the hiss and then at most one swipe a round, with a cool-down, and the leopard goes on to flee (its mind's fear is already
 *  up). Never on Peaceful, never at a creative or spectator player, never by a cub.
 *
 *  <p>The round is pure ({@link Round}); the goal only reads the world into it. Every strike passes {@link Tell#strike()}. */
public final class SnowLeopardDefendGoal extends Goal {
    /** The hiss before the swipe (ticks), the swipe's damage, the cool-down after a round and the longest a round runs. */
    public static final int HISS_TICKS=12,COOLDOWN=160,ROUND_MAX=60;
    public static final float DAMAGE=3F;
    /** It answers a hit only from this near, and only for this long after it (ticks). */
    public static final double ANSWER_REACH=4.5;
    public static final int MEMORY=100;

    /** What a round asks of the animal this tick. */
    public enum Step {NONE,HISS,SWIPE,STOP}

    // ---------------------------------------------------------------- the pure rules

    /** The one rule that keeps it off a player: it swipes only at something that has hit it, after a full hiss. */
    public static boolean mayStrike(boolean wasHit,boolean hissed) {return wasHit&&hissed;}
    /** Whether this attacker counts at all (not a spectator, not a creative player). */
    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}

    /** One round: the hiss, then the swipe. */
    public static final class Round {
        private final Tell tell=new Tell(HISS_TICKS);
        private int ran;
        private boolean done;

        public Tell tell() {return tell;}
        public boolean done() {return done;}
        public Step begin(boolean wasHit,boolean peaceful,boolean cub) {
            if(!wasHit||peaceful||cub) {done=true;return Step.NONE;}
            tell.begin();
            return Step.HISS;
        }
        /** One tick. {@code toTarget} and {@code reach}: the gap to the animal that hit it, and the gap at which the swipe lands. */
        public Step tick(boolean wasHit,boolean peaceful,double toTarget,double reach) {
            if(done) return Step.STOP;
            if(peaceful||!wasHit||++ran>ROUND_MAX) {tell.cancel();done=true;return Step.STOP;}
            if(!tell.ready()) {tell.tick();return Step.HISS;}
            if(toTarget>reach) {tell.cancel();done=true;return Step.STOP;}
            if(mayStrike(wasHit,tell.strike())) {done=true;return Step.SWIPE;}
            return Step.HISS;
        }
    }

    // ---------------------------------------------------------------- the goal

    private final SnowLeopard cat;
    private Round round;
    private LivingEntity target;
    private int look,cooldown;

    public SnowLeopardDefendGoal(SnowLeopard cat) {
        this.cat=cat;
        look=cat.getRandom().nextInt(5);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean peaceful() {return cat.level().getDifficulty()==Difficulty.PEACEFUL;}

    @Override public boolean canUse() {
        if(cat.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--look>0) return false;
        look=5;
        if(peaceful()||cat.isBaby()) return false;
        var hitBy=cat.getLastHurtByMob();
        if(hitBy==null||!hitBy.isAlive()||cat.tickCount-cat.getLastHurtByMobTimestamp()>MEMORY) return false;
        if(hitBy instanceof Player p&&!counts(p.isSpectator(),p.isCreative())) return false;
        if(cat.distanceTo(hitBy)>ANSWER_REACH) return false;
        target=hitBy;
        return true;
    }
    @Override public boolean canContinueToUse() {return round!=null&&!round.done()&&target!=null&&target.isAlive();}
    @Override public void start() {
        round=new Round();
        round.begin(true,peaceful(),cat.isBaby());
        cat.setHiss(round.tell());
    }
    @Override public void stop() {
        if(round!=null) round.tell().cancel();
        cat.setHiss(round==null?null:round.tell());
        round=null;target=null;
        cooldown=COOLDOWN;
        cat.getNavigation().stop();
    }
    @Override public void tick() {
        if(round==null||target==null) return;
        boolean wasHit=cat.getLastHurtByMob()==target;
        double reach=cat.getBbWidth()*.5+target.getBbWidth()*.5+1.4;
        var step=round.tick(wasHit,peaceful(),cat.distanceTo(target),reach);
        cat.getLookControl().setLookAt(target,40,40);
        cat.getNavigation().stop();
        if(step==Step.SWIPE&&cat.level() instanceof ServerLevel level) {
            cat.swiped();
            cat.doHurtTarget(level,target);
        }
        cat.setHiss(round.tell());
    }
}
