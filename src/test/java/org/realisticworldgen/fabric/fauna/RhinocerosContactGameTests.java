package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

public class RhinocerosContactGameTests {
    private static WhiteRhinoceros add(GameTestHelper helper,int offset) {
        var level=helper.getLevel();
        var rhino=RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.BREEDING);
        var center=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,2,3)));
        rhino.snapTo(center.add(offset,0,0),0,0);
        rhino.yBodyRot=0;
        rhino.setBaby(offset!=0);
        rhino.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(rhino),"rhino added");
        return rhino;
    }

    @GameTest
    public void firstCallerKeepsTheCowsAttentionUntilItLeaves(GameTestHelper helper) {
        var cow=add(helper,0);
        var calf=add(helper,2);
        var second=add(helper,-2);
        calf.squeal(cow);
        helper.assertTrue(calf.callTurn()==25&&cow.callTurn()==-25,"turn towards each other");
        second.squeal(cow);
        cow.tickCall();
        helper.assertTrue(cow.callTurn()==-25,"second calf cannot redirect the response");
        calf.discard();
        cow.tickCall();
        helper.assertTrue(cow.callTicks(0)<0&&cow.callTurn()==0,"no answer to a missing calf");
        helper.succeed();
    }

    @GameTest
    public void dangerAndMaturationStopTheExchange(GameTestHelper helper) {
        var cow=add(helper,0);
        var calf=add(helper,-2);
        calf.squeal(cow);
        helper.assertTrue(cow.callTicks(0)==0&&calf.callTicks(0)==0,"call started together");
        cow.setCharging(true);
        cow.tickCall();
        helper.assertTrue(cow.callTicks(0)<0,"the charge takes over");
        calf.setAge(0);
        helper.assertTrue(calf.callTicks(0)<0,"the adult cannot inherit the squeal");
        helper.succeed();
    }
}
