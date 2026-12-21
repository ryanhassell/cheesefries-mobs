package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;
import static org.junit.jupiter.api.Assertions.*;

class SealLandingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos feet=new BlockPos(15,63,5);
    private final BlockPos pad=feet.below();
    private final BlockPos water=pad.east();
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private final Spots.Claims claims=new Spots.Claims();
    private int missing=99,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    reads++;
                    yield map.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void put(BlockPos pos,Block block) {map.put(pos,block.defaultBlockState());}

    private boolean landing() {
        return new SealLanding(sea,feet).available(feet);
    }

    private BlockPos find(UUID id,long now) {
        var shore=new SealLanding(sea,water);
        return SealHaulOutGoal.find(new Spots.LevelEnv(sea),shore::available,claims,id,water,4,RandomSource.create(17),now);
    }

    @Test void floeAtRealWaterlineIsVisibleToTheExistingFinder() {
        assertTrue(VanillaHabitats.accepts("grey_seal","cold_ocean"));
        put(pad,Blocks.ICE);
        put(water,Blocks.WATER);
        for(var dir:Direction.Plane.HORIZONTAL)assertTrue(sea.getBlockState(feet.relative(dir)).getFluidState().isEmpty());
        assertEquals(feet,find(new UUID(17,2),0));
        assertNull(find(new UUID(17,3),0));
    }

    @Test void waterlineSupportsIceRockAndSand() {
        put(water,Blocks.WATER);
        for(var floor:new Block[]{Blocks.ICE,Blocks.BLUE_ICE,Blocks.PACKED_ICE,Blocks.FROSTED_ICE,
                Blocks.GRAVEL,Blocks.STONE,Blocks.SAND}) {
            put(pad,floor);
            reads=0;
            assertTrue(landing());
            assertTrue(reads<=10);
        }
    }

    @Test void lowBankWithWaterAtFeetStillWorks() {
        put(pad,Blocks.GRAVEL);
        put(feet.east(),Blocks.WATER);
        assertTrue(landing());
        put(feet.east().above(),Blocks.STONE);
        assertFalse(landing());
    }

    @Test void lavaAtEitherHeightIsNotASea() {
        put(pad,Blocks.SAND);
        put(water,Blocks.LAVA);
        assertFalse(landing());
        put(water.above(),Blocks.LAVA);
        assertFalse(landing());
    }

    @Test void noClimbThroughAnIceLidOrWaterloggedObstacle() {
        put(pad,Blocks.STONE);
        put(water,Blocks.WATER);
        put(water.above(),Blocks.ICE);
        assertFalse(landing());
        put(water.above(),Blocks.AIR);
        map.put(water,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        assertFalse(landing());
        put(water,Blocks.BUBBLE_COLUMN);
        assertFalse(landing());
    }

    @Test void noRestOnAnOverhangOrUnsafeBlock() {
        put(water,Blocks.WATER);
        for(var floor:new Block[]{Blocks.AIR,Blocks.MAGMA_BLOCK,Blocks.OAK_SLAB,Blocks.POWDER_SNOW,Blocks.WATER}) {
            put(pad,floor);
            assertFalse(landing());
        }
        put(pad,Blocks.STONE);
        put(feet,Blocks.COBBLESTONE);
        assertFalse(landing());
    }

    @Test void thawOrRefreezeInvalidatesTheSameClaimedSite() {
        put(pad,Blocks.ICE);
        put(water,Blocks.WATER);
        assertTrue(landing());
        put(pad,Blocks.WATER);
        assertFalse(landing());
        put(pad,Blocks.ICE);
        put(water,Blocks.ICE);
        assertFalse(landing());
    }

    @Test void unloadedColumnsAreSkippedWithoutHidingAnotherOpening() {
        put(pad,Blocks.ICE);
        put(water,Blocks.WATER);
        missing=1;
        assertFalse(landing());
        put(pad.west(),Blocks.WATER);
        assertTrue(landing());
        missing=0;
        reads=0;
        assertFalse(landing());
        assertEquals(0,reads);
    }

    @Test void adultAndPupHaveDryTargetsWithinTheirOwnCell() {
        var random=RandomSource.create(5);
        for(double size:new double[]{GreySeal.PUP_WIDE,GreySeal.WIDE*GreySeal.COW_SCALE,GreySeal.WIDE*GreySeal.BULL_SCALE}) {
            for(int i=0;i<40;i++) {
                var point=SealLanding.point(feet,size,random);
                assertTrue(Math.abs(point.x-feet.getX()-.5)+size/2<=.5);
                assertTrue(Math.abs(point.z-feet.getZ()-.5)+size/2<=.5);
                assertTrue(SealLanding.settled(feet,point,true,false));
            }
        }
    }

    @Test void pathArrivalAloneCannotPutASwimmingSealToSleep() {
        var point=SealLanding.point(feet,GreySeal.WIDE,RandomSource.create(55));
        var below=point.add(0,-1,0);
        assertTrue(Spots.arrived(below,point,Spots.ARRIVED));
        assertFalse(SealLanding.settled(feet,below,true,false));
        assertFalse(SealLanding.settled(feet,point,false,false));
        assertFalse(SealLanding.settled(feet,point,true,true));
        assertFalse(SealLanding.settled(feet,point.add(1,0,0),true,false));
        assertTrue(SealLanding.settled(feet,point,true,false));
    }

    @Test void spacedColonyStillPrefersAnUnoccupiedFloe() {
        for(int i=0;i<=3;i++) {
            put(pad.south(i),Blocks.PACKED_ICE);
            put(water.south(i),Blocks.WATER);
        }
        assertTrue(claims.claim(feet,SealHaulOutGoal.CLAIM,new UUID(1,2),1,0));
        var other=find(new UUID(1,3),1);
        assertNotNull(other);
        assertTrue(SealHaulOutGoal.colonyNear(other,feet));
    }

    @Test void onlyAnUnexpiredOwnerCanKeepAUsableLanding() {
        put(pad,Blocks.ICE);
        put(water,Blocks.WATER);
        var owner=new UUID(17,4);
        assertEquals(feet,find(owner,0));
        var shore=new SealLanding(sea,feet);
        assertFalse(shore.renew(feet,claims,new UUID(17,5),1));
        for(int t=20;t<=GreySeal.LIE_MAX;t+=20)assertTrue(shore.renew(feet,claims,owner,t));
        assertFalse(shore.renew(feet,claims,owner,GreySeal.LIE_MAX+Spots.CLAIM_TTL+1));
        assertEquals(feet,find(owner,3000));
        put(pad,Blocks.WATER);
        assertFalse(new SealLanding(sea,feet).renew(feet,claims,owner,3020));
    }

    @Test void haulAndSleepUseGameTicksEvenForOddEntityIds() {
        var goal=new SealHaulOutGoal(null,1,16,GreySeal.LIE_MIN,GreySeal.LIE_MAX,()->true);
        assertTrue(goal.requiresUpdateEveryTick());
    }

    @Test void onlyOpenWaterWithinOneStepCounts() {
        put(pad,Blocks.STONE);
        put(water.below(),Blocks.WATER);
        assertFalse(landing());
        put(water.east(),Blocks.WATER);
        assertFalse(landing());
        put(water,Blocks.WATER);
        assertTrue(landing());
    }
}
