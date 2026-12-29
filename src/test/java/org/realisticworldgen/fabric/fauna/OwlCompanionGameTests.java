package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Isolate flight selection from the random wild patrol and from physics between ticks. */
public class OwlCompanionGameTests {
    @GameTest
    public void fullShouldersAvoidTrapdoorPocket(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,3,3));
        var pocket=at.east().south();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
            level.setBlockAndUpdate(pocket.relative(side),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pocket.above(),Blocks.OAK_TRAPDOOR.defaultBlockState());
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var barn=HuntingOwls.BARN.create(level,EntitySpawnReason.COMMAND);
        var snowy=HuntingOwls.SNOWY.create(level,EntitySpawnReason.COMMAND);
        try {
            owner.snapTo(Vec3.atBottomCenterOf(at),0,0);
            owner.yBodyRot=owner.yBodyRotO=0;
            owner.setOnGround(true);
            barn.snapTo(Vec3.atBottomCenterOf(at.north()));
            snowy.snapTo(Vec3.atBottomCenterOf(at.west()));
            for(var owl:java.util.List.of(barn,snowy)) {
                h.assertTrue(level.addFreshEntity(owl),"owl present");
                WildCompanions.bond(owl,owner);
            }
            WildCompanions.offer(owner,InteractionHand.MAIN_HAND,barn);
            owner.setShiftKeyDown(true);
            WildCompanions.offer(owner,InteractionHand.MAIN_HAND,barn);
            WildCompanions.offer(owner,InteractionHand.MAIN_HAND,snowy);
            owner.setShiftKeyDown(false);
            barn.aiStep();
            snowy.aiStep();
            h.assertTrue(CompanionShoulder.occupies(barn,owner,true)&&CompanionShoulder.occupies(snowy,owner,false),
                    "both shoulders occupied");
            owner.setShiftKeyDown(true);
            barn.aiStep();
            snowy.aiStep();
            h.assertFalse(pocket.equals(barn.blockPosition())||pocket.equals(snowy.blockPosition()),
                    "neither owl lands under the closed hatch");
            h.assertTrue(!barn.blockPosition().equals(snowy.blockPosition())
                    &&WildCompanions.staying(barn)&&!WildCompanions.staying(snowy),"separate landings keep both orders");
            for(var owl:java.util.List.of(barn,snowy))
                h.assertTrue(!CompanionShoulder.riding(owl)&&!owl.noPhysics&&level.noCollision(owl)&&owl.getY()==at.getY()
                        &&level.getEntity(owl.getUUID())==owl&&owner.getUUID().equals(WildCompanions.ownerId(owl)),
                        "same bonded owl on open ground");
        } finally {
            barn.discard();
            snowy.discard();
            owner.discard();
        }
        h.succeed();
    }

    @GameTest
    public void owlAvoidsPocketsClosedByRailsOrWaterloggedSlabs(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,3,3));
        var pocket=at.east().south();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        for(var side:net.minecraft.core.Direction.values())
            level.setBlockAndUpdate(pocket.relative(side),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pocket.south().east(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pocket.south().west(),Blocks.STONE.defaultBlockState());
        for(boolean rail:new boolean[]{true,false}) {
            level.setBlockAndUpdate(pocket.south(),rail?Blocks.OAK_FENCE.defaultBlockState()
                    .setValue(FenceBlock.EAST,true).setValue(FenceBlock.WEST,true):Blocks.STONE.defaultBlockState());
            if(!rail) level.setBlockAndUpdate(pocket.below(),Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE,SlabType.TOP).setValue(SlabBlock.WATERLOGGED,true));
            var owner=h.makeMockPlayer(GameType.SURVIVAL);
            var owl=HuntingOwls.SNOWY.create(level,EntitySpawnReason.COMMAND);
            try {
                owner.snapTo(Vec3.atBottomCenterOf(at),0,0);
                owner.yBodyRot=owner.yBodyRotO=0;
                owner.setOnGround(true);
                owl.snapTo(Vec3.atBottomCenterOf(at.north()));
                h.assertTrue(level.addFreshEntity(owl),"snowy owl present");
                WildCompanions.bond(owl,owner);
                owner.setShiftKeyDown(true);
                WildCompanions.offer(owner,InteractionHand.MAIN_HAND,owl);
                owner.setShiftKeyDown(false);
                owl.aiStep();
                h.assertTrue(CompanionShoulder.occupies(owl,owner,true),"owl boards beside the recess");
                owner.discard();
                owl.aiStep();
                h.assertFalse(owl.blockPosition().equals(pocket),rail?"owl avoids rail trap":"owl avoids slab trap");
                h.assertTrue(!CompanionShoulder.riding(owl)&&!owl.noPhysics&&level.noCollision(owl)
                        &&owl.getY()==at.getY()&&owner.getUUID().equals(WildCompanions.ownerId(owl)),
                        "bonded owl returns to the open floor");
            } finally {
                owl.discard();
                if(!owner.isRemoved()) owner.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void owlAvoidsSealedFloorPocketOnLogoutOrCrouch(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,3,3));
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var pocket=at.east().south();
        for(var side:net.minecraft.core.Direction.values())
            level.setBlockAndUpdate(pocket.relative(side),Blocks.STONE.defaultBlockState());
        for(boolean logout:new boolean[]{true,false}) {
            var owner=h.makeMockPlayer(GameType.SURVIVAL);
            var owl=HuntingOwls.BARN.create(level,EntitySpawnReason.COMMAND);
            try {
                owner.snapTo(Vec3.atBottomCenterOf(at),0,0);
                owner.yBodyRot=owner.yBodyRotO=0;
                owner.setOnGround(true);
                owl.snapTo(Vec3.atBottomCenterOf(at.north()));
                h.assertTrue(level.addFreshEntity(owl),"barn owl present");
                WildCompanions.bond(owl,owner);
                owner.setShiftKeyDown(true);
                WildCompanions.offer(owner,InteractionHand.MAIN_HAND,owl);
                owner.setShiftKeyDown(false);
                owl.aiStep();
                h.assertTrue(CompanionShoulder.occupies(owl,owner,true),"owl boards beside the corner");
                if(logout) owner.discard();
                else owner.setShiftKeyDown(true);
                owl.aiStep();
                h.assertFalse(owl.blockPosition().equals(pocket),"owl avoids sealed floor pocket");
                h.assertTrue(!CompanionShoulder.riding(owl)&&!owl.noPhysics&&owl.isAlive()
                        &&level.getEntity(owl.getUUID())==owl&&owner.getUUID().equals(WildCompanions.ownerId(owl))
                        &&owl.getY()==at.getY()&&level.noCollision(owl),"same bonded owl on the open floor");
            } finally {
                owl.discard();
                if(!owner.isRemoved()) owner.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void shoulderOwlLandsClearWhenOwnerBoardsBoat(GameTestHelper h) {
        var level=h.getLevel();
        var waterline=h.absolutePos(new BlockPos(4,4,4));
        var pier=waterline.west(3);
        level.setBlockAndUpdate(pier.below(),Blocks.STONE.defaultBlockState());
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int depth=1;depth<=3;depth++)
            level.setBlockAndUpdate(waterline.offset(dx,-depth,dz),Blocks.WATER.defaultBlockState());
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var owl=HuntingOwls.SNOWY.create(level,EntitySpawnReason.COMMAND);
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        try {
            owner.snapTo(Vec3.atBottomCenterOf(pier),-90,0);
            owner.yBodyRot=owner.yBodyRotO=-90;
            owner.setOnGround(true);
            owl.snapTo(owner.position());
            h.assertTrue(level.addFreshEntity(owl),"owl present");
            WildCompanions.bond(owl,owner);
            owner.setShiftKeyDown(true);
            WildCompanions.offer(owner,InteractionHand.MAIN_HAND,owl);
            owner.setShiftKeyDown(false);
            owl.aiStep();
            h.assertTrue(CompanionShoulder.occupies(owl,owner,true),"owl on the shoulder at the dock");
            boat.snapTo(Vec3.atBottomCenterOf(waterline).add(0,-.30,0),0,0);
            h.assertTrue(level.addFreshEntity(boat),"boat afloat");
            var hit=boat.getBoundingBox().getCenter().subtract(.65,0,0);
            h.assertTrue(owner.getEyePosition().distanceTo(hit)<3
                    &&owner.interactOn(boat,InteractionHand.MAIN_HAND,hit.subtract(boat.position())).consumesAction()
                    &&owner.getVehicle()==boat,"keeper boards within reach");
            boat.positionRider(owner);
            owl.tick();
            h.assertTrue(!CompanionShoulder.riding(owl)&&!owl.noPhysics&&!owl.isPassenger()
                    &&owner.getUUID().equals(WildCompanions.ownerId(owl))&&boat.getFirstPassenger()==owner,
                    "keeper stays aboard and the same owl dismounts");
            h.assertTrue(owl.getY()==waterline.getY()&&level.getBlockState(owl.blockPosition().below()).is(Blocks.WATER)
                    &&!owl.getBoundingBox().intersects(boat.getBoundingBox())&&level.noCollision(owl),
                    "owl lands on open water clear of the hull");
        } finally {
            owl.discard();
            boat.discard();
            owner.discard();
        }
        h.succeed();
    }

    @GameTest
    public void bothOwlsWaitForFoodThenTakeWingAndHeedStay(GameTestHelper h) {
        var world=h.getLevel();
        var centre=new BlockPos(4,4,4);
        var from=centre.offset(-3,0,-3);
        var near=h.absolutePos(centre);
        var player=h.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        h.setBlock(from.below(),Blocks.STONE);
        h.setBlock(centre.below(),Blocks.STONE);
        h.setBlock(centre.east(2).below(),Blocks.MAGMA_BLOCK);
        h.setBlock(centre.south(2).below(),Blocks.STONE);
        h.setBlock(centre.south(2),Blocks.WATER);
        for(var type:java.util.List.of(HuntingOwls.BARN,HuntingOwls.SNOWY)) {
            var owl=type.create(world,EntitySpawnReason.COMMAND);
            var goal=owl.new CompanionGoal();
            owl.snapTo(Vec3.atBottomCenterOf(h.absolutePos(from)),0,0);
            owl.setOnGround(true);
            h.assertTrue(world.addFreshEntity(owl),"owl added");
            player.snapTo(owl.position().add(1,0,0));
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertFalse(owl.calmAround(player)||goal.canUse(),"wild owl keeps its alarm");
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(owl.snowy()?Items.RABBIT:Items.CHICKEN));
            h.assertTrue(owl.calmAround(player)&&goal.canUse(),"food allows a quiet approach");
            WildCompanions.bond(owl,player);
            h.assertTrue(owl.calmAround(null)&&owl.shouldBeSaved(),"bonded owl stays in its save");
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            player.snapTo(Vec3.atBottomCenterOf(near));
            // Keep all landing candidates except one unsafe or unsupported.
            h.assertTrue(owl.landing(world,near)==null,"no landing on magma or in water");
            h.setBlock(centre.north(2).below(),Blocks.STONE);
            h.setBlock(centre.north(2),Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4));
            Vec3 spot=owl.landing(world,near);
            h.assertTrue(spot!=null&&BlockPos.containing(spot).equals(near.north(2))&&spot.y>near.getY(),
                    "find a perch on top of a snow layer");
            owl.snapTo(owl.position().add(0,3,0));
            goal.start();
            goal.tick();
            h.assertTrue(owl.flight().flying()&&near.north(2).equals(owl.flight().target()),"fly near the owner");
            WildCompanions.offer(player,InteractionHand.MAIN_HAND,owl);
            goal.tick();
            h.assertTrue(WildCompanions.staying(owl)&&!owl.flight().flying(),"stay cancels the flight");
            goal.stop();
            owl.discard();
            h.setBlock(centre.north(2),Blocks.AIR);
            h.setBlock(centre.north(2).below(),Blocks.AIR);
        }
        h.succeed();
    }
}
