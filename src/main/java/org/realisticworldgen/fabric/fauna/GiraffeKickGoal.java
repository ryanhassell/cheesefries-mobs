package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;

/** LARGE FAUNA 2 LF2-B1 (giraffe.md 6). THE ONE KICK. A giraffe that a SURVIVAL or ADVENTURE player has just hit lifts a foreleg for {@link Tell#MIN} (10)
 *  ticks (the tell the model draws), kicks ONCE at the attacker if he is still within {@link #REACH} blocks, and then it runs (the mind is told, so the
 *  wary goal takes it away). One kick per {@link #COOLDOWN} (200) ticks. The hit is {@code doHurtTarget}: {@code ATTACK_DAMAGE} {@link #DAMAGE}
 *  (vanilla's difficulty scaling: Easy 3, Normal 4, Hard 6) and the attack knockback. Never on Peaceful, never at a creative or spectator player, never by a
 *  calf. Every strike passes {@link Tell#strike()}. The round is pure ({@link Round}); the goal only reads the world into it. */
public final class GiraffeKickGoal extends Goal {
    public static final float DAMAGE=4F;
    /** The farthest the attacker may stand for the kick to land, the farthest it answers a hit, and the pause after a kick. */
    public static final double REACH=3,ANSWER=8;
    public static final int COOLDOWN=200,KICK_TICKS=14;

    public enum Step {NONE,TELL,STRIKE,STOP}

    /** Whether this player counts at all (survival or adventure: not spectating, not creative). */
    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}

    /** One round: the foreleg's lift, then one kick or none. */
    public static final class Round {
        private final Tell tell=new Tell(Tell.MIN);
        private boolean done,struck;

        public Tell tell() {return tell;}
        public boolean done() {return done;}
        public boolean struck() {return struck;}

        public Step begin(boolean counts,boolean peaceful,boolean grown) {
            if(!counts||peaceful||!grown) {done=true;return Step.NONE;}
            tell.begin();
            return Step.TELL;
        }
        /** One tick. {@code distance} is the gap to the attacker now. */
        public Step tick(boolean counts,boolean peaceful,boolean grown,double distance) {
            if(done) return Step.STOP;
            if(!counts||peaceful||!grown) return stop();
            tell.tick();
            if(!tell.ready()) return Step.TELL;
            if(distance<=REACH&&tell.strike()) {done=true;struck=true;return Step.STRIKE;}
            return stop();
        }
        private Step stop() {tell.cancel();done=true;return Step.STOP;}
    }

    private final Giraffe giraffe;
    private Round round;
    private Player target;
    private long lastKick=Long.MIN_VALUE/2;
    private int look;

    public GiraffeKickGoal(Giraffe giraffe) {
        this.giraffe=giraffe;
        look=giraffe.getRandom().nextInt(5);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean peaceful() {return giraffe.level().getDifficulty()==Difficulty.PEACEFUL;}
    private boolean present(Player player) {
        return player!=null&&player.isAlive()&&player.level()==giraffe.level()
                &&counts(player.isSpectator(),player.isCreative());
    }

    @Override public boolean canUse() {
        if(giraffe.level().isClientSide()) return false;
        var by=giraffe.provoker();
        if(by==null) return false;
        if(--look>0) return false;
        look=5;
        long now=giraffe.level().getGameTime();
        if(giraffe.isBaby()||peaceful()||!present(by)) {
            giraffe.provoke(null);
            return false;
        }
        if(now-lastKick<COOLDOWN||giraffe.distanceToSqr(by)>ANSWER*ANSWER)return false;
        target=by;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return round!=null&&!round.done()&&giraffe.isAlive()&&target==giraffe.provoker()&&present(target);
    }
    @Override public void start() {
        round=new Round();
        round.begin(true,peaceful(),!giraffe.isBaby());
        giraffe.setTell(round.tell());
        giraffe.getNavigation().stop();
    }
    @Override public void stop() {
        if(round!=null&&round.struck()) lastKick=giraffe.level().getGameTime();
        if(round!=null) round.tell().cancel();
        giraffe.setTell(null);
        // it runs: the mind is told who it is running from
        if(target!=null&&giraffe.provoker()==target) {
            if(present(target))giraffe.mind().told(target,target.position());
            giraffe.provoke(null);
        }
        round=null;target=null;
    }
    @Override public void tick() {
        if(!canContinueToUse())return;
        giraffe.getLookControl().setLookAt(target,30,30);
        var step=round.tick(counts(target.isSpectator(),target.isCreative()),peaceful(),!giraffe.isBaby(),giraffe.distanceTo(target));
        giraffe.getNavigation().stop();
        if(step==Step.STRIKE) {
            giraffe.doHurtTarget((ServerLevel)giraffe.level(),(LivingEntity)target);
            giraffe.setKick();
        } else if(step==Step.TELL) giraffe.setTell(round.tell());
    }
}
