package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** R401. CLIMBING A PLAYER AND RIDING THEIR SHOULDER, and getting off it again to go gliding.
 *
 *  <h2>Why this is not vanilla's parrot</h2>
 *  Vanilla's shoulder is a trick: the parrot is DELETED and a copy of its NBT is hung on the player, which is then
 *  drawn by a render layer that is hardcoded to parrots. Nothing else can use it, a shoulder parrot has no AI, no
 *  animation state and no identity, and it cannot get off by itself. R401 asks for the opposite of all four -- the
 *  glider "launches from the shoulder into a glide of its own when the player is high up, coming back afterwards" --
 *  so this rides as a REAL PASSENGER of the player. It stays alive, it keeps its name, its trust, its pollen and its
 *  animation state, its own renderer draws it, and it can simply stop riding.
 *
 *  Where it sits is the animal's own
 *  {@link net.minecraft.world.entity.Entity#getVehicleAttachmentPoint}, which the vanilla rider positioning already
 *  asks the PASSENGER for -- so no mixin on the player and nothing patched.
 *
 *  <h2>What the goal actually decides</h2>
 *  Three things. Get on, when the owner is somewhere a small animal could hold on to. Get OFF for a glide, when the
 *  owner is high enough that a glide from their shoulder is a real glide -- the goal only lets go, and {@link
 *  GlideGoal} does the rest, because a launch written twice is a launch that disagrees with itself. And get off for
 *  good when the owner goes into water, starts flying, or is no longer there. */
public final class RideShoulderGoal extends Goal {
    /** How far it will come to a shoulder, how close it has to be to climb on, and how long it waits between rides. */
    public static final int RANGE=16,CLIMB_ON=2,COOLDOWN=100;
    /** How far the ground has to be under the owner before a glider on their shoulder will take the air. */
    public static final int LAUNCH_HEIGHT=7;
    /** How often it thinks about letting go, and the chance it does when it is high enough. */
    public static final int RESTLESS_EVERY=40;
    public static final float RESTLESS=.30F;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Supplier<LivingEntity> owner;
    private final double speed;
    /** Whether it is willing to be carried at all: not asleep, not frightened, not ordered to stay. */
    private final BooleanSupplier willing;
    private int wait,restless;
    private LivingEntity shoulder;
    /** Set on launch or failed boarding, until the next selector pass stops the goal. */
    private boolean letGo;

    public RideShoulderGoal(PathfinderMob mob,MobBehaviour.Busy busy,Supplier<LivingEntity> owner,double speed,
            BooleanSupplier willing) {
        this.mob=mob;this.busy=busy;this.owner=owner;this.speed=speed;this.willing=willing;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!willing.getAsBoolean()) return false;
        if(wait>0) {wait--;return false;}
        var on=owner.get();
        return rideable(on)&&mob.distanceToSqr(on)<(double)RANGE*RANGE;
    }
    @Override public boolean canContinueToUse() {
        return !letGo&&willing.getAsBoolean()&&shoulder==owner.get()&&rideable(shoulder)
                &&(mob.isPassenger()||mob.distanceToSqr(shoulder)<(double)RANGE*RANGE);
    }
    @Override public void start() {shoulder=owner.get();restless=RESTLESS_EVERY;letGo=false;}
    @Override public void stop() {
        if(shoulder!=null&&mob.getVehicle()==shoulder) mob.stopRiding();
        shoulder=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);
        mob.getNavigation().stop();
        wait=COOLDOWN;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so after letting go the next tick must
        // not climb straight back on (force-boarding would defeat the glide that follows).
        if(!canContinueToUse()) return;
        var on=shoulder;
        if(!mob.isPassenger()) {
            // THE CLIMB ON. It runs up the player the same way it runs up a tree, which is why the state is CLIMB and
            // not IDLE: the last stride before it is on the shoulder is an animal going up something vertical.
            busy.setDoing(mob.distanceToSqr(on)<9?MobBehaviour.Doing.CLIMB:MobBehaviour.Doing.IDLE);
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(on,speed);
            mob.getLookControl().setLookAt(on,30,30);
            // Even forced boarding can fail, e.g. when vanilla disallows a non-serializable vehicle.
            if(mob.distanceToSqr(on)<CLIMB_ON*CLIMB_ON&&!mob.startRiding(on,true,true)) letGo=true;
            return;
        }
        // ON THE SHOULDER. It rides; it does not steer, it does not path, and its own navigation is off.
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.IDLE);
        mob.setYRot(on.getYRot());mob.yBodyRot=on.getYRot();
        if(--restless>0) return;
        restless=RESTLESS_EVERY;
        // LETTING GO. The only decision made up here: is there enough air under this player to be worth it. What
        // happens next belongs to GlideGoal, which will find its own tree or decide there is not one.
        if(clearBelow(on)>=LAUNCH_HEIGHT&&mob.getRandom().nextFloat()<RESTLESS) {
            mob.stopRiding();
            wait=COOLDOWN;
            letGo=true;
        }
    }

    /** A shoulder a small animal could actually hold on to: a player who is standing in the world rather than
     *  swimming, flying, spectating or already carrying something. */
    private boolean rideable(LivingEntity on) {
        if(!(on instanceof Player player)||!player.isAlive()||player.level()!=mob.level()) return false;
        if(player.isSpectator()||player.getAbilities().flying||player.isInWater()||player.isInPowderSnow) return false;
        return mob.isPassenger()?mob.getVehicle()==player:player.getPassengers().isEmpty();
    }
    /** How far the ground is under the owner, up to what a launch needs. */
    private int clearBelow(LivingEntity on) {
        var level=mob.level();
        var cursor=on.blockPosition().mutable();
        for(int i=1;i<=LAUNCH_HEIGHT+2;i++) {
            cursor.move(0,-1,0);
            if(level.getBlockState(cursor).isSolid()) return i-1;
        }
        return LAUNCH_HEIGHT+2;
    }
}
