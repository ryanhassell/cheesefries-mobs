package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.StripBerriesGoal;

public class BearForageGameTests {
    @GameTest
    public void brownCompanionWalksToPartlyRipeBerries(GameTestHelper helper) {
        forage(helper,BrownBearContent.BROWN_BEAR,2,Trial.WALK);
    }

    @GameTest
    public void blackCompanionWalksToFullBerries(GameTestHelper helper) {
        forage(helper,BrownBearContent.BLACK_BEAR,3,Trial.WALK);
    }

    @GameTest
    public void stayProtectsNearbyFruitUntilReleased(GameTestHelper helper) {
        forage(helper,BrownBearContent.BLACK_BEAR,3,Trial.STAY);
    }

    @GameTest
    public void companionCannotFinishThroughANewCorner(GameTestHelper helper) {
        forage(helper,BrownBearContent.BROWN_BEAR,3,Trial.WALL);
    }

    @GameTest
    public void keeperLeavingThePatchCancelsTheLastBite(GameTestHelper helper) {
        forage(helper,BrownBearContent.BLACK_BEAR,2,Trial.LEAVE);
    }

    private enum Trial { WALK, STAY, WALL, LEAVE }

    // Run the installed selectors, navigation, movement and residue sync in one server callback.
    // No random bush growth between the first approach and inspection of the stripped plant.
    private static void step(BrownBear bear) {
        bear.tickCount++;
        bear.aiStep();
    }

    private static void forage(GameTestHelper helper,EntityType<BrownBear> type,int age,Trial trial) {
        var level=helper.getLevel();
        for(int x=0;x<=6;x++) for(int z=1;z<=5;z++) helper.setBlock(new BlockPos(x,2,z),Blocks.DIRT);
        var bush=helper.absolutePos(new BlockPos(5,3,3));
        var fruit=Vec3.atBottomCenterOf(bush);
        var ripe=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,age);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(fruit.add(-2,0,0));
        owner.setOnGround(true);
        var bear=type.create(level,EntitySpawnReason.COMMAND);
        bear.addTag(LandStock.TAG);
        bear.tame(owner);
        bear.setHealth(bear.getMaxHealth());
        // The slight offset makes the sight ray cross the west stone rather than graze a vertex.
        var start=switch(trial) {
            case WALK -> fruit.add(-4,0,0);
            case WALL -> fruit.add(-.985,0,-1);
            // Leave turning room for FollowOwnerGoal. Brushing ripe fruit stains paws even without a bite.
            case LEAVE -> fruit.add(-1.2,0,0);
            default -> fruit.add(-1,0,0);
        };
        bear.snapTo(start);
        bear.setOnGround(true);
        helper.assertTrue(bear.getOwner()==owner&&!bear.isBaby()&&!bear.isOrderedToSit()&&!LandStock.stocked(bear)
                &&owner.getMainHandItem().isEmpty()&&owner.getOffhandItem().isEmpty()
                &&!bear.hasBerryFace()&&!bear.hasBerryPaws(),"clean adult with empty-handed keeper");
        var rules=level.getGameRules();
        boolean griefing=rules.get(GameRules.MOB_GRIEFING);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(bush,ripe);
            helper.assertTrue(level.getBlockState(bush)==ripe&&NaturalSite.loaded(level,bush)
                    &&bear.mayInteract(level,bush)&&level.mayInteract(bear,bush),"loaded, usable fruit at "+bush);
            if(trial==Trial.STAY) {
                bear.setOrderedToSit(true);
                for(int i=0;i<2*StripBerriesGoal.STRIP_TICKS;i++) step(bear);
                helper.assertTrue(bear.isInSittingPose()&&level.getBlockState(bush)==ripe
                        &&!bear.hasBerryFace()&&!bear.hasBerryPaws(),"stay leaves fruit untouched within reach");
                bear.setOrderedToSit(false);
            }
            int limit=StripBerriesGoal.WALK_LIMIT+StripBerriesGoal.STRIP_TICKS;
            for(int i=0;i<limit&&(bear.doing()!=MobBehaviour.Doing.BROWSE||bear.phase()<.95F);i++) step(bear);
            helper.assertTrue(bear.doing()==MobBehaviour.Doing.BROWSE&&bear.phase()>=.95F
                    &&bear.blockPosition().closerThan(bush,StripBerriesGoal.REACH)
                    &&level.getBlockState(bush)==ripe&&!bear.hasBerryFace(),
                    trial+" must approach and work on the visible fruit before earning it at "+bush+" from "+bear.position());
            if(trial==Trial.WALK) helper.assertTrue(bear.getX()>start.x+2,"walked past the keeper");
            if(trial==Trial.WALL) {
                level.setBlockAndUpdate(bush.west(),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(bush.north(),Blocks.STONE.defaultBlockState());
            }
            if(trial==Trial.LEAVE) owner.snapTo(fruit.add(-10,0,0));
            for(int i=0;i<6;i++) step(bear);
            if(trial==Trial.WALL||trial==Trial.LEAVE) {
                helper.assertTrue(level.getBlockState(bush)==ripe&&!bear.hasBerryFace()&&!bear.hasBerryPaws()
                        &&bear.doing()!=MobBehaviour.Doing.BROWSE,trial+" cancels the bite without a reward "
                        +level.getBlockState(bush)+" face="+bear.hasBerryFace()+" paws="+bear.hasBerryPaws()
                        +" doing="+bear.doing()+" at "+bear.position()+" bush="+bush+" keeper="+owner.position());
            } else {
                helper.assertTrue(level.getBlockState(bush)==ripe.setValue(SweetBerryBushBlock.AGE,1)
                        &&bear.hasBerryFace()&&bear.hasBerryPaws()&&bear.getHealth()==bear.getMaxHealth(),
                        "autonomous harvest leaves a growing bush, stained face and paws, and full health");
            }
        } finally {
            rules.set(GameRules.MOB_GRIEFING,griefing,level.getServer());
            level.setBlockAndUpdate(bush,Blocks.AIR.defaultBlockState());
            if(trial==Trial.WALL) {
                level.setBlockAndUpdate(bush.west(),Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(bush.north(),Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }
}
