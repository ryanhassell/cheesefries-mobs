package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BasiliskRunTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(-.5,64,.5),DANGER=START.add(-3,0,0);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int far=13,drop,missing=Integer.MAX_VALUE;
    private BlockState state(BlockPos p) {
        assertNotEquals(missing,p.getX()>>4,"read across unloaded seam");
        if(blocks.containsKey(p))return blocks.get(p);
        int top=p.getX()<=0?64:64-drop;
        if(p.getY()>=top)return Blocks.AIR.defaultBlockState();
        if(p.getX()>0&&p.getX()<far&&p.getY()>=top-2)return Blocks.WATER.defaultBlockState();
        return Blocks.GRASS_BLOCK.defaultBlockState();
    }
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->state((BlockPos)args[0]);
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB body(Vec3 p) {
        return new AABB(p.add(-.18,0,-.18),p.add(.18,.45,.18));
    }
    private BasiliskRun choose() {return BasiliskRun.find(level,START,DANGER);}

    @Test void registeredVanillaMarginsExcludeFrozenOceanAndDryBiomes() {
        String id="common_basilisk";
        for(String b:new String[]{"river","swamp","mangrove_swamp","jungle"})
            assertTrue(VanillaHabitats.accepts(id,b),b);
        for(String b:new String[]{"frozen_river","ocean","desert","plains","snowy_taiga"})
            assertFalse(VanillaHabitats.accepts(id,b),b);
    }

    @Test void twelveBlockPondAndLowerWaterlineReachTheFarBank() {
        for(drop=0;drop<=1;drop++) {
            var run=choose();
            assertNotNull(run);
            assertEquals(64-drop,run.surface());
            assertEquals(new BlockPos(13,63-drop,0),run.landing());
            assertTrue(cross(run)>=19);
        }
    }

    private int cross(BasiliskRun run) {
        Vec3 p=START;
        int wet=0,launch=0;
        for(int age=1;age<=BasiliskRun.TICKS;age++) {
            assertTrue(run.clear(level,p,body(p),wet>0,launch>0),"stopped at "+p);
            boolean water=run.wet(level,p);
            if(water&&wet>0&&launch==0&&run.pushOff(p))launch=age;
            if(water&&p.y<=run.surface()+.18)wet++;
            double lift=age==1?.14:water?Math.clamp(run.surface()-.06-p.y,-.27,.16):-.09;
            if(launch>0)lift=age==launch?.34:age-launch==1?.19:-.15;
            p=p.add(run.way().scale(BasiliskRun.SPEED)).add(0,lift,0);
            if(p.x<.82)p=new Vec3(p.x,Math.max(64,p.y),p.z);
            if(p.x>=far) {
                assertTrue(launch>0);
                assertTrue(p.y>=run.surface()-.01);
                return wet;
            }
        }
        fail("missed the far bank");
        return 0;
    }

    @Test void sidestepALogFarBeyondTheFormerTwoWetSamples() {
        far=10;
        blocks.put(new BlockPos(7,64,0),Blocks.OAK_LOG.defaultBlockState());
        // The original direction passed both probes.
        assertTrue(state(new BlockPos(1,63,0)).is(Blocks.WATER));
        assertTrue(state(new BlockPos(2,63,0)).is(Blocks.WATER));
        var run=choose();
        assertNotNull(run);
        assertTrue(Math.abs(run.way().z)>.4&&run.way().x>0);
        assertNotNull(run.landing());
        assertTrue(cross(run)>12);
    }

    @Test void preferASideBankToSwimmingOutButKeepAnOpenRiverFallback() {
        far=40;
        var open=choose();
        assertNotNull(open);
        assertNull(open.landing());
        assertEquals(1,open.way().x,.001);
        for(int z=-9;z<=-3;z++)for(int x=6;x<13;x++)
            blocks.put(new BlockPos(x,63,z),Blocks.SAND.defaultBlockState());
        var side=choose();
        assertNotNull(side);
        assertNotNull(side.landing());
        assertTrue(side.way().z<0);
        assertTrue(side.way().dot(START.subtract(DANGER))>0);
    }

    @Test void noDashOverWaterloggedStoneLidsOrThroughBlockedBanks() {
        for(var obstacle:new BlockState[]{Blocks.LILY_PAD.defaultBlockState(),Blocks.OAK_LOG.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true)}) {
            blocks.clear();
            for(int z=-11;z<=11;z++)blocks.put(new BlockPos(3,obstacle.is(Blocks.STONE_SLAB)?63:64,z),obstacle);
            assertNull(choose());
        }
        blocks.clear();
        far=2;
        assertNull(choose());
        far=1;
        assertNull(choose());
    }

    @Test void lateHazardsAndUnloadedEdgesCancelBeforeTheNextStep() {
        var run=choose();
        Vec3 p=new Vec3(5.55,63.94,.5);
        assertTrue(run.clear(level,p,body(p),true,false));
        blocks.put(run.landing().above(),Blocks.OAK_LOG.defaultBlockState());
        assertFalse(run.clear(level,p,body(p),true,false));
        blocks.clear();
        blocks.put(new BlockPos(6,64,0),Blocks.LILY_PAD.defaultBlockState());
        assertFalse(run.clear(level,p,body(p),true,false));
        blocks.clear();
        blocks.put(new BlockPos(6,63,0),Blocks.STONE.defaultBlockState());
        assertFalse(run.clear(level,p,body(p),true,false));
        blocks.clear();
        missing=0;
        assertFalse(run.clear(level,p,body(p),true,false));
        assertNull(choose());
        missing=-1;
        assertNull(choose());
    }

    @Test void shoulderClearanceMattersEvenWhenTheCentreStaysInLoadedWater() {
        far=40;
        var run=choose();
        assertNull(run.landing());
        Vec3 edge=new Vec3(15.5,63.94,.5);
        missing=1;
        assertTrue(run.wet(level,edge));
        assertTrue(run.wet(level,edge.add(run.way().scale(BasiliskRun.SPEED))));
        assertFalse(run.clear(level,edge,body(edge),true,false));
        missing=Integer.MAX_VALUE;
        assertTrue(run.clear(level,edge,body(edge),true,false));
        assertFalse(run.clear(level,edge.add(0,-1,0),body(edge.add(0,-1,0)),true,false));
    }
}
