package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class FennecDenGameTests {
    @GameTest
    public void restingFoxHearsEachApproach(GameTestHelper helper) {
        var bed=new BlockPos(2,2,2);
        helper.setBlock(bed.below(),Blocks.RED_SAND);
        var fox=FennecContent.FENNEC.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
        fox.nightOverride=false;
        fox.setDen(helper.absolutePos(bed));
        var center=Vec3.atBottomCenterOf(fox.den());
        fox.snapTo(center,0,0);
        fox.yBodyRot=0;
        fox.setOnGround(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(fox),"fox added");
        var visitor=helper.makeMockPlayer(GameType.SURVIVAL);
        var walker=helper.makeMockPlayer(GameType.SURVIVAL);
        fox.sleepAtDen();
        visitor.snapTo(center.add(6,0,0));
        fox.listenAtDen(List.of(visitor));
        helper.assertTrue(fox.listeningAtDen()&&fox.ears()<-.9F,"left ear, still asleep");
        visitor.setShiftKeyDown(true);
        fox.listenAtDen(List.of(visitor));
        helper.assertTrue(fox.atDen()&&!fox.listeningAtDen(),"quiet approach");
        visitor.snapTo(center.add(3,0,0));
        fox.listenAtDen(List.of(visitor));
        helper.assertTrue(fox.listeningAtDen(),"closer quiet warning");
        helper.setBlock(bed.below(),Blocks.STONE);
        fox.listenAtDen(List.of(visitor));
        helper.assertTrue(!fox.listeningAtDen(),"no sand");
        walker.snapTo(center.add(-4,0,0));
        fox.listenAtDen(List.of(visitor,walker));
        helper.assertTrue(!fox.atDen()&&!fox.listeningAtDen(),"closer crouching player cannot hide the walker");
        helper.succeed();
    }
}
