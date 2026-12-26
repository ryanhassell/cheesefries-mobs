package org.realisticworldgen.fabric.fauna;

import java.util.HashMap;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DipperReddTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 EYE=new Vec3(10.5,65.3,7.5);
    private static final BlockPos FISH=new BlockPos(15,62,7),TAIL=FISH.east().below();
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private int missing=-99,reads;
    private boolean corner;
    private final LevelReader river=(LevelReader)java.lang.reflect.Proxy.newProxyInstance(
            LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var pos=(BlockPos)args[0];
                boolean loaded=(pos.getX()>>4)!=missing&&!(corner&&pos.getX()>=16&&pos.getZ()<16);
                if(method.getName().equals("hasChunkAt"))return loaded;
                if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
                assertTrue(loaded,"read outside loaded chunks");
                reads++;
                return cells.getOrDefault(pos,(pos.getY()<=63?Blocks.WATER:Blocks.AIR).defaultBlockState());
            });

    // Clay and gravel stand in for the optional tail and pit in a vanilla registry.
    private static final BiPredicate<BlockState,BlockState> PIT=(tail,p)->p.is(Blocks.GRAVEL);
    private Vec3 inspect() {
        return DipperRedd.inspect(river,EYE,FISH,state->state.is(Blocks.CLAY),PIT);
    }

    @Test void besideThePitTheBirdFacesTheSurfaceOverTheTail() {
        cells.put(TAIL,Blocks.CLAY.defaultBlockState());
        assertNull(inspect(),"a lone placed tail cannot mimic a spawning site");
        cells.put(FISH.below(),Blocks.GRAVEL.defaultBlockState());
        var wake=inspect();
        assertNotNull(wake);
        assertEquals(16.5,wake.x);
        assertEquals(63+8/9.0+.025,wake.y,1e-6);
        assertEquals(7.5,wake.z);
        assertEquals(-90,DipperRedd.heading(EYE,wake),.01);
        assertEquals(0,DipperRedd.heading(EYE,EYE.add(0,-1,5)),.01);
        assertEquals(2,cells.size());
        assertTrue(cells.get(TAIL).is(Blocks.CLAY));
        assertNull(DipperRedd.inspect(river,EYE,FISH,TroutRoeDrift::fresh,PIT));
        cells.clear();
        cells.put(FISH.below(2),Blocks.CLAY.defaultBlockState());
        cells.put(FISH.east().below(),Blocks.GRAVEL.defaultBlockState());
        assertEquals(63+8/9.0+.025,inspect().y,1e-6);
    }

    @Test void salmonAloneDryGravelIceAndHiddenEggsGiveNoSignal() {
        assertNull(inspect());
        assertTrue(reads<=19);
        cells.put(TAIL,Blocks.CLAY.defaultBlockState());
        cells.put(FISH.below(),Blocks.GRAVEL.defaultBlockState());
        cells.put(TAIL.above(),Blocks.AIR.defaultBlockState());
        assertNull(inspect());
        cells.remove(TAIL.above());
        cells.put(TAIL.above(3),Blocks.ICE.defaultBlockState());
        assertNull(inspect());
        cells.remove(TAIL.above(3));
        cells.put(new BlockPos(13,64,7),Blocks.STONE.defaultBlockState());
        cells.put(new BlockPos(13,63,7),Blocks.STONE.defaultBlockState());
        assertNull(inspect());
        cells.clear();
        cells.put(TAIL,Blocks.CLAY.defaultBlockState());
        cells.put(FISH.below(),Blocks.GRAVEL.defaultBlockState());
        cells.put(FISH,Blocks.AIR.defaultBlockState());
        assertNull(inspect());
    }

    @Test void noReadIntoAnUnavailableSalmonOrMoundColumnOrAcrossAnUnloadedSightLine() {
        cells.put(TAIL,Blocks.CLAY.defaultBlockState());
        cells.put(TAIL.east(),Blocks.GRAVEL.defaultBlockState());
        missing=0;
        assertNull(inspect());
        assertEquals(0,reads);
        missing=1;
        assertNull(inspect());
        missing=-99;
        assertNotNull(inspect());
        // Both endpoints are loaded. The line briefly crosses a corner of a third chunk.
        var near=new Vec3(14.5,65.3,13.5);
        var fish=new BlockPos(16,62,16);
        cells.put(fish.below(),Blocks.CLAY.defaultBlockState());
        cells.put(fish.east().below(),Blocks.GRAVEL.defaultBlockState());
        assertNotNull(DipperRedd.inspect(river,near,fish,state->state.is(Blocks.CLAY),PIT));
        corner=true;
        assertNull(DipperRedd.inspect(river,near,fish,state->state.is(Blocks.CLAY),PIT));
    }

    @Test void surfaceHeightFollowsTheFlowAndDeepOrDistantWaterStaysQuiet() {
        cells.put(TAIL,Blocks.CLAY.defaultBlockState());
        cells.put(FISH.below(),Blocks.GRAVEL.defaultBlockState());
        var shallow=Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,5);
        cells.put(TAIL.above(2),shallow);
        assertEquals(63+3/9.0+.025,inspect().y,1e-6);
        assertNull(DipperRedd.inspect(river,EYE.add(-10,0,0),FISH,state->state.is(Blocks.CLAY),PIT));
        cells.put(TAIL.above(3),Blocks.WATER.defaultBlockState());
        cells.put(TAIL.above(4),Blocks.WATER.defaultBlockState());
        assertNull(inspect());
    }

    @Test void scanIsStaggeredAndASuccessWaitsTenSurveyIntervals() {
        assertTrue(DipperRedd.due(53,7,0));
        assertFalse(DipperRedd.due(53,8,0));
        int next=53+DipperRedd.REST;
        for(int t=54;t<653;t++)assertFalse(DipperRedd.due(t,7,next));
        assertTrue(DipperRedd.due(653,7,next));
    }
}
