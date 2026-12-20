package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CuttlefishStrikeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=Integer.MIN_VALUE,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded block read");
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });
    private final Vec3 east=new Vec3(1,0,0),at=new Vec3(8.6,16.5,5.5);
    private static AABB fish(Vec3 centre) {return AABB.ofSize(centre,.4,.25,.4);}
    private final AABB prey=fish(at.add(.98,0,0));

    @Test void leadsMovingFishThenClosesDirectly() {
        var target=at.add(3,0,0);
        var drift=new Vec3(0,.05,.06);
        assertEquals(target.add(0,0,1),CuttlefishStrike.stalk(at,target,drift));
        assertEquals(target,CuttlefishStrike.stalk(at,target,Vec3.ZERO));
        assertEquals(prey.getCenter(),CuttlefishStrike.stalk(at,prey.getCenter(),drift));
    }

    @Test void oneThirdTickContactThenThreeFramesWithNoFishOrReads() {
        for(int i=0;i<8;i++) {
            var h=Vec3.directionFromRotation(0,i*45);
            var target=fish(at.add(h.scale(.99)).add(0,.07,0));
            var cast=CuttlefishStrike.launch(sea,at,h,target);
            assertNotNull(cast);
            var here=at;
            int before=0;
            for(int t=0;t<=6;t++) {
                var frame=cast.advance(sea,here,t<=3?target:null);
                assertNotNull(frame);
                assertEquals(t==3,frame.snap());
                assertEquals(t==3,frame.contact());
                assertEquals(t>=3,cast.recovering());
                assertEquals(t==6,cast.done());
                assertTrue(frame.motion().length()<.15);
                here=here.add(frame.motion());
                if(t==3)before=reads;
                if(t>3)assertEquals(before,reads);
            }
            assertEquals(.30,here.subtract(at).horizontalDistance(),.001);
            assertNull(cast.advance(sea,here,target),"repeat catch");
        }
    }

    @Test void lockedAimDoesNotReachBehindAroundOrAbove() {
        for(var escaped:new AABB[]{prey.move(-1.8,0,0),prey.move(.28,0,0),
                prey.move(0,0,.45),prey.move(0,.35,0)}) {
            var cast=CuttlefishStrike.launch(sea,at,east,prey);
            var here=at;
            for(int t=0;t<3;t++)here=here.add(cast.advance(sea,here,prey).motion());
            var frame=cast.advance(sea,here,escaped);
            assertTrue(frame.snap());
            assertFalse(frame.contact());
            assertNotNull(cast.advance(sea,here,null));
        }
        assertNull(CuttlefishStrike.launch(sea,at,east.reverse(),prey));
        assertNull(CuttlefishStrike.launch(sea,at,east,prey.move(.1,0,0)));
        assertNull(CuttlefishStrike.launch(sea,at,east,prey.move(0,.3,0)));
    }

    @Test void coralAirAndDisappearingPreyInterruptTheCast() {
        for(var obstacle:new Block[]{Blocks.TUBE_CORAL_BLOCK,Blocks.AIR}) {
            blocks.clear();
            var cast=CuttlefishStrike.launch(sea,at,east,prey);
            assertNotNull(cast);
            var here=at.add(cast.advance(sea,at,prey).motion());
            blocks.put(new BlockPos(9,16,5),obstacle);
            assertNull(cast.advance(sea,here,prey));
            assertNull(CuttlefishStrike.launch(sea,at,east,prey));
        }
        blocks.clear();
        blocks.put(new BlockPos(9,16,5),Blocks.SEAGRASS);
        assertNull(CuttlefishStrike.launch(sea,at,east,prey).advance(sea,at,null));
    }

    @Test void burstFollowsClearWaterForFourBlocksAndStopsAtAClosedBank() {
        var straight=CuttlefishStrike.escape(sea,at,prey,Vec3.ZERO);
        double coast=0;
        for(double speed=straight.x;speed>1e-7;speed*=.9)coast+=speed;
        assertEquals(4,coast,.001);
        blocks.put(new BlockPos(11,16,5),Blocks.STONE);
        var dodge=CuttlefishStrike.escape(sea,at,prey,Vec3.ZERO);
        assertTrue(dodge.x>=0&&Math.abs(dodge.z)>.35);
        assertEquals(0,dodge.y);
        assertTrue(CuttlefishStrike.water(sea,prey.expandTowards(dodge.scale(10))));
        for(int x=8;x<=10;x++)for(int z=4;z<=6;z++)if(x!=9||z!=5)
            blocks.put(new BlockPos(x,16,z),Blocks.STONE);
        assertEquals(Vec3.ZERO,CuttlefishStrike.escape(sea,at,prey,Vec3.ZERO));
        blocks.clear();
        assertEquals(Vec3.ZERO,CuttlefishStrike.escape(sea,at,prey,east.scale(.35)));
    }

    @Test void onlyVisibleNearbySchoolmatesReact() {
        assertTrue(CuttlefishStrike.nearby(sea,at,prey,Vec3.ZERO));
        blocks.put(new BlockPos(10,16,5),Blocks.STONE);
        assertFalse(CuttlefishStrike.nearby(sea,at,prey.move(1.6,0,0),Vec3.ZERO));
        blocks.clear();
        int before=reads;
        assertFalse(CuttlefishStrike.nearby(sea,at,prey.move(2.1,0,0),Vec3.ZERO));
        assertEquals(before,reads);
    }

    @Test void strikeEscapeAndBedRingStayInsideLoadedWater() {
        var edge=at.add(7,0,0);
        var target=prey.move(7,0,0);
        var cast=CuttlefishStrike.launch(sea,edge,east,target);
        assertNotNull(cast);
        missing=1;
        int before=reads;
        assertNull(cast.advance(sea,edge,target));
        assertNull(CuttlefishStrike.launch(sea,edge,east,target));
        assertFalse(CuttlefishStrike.nearby(sea,edge,target,Vec3.ZERO));
        assertNull(CuttlefishRules.readBed(sea,BlockPos.containing(edge),8));
        assertEquals(before,reads);
        var point=at.add(5.7,0,0);
        var shore=prey.move(5.7,0,0);
        var turn=CuttlefishStrike.escape(sea,point,shore,Vec3.ZERO);
        assertTrue(Math.abs(turn.z)>.35);
        assertTrue(shore.maxX+turn.x*10<16);
    }
}
