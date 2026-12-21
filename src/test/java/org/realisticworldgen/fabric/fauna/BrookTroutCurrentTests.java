package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrookTroutCurrentTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos here=new BlockPos(15,62,-1);
    private final Vec3 feet=Vec3.atBottomCenterOf(here).add(0,.05,0);
    private final Vec3 east=new Vec3(.04,0,0);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private int missing=99,reads;
    private final LevelReader channel=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState","getFluidState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    assertTrue(Math.abs(pos.getX()-here.getX())<=1&&Math.abs(pos.getZ()-here.getZ())<=1);
                    reads++;
                    var state=map.getOrDefault(pos,Blocks.STONE.defaultBlockState());
                    yield m.getName().equals("getBlockState")?state:state.getFluidState();
                }
                default->throw new AssertionError(m);
            });

    private void water(BlockPos at,int level) {
        map.put(at,Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,level));
    }

    private void stream(Direction dir) {
        map.clear();
        water(here,2);
        water(here.relative(dir.getOpposite()),1);
        water(here.relative(dir),3);
        reads=0;
    }

    private BrookTroutCurrent sample(Vec3 velocity) {
        return BrookTroutCurrent.catchDrift(channel,null,feet,velocity,100,100);
    }

    @Test void allDirectionsComeFromAnActualVanillaFluidGradient() {
        for(var d:Direction.Plane.HORIZONTAL) {
            stream(d);
            var drift=new Vec3(d.getStepX()*.04,0,d.getStepZ()*.04);
            var c=sample(drift);
            assertNotNull(c);
            assertEquals(1,c.down().dot(drift.normalize()),1e-6);
            assertEquals(0,Mth.wrapDegrees(c.upstream()-d.getOpposite().toYRot()),.01);
            assertTrue(reads<=10);
        }
    }

    @Test void stillWaterThinSheetsIceFallsAndLavaDoNotTurnTheFish() {
        stream(Direction.EAST);
        for(int level:new int[]{0,6,7,8,12,15}) {
            water(here,level);
            assertNull(sample(east));
        }
        for(var block:List.of(Blocks.ICE,Blocks.LAVA,Blocks.BUBBLE_COLUMN,Blocks.SEAGRASS)) {
            map.put(here,block.defaultBlockState());
            assertNull(sample(east));
        }
        stream(Direction.EAST);
        water(here.west(),2);
        water(here.east(),2);
        assertNull(sample(east));
    }

    @Test void idleFishAndCooldownSkipEveryBlockRead() {
        stream(Direction.EAST);
        assertNull(sample(Vec3.ZERO));
        assertNull(sample(new Vec3(.001,0,0)));
        assertNull(sample(new Vec3(.2,0,0)));
        assertNull(sample(new Vec3(.04,-.14,0)));
        assertNull(BrookTroutCurrent.catchDrift(channel,null,feet,east,179,100+BrookTroutCurrent.COOLDOWN));
        assertEquals(0,reads);
        assertNotNull(BrookTroutCurrent.catchDrift(channel,null,feet,east,180,100+BrookTroutCurrent.COOLDOWN));
    }

    @Test void aPairedRiverFieldKeepsControlEvenWhenItsVelocityIsZero() {
        stream(Direction.EAST);
        for(var flow:List.of(Vec3.ZERO,new Vec3(-.002,0,0),east,new Vec3(.3,0,0)))
            assertNull(BrookTroutCurrent.catchDrift(channel,flow,feet,east,100,0));
        assertEquals(0,reads);
        assertNotNull(sample(east));
    }

    @Test void neverSamplesAnUnloadedBank() {
        stream(Direction.EAST);
        missing=1;
        assertNull(sample(east));
        assertEquals(1,reads);
        missing=0;
        reads=0;
        assertNull(sample(east));
        assertEquals(0,reads);
    }

    @Test void aCrossingFishOrOneAlreadySwimmingUpstreamIgnoresTheFlow() {
        stream(Direction.EAST);
        assertNull(sample(east.reverse()));
        assertNull(sample(new Vec3(0,0,.05)));
        assertNull(BrookTroutCurrent.catchDrift(channel,null,feet.add(0,.48,0),east,100,0));
    }

    @Test void briefHoldEndsOnTimeoutDrainageOrLeavingTheCell() {
        stream(Direction.EAST);
        var c=sample(east);
        assertNotNull(c);
        reads=0;
        assertTrue(c.valid(channel,feet,east,115));
        assertEquals(1,reads);
        assertFalse(c.valid(channel,feet,east,116));
        assertFalse(c.valid(channel,feet.add(1,0,0),east,103));
        assertFalse(c.valid(channel,feet.add(0,.48,0),east,103));
        assertFalse(c.valid(channel,feet,east.reverse(),103));
        assertFalse(c.valid(channel,feet,new Vec3(.2,0,0),103));
        assertFalse(c.valid(channel,feet,new Vec3(.04,.2,0),103));
        assertEquals(1,reads);
        missing=0;
        assertFalse(c.valid(channel,feet,east,104));
        missing=99;
        water(here,1);
        assertFalse(c.valid(channel,feet,east,104));
        map.clear();
        assertFalse(c.valid(channel,feet,east,104));
    }

    @Test void easingTurnsBeforeItBrakes() {
        stream(Direction.EAST);
        var c=sample(east);
        float yaw=Direction.EAST.toYRot();
        assertEquals(east,c.brake(east,yaw));
        for(int i=0;i<BrookTroutCurrent.TICKS;i++) {
            float next=c.turn(yaw);
            assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=12.001);
            yaw=next;
        }
        assertEquals(0,Mth.wrapDegrees(yaw-c.upstream()),.01);
        assertTrue(c.brake(east,yaw).x<east.x);
    }

    @Test void brakingHasNoVerticalOrSideImpulseAndNeverReversesDrift() {
        stream(Direction.EAST);
        var c=sample(east);
        for(double speed:new double[]{.003,.01,.04,.1}) {
            var v=new Vec3(speed,-.02,.025);
            var after=c.brake(v,c.upstream());
            assertEquals(v.y,after.y,1e-7);
            assertEquals(v.z,after.z,1e-7);
            assertTrue(after.x>0&&after.x<speed&&speed-after.x<=.0120001);
        }
    }

    @Test void diagonalStreamOnlySlowsTheDownstreamPart() {
        stream(Direction.EAST);
        water(here.north(),1);
        water(here.south(),3);
        var v=new Vec3(.05,.01,.02);
        var c=sample(v);
        assertNotNull(c);
        assertEquals(Math.sqrt(.5),c.down().z,1e-6);
        var after=c.brake(v,c.upstream());
        assertEquals(v.x-v.z,after.x-after.z,1e-7);
        assertTrue(after.dot(c.down())<v.dot(c.down()));
    }
}
