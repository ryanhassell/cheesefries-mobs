package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.WaryGoal;

/** A calm vicuna turns its nearer flank to a familiar feeder showing shears. No approach or automatic shearing. */
final class VicunaFleeceGoal extends Goal {
    private final Vicuna animal;
    private final WaryGoal watch;
    private Player feeder;
    private Vec3 offeredAt;
    private float yaw;
    private int remaining;
    private long nextLook;

    VicunaFleeceGoal(Vicuna animal,WaryGoal watch) {
        this.animal=animal;
        this.watch=watch;
        // No flags. This only changes the pose while watching a player, never the path or escape decision.
    }

    private boolean watching() {
        return watch.stage()==WaryGoal.Stage.BUNCH&&animal.readyForShearing()&&animal.onGround()
                &&!animal.isInWater()&&!animal.isPassenger()&&animal.hurtTime==0&&animal.mind().fear()<.95F
                &&animal.getNavigation().isDone()&&animal.getDeltaMovement().horizontalDistance()<=Vicuna.WALK_AT;
    }

    static boolean inReach(Vec3 animal,Vec3 player,double flight) {
        double dx=animal.x-player.x,dz=animal.z-player.z;
        return animal.distanceToSqr(player)<=64&&dx*dx+dz*dz>flight*flight
                &&Math.abs(animal.y-player.y)<=1.5;
    }

    private boolean showingShears(Player player) {
        return player.level()==animal.level()&&animal.mind().threat()==player
                &&player.isAlive()&&!player.isRemoved()&&!player.isSpectator()&&player.onGround()
                &&player.isShiftKeyDown()&&!player.isUsingItem()&&player.isHolding(Items.SHEARS)
                &&animal.mind().faces.friendOf(player.getUUID(),animal.level().getGameTime())
                &&inReach(animal.position(),player.position(),animal.mind().flightFrom(animal,player))
                &&animal.hasLineOfSight(player);
    }

    @Override public boolean canUse() {
        long now=animal.level().getGameTime();
        if(now<nextLook||animal.level().isClientSide()||animal.mind().faces.empty()||!watching()) return false;
        nextLook=now+10;
        if(!(animal.mind().threat() instanceof Player player)||!showingShears(player)) return false;
        feeder=player;
        return true;
    }

    static float flankYaw(float facing,Vec3 toPlayer) {
        float parallel=(float)Math.toDegrees(Math.atan2(toPlayer.z,toPlayer.x));
        return Math.abs(Mth.wrapDegrees(parallel-facing))<=90?parallel:parallel+180;
    }

    @Override public void start() {
        offeredAt=feeder.position();
        yaw=flankYaw(animal.getYRot(),offeredAt.subtract(animal.position()));
        remaining=50;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return remaining>0&&watching();}

    @Override public void tick() {
        // The selector can tick a running goal between continuation checks.
        if(remaining<=0||!watching()||feeder.position().distanceToSqr(offeredAt)>.25||!showingShears(feeder)) {
            remaining=0;
            return;
        }
        remaining--;
        float turn=Mth.approachDegrees(animal.getYRot(),yaw,9);
        animal.setYRot(turn);
        animal.setYBodyRot(turn);
        animal.setYHeadRot(turn);
        var forward=Vec3.directionFromRotation(0,turn);
        animal.getLookControl().setLookAt(animal.getX()+forward.x,animal.getEyeY(),animal.getZ()+forward.z,15,15);
    }

    @Override public void stop() {
        feeder=null;
        offeredAt=null;
        remaining=0;
        nextLook=animal.level().getGameTime()+100;
    }
}
