package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** CRAYFISH 2.1.3. The caridoid escape reflex: when something dangerous comes near in the water, the animal is thrown
 *  BACKWARD, away from it, by a snap of the abdomen -- a crayfish, a shrimp, a lobster, a krill. It keeps FACING the
 *  threat while it goes (the claws stay between it and the danger) and lets the water's drag stop it.
 *
 *  One impulse per flip ({@link #impulse}), a flip lasting {@code ticks} ticks for the model to draw, a rest between
 *  flips, and a budget: after {@code most} flips in a row the animal is SPENT for a while and can only display
 *  ({@link Budget}). So a chase by an otter is a chase the otter usually wins. The threat search is one
 *  {@link MobBehaviour#nearest} query every five ticks, and none at all while the animal is tucked away in a refuge. */
public class TailFlipGoal extends Goal {
    /** What the animal must give the goal: a state to draw the flip in, and whether it is hidden away. */
    public interface Flipper {
        /** The flip begins (progress 0), runs (0 to 1) and ends ({@code on} false). */
        void setFlipping(boolean on,float progress);
        /** Hidden in a refuge or dug in: it does not flip, it sits. */
        boolean tucked();
    }
    /** @param fright how close a threat must come, @param frightSneak how close a SNEAKING player must come,
     *  @param ticks how long a flip is drawn, @param push horizontal b/t of the impulse, @param lift upward b/t,
     *  @param rest ticks between flips, @param most flips in a row, @param spent ticks of exhaustion after them. */
    public record Params(double fright,double frightSneak,int ticks,double push,double lift,int rest,int most,int spent) {}

    /** The flip budget, pure so a test can run it without an animal: flips come {@code rest} ticks apart, and the
     *  {@code most}th in a row spends the animal for {@code spent} ticks. A pause longer than four rests starts the count again. */
    public static final class Budget {
        private final Params p;
        private int flips;
        private long restUntil,spentUntil,last=-1_000_000;
        public Budget(Params p) {this.p=p;}
        public boolean spent(long now) {return now<spentUntil;}
        public boolean ready(long now) {return !spent(now)&&now>=restUntil;}
        /** A flip has just finished at {@code now}. */
        public void flipped(long now) {
            if(now-last>p.rest()*4L) flips=0;
            last=now;
            flips++;
            restUntil=now+p.rest();
            if(flips>=p.most()) {spentUntil=now+p.spent();flips=0;}
        }
        public int flips() {return flips;}
        /** ABUNDANCE 2.1 C. The rest between flips ends now (a pinch has just made room to get away); never touches the
         *  spent time, so an exhausted animal is still exhausted. */
        public void free(long now) {restUntil=Math.min(restUntil,now);}
    }

    /** The impulse of a flip: horizontally AWAY from the threat by {@code push}, and {@code lift} up. A threat on top of
     *  the animal gives a flip straight along +x, never a zero. */
    public static Vec3 impulse(Vec3 mob,Vec3 threat,double push,double lift) {
        double dx=mob.x-threat.x,dz=mob.z-threat.z,length=Math.sqrt(dx*dx+dz*dz);
        if(length<1e-4) {dx=1;dz=0;length=1;}
        return new Vec3(dx/length*push,lift,dz/length*push);
    }
    /** The yaw (the game's convention, 0 = +z) that faces from one point toward another. */
    public static float yawToward(Vec3 from,Vec3 to) {
        return (float)(Math.atan2(to.z-from.z,to.x-from.x)*(180/Math.PI))-90;
    }

    private final PathfinderMob mob;
    private final Flipper flipper;
    private final Params params;
    private final Predicate<Entity> threats;
    private final Budget budget;
    private Entity threat;
    private int flipTick;

    public <M extends PathfinderMob & Flipper> TailFlipGoal(M mob,Params params,Predicate<Entity> threats) {
        this.mob=mob;this.flipper=mob;this.params=params;this.threats=threats;budget=new Budget(params);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }
    /** Exhausted: it can only display. */
    public boolean spent() {return budget.spent(mob.tickCount);}
    public Budget budget() {return budget;}

    @Override public boolean canUse() {
        if(!mob.isInWater()||flipper.tucked()||!budget.ready(mob.tickCount)) return false;
        boolean hurt=mob.hurtTime>0;
        threat=null;
        if(hurt) threat=mob.getLastHurtByMob();
        if(threat==null&&(mob.tickCount+mob.getId())%5==0) {
            var found=MobBehaviour.nearest(mob,params.fright(),threats);
            if(found!=null) {
                // A sneaking player is only a threat much nearer: the same shyness as a real animal's.
                boolean sneaking=found instanceof Player p&&p.isCrouching();
                if(!sneaking||found.distanceToSqr(mob)<=params.frightSneak()*params.frightSneak()) threat=found;
            }
        }
        return threat!=null||hurt;
    }
    @Override public boolean canContinueToUse() {return flipTick<params.ticks();}
    @Override public boolean isInterruptable() {return false;}
    @Override public void start() {
        flipTick=0;
        mob.getNavigation().stop();
        Vec3 from=threat!=null?threat.position()
                :mob.position().add(-Math.sin(Math.toRadians(mob.getYRot())),0,Math.cos(Math.toRadians(mob.getYRot())));
        // The body is not turned: it goes on facing the thing, so the push is BACKWARD along its own heading.
        mob.setDeltaMovement(mob.getDeltaMovement().add(impulse(mob.position(),from,params.push(),params.lift())));
        flipper.setFlipping(true,0);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        flipTick++;
        if(threat!=null&&threat.isAlive()) MobBehaviour.face(mob,threat);
        flipper.setFlipping(true,Math.min(1F,flipTick/(float)params.ticks()));
    }
    @Override public void stop() {
        flipper.setFlipping(false,0);
        budget.flipped(mob.tickCount);
        threat=null;
    }
}
