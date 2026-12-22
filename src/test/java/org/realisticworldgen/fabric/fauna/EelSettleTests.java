package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EelSettleTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos at=new BlockPos(15,60,-1);
    private final Vec3 feet=Vec3.atBottomCenterOf(at).add(0,.05,0);
    private final Vec3 south=new Vec3(0,0,.04);
    private final HashMap<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=99,reads,samples;
    private final LevelReader channel=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState","getFluidState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    assertTrue(Math.abs(pos.getX()-at.getX())<=1&&Math.abs(pos.getZ()-at.getZ())<=1);
                    reads++;
                    var state=blocks.getOrDefault(pos,Blocks.STONE.defaultBlockState());
                    yield m.getName().equals("getBlockState")?state:state.getFluidState();
                }
                default->throw new AssertionError(m);
            });

    private void water(BlockPos pos,int n) {
        blocks.put(pos.immutable(),Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,n));
    }

    @Test void rainIsSampledAboveTheWaterAndBelowAnyRoof() {
        water(at,0);
        blocks.put(at.above(),Blocks.AIR.defaultBlockState());
        var blocking=Heightmap.Types.MOTION_BLOCKING.isOpaque();
        assertTrue(blocking.test(blocks.get(at)));
        assertFalse(blocking.test(blocks.get(at.above())));
        assertEquals(at,EelRules.rainySurface(channel,at,at.above()::equals));
        assertNull(EelRules.rainySurface(channel,at,pos->false));
        blocks.put(at.above(),Blocks.GLASS.defaultBlockState());
        assertTrue(blocks.get(at.above()).isCollisionShapeFullBlock(channel,at.above()));
        assertNull(EelRules.rainySurface(channel,at,pos->pos.getY()>=at.getY()+2));
    }

    @Test void sealedSwimmingStartCannotUseDefaultHeightAsAShortcut() {
        var surface=new EelRules.Surface() {
            public EelRules.Kind kind(int x,int z) {
                return x==1&&z==0?EelRules.Kind.WATER:EelRules.Kind.BLOCKED;
            }
            public int level(int x,int z) {return 0;}
        };
        assertNull(EelRules.plan(surface,0,0,false));
    }

    private void channel(Direction flow) {
        blocks.clear();
        blocks.put(at.below(),Blocks.GRAVEL.defaultBlockState());
        for(var p:BlockPos.betweenClosed(at.offset(-1,0,-1),at.offset(1,0,1)))
            water(p,flow==null?0:2+flow.getStepX()*(p.getX()-at.getX())+flow.getStepZ()*(p.getZ()-at.getZ()));
        reads=samples=0;
    }

    private EelSettle start(Vec3 modeled,float yaw) {
        return EelSettle.begin(channel,feet,yaw,100,(world,pos)->{
            assertSame(channel,world);assertEquals(at,pos);samples++;return modeled;
        });
    }

    @Test void naturalAndVanillaCurrentsAgreeOnAllFourBearings() {
        for(var d:Direction.Plane.HORIZONTAL) {
            channel(d);
            var wild=start(null,d.toYRot());
            assertNotNull(wild);
            assertEquals(1,samples);
            assertTrue(reads<=21);
            assertEquals(0,Mth.wrapDegrees(wild.yaw(20)-d.getOpposite().toYRot()),.01);
            channel(null);
            var river=start(new Vec3(d.getStepX()*.02,0,d.getStepZ()*.02),d.toYRot());
            assertNotNull(river);
            assertEquals(wild.yaw(20),river.yaw(20),.01);
        }
    }

    @Test void theRiverHasPriorityIncludingSlackWater() {
        channel(Direction.EAST);
        assertNull(start(Vec3.ZERO,0));
        assertNull(start(new Vec3(0,0,.009),0));
        assertNull(start(new Vec3(Double.NaN,0,1),0));
        var turn=start(south,0);
        assertEquals(180,Math.abs(turn.arc()),.01);
        assertNull(start(south,179));
    }

    @Test void slackFallsThinSheetsAndHardBedsStayAsTheyWere() {
        channel(null);
        assertNull(start(null,0));
        for(int n:new int[]{7,8,10,15}) {
            water(at,n);
            assertNull(start(null,0));
        }
        channel(Direction.NORTH);
        blocks.put(at.below(),Blocks.STONE.defaultBlockState());
        assertNull(start(south,0));
        assertEquals(0,samples);
        blocks.put(at.below(),Blocks.SAND.defaultBlockState());
        assertNotNull(start(south,0));
    }

    @Test void everyCornerOfTheTailSweepMustBeWet() {
        for(var p:BlockPos.betweenClosed(at.offset(-1,0,-1),at.offset(1,0,1))) {
            channel(null);
            blocks.put(p.immutable(),Blocks.OAK_LOG.defaultBlockState());
            assertNull(start(south,0));
            blocks.put(p.immutable(),Blocks.AIR.defaultBlockState());
            assertNull(start(south,0));
        }
    }

    @Test void neverReadBeyondLoadedWater() {
        channel(Direction.SOUTH);
        missing=0;
        assertNull(start(null,0));
        assertEquals(0,reads);
        assertEquals(0,samples);
        missing=1;
        assertNull(start(null,0));
        assertEquals(2,reads);
        assertNull(start(south,0));
        assertEquals(4,reads);
    }

    @Test void uninterruptedTurnSamplesTheRiverOnceThenStopsAtHalfBurial() {
        channel(null);
        var turn=start(south,0);
        int buried=1;
        for(int i=1;i<EelSettle.TURN;i++) {
            buried=Eel.buryStep(buried,true);
            assertTrue(turn.valid(channel,feet,100+i,buried));
        }
        assertEquals(1,samples);
        assertTrue(reads<=60);
        assertEquals(EelRules.BURY_TICKS/2,buried);
        assertFalse(turn.valid(null,feet,120,21));
        assertEquals(turn.yaw(20),turn.yaw(40));
    }

    @Test void onlyTheFirstTickOfAFreshBurialCanRequestACurrent() {
        assertTrue(EelSettle.due(1,100,0));
        long retry=100+EelSettle.RETRY;
        for(int dt=1;dt<EelSettle.RETRY;dt++)assertFalse(EelSettle.due(1,100+dt,retry));
        assertTrue(EelSettle.due(1,retry,retry));
        for(int i=2;i<=EelRules.BURY_TICKS;i++)assertFalse(EelSettle.due(i,retry+200,retry));
        assertFalse(EelSettle.due(0,retry+100,retry));
    }

    @Test void hardeningTheBedEndsTheTurnEvenUnderARoof() {
        channel(null);
        var turn=start(south,0);
        assertNotNull(turn);
        blocks.put(at.above(),Blocks.OAK_LOG.defaultBlockState());
        blocks.put(at.below(),Blocks.STONE.defaultBlockState());
        assertFalse(turn.valid(channel,feet,105,6));
    }

    @Test void aDisturbedBedCannotResumeAnOldTurn() {
        channel(null);
        var turn=start(south,0);
        assertFalse(turn.valid(null,feet,105,Eel.buryStep(5,false)));
        assertFalse(turn.valid(null,feet.add(1,0,0),105,6));
        assertFalse(turn.valid(null,feet.add(0,.75,0),105,6));
        assertFalse(turn.valid(null,feet,99,0));
        blocks.put(at.west(),Blocks.ICE.defaultBlockState());
        assertFalse(turn.valid(channel,feet,105,6));
        blocks.put(at,Blocks.AIR.defaultBlockState());
        assertFalse(turn.valid(channel,feet,107,8));
    }
}
