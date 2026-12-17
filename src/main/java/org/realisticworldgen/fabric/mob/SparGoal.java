package org.realisticworldgen.fabric.mob;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** TWO BULLS SPARRING. Distinct from a heap's shoving, which is an argument about space: this is two grown males of a
 *  kind facing each other off, reared up and striking -- a walrus bull's tusks jabbed down at the other's neck, an
 *  ibex's horns, a musk ox's boss -- over who is the bigger animal. It is the loudest thing on a haul-out and it is
 *  over in a few seconds. One animal challenges ({@link Sparrer#challenge}) and the other answers on its own goal, so
 *  both are drawn sparring at once; the work's phase runs through the bout so a model can land the jabs on it, and each
 *  jab is heard ({@code clash}) and shoves the other back. Nobody is hurt: a spar is a test, not a fight. */
public final class SparGoal extends Goal {
    public static final double CLOSE=2.4;
    public static final int SHORTEST=80,LONGEST=160,JABS=4;

    /** An animal that can be challenged to a spar. */
    public interface Sparrer {
        /** Whether it would take a challenge now: grown, male, and not busy with anything that matters more. */
        boolean willSpar();
        void challenge(PathfinderMob by);
        PathfinderMob challenger();
    }

    private final PathfinderMob mob;
    private final double look,speed;
    private final int cool;
    private final BooleanSupplier willing;
    private final Consumer<Float> working;
    private final SoundEvent clash;
    private PathfinderMob partner;
    private int timer,length,walking,lastJab;
    private long last=Long.MIN_VALUE/2;
    private int check;

    public SparGoal(PathfinderMob mob,double look,double speed,int cool,BooleanSupplier willing,Consumer<Float> working,
                    SoundEvent clash) {
        this.mob=mob;this.look=look;this.speed=speed;this.cool=cool;this.willing=willing;this.working=working;
        this.clash=clash;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!(mob instanceof Sparrer me)) return false;
        var asked=me.challenger();
        if(asked!=null&&asked.isAlive()&&asked.distanceToSqr(mob)<look*look*2) {partner=asked;return true;}
        if(mob.tickCount-last<cool||--check>0) return false;
        check=20;
        if(!willing.getAsBoolean()||!me.willSpar()) return false;
        partner=null;
        for(var other:mob.level().getEntitiesOfClass(PathfinderMob.class,mob.getBoundingBox().inflate(look),
                e->e!=mob&&e.getType()==mob.getType()&&e instanceof Sparrer s&&s.willSpar()&&s.challenger()==null)) {
            partner=other;break;
        }
        if(partner==null) return false;
        ((Sparrer)partner).challenge(mob);
        return true;
    }
    @Override public boolean canContinueToUse() {
        return partner!=null&&partner.isAlive()&&timer<length&&walking<160&&mob.distanceToSqr(partner)<look*look*2;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;walking=0;lastJab=-1;
        length=SHORTEST+mob.getRandom().nextInt(LONGEST-SHORTEST);
    }
    @Override public void stop() {
        last=mob.tickCount+mob.getRandom().nextInt(Math.max(1,cool/2));
        if(mob instanceof Sparrer me) me.challenge(null);
        partner=null;working.accept(-1F);mob.getNavigation().stop();
    }
    @Override public void tick() {
        MobBehaviour.face(mob,partner);
        double apart=mob.distanceTo(partner);
        if(apart>CLOSE+mob.getBbWidth()*.5) {
            walking++;
            if(mob.getNavigation().isDone()||walking%15==0) mob.getNavigation().moveTo(partner,speed);
            working.accept(0F);
            return;
        }
        mob.getNavigation().stop();
        float phase=timer/(float)length;
        working.accept(Math.max(.001F,phase));
        timer++;
        // A jab on each quarter of the bout's beat: heard, and the other animal knocked back a little.
        int jab=(int)(phase*JABS*2);
        if(jab!=lastJab&&jab%2==1) {
            lastJab=jab;
            if(clash!=null&&!mob.isSilent()) mob.level().playSound(null,mob.getX(),mob.getY(),mob.getZ(),clash,SoundSource.NEUTRAL,
                    1F,.8F+mob.getRandom().nextFloat()*.2F);
            double dx=partner.getX()-mob.getX(),dz=partner.getZ()-mob.getZ(),d=Math.max(.1,Math.sqrt(dx*dx+dz*dz));
            partner.push(dx/d*.18,.02,dz/d*.18);
        }
    }
}
