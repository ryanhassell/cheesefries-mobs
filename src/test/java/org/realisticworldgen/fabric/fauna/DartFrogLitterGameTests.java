package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public class DartFrogLitterGameTests {
    @GameTest(maxTicks=40)
    public void frogTouchesLitterAndRetractsIfItIsRemoved(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(2,2,2));
        var litter=Blocks.LEAF_LITTER.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH)
                .setValue(BlockStateProperties.SEGMENT_AMOUNT,2);
        level.setBlockAndUpdate(pos.below(),Blocks.PODZOL.defaultBlockState());
        level.setBlockAndUpdate(pos,litter);
        var frog=FaunaTwoContent.DART_FROG.create(level,EntitySpawnReason.COMMAND);
        frog.setMale(false);
        frog.snapTo(Vec3.atBottomCenterOf(pos).add(-.25,0,0));
        frog.setYRot(0);
        frog.setYBodyRot(0);
        frog.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(frog),"frog on podzol");
        try {
            // Drive the server half synchronously, without waiting for a random hop or a daylight window.
            frog.tickCount=DartFrog.TONGUE_MAX+1;
            frog.tickOwn();
            for(int i=1;i<=DartFrog.TONGUE_TICKS;i++) {
                frog.tickCount++;
                frog.tickOwn();
                float expected=DartFrog.tongueAt(DartFrog.TONGUE_TICKS-i);
                helper.assertTrue(Math.abs(frog.tongue()-expected)<.01,"flick pose "+i);
            }
            helper.assertTrue(level.getBlockState(pos)==litter,"cosmetic contact only");
            frog.tickCount+=DartFrog.TONGUE_MAX+1;
            frog.tickOwn();
            frog.tickCount++;
            frog.tickOwn();
            helper.assertTrue(frog.tongue()>0,"next flick started");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            frog.tickCount++;
            frog.tickOwn();
            helper.assertTrue(frog.tongue()==0&&level.getBlockState(pos).isAir(),"no stale contact");
            // One north-facing segment leaves the southwest quarter bare.
            level.setBlockAndUpdate(pos,litter.setValue(BlockStateProperties.SEGMENT_AMOUNT,1));
            frog.tickCount+=DartFrog.TONGUE_MAX+1;
            frog.tickOwn();
            frog.tickCount++;
            frog.tickOwn();
            helper.assertTrue(frog.tongue()==0,"no flick over a missing quarter");
        } finally {
            frog.discard();
        }
        helper.succeed();
    }
}
