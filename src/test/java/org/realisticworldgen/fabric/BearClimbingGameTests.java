package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.List;

/** Exercise actual server movement beside a trunk, including the transition back to solid ground. */
public class BearClimbingGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);

    private static BlockPos tree(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,2,3));
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        for(int i=0;i<=5;i++) level.setBlockAndUpdate(at.north().above(i),Blocks.OAK_LOG.defaultBlockState());
        return at;
    }

    private static BrownBear bear(GameTestHelper helper,BlockPos at,EntityType<BrownBear> type) {
        var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        bear.snapTo(Vec3.atBottomCenterOf(at));
        bear.setOnGround(true);
        return bear;
    }

    @GameTest
    public void climbToHiveThenEatOnGround(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var hive=at.above(5);
        for(var type:SPECIES) for(var block:List.of(Blocks.BEE_NEST,Blocks.BEEHIVE)) {
            var full=block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(hive,full);
            var bear=bear(helper,at,type);
            var tag=new CompoundTag();
            tag.putFloat("Belly",.1F);
            tag.putBoolean("Foraging",true);
            bear.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            boolean reached=false;
            for(int tick=1;tick<=320&&bear.doing()!=MobBehaviour.Doing.STUNG;tick++) {
                bear.tickCount=tick;
                bear.aiStep();
                reached|=bear.isTreeClimbing()&&bear.getY()>at.getY()+2;
            }
            helper.assertTrue(reached&&bear.honeyed()&&bear.hasHoneyPaws(),"climbed to collect honey");
            helper.assertTrue(!bear.isTreeClimbing()&&bear.onGround()&&bear.isEatingComb()
                    &&bear.getHealth()==bear.getMaxHealth(),"safe descent to eat on the ground");
            helper.assertTrue(level.getBlockState(hive)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),"hive preserved");
            level.setBlockAndUpdate(hive,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void petsClimbOnlyWhenFree(GameTestHelper helper) {
        var at=tree(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=bear(helper,at,type);
            bear.setBaby(cub);
            owner.snapTo(bear.position().add(1,0,0));
            bear.tame(owner);
            var climb=bear.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BearClimbing.class::isInstance).map(BearClimbing.class::cast).findFirst().orElseThrow();
            bear.tickCount=300;
            bear.setOrderedToSit(true);
            helper.assertFalse(climb.canUse(),"stay prevents climbing");
            bear.setOrderedToSit(false);
            owner.snapTo(bear.position().add(8,0,0));
            helper.assertFalse(climb.canUse(),"follow takes priority");
            owner.snapTo(bear.position().add(1,0,0));
            boolean climbed=false;
            for(int i=0;i<110;i++) {
                bear.tickCount++;
                bear.aiStep();
                climbed|=bear.isTreeClimbing()&&bear.getY()>at.getY()+1.8;
            }
            helper.assertTrue(climbed&&!bear.isTreeClimbing()&&bear.onGround(),"free pet climbed and returned");
        }
        helper.succeed();
    }

    @GameTest
    public void noClimbingWallsOrMissingLogs(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var bear=bear(helper,at,BrownBearContent.BLACK_BEAR);
        var climb=new BearClimbing(bear);
        var log=at.north().above();
        for(var block:List.of(Blocks.STONE.defaultBlockState(),Blocks.OAK_LOG.defaultBlockState()
                .setValue(BlockStateProperties.AXIS,Direction.Axis.X))) {
            level.setBlockAndUpdate(log,block);
            bear.tickCount+=1000;
            helper.assertFalse(climb.canUse(),"requires continuous upright logs");
        }
        level.setBlockAndUpdate(log,Blocks.OAK_LOG.defaultBlockState());
        bear.tickCount+=1000;
        helper.assertTrue(climb.canUse(),"wild climb");
        climb.start();
        climb.tick();
        helper.assertTrue(bear.isTreeClimbing(),"latched");
        level.setBlockAndUpdate(log,Blocks.AIR.defaultBlockState());
        climb.tick();
        helper.assertFalse(bear.isTreeClimbing()||climb.canContinueToUse(),"loss of support releases grip");
        helper.succeed();
    }
}
