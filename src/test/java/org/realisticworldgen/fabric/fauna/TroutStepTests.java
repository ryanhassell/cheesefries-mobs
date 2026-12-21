package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TroutStepTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private BlockPos start=new BlockPos(14,62,7);
    private final HashMap<BlockPos,BlockState> blocks=new HashMap<>();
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
                    assertTrue(++reads<=48);
                    var state=blocks.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                    yield m.getName().equals("getBlockState")?state:state.getFluidState();
                }
                default->throw new AssertionError(m);
            });

    private void water(BlockPos at,int level) {
        blocks.put(at,Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,level));
    }

    private void step(Direction up,int lip,boolean modeled) {
        blocks.clear();
        for(int i=-1;i<=lip+2;i++) {
            var at=start.relative(up,i);
            if(i<=lip) water(at,modeled?0:i==lip?8:lip-i);
            else blocks.put(at,Blocks.STONE.defaultBlockState());
            if(i>=lip) water(at.above(),i==lip&&!modeled?1:0);
        }
    }

    private TroutStep read(Vec3 river) {
        reads=0;
        return TroutStep.find(channel,start,river);
    }

    @Test void bothCurrentsFindRealStepsAndCarryFishIntoUpperWater() {
        for(boolean modeled:new boolean[]{false,true}) for(Direction dir:Direction.Plane.HORIZONTAL)
                for(int lip=1;lip<=3;lip++) {
            step(dir,lip,modeled);
            Vec3 river=modeled?new Vec3(-dir.getStepX()*.25,0,-dir.getStepZ()*.25):null;
            var plan=read(river);
            assertNotNull(plan);
            assertEquals(dir,plan.up());
            assertEquals(lip,plan.lip());
            assertEquals(modeled,plan.modeled());
            assertEquals(plan,read(river));
            for(float roll:new float[]{0,.5F,1}) arc(plan,roll);
        }
    }

    private void arc(TroutStep plan,float roll) {
        Vec3 pos=Vec3.atBottomCenterOf(start).add(.26,.05,-.28);
        for(int i=0;i<12&&!plan.aligned(plan.approach(pos),plan.up().toYRot());i++)
            pos=pos.add(plan.approach(pos));
        assertTrue(plan.aligned(plan.approach(pos),plan.up().toYRot()));
        assertFalse(plan.aligned(plan.approach(pos),plan.up().getOpposite().toYRot()));
        Vec3 velocity=plan.impulse(pos,roll);
        assertNotNull(velocity);
        double peak=0;
        var lip=start.relative(plan.up(),plan.lip()).above();
        double high=lip.getY()+blocks.get(lip).getFluidState().getOwnHeight();
        // First move is AbstractFish.travelInWater, then vanilla air drag and gravity.
        for(int tick=1;tick<=BrookTrout.LEAP_TICKS;tick++) {
            pos=pos.add(velocity);
            peak=Math.max(peak,pos.y-plan.top());
            double progress=pos.subtract(Vec3.atBottomCenterOf(start)).dot(Vec3.atLowerCornerOf(plan.up().getUnitVec3i()));
            if(progress+BrookTrout.WIDTH*.5>plan.lip()-.5&&pos.y<high) {
                assertTrue(velocity.y<0);
                assertFalse(TroutStep.inFlight(tick,BrookTrout.LEAP_TICKS,true,false));
                assertTrue(peak>=1&&peak<=1.5,"peak "+peak);
                assertTrue(progress>=plan.lip()-.5&&progress+BrookTrout.WIDTH*.5<plan.lip()+2.5);
                assertTrue(blocks.get(BlockPos.containing(pos)).is(Blocks.WATER));
                return;
            }
            assertTrue(TroutStep.inFlight(tick,BrookTrout.LEAP_TICKS,false,false));
            velocity=tick==1?velocity.scale(.9).add(0,-.005,0):velocity.add(0,-.08,0).multiply(.91,.98,.91);
        }
        fail("no wet landing");
    }

    @Test void noFallsInStillWaterOrAgainstTheModeledCurrent() {
        step(Direction.EAST,2,false);
        assertNull(read(Vec3.ZERO));
        assertEquals(0,reads);
        assertNull(read(new Vec3(-.002,0,0)));
        assertNull(read(new Vec3(.25,0,0)));
        assertNotNull(read(null));
        for(int i:new int[]{0,5,8,15}) {
            water(start,i);
            assertNull(read(null));
        }
        step(Direction.EAST,4,true);
        assertNull(read(new Vec3(-.25,0,0)));
        step(Direction.EAST,2,false);
        for(int i=2;i<=4;i++) blocks.remove(start.east(i).above());
        assertNull(read(null));
    }

    @Test void obstructionDrainageOrUnloadingCancelsTheSecondCheck() {
        for(var pos:List.of(start.above(2),start.east(),start.east(2),start.east(2).above(2),
                start.east(3).above(),start.east(4).above())) {
            step(Direction.EAST,2,false);
            assertNotNull(read(null));
            blocks.put(pos,Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
            assertNull(read(null));
        }
        step(Direction.EAST,2,false);
        blocks.remove(start.east(3).above());
        assertNull(read(null));
        step(Direction.EAST,2,false);
        missing=1;
        assertNull(read(null));
        assertNull(read(new Vec3(-.25,0,0)));
        missing=0;
        assertNull(read(null));
        assertEquals(0,reads);
    }

    @Test void negativeFacingApproachStopsBeforeTheFirstUnloadedColumn() {
        start=new BlockPos(1,62,7);
        step(Direction.WEST,2,false);
        missing=-1;
        assertNull(read(new Vec3(.25,0,0)));
        assertNull(read(null));
        missing=99;
        assertNotNull(read(null));
    }

    @Test void riseFromDepthStaysInColumnAndCannotLaunchFromTheBank() {
        step(Direction.WEST,2,true);
        var river=new Vec3(.25,0,0);
        for(int i=1;i<=3;i++) water(start.below(i),0);
        var plan=TroutStep.find(channel,start.below(3),river);
        assertEquals(read(river),plan);
        assertTrue(plan.overChannel(start.below(2)));
        assertFalse(plan.overChannel(start.south()));
        assertFalse(plan.overChannel(start.above()));
        var feet=Vec3.atBottomCenterOf(start.below(3));
        assertNull(plan.impulse(feet,0));
        for(int i=0;i<40;i++) feet=feet.add(plan.approach(feet));
        assertNotNull(plan.impulse(feet,0));
        assertNull(plan.impulse(feet.add(.28,0,0),0));
    }

    @Test void onlyTheLiveArcSurvivesAirAndItEndsAtCollisionReentryOrTimeout() {
        long end=100+BrookTrout.LEAP_TICKS;
        assertTrue(TroutStep.inFlight(100,end,true,false));
        assertFalse(TroutStep.inFlight(101,end,true,false));
        assertTrue(TroutStep.inFlight(106,end,false,false));
        assertFalse(TroutStep.inFlight(106,end,true,false));
        assertFalse(TroutStep.inFlight(106,end,false,true));
        assertFalse(TroutStep.inFlight(end,end,false,false));
    }
}
