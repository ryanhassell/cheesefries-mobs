package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PotentSulfurBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PotentSulfurState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.SulfurDressing.Kind;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LavaLizardVentTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Column implements BlockGetter {
        final Map<BlockPos,BlockState> cells=new HashMap<>();
        BlockPos unseen;
        public BlockState getBlockState(BlockPos p) {
            if(unseen!=null&&p.getX()==unseen.getX()&&p.getZ()==unseen.getZ()) fail("unloaded bank read");
            return cells.getOrDefault(p,Blocks.AIR.defaultBlockState());
        }
        public FluidState getFluidState(BlockPos p) {return getBlockState(p).getFluidState();}
        public BlockEntity getBlockEntity(BlockPos p) {return null;}
        public int getMinY() {return -64;}
        public int getHeight() {return 384;}
    }

    @Test void springLedgeStaysAboveTheGasAndNeedsTheIntactSource() {
        var level=new Column();
        var water=new BlockPos(-2989,79,4328);
        var face=water.above(2);
        var sulfur=Blocks.POTENT_SULFUR.defaultBlockState();
        level.cells.put(water,Blocks.WATER.defaultBlockState());
        assertFalse(LavaLizardSpawns.openVent(level,face,Kind.TERRACE));
        for(var state:PotentSulfurState.values()) {
            level.cells.put(water.below(),sulfur.setValue(PotentSulfurBlock.STATE,state));
            assertEquals(state==PotentSulfurState.WET,LavaLizardSpawns.openVent(level,face,Kind.TERRACE));
        }
        level.cells.put(water.below(),sulfur.setValue(PotentSulfurBlock.STATE,PotentSulfurState.WET));
        assertFalse(LavaLizardSpawns.openVent(level,water.above(),Kind.TERRACE));
        assertFalse(LavaLizardSpawns.openVent(level,face.above(),Kind.TERRACE));
        level.cells.put(water,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1));
        assertFalse(LavaLizardSpawns.openVent(level,face,Kind.TERRACE));
        level.cells.put(water,Blocks.LAVA.defaultBlockState());
        assertFalse(LavaLizardSpawns.openVent(level,face,Kind.TERRACE));
    }

    @Test void chimneyNeedsAnOpenDryOrificeAtFootHeight() {
        var level=new Column();
        var tip=new BlockPos(5753,187,-7177);
        level.cells.put(tip,Blocks.SULFUR.defaultBlockState());
        assertFalse(LavaLizardSpawns.openVent(level,tip,Kind.CHIMNEY));
        for(var state:PotentSulfurState.values()) {
            level.cells.put(tip,Blocks.POTENT_SULFUR.defaultBlockState().setValue(PotentSulfurBlock.STATE,state));
            assertEquals(state==PotentSulfurState.DRY,LavaLizardSpawns.openVent(level,tip,Kind.CHIMNEY));
        }
        level.cells.put(tip,Blocks.POTENT_SULFUR.defaultBlockState());
        assertTrue(LavaLizardSpawns.openVent(level,tip,Kind.CHIMNEY));
        level.cells.put(tip.above(),Blocks.STONE.defaultBlockState());
        assertFalse(LavaLizardSpawns.openVent(level,tip,Kind.CHIMNEY));
    }

    @Test void springNeedsAnImmediatelyReachableDryBankAndRechecksIt() {
        var level=new Column();
        var water=new BlockPos(-16,79,15);
        level.cells.put(water,Blocks.WATER.defaultBlockState());
        level.cells.put(water.below(),Blocks.POTENT_SULFUR.defaultBlockState().setValue(PotentSulfurBlock.STATE,PotentSulfurState.WET));
        level.cells.put(water.north().above(),Blocks.SULFUR.defaultBlockState()); // two high
        level.cells.put(water.south(),Blocks.LAVA.defaultBlockState());
        level.cells.put(water.east(),Blocks.WATER.defaultBlockState());
        level.cells.put(water.south().east(),Blocks.SULFUR.defaultBlockState()); // diagonal
        assertNull(LavaLizardSpawns.springBank(level,water,p->true));
        var low=water.west();
        level.cells.put(low,Blocks.SULFUR.defaultBlockState());
        level.unseen=low;
        assertNull(LavaLizardSpawns.springBank(level,water,p->p.getX()>>4==-1));
        level.unseen=null;
        assertEquals(low.above(),LavaLizardSpawns.springBank(level,water,p->true));
        for(int i=1;i<=3;i++) {
            for(var col:new BlockPos[]{water,low}) {
                level.cells.put(col.above(i),Blocks.STONE.defaultBlockState());
                assertNull(LavaLizardSpawns.springBank(level,water,p->true));
                level.cells.remove(col.above(i));
            }
        }
        level.cells.remove(water.below());
        assertNull(LavaLizardSpawns.springBank(level,water,p->true));
    }

    @Test void oneStrokeCarriesTheWholeBodyOntoTheBankOnTheRecordedArc() {
        // Small 847. During the first surfacing the feet broke Y80 at tick 132,
        // then descended through that height 14 ticks later. Vanilla airborne XZ drag is .91.
        var water=new BlockPos(-2989,79,4328);
        for(var side:Direction.Plane.HORIZONTAL) for(double x:new double[]{-.31,0,.31}) for(double z:new double[]{-.31,0,.31}) {
            var bank=water.relative(side).above();
            var start=new Vec3(water.getX()+.5+x,80.4816,water.getZ()+.5+z);
            var v=LavaLizard.bankStroke(start,new Vec3(0,.4856,0),bank);
            assertEquals(.4856,v.y);
            assertTrue(v.horizontalDistance()<=.19);
            var at=start;
            for(int tick=0;tick<14;tick++) {
                at=at.add(v.x,0,v.z);
                v=v.scale(.91F);
            }
            assertTrue(Math.abs(at.x-bank.getX()-.5)+.175<.5);
            assertTrue(Math.abs(at.z-bank.getZ()-.5)+.175<.5);
        }
    }
}
