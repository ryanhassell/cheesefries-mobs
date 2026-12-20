package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** BIG FAUNA BF-B7 (1.8). THE YAWN, AND THE CHARGE THAT FOLLOWS A HIT. A hippo never attacks out of nothing:
 *  <ul>
 *  <li><b>The yawn is the warning.</b> A player (survival) within {@link #WARN} blocks of a hippo that is in the water gets a
 *      {@link #YAWN_TICKS}-tick yawn (the synced tell; the model opens the jaw for it), then the hippo is quiet for
 *      {@link #YAWN_COOLDOWN} ticks. It hurts nobody.</li>
 *  <li><b>It attacks only if hit.</b> The one thing that makes it charge is damage from a living thing within
 *      {@link #REVENGE_REACH}, taken in the last {@link #REVENGE_TICKS}: a {@link Tell#STANDARD}-tick tell, then one short charge
 *      (never past {@link #CHARGE_MAX} blocks from where it stood), one strike of {@link #DAMAGE}, and a cool-down. Never on
 *      Peaceful; every strike passes {@link Tell#strike()}.</li>
 *  </ul>
 *  The round is pure ({@link Round}); the goal only reads the world into it. */
public final class HippoWarnGoal extends Goal {
    /** A player this near a hippo in the water is warned off by the yawn. */
    public static final double WARN=6;
    /** A living thing that hit the hippo this recently and is this near is what it charges. */
    public static final int REVENGE_TICKS=100;
    public static final double REVENGE_REACH=14;
    /** The charge never carries the hippo farther than this from where the tell began, and times out. */
    public static final double CHARGE_MAX=8;
    public static final int YAWN_TICKS=40;
    public static final int RUSH_TICKS=60,CHARGE_COOLDOWN=600,YAWN_COOLDOWN=400;
    /** The strike's damage (the attack attribute is set to it): four, two hearts. */
    public static final float DAMAGE=4F;
    public static final int LOOK_EVERY=10;

    /** What a round asks of the animal this tick. */
    public enum Step {NONE,TELL,RUSH,STRIKE,STOP}

    // ---------------------------------------------------------------- the pure rules

    /** Whether a player at this distance from a hippo in the water is warned. */
    public static boolean warns(boolean inWater,double distance) {return inWater&&distance<=WARN;}
    /** Whether this player counts at all (survival, not spectating). */
    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}
    /** Whether a hit still is a reason to charge: recent enough, and its author near enough. */
    public static boolean revenge(int ticksSinceHit,double distanceToAttacker) {
        return ticksSinceHit>=0&&ticksSinceHit<=REVENGE_TICKS&&distanceToAttacker<=REVENGE_REACH;
    }

    /** One round, a yawn or a charge. */
    public static final class Round {
        private final Tell tell;
        private final boolean charge;
        private boolean rushing,done;
        private int rush;

        /** @param charge false for a yawn (no strike, ever), true for the answer to a hit. */
        public Round(boolean charge) {
            this.charge=charge;
            tell=new Tell(charge?Tell.STANDARD:YAWN_TICKS);
        }
        public Tell tell() {return tell;}
        public boolean rushing() {return rushing&&!done;}
        public boolean done() {return done;}
        public boolean isCharge() {return charge;}

        /** Opens the round. A charge is never begun on Peaceful. */
        public Step begin(boolean peaceful) {
            if(charge&&peaceful) {done=true;return Step.NONE;}
            tell.begin();
            return Step.TELL;
        }
        /** One tick. {@code warranted}: the reason still holds (a player still near; the attacker still near). {@code fromStart}:
         *  how far the hippo is from where the tell began; {@code toTarget} and {@code reach}: the gap to the target and the gap at
         *  which it connects. */
        public Step tick(boolean warranted,boolean peaceful,double fromStart,double toTarget,double reach) {
            if(done) return Step.STOP;
            if(!warranted||charge&&peaceful) return stop();
            if(!rushing) {
                tell.tick();
                if(tell.ready()) {
                    if(!charge) return stop();         // the yawn is over: nothing was struck
                    rushing=true;
                    return Step.RUSH;
                }
                return Step.TELL;
            }
            if(fromStart>CHARGE_MAX||++rush>RUSH_TICKS) return stop();
            if(toTarget<=reach&&tell.strike()) {done=true;return Step.STRIKE;}
            return Step.RUSH;
        }
        private Step stop() {tell.cancel();done=true;return Step.STOP;}
    }

    // ---------------------------------------------------------------- the goal

    private final Hippo hippo;
    private Round round;
    private LivingEntity target;
    private double startX,startZ;
    private int look,cooldown,yawnCooldown;

    public HippoWarnGoal(Hippo hippo) {
        this.hippo=hippo;
        look=hippo.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    private boolean peaceful() {return hippo.level().getDifficulty()==Difficulty.PEACEFUL;}

    @Override public boolean canUse() {
        if(hippo.level().isClientSide()) return false;
        if(cooldown>0) cooldown--;
        if(yawnCooldown>0) yawnCooldown--;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(hippo.isBaby()) return false;
        var level=(ServerLevel)hippo.level();
        // The charge: only the answer to a hit.
        var by=hippo.getLastHurtByMob();
        if(cooldown==0&&!peaceful()&&GuardTarget.present(hippo,by)&&level.hasChunkAt(by.blockPosition())
                &&revenge(hippo.tickCount-hippo.getLastHurtByMobTimestamp(),hippo.distanceTo(by))) {
            target=by;
            round=new Round(true);
            return true;
        }
        // The yawn: a player near a hippo in the water.
        if(yawnCooldown==0&&hippo.isInWater()) {
            var player=level.getNearestPlayer(hippo.getX(),hippo.getY(),hippo.getZ(),WARN,
                    e->e instanceof Player p&&p.isAlive()&&counts(p.isSpectator(),p.isCreative()));
            if(player!=null&&warns(true,hippo.distanceTo(player))) {
                target=player;
                round=new Round(false);
                return true;
            }
        }
        return false;
    }
    @Override public boolean canContinueToUse() {
        return round!=null&&!round.done()&&GuardTarget.present(hippo,target)&&hippo.level().hasChunkAt(target.blockPosition())
                &&(!round.isCharge()||!peaceful()&&target==hippo.getLastHurtByMob());
    }

    @Override public void start() {
        if(round==null||target==null) return;
        startX=hippo.getX();startZ=hippo.getZ();
        round.begin(peaceful());
        hippo.setTell(round.tell());
    }
    @Override public void stop() {
        if(round==null) return;
        round.tell().cancel();
        if(round.isCharge()) cooldown=CHARGE_COOLDOWN; else yawnCooldown=YAWN_COOLDOWN;
        hippo.setTell(round.tell());
        hippo.setCharging(false);
        round=null;target=null;
        hippo.getNavigation().stop();
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        double fromStart=Math.hypot(hippo.getX()-startX,hippo.getZ()-startZ);
        double reach=hippo.getBbWidth()*.5+target.getBbWidth()*.5+1.2;
        boolean warranted=round.isCharge()?revenge(hippo.tickCount-hippo.getLastHurtByMobTimestamp(),hippo.distanceTo(target))
                :warns(hippo.isInWater(),hippo.distanceTo(target));
        var step=round.tick(warranted,peaceful(),fromStart,hippo.distanceTo(target),reach);
        if(step==Step.STOP) {stop();return;}
        hippo.getLookControl().setLookAt(target,30,30);
        switch(step) {
            case TELL->{hippo.getNavigation().stop();hippo.setCharging(false);}
            case RUSH->{hippo.setCharging(true);hippo.getNavigation().moveTo(target,1.6);}
            case STRIKE->{
                hippo.setCharging(false);
                hippo.getNavigation().stop();
                if(hippo.hasLineOfSight(target)) hippo.doHurtTarget((ServerLevel)hippo.level(),target);
            }
            default->{}
        }
        hippo.setTell(round.tell());
    }
}
