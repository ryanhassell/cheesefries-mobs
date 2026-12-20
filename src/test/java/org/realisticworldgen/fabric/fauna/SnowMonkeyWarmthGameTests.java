package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** Exercise the registered goals and real entity flags. Every case is synchronous,
 * restoring the test clock before the next server tick. */
public class SnowMonkeyWarmthGameTests {
    private static SnowMonkey spawn(GameTestHelper helper,Vec3 pos,boolean young) {
        var level=helper.getLevel();
        var m=FaunaTwoContent.SNOW_MONKEY.create(level,EntitySpawnReason.COMMAND);
        m.setBaby(young);
        m.snapTo(pos);
        m.setYRot(0);
        m.setOnGround(true);
        m.fixAir(-5);
        helper.assertTrue(level.addFreshEntity(m),"test monkey placed");
        helper.assertTrue(m.warmth!=null&&m.goalOf(SnowMonkeyWarmthGoal.class)==m.warmth,"paired goal wired");
        return m;
    }

    private static void pair(GameTestHelper helper,boolean interruptYoung) {
        long clock=helper.getLevel().getDefaultClockTime();
        var origin=new BlockPos(3,2,3);
        for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++)
            helper.setBlock(origin.offset(x,-1,z),Blocks.SNOW_BLOCK);
        var seat=Vec3.atBottomCenterOf(helper.absolutePos(origin));
        var adult=spawn(helper,seat,false);
        var young=spawn(helper,SnowMonkeyWarmthGoal.slot(seat,0),true);
        var first=adult.warmth;
        var second=young.warmth;
        try {
            adult.readTroop();
            young.readTroop();
            helper.setTime(6000);
            helper.assertFalse(first.canUse()||second.canUse(),"no daytime pair");
            helper.setTime(18000);
            adult.setDoing(Doing.GROOM);
            helper.assertFalse(first.canUse(),"grooming wins");
            adult.setDoing(Doing.IDLE);
            young.setOnGround(false);
            helper.assertFalse(second.canUse(),"no airborne approach");
            young.setOnGround(true);
            helper.assertTrue(first.canUse(),"cold adult found the youngster");
            first.start();
            first.tick();
            helper.assertFalse(adult.huddle()||young.huddle(),"must wait for partner");
            helper.assertTrue(second.canUse(),"youngster accepts");
            second.start();
            first.tick();
            second.tick();
            helper.assertTrue(adult.huddle()&&young.huddle(),"both settled at the slot");
            var alarmed=interruptYoung?young:adult;
            alarmed.raiseAlarm(seat,false);
            helper.assertFalse(adult.huddle()||young.huddle(),"alarm clears both postures immediately");
            helper.assertFalse(first.canContinueToUse()||second.canContinueToUse(),"neither partner stuck");
            helper.assertTrue(alarmed.alarmLeft()>0,"alarm survives release");
            first.stop();
            second.stop();
            helper.assertFalse(first.canUse()||second.canUse(),"no immediate retry");
        } finally {
            helper.setTime(clock);
            young.discard();
            adult.discard();
        }
        helper.succeed();
    }

    @GameTest public void alarmedYoungsterFreesAdult(GameTestHelper helper) {pair(helper,true);}
    @GameTest public void alarmedAdultFreesYoungster(GameTestHelper helper) {pair(helper,false);}
}
