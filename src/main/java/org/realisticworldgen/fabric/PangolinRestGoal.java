package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.NeedGoals;

import java.util.function.Predicate;

/** R318. Back down a familiar, open tunnel at daybreak. The normal rest goal still decides
 *  when sleep is due, recovers fatigue and owns the cooldown, including away from home. */
final class PangolinRestGoal extends Goal {
    private static final int WALK_LIMIT=110;
    private final Pangolin mob;
    private final NeedGoals.Rest rest;
    private BlockPos room;
    private Direction out;
    private int steps,retry;
    private boolean sleeping,faceIn;

    PangolinRestGoal(Pangolin mob) {
        this.mob=mob;
        rest=new NeedGoals.Rest(mob,mob.mind());
        setFlags(rest.getFlags());
    }

    // DigBurrowGoal saves the chamber, not the heading. Outside the mouth (cell 2)
    // allow a short walk across the bank to line up with the three cells it dug.
    static Direction entrance(BlockPos room,BlockPos feet) {
        if(room==null||room.getY()!=feet.getY()) return null;
        int dx=feet.getX()-room.getX(),dz=feet.getZ()-room.getZ();
        int along=Math.max(Math.abs(dx),Math.abs(dz)),across=Math.min(Math.abs(dx),Math.abs(dz));
        if(along==0||along>5||across>(along>2?2:0)) return null;
        if(Math.abs(dx)==along) return dx>0?Direction.EAST:Direction.WEST;
        return dz>0?Direction.SOUTH:Direction.NORTH;
    }

    static boolean clear(BlockPos room,BlockPos feet,Direction out,Predicate<BlockPos> dry) {
        if(out==null||entrance(room,feet)!=out) return false;
        int along=Math.abs(out.getAxis().choose(feet.getX()-room.getX(),0,feet.getZ()-room.getZ()));
        for(int i=0;i<=Math.max(2,along);i++) if(!dry.test(room.relative(out,i))) return false;
        var line=room.relative(out,along);
        for(var p:BlockPos.betweenClosed(line,feet)) if(!p.equals(line)&&!dry.test(p)) return false;
        return true;
    }

    private boolean safe() {
        return mob.isAlive()&&mob.hurtTime==0&&!mob.isOnFire()&&!mob.isInLava()&&mob.onGround()
                &&!mob.alarmed()&&!mob.withdrawn()&&!mob.isLeashed()&&!mob.isPassenger()&&!mob.isVehicle();
    }

    private boolean dry(BlockPos p) {
        var level=mob.level();
        if(!level.isLoaded(p)||!level.getWorldBorder().isWithinBounds(p)||!level.getBlockState(p).isAir())
            return false;
        var floor=level.getBlockState(p.below());
        return floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,p.below(),Direction.UP)
                &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CACTUS);
    }

    private boolean open() {
        if(!room.equals(mob.kept())||mob.mind().awake(mob)>.5||!clear(room,mob.blockPosition(),out,this::dry))
            return false;
        var level=mob.level();
        var roof=room.above(2);
        if(!level.getBlockState(room.above()).isAir()||!level.getBlockState(roof).isFaceSturdy(level,roof,Direction.DOWN))
            return false;
        var passage=new AABB(room).minmax(new AABB(room.relative(out,2))).minmax(new AABB(mob.blockPosition()));
        return level.getEntitiesOfClass(LivingEntity.class,passage,
                e->e!=mob&&e.isAlive()&&!e.isSpectator()).isEmpty();
    }

    @Override public boolean canUse() {
        return safe()&&rest.canUse();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        mob.getNavigation().stop();
        steps=0;
        room=mob.kept();
        out=entrance(room,mob.blockPosition());
        if(out==null||mob.tickCount<retry||!open()) {
            out=null;
            settle();
        } else {
            // Already inside? Keep the nearer heading instead of swinging the tail through a wall.
            faceIn=room.distManhattan(mob.blockPosition())<=2
                    &&Math.abs(Mth.wrapDegrees(mob.getYRot()-out.toYRot()))>90;
        }
    }
    private void settle() {
        steps=0;
        sleeping=true;
        rest.start();
    }
    @Override public boolean canContinueToUse() {
        if(!safe()) return false;
        if(sleeping) return rest.canContinueToUse()&&(out==null||++steps%5!=0||open());
        return steps<WALK_LIMIT&&rest.canUse()&&open();
    }
    @Override public void tick() {
        if(sleeping) {
            rest.tick();
            return;
        }
        // A running goal can receive an intervening tick between selector checks.
        if(!safe()||!rest.canUse()||!open()) {
            steps=WALK_LIMIT;
            return;
        }
        steps++;
        // Turn away from the bank before reversing. Line up across the mouth first,
        // leaving room behind the hips for the full tail and the nose towards daylight.
        Vec3 delta=Vec3.atBottomCenterOf(room.relative(out)).subtract(mob.position());
        boolean eastWest=out.getAxis()==Direction.Axis.X;
        double side=eastWest?delta.z:delta.x;
        float yaw=(faceIn?out.getOpposite():out).toYRot();
        if(Math.abs(side)>.025) {
            delta=eastWest?new Vec3(0,0,side):new Vec3(side,0,0);
            if(room.distManhattan(mob.blockPosition())>2)
                yaw=(float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90;
        }
        float next=Mth.approachDegrees(mob.getYRot(),yaw,14);
        mob.setYRot(next);
        mob.setYHeadRot(next);
        mob.setYBodyRot(next);
        if(Math.abs(Mth.wrapDegrees(next-yaw))>1) {
            mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
            return;
        }
        double distance=delta.horizontalDistance();
        if(distance<.04&&Math.abs(side)<=.025) {
            mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
            settle();
            return;
        }
        double k=Math.min(.42,.092/distance);
        mob.setDeltaMovement(delta.x*k,mob.getDeltaMovement().y,delta.z*k);
    }
    @Override public void stop() {
        if(sleeping) rest.stop();
        else retry=mob.tickCount+400;
        sleeping=false;
        room=null;
        out=null;
    }
}
