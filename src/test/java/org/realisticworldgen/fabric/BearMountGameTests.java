package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Server-side riding, vanilla steering hooks and safe landing on a small test platform. */
public class BearMountGameTests {
    private static final BlockPos CENTER=new BlockPos(3,3,3);

    @GameTest
    public void onlyAnOwnerSteersAnAwakeAdult(GameTestHelper helper) {
        var center=Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        helper.setBlock(CENTER.below(),Blocks.STONE);
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR)) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            // makeMockPlayer disables client authority, unlike a connected rider.
            var rider=helper.makeMockServerPlayerInLevel();
            var other=helper.makeMockPlayer(GameType.SURVIVAL);
            bear.snapTo(center,0,0);
            rider.snapTo(center,90,30);
            check(!rider.startRiding(bear),"wild");
            bear.tame(rider);
            check(!other.startRiding(bear),"other player");
            bear.setBaby(true);
            check(!rider.startRiding(bear),"cub");
            bear.setBaby(false);
            bear.setOrderedToSit(true);
            check(!rider.startRiding(bear),"stay");
            bear.setOrderedToSit(false);
            helper.setBlock(CENTER.above(2),Blocks.STONE);
            check(!rider.startRiding(bear),"blocked headroom");
            helper.setBlock(CENTER.above(2),Blocks.AIR);
            check(rider.startRiding(bear),"owner");
            check(bear.getControllingPassenger()==rider&&bear.isClientAuthoritative(),"vehicle authority");
            check(!other.startRiding(bear),"one seat");
            rider.xxa=1;
            rider.zza=-1;
            check(bear.getRiddenInput(rider,Vec3.ZERO).equals(new Vec3(.5,0,-.25)),"strafe and reverse");
            rider.xxa=0;
            rider.zza=1;
            check(bear.getRiddenInput(rider,Vec3.ZERO).equals(new Vec3(0,0,1)),"forward");
            check(bear.getRiddenSpeed(rider)==(float)bear.getAttributeValue(Attributes.MOVEMENT_SPEED),"speed");
            bear.aiStep();
            check(bear.getYRot()==90&&bear.yBodyRot==90&&bear.yHeadRot==90&&bear.getXRot()==15,"turn");
            bear.positionRider(rider);
            check(rider.position().distanceTo(center.add(.12,.56,0))<.001,"hip attachment");
            rider.stopRiding();
            check(!bear.isVehicle()&&bear.getControllingPassenger()==null,"control released");
            check(rider.position().distanceTo(center)<.001,"narrow pillar fallback");
        }
        helper.succeed();
    }

    @GameTest
    public void avoidDropsMagmaAndBlockedLandings(GameTestHelper helper) {
        var rider=helper.makeMockPlayer(GameType.SURVIVAL);
        var bear=BrownBearContent.BLACK_BEAR.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
        var center=Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        bear.snapTo(center,0,0);
        bear.tame(rider);
        helper.setBlock(CENTER.below(),Blocks.STONE);
        helper.setBlock(CENTER.east().below(),Blocks.MAGMA_BLOCK);
        helper.setBlock(CENTER.north().below(),Blocks.STONE);
        helper.setBlock(CENTER.north().above(),Blocks.STONE);
        helper.setBlock(CENTER.west().below(),Blocks.STONE);
        check(rider.startRiding(bear),"mounted");
        rider.stopRiding();
        check(rider.position().distanceTo(center.add(-1,0,0))<.001,"only safe flank");
        rider.snapTo(center);
        bear.setBaby(true);
        helper.setBlock(CENTER.west().below(),Blocks.MAGMA_BLOCK);
        helper.setBlock(CENTER.below(),Blocks.MAGMA_BLOCK);
        check(BearMount.safeLanding(bear,rider).distanceTo(center.add(0,0,-1))<.001,"cub-sized opening");
        bear.setBaby(false);
        check(BearMount.safeLanding(bear,rider)==null,"grown bear cannot fit");
        helper.setBlock(CENTER.south().below(),Blocks.STONE);
        check(BearMount.safeLanding(bear,rider).distanceTo(center.add(0,0,1))<.001,"adult landing");
        helper.setBlock(CENTER.south().below(),Blocks.AIR);
        helper.setBlock(CENTER.north().below(),Blocks.AIR);
        helper.setBlock(CENTER.north().above(),Blocks.AIR);
        helper.setBlock(CENTER.below(),Blocks.WATER);
        check(bear.getDismountLocationForPassenger(rider).distanceTo(center)<.001,"stay midstream over a magma bank");
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) helper.setBlock(CENTER.offset(x,-1,z),Blocks.MAGMA_BLOCK);
        helper.setBlock(CENTER.west().below(),Blocks.STONE);
        helper.setBlock(CENTER.west(),Blocks.WATER);
        check(bear.getDismountLocationForPassenger(rider).distanceTo(center.add(-1,0,0))<.001,
                "step into shallow water when the only dry footing is magma");
        helper.setBlock(CENTER.west().above(),Blocks.STONE);
        rider.snapTo(center.add(0,.56,0));
        check(bear.getDismountLocationForPassenger(rider).distanceTo(rider.position())<.001,
                "no safe step, keep the rider's position");
        helper.succeed();
    }

    @GameTest
    public void dismountFromMagmaBankIntoOneBlockOfWater(GameTestHelper helper) {
        var center=Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        var water=CENTER.west().below();
        var step=center.add(-1,-1,0);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) helper.setBlock(CENTER.offset(x,-1,z),Blocks.MAGMA_BLOCK);
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR)) {
            var rider=helper.makeMockPlayer(GameType.SURVIVAL);
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(center,0,0);
            bear.tame(rider);
            rider.snapTo(center);
            helper.setBlock(water.below(),Blocks.STONE);
            helper.setBlock(water,Blocks.WATER);
            check(rider.startRiding(bear),"mounted on bank");
            rider.stopRiding();
            check(rider.position().distanceTo(step)<.001&&rider.getPose()==Pose.STANDING,"step down into the shallows");

            rider.snapTo(center.add(0,.56,0));
            helper.setBlock(water.above(2),Blocks.STONE);
            check(bear.getDismountLocationForPassenger(rider).equals(rider.position()),"no step through an overhang");
            helper.setBlock(water.above(2),Blocks.AIR);
            helper.setBlock(water.below(),Blocks.WATER);
            check(bear.getDismountLocationForPassenger(rider).equals(rider.position()),"no submerged landing");
            helper.setBlock(water.below(),Blocks.MAGMA_BLOCK);
            check(bear.getDismountLocationForPassenger(rider).equals(rider.position()),"no submerged magma");

            helper.setBlock(water.below(),Blocks.STONE);
            helper.setBlock(water,Blocks.SEAGRASS);
            var plant=helper.getLevel().getBlockState(helper.absolutePos(water));
            check(plant.is(Blocks.SEAGRASS),"seagrass setup");
            var expected=HedgehogShoulder.fallbackSpace(plant,Blocks.STONE.defaultBlockState())?step:rider.position();
            check(bear.getDismountLocationForPassenger(rider).distanceTo(expected)<.001,"same water plants as shoulder pets");
        }
        helper.succeed();
    }

    @GameTest
    public void shoulderFollowsBodyYawAndCrouch(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var center=Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        owner.snapTo(center,180,0);
        owner.yBodyRotO=0;
        owner.yBodyRot=90;
        check(BearMount.shoulderOf(owner,1).distanceTo(center.add(0,1.36,.4))<.001,"left shoulder");
        owner.setPose(Pose.CROUCHING);
        check(BearMount.shoulderOf(owner,1).distanceTo(center.add(0,1.06,.4))<.001,"crouch");
        helper.succeed();
    }

    private static void check(boolean condition,String message) {
        if(!condition) throw new AssertionError(message);
    }
}
