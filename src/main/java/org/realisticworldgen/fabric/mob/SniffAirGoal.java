package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** STANDING UP TO SCENT THE AIR. A bear that catches something it cannot place stands on its hind legs, nose up, and
 *  works the air until it has it -- which is not a threat, though every film of it is cut as one, and it is the single
 *  most bear-like thing an animal can do at a distance a player can safely watch from.
 *
 *  Two things set it off: something the animal is interested in at the edge of its notice ({@code near} to {@code far}
 *  blocks) that it has not already placed, and, now and then, nothing at all -- an animal on the move stops and checks
 *  the wind. It stands for {@code ticks}, turning its head to whatever it caught (or across the wind if it caught
 *  nothing), and the animal is told what it placed so it can decide what to do about it: a bear that has scented you is
 *  no longer surprised by you, and walks away.
 *
 *  <h2>Cheap</h2>
 *  One box query every {@link #LOOK_EVERY} ticks between spells, and nothing while one is cooling down. */
public final class SniffAirGoal extends Goal {
    public static final int LOOK_EVERY=20;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Predicate<LivingEntity> interesting;
    private final double near,far;
    private final int ticks,cool,alone;
    private final Consumer<LivingEntity> placed;
    private final java.util.function.BooleanSupplier willing;
    private LivingEntity caught;
    private int timer,look;
    private float wind;
    private long last=Long.MIN_VALUE/2;
    private final java.util.Set<java.util.UUID> known=new java.util.HashSet<>();

    /** @param alone one chance in this many, a look, of standing up for nothing at all; 0 never
     *  @param placed told of what it caught when it drops back down, or of null if it caught nothing */
    public SniffAirGoal(PathfinderMob mob,MobBehaviour.Busy busy,Predicate<LivingEntity> interesting,double near,double far,
                        int ticks,int cool,int alone,java.util.function.BooleanSupplier willing,Consumer<LivingEntity> placed) {
        this.mob=mob;this.busy=busy;this.interesting=interesting;this.near=near;this.far=far;
        this.ticks=ticks;this.cool=cool;this.alone=alone;this.willing=willing;this.placed=placed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(mob.tickCount-last<cool) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!willing.getAsBoolean()) return false;
        caught=null;
        for(var living:mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(far),
                e->e!=mob&&e.isAlive()&&interesting.test(e))) {
            double d=living.distanceTo(mob);
            if(d<near||d>far||known.contains(living.getUUID())) continue;
            caught=living;break;
        }
        if(caught!=null) return true;
        return alone>0&&mob.getRandom().nextInt(alone)==0;
    }
    @Override public boolean canContinueToUse() {return timer<ticks&&mob.getLastHurtByMob()==null;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;mob.getNavigation().stop();
        wind=mob.getYRot()+(mob.getRandom().nextFloat()-.5F)*160;
    }
    @Override public void stop() {
        last=mob.tickCount+mob.getRandom().nextInt(Math.max(1,cool/2));
        if(caught!=null) {
            known.add(caught.getUUID());
            if(known.size()>16) known.clear();
        }
        placed.accept(caught);
        caught=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
    }
    @Override public void tick() {
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
        busy.setDoing(MobBehaviour.Doing.SNIFF);
        busy.setDoingPhase(timer/(float)ticks);
        timer++;
        // Up, then the nose turns to what it caught -- or sweeps across the wind, a little each way.
        if(caught!=null&&timer>ticks/4) mob.getLookControl().setLookAt(caught,20,20);
        else {
            float sweep=wind+(float)Math.sin(timer*.09)*35;
            double r=Math.toRadians(sweep);
            mob.getLookControl().setLookAt(mob.getX()-Math.sin(r)*6,mob.getEyeY()+2.5,mob.getZ()+Math.cos(r)*6,15,20);
        }
    }
}
