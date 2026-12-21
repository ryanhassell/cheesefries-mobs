package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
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

class LungfishOpeningTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos pad=new BlockPos(15,62,-2);
    private final Vec3 centre=Vec3.atBottomCenterOf(pad);
    private final HashMap<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=99;
    private final LevelReader pond=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt" -> InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk" -> (int)args[0]!=missing;
                case "getMinY" -> -64;
                case "getMaxY" -> 319;
                case "getBlockState" -> {
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    yield blocks.getOrDefault(pos,Blocks.STONE.defaultBlockState());
                }
                default -> throw new AssertionError(m);
            });

    private void lane(Direction dir) {
        blocks.clear();
        for(var p:BlockPos.betweenClosed(pad.offset(-1,-1,-1),pad.offset(1,0,1)))
            blocks.put(p.immutable(),Blocks.WATER.defaultBlockState());
        for(int i=0;i<=2;i++) {
            var p=pad.relative(dir,i);
            blocks.put(p,Blocks.WATER.defaultBlockState());
            blocks.put(p.below(),Blocks.WATER.defaultBlockState());
            blocks.put(p.above(),(i==0?Blocks.LILY_PAD:Blocks.AIR).defaultBlockState());
        }
    }
    private LungfishOpening find() {return LungfishOpening.find(pond,pad,centre,0,p->true);}

    @Test void duckUnderThePadAndOnlyRiseInsideTheGap() {
        for(var dir:Direction.Plane.HORIZONTAL) {
            lane(dir);
            var route=find();
            assertNotNull(route);
            assertEquals(dir,route.heading());
            for(double y:new double[]{-1,-.4,.53}) {
                Vec3 at=centre.add(0,y,0);
                for(int i=0;i<LungfishOpening.LIMIT;i++) {
                    assertTrue(route.contains(at));
                    var delta=route.alignment(at);
                    if(delta.lengthSqr()<.0025)break;
                    if(delta.horizontalDistance()>0)assertTrue(at.y+.43<pad.getY()+.12);
                    at=at.add(PoolLife.cap(delta.scale(.26),.055));
                }
                assertEquals(route.gap(),BlockPos.containing(at.add(0,.5,0)));
                assertTrue(at.subtract(Vec3.atBottomCenterOf(route.gap())).horizontalDistance()<.05);
            }
        }
    }

    @Test void noDetourWithoutStillWaterAnActualPadAndAnOpenSnoutLane() {
        lane(Direction.EAST);
        var to=pad.east();
        assertNull(LungfishOpening.find(pond,pad,centre,0,p->false));
        for(var p:new BlockPos[]{pad.above(),pad,pad.below(),pad.west(),pad.north().below(),
                to,to.below(),to.above(),to.east(),to.east().below(),to.east().above()}) {
            var before=blocks.put(p,Blocks.STONE.defaultBlockState());
            assertNull(find());
            blocks.put(p,before);
        }
        blocks.put(to,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1));
        assertNull(find());
    }

    @Test void closeTheLaneIfLoadedWaterOrClearanceIsLost() {
        lane(Direction.EAST);
        var route=find();
        assertNotNull(route);
        assertFalse(route.contains(centre.add(0,0,.16)));
        assertFalse(route.contains(centre.add(-.2,0,0)));
        assertFalse(route.contains(centre.add(0,-1.1,0)));
        blocks.put(pad.east().above(),Blocks.LILY_PAD.defaultBlockState());
        assertFalse(route.open(pond));
        lane(Direction.EAST);
        missing=1;
        assertFalse(route.open(pond));
        assertNull(find());
        assertFalse(LungfishOpening.loaded(pond,pad));
    }
}
