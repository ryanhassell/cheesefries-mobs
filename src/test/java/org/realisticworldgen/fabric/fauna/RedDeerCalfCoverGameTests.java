package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;

public class RedDeerCalfCoverGameTests {
    private static final BlockPos BED=new BlockPos(2,2,2);

    private static RedDeer add(GameTestHelper helper,boolean baby) {
        var at=baby?BED:BED.offset(3,0,0);
        helper.setBlock(at.below(),Blocks.PODZOL);
        var level=helper.getLevel();
        var deer=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.BREEDING);
        deer.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(at)),0,0);
        deer.setMale(false);
        deer.setBaby(baby);
        deer.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(deer),"deer added");
        return deer;
    }

    @GameTest
    public void grazingHindAndDryBedAreBothRequired(GameTestHelper helper) {
        var hind=add(helper,false);
        var calf=add(helper,true);
        calf.setMother(hind);
        var goal=calf.new CalfGoal();
        helper.assertTrue(!goal.canUse(),"idle mother");
        hind.setDoing(MobBehaviour.Doing.GRAZE);
        helper.setBlock(BED.below(),Blocks.OAK_PLANKS);
        helper.assertTrue(!goal.canUse(),"no bedding on planks");
        helper.setBlock(BED.below(),Blocks.PODZOL);
        helper.setBlock(BED,Blocks.FERN);
        calf.tickCount+=10;
        helper.assertTrue(goal.canUse(),"fern on podzol");
        goal.start();
        helper.assertTrue(goal.canContinueToUse(),"calf can stay down");
        hind.setDoing(MobBehaviour.Doing.IDLE);
        helper.assertTrue(!goal.canContinueToUse(),"hind moved on");
        goal.stop();
        hind.setDoing(MobBehaviour.Doing.GRAZE);
        helper.assertTrue(!goal.canUse(),"no immediate repeat");
        calf.tickCount+=200;
        helper.assertTrue(goal.canUse(),"ready again");
        goal.start();
        calf.setAlarm(true);
        helper.assertTrue(!goal.canContinueToUse(),"alarm interrupts cover");
        goal.stop();
        helper.succeed();
    }

    @GameTest
    public void losingTheFloorOrGrowingUpReleasesTheCalf(GameTestHelper helper) {
        var hind=add(helper,false);
        var calf=add(helper,true);
        calf.setMother(hind);
        hind.setDoing(MobBehaviour.Doing.GRAZE);
        var goal=calf.new CalfGoal();
        helper.assertTrue(goal.canUse(),"dry ground");
        goal.start();
        helper.setBlock(BED.below(),Blocks.AIR);
        helper.assertTrue(!goal.canContinueToUse(),"support removed");
        goal.stop();
        helper.setBlock(BED.below(),Blocks.GRASS_BLOCK);
        calf.tickCount+=200;
        helper.assertTrue(goal.canUse(),"grass");
        goal.start();
        calf.setAge(0);
        helper.assertTrue(!goal.canContinueToUse(),"adult cannot stay hidden");
        goal.stop();
        helper.succeed();
    }
}
