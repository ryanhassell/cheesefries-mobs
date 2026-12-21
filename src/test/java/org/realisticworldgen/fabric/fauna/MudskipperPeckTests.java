package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MudskipperPeckTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos bank=new BlockPos(15,63,8);
    private final Vec3 feet=new Vec3(15.5,63.875,8.5);
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private int reads;
    private boolean missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->!missing||(int)args[0]!=1;
                case "getFluidState"->{
                    var pos=(BlockPos)args[0];
                    assertFalse(missing&&pos.getX()>=16,"read outside loaded bank at "+pos);
                    reads++;
                    yield Blocks.WATER.defaultBlockState().getFluidState();
                }
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertFalse(missing&&pos.getX()>=16);
                    reads++;
                    yield changes.getOrDefault(pos,(pos.equals(bank)?Blocks.MUD:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void theMudIsInsideTheFootCellOnAThinBank() {
        changes.put(bank.below(),Blocks.STONE.defaultBlockState());
        assertFalse(Mudskipper.onMud(level.getBlockState(BlockPos.containing(feet).below())));
        assertEquals(14,MudskipperPeck.duration(level,feet,0));
        changes.put(bank,Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState());
        assertEquals(0,MudskipperPeck.duration(level,feet,0));
        assertEquals(14,MudskipperPeck.duration(level,feet.add(0,.125,0),0));
        changes.put(bank,Blocks.SAND.defaultBlockState());
        changes.put(bank.below(),Blocks.MUD.defaultBlockState());
        assertEquals(0,MudskipperPeck.duration(level,feet.add(0,.125,0),0));
    }

    @Test void aStillOpenPoolInvitesTwoDipsAndNoReadsBetweenThem() {
        for(var side:Direction.Plane.HORIZONTAL) {
            changes.clear();
            changes.put(bank.relative(side),Blocks.WATER.defaultBlockState());
            reads=0;
            int left=MudskipperPeck.duration(level,feet,0);
            assertEquals(32,left);
            assertTrue(reads<=7);
            int initial=reads;
            for(int age=1;age<=32;age++) {
                left=MudskipperPeck.advance(level,feet,0,left,true);
                assertEquals(32-age,left);
                assertEquals(age<18?initial:2*initial,reads);
            }
        }
    }

    @Test void doNotLeanOverAnEdgeIntoWaterOrThroughRoots() {
        var edge=feet.add(.32,0,0);
        changes.put(bank.east(),Blocks.WATER.defaultBlockState());
        assertEquals(0,MudskipperPeck.duration(level,edge,-90));
        assertEquals(32,MudskipperPeck.duration(level,edge,90));
        changes.put(bank.east(),Blocks.MUD.defaultBlockState());
        assertEquals(14,MudskipperPeck.duration(level,edge,-90));
        changes.put(bank.east().above(),Blocks.MANGROVE_ROOTS.defaultBlockState());
        assertEquals(0,MudskipperPeck.duration(level,edge,-90));
    }

    @Test void recedingWaterCoverOrUnloadCancelsTheRepeat() {
        var water=Blocks.WATER.defaultBlockState();
        changes.put(bank.east(),water);
        assertEquals(32,MudskipperPeck.duration(level,feet,0));
        for(var replaced:new BlockState[]{Blocks.AIR.defaultBlockState(),water.setValue(LiquidBlock.LEVEL,5)}) {
            changes.put(bank.east(),replaced);
            assertEquals(0,MudskipperPeck.advance(level,feet,0,15,true));
        }
        changes.put(bank.east(),water);
        changes.put(bank.east().above(),Blocks.STONE.defaultBlockState());
        assertEquals(14,MudskipperPeck.duration(level,feet,0));
        changes.clear();
        missing=true;
        assertEquals(0,MudskipperPeck.advance(level,feet,0,15,true));
        assertEquals(0,MudskipperPeck.duration(level,feet.add(.32,0,0),-90));
        reads=0;
        assertEquals(0,MudskipperPeck.duration(level,feet.add(1,0,0),0));
        assertEquals(0,reads);
    }

    @Test void disturbanceEndsEitherDipOrThePauseWithoutSampling() {
        for(int left=32;left>0;left--)assertEquals(0,MudskipperPeck.advance(level,feet,0,left,false));
        assertEquals(0,MudskipperPeck.advance(level,feet,0,0,true));
        assertEquals(0,reads);
    }

    @Test void strollSkipsAnUnloadedColumnBeforeAnyFluidOrFootingReads() {
        missing=true;
        var random=new net.minecraft.world.level.levelgen.LegacyRandomSource(37) {
            @Override public int nextInt(int bound) {assertEquals(11,bound);return 6;}
        };
        for(boolean land:new boolean[]{true,false})
            assertNull(Mudskipper.pickTarget(level,bank,random,land));
        assertEquals(0,reads);
    }
}
