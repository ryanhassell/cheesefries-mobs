package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PlayerRideable;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Both bear species use vanilla's ridden travel and vehicle movement packets. */
public abstract class BearMount extends TamableAnimal implements PlayerRideable {
    protected BearMount(EntityType<? extends BearMount> type,Level level) {
        super(type,level);
    }

    private boolean canSteer(Player rider) {
        var owner=getOwnerReference();
        return isAlive()&&isTame()&&!isBaby()&&!isPassenger()&&!isOrderedToSit()&&!isInSittingPose()
                &&rider.isAlive()&&!rider.isSpectator()&&owner!=null&&owner.matches(rider);
    }

    final boolean canMount(Player rider) {
        if(!canSteer(rider)||isVehicle()||rider.isPassenger()) return false;
        Vec3 feet=getPassengerRidingPosition(rider).subtract(rider.getVehicleAttachmentPoint(this));
        return clear(rider,rider.getDimensions(Pose.STANDING).makeBoundingBox(feet),false);
    }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player rider&&canMount(rider);
    }

    @Override public @Nullable LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player rider&&canSteer(rider)?rider:null;
    }

    @Override protected Vec3 getRiddenInput(Player rider,Vec3 input) {
        return new Vec3(rider.xxa*.5,0,rider.zza<0?rider.zza*.25:rider.zza);
    }

    @Override protected float getRiddenSpeed(Player rider) {
        return (float)getAttributeValue(Attributes.MOVEMENT_SPEED);
    }

    @Override protected void tickRidden(Player rider,Vec3 input) {
        super.tickRidden(rider,input);
        setRot(rider.getYRot(),rider.getXRot()*.5F);
        yRotO=yHeadRot=yBodyRot=getYRot();
    }

    /** Seat just behind the hump of both models. The player's attachment is at hip height. */
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        return new Vec3(0,1.16,-.12).scale(scale).yRot(-yBodyRot*Mth.DEG_TO_RAD);
    }

    /** Follow the left shoulder through turns of the torso, independent of the player's gaze. */
    public static Vec3 shoulderOf(Player player,float partialTicks) {
        float yaw=Mth.rotLerp(partialTicks,player.yBodyRotO,player.yBodyRot);
        Vec3 offset=new Vec3(.40,player.isCrouching()?1.06:1.36,0);
        return player.getPosition(partialTicks).add(offset.scale(player.getScale()).yRot(-yaw*Mth.DEG_TO_RAD));
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        for(Pose pose:rider.getDismountPoses()) {
            Vec3 landing=safeLanding(rider,this,rider.getDimensions(pose));
            if(landing!=null) {
                rider.setPose(pose);
                return landing;
            }
        }
        // Collision alone permits fire and magma. Try a shallow step off a dangerous
        // mount first, leaving normal midstream dismounts over the bear.
        if(rider.getType().isBlockDangerous(level().getBlockState(blockPosition()))
                ||rider.getType().isBlockDangerous(level().getBlockState(blockPosition().below()))) {
            Vec3 landing=shallowLanding(rider);
            if(landing!=null) {
                rider.setPose(Pose.STANDING);
                return landing;
            }
            return rider.position();
        }
        for(Pose pose:rider.getDismountPoses()) {
            if(DismountHelper.canDismountTo(level(),rider,rider.getDimensions(pose).makeBoundingBox(position()))) {
                rider.setPose(pose);
                return position();
            }
        }
        return rider.position();
    }

    private @Nullable Vec3 shallowLanding(LivingEntity rider) {
        var size=rider.getDimensions(Pose.STANDING);
        // The checked space is one water block and one air block above it.
        if(size.width()>1||size.height()>2) return null;
        var offsets=DismountHelper.offsetsForDirection(getDirection());
        // Prefer level water. At a bank the surface can be flush with the bear's feet.
        // Keep headroom clear through the step down, including above the final pose.
        for(int dy=0;dy>=-1;dy--) for(var offset:offsets) {
            var pos=blockPosition().offset(offset[0],dy,offset[1]);
            if(!level().isInWorldBounds(pos.below())||!level().isInWorldBounds(pos.above(1-dy))
                    ||!level().isLoaded(pos)) continue;
            var water=level().getBlockState(pos);
            // Shoulder pets may land in air too. A rider here needs actual water over a safe floor.
            if(water.getFluidState().isEmpty()) continue;
            var below=level().getBlockState(pos.below());
            if(!HedgehogShoulder.fallbackSpace(water,below)||rider.getType().isBlockDangerous(below)
                    ||level().getBlockFloorHeight(pos)!=0||!level().getBlockState(pos.above()).isAir()
                    ||dy<0&&!level().getBlockState(pos.above(2)).isAir()) continue;
            Vec3 feet=Vec3.atBottomCenterOf(pos);
            var box=size.makeBoundingBox(feet);
            if(!box.intersects(getBoundingBox())&&DismountHelper.canDismountTo(level(),rider,box)) return feet;
        }
        return null;
    }

    /** A carried cub needs its full ground footprint. On the growth tick it needs the adult's. */
    static @Nullable Vec3 safeLanding(LivingEntity passenger,Entity mount) {
        boolean cub=passenger instanceof BearMount&&passenger.isBaby();
        var size=cub?BrownBearContent.CUB_SIZE.scale(passenger.getScale()):passenger.getDimensions(Pose.STANDING);
        var near=safeLanding(passenger,mount,size);
        if(!cub||near!=null&&!HedgehogShoulder.otherPetAt(passenger,size.makeBoundingBox(near))) return near;
        // Vanilla's type-based dismount check uses the adult's height. Try the outer ring
        // with the cub's ground dimensions before falling back to water or open space.
        var origin=mount.blockPosition();
        boolean retryInner=near!=null;
        for(int dy:HedgehogShoulder.landingHeights(mount==passenger)) {
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                if(!retryInner&&dy>=-1&&Math.max(Math.abs(x),Math.abs(z))<2) continue;
                var cell=origin.offset(x,dy,z);
                var feet=landingAt(passenger,mount,size,cell,x==0&&z==0);
                if(feet==null||!HedgehogShoulder.openDescent(passenger,cell,dy)) continue;
                if(!HedgehogShoulder.otherPetAt(passenger,size.makeBoundingBox(feet))) return feet;
                if(near==null) near=feet;
            }
        }
        // Sharing the only safe cell is preferable to an unsupported drop.
        return near;
    }

    private static @Nullable Vec3 safeLanding(LivingEntity passenger,Entity mount,EntityDimensions size) {
        var offsets=DismountHelper.offsetsForDirection(mount.getDirection());
        var origin=mount.blockPosition();
        // Prefer a level step off the flank. In a tight spot try the ground under the mount last.
        for(int dy:new int[]{0,1,-1}) {
            for(int i=0;i<=offsets.length;i++) {
                boolean center=i==offsets.length;
                BlockPos pos=center?origin.above(dy):origin.offset(offsets[i][0],dy,offsets[i][1]);
                var feet=landingAt(passenger,mount,size,pos,center);
                if(feet!=null) return feet;
            }
        }
        return null;
    }

    private static @Nullable Vec3 landingAt(LivingEntity passenger,Entity mount,EntityDimensions size,BlockPos pos,boolean center) {
        var level=mount.level();
        if(!level.isInWorldBounds(pos)||!level.isLoaded(pos)) return null;
        double floor=level.getBlockFloorHeight(pos);
        if(!DismountHelper.isBlockFloorValid(floor)) return null;
        var ground=level.getBlockState(floor>0?pos:pos.below());
        if(passenger.getType().isBlockDangerous(ground)) return null;
        Vec3 feet=Vec3.upFromBottomCenterOf(pos,floor);
        var box=size.makeBoundingBox(feet);
        if(!center&&box.intersects(mount.getBoundingBox())) return null;
        return clear(passenger,box,true)?feet:null;
    }

    private static boolean clear(LivingEntity passenger,AABB box,boolean avoidPortals) {
        var level=passenger.level();
        // Nether portals have no collision and are absent from INVALID_SPAWN_INSIDE.
        // Never pick one as a landing for a rider or cub. Mounting checks the seat only.
        return DismountHelper.canDismountTo(level,passenger,box)
                &&level.getBlockStates(box.deflate(1.0E-6)).noneMatch(state->
                    !state.getFluidState().isEmpty()||state.is(BlockTags.INVALID_SPAWN_INSIDE)
                    ||avoidPortals&&state.is(BlockTags.PORTALS)
                    ||passenger.getType().isBlockDangerous(state));
    }
}
