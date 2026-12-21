package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HatchetfishDepthTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    static final BlockPos TOP=new BlockPos(7,64,7),HERE=TOP.below(12);
    final Map<BlockPos,BlockState> blocks=new HashMap<>();
    int missing=Integer.MAX_VALUE,reads;
    private BlockState state(BlockPos p) {
        assertNotEquals(missing,p.getX()>>4,"read across an unloaded seam");
        reads++;
        var block=p.getY()>=64?Blocks.AIR:p.getY()<49?Blocks.SAND:Blocks.WATER;
        return blocks.getOrDefault(p,block.defaultBlockState());
    }
    final LevelAccessor sea=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->state((BlockPos)args[0]);
                case "getFluidState"->state((BlockPos)args[0]).getFluidState();
                case "canSeeSky"->((BlockPos)args[0]).getY()>=64;
                case "getBrightness"->args[0]==LightLayer.SKY?15:0;
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    static AABB body(Vec3 p) {
        return new AABB(p.add(-.19,0,-.19),p.add(.19,.35,.19));
    }
    private HatchetfishDepth band(long clock) {
        return new HatchetfishDepth(0,HatchetfishDepth.target(sea,HERE,TOP,clock));
    }

    @Test void deepOceanHasBothHabitatRoutes() {
        String id="marine_hatchetfish";
        assertTrue(VanillaHabitats.accepts(id,"deep_ocean"));
        assertTrue(VanillaHabitats.accepts(id,"deep_cold_ocean"));
        assertFalse(VanillaHabitats.accepts(id,"river"));
        var row=MoreFaunaRows.ROWS.stream().filter(s->id.equals(s.id)).findFirst().orElseThrow();
        assertFalse(row.landSide());
        assertEquals(4,row.groupMin);
        assertEquals(6,row.groupMax);
    }

    @Test void duskDawnAndDayBoundaryAreContinuous() {
        assertEquals(52.5,band(6000).target());
        assertEquals(56,band(12300).target());
        assertEquals(59.5,band(18000).target());
        assertEquals(56,band(23700).target());
        assertEquals(band(0).target(),band(23999).target(),.012);
        assertEquals(band(0).target(),band(12000).target());
    }

    @Test void airRoofFlowingSurfaceAndShortColumns() {
        assertTrue(Double.isFinite(band(18000).target()));
        for(var b:new BlockState[]{Blocks.STONE.defaultBlockState(),Blocks.ICE.defaultBlockState(),
                Blocks.GLASS.defaultBlockState()}) {
            blocks.put(TOP,b);
            assertTrue(Double.isNaN(band(18000).target()));
        }
        blocks.clear();
        blocks.put(TOP.below(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,3));
        assertTrue(Double.isNaN(band(18000).target()));
        blocks.clear();
        blocks.put(TOP.below(15),Blocks.GRAVEL.defaultBlockState());
        assertTrue(Double.isNaN(band(18000).target()));
        assertTrue(Double.isNaN(HatchetfishDepth.target(sea,TOP.below(5),TOP,18000)));
    }

    @Test void alarmDamageAndDarknessYieldBeforeAnyRead() {
        var night=band(18000);
        var box=body(Vec3.atCenterOf(HERE));
        reads=0;
        for(int alarm:new int[]{50,25,1})
            assertTrue(Double.isNaN(night.steer(sea,box,Vec3.ZERO,-.035,alarm,0)));
        assertTrue(Double.isNaN(night.steer(sea,box,Vec3.ZERO,0,0,1)));
        assertTrue(Double.isNaN(HatchetfishDepth.DARK.steer(sea,box,Vec3.ZERO,0,0,0)));
        assertEquals(0,reads);
        assertTrue(night.steer(sea,box,Vec3.ZERO,0,0,0)>0);
    }

    @Test void thePitchedTailNeedsHeadroomEvenWhenTheHitboxFits() {
        var night=band(18000);
        var box=body(new Vec3(7.5,52.46,7.5));
        assertTrue(box.maxY<53);
        blocks.put(HERE.above(),Blocks.STONE.defaultBlockState());
        assertTrue(Double.isNaN(night.steer(sea,box,Vec3.ZERO,0,0,0)));
    }

    @Test void bothEdgesOfTheNextStrokeMustBeClear() {
        var night=band(18000);
        var box=body(new Vec3(7.45,52.5,7.5));
        var drift=new Vec3(.12,.02,0);
        assertTrue(night.steer(sea,box,drift,0,0,0)>0);
        for(var b:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.ICE.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2)}) {
            blocks.put(HERE.east().above(),b);
            assertTrue(Double.isNaN(night.steer(sea,box,drift,0,0,0)));
        }
        blocks.clear();
        blocks.put(HERE.west(),Blocks.TUBE_CORAL_BLOCK.defaultBlockState());
        assertTrue(Double.isNaN(night.steer(sea,box,drift,0,0,0)));
    }

    @Test void missingColumnAndAdjacentChunkNeverRead() {
        var night=band(18000);
        reads=0;
        missing=1;
        var edge=body(new Vec3(15.4,52.5,7.5));
        assertTrue(Double.isNaN(night.steer(sea,edge,new Vec3(.13,0,0),0,0,0)));
        missing=0;
        assertTrue(Double.isNaN(band(18000).target()));
        assertEquals(0,reads);
    }

    @Test void leaderAndFollowerClimbAndReturnWithPelagicInertia() {
        Vec3 lead=Vec3.atCenterOf(HERE),wing=lead.add(.53,.4,-1.6);
        Vec3 v=Vec3.ZERO,w=Vec3.ZERO;
        for(int start:new int[]{12000,23400}) {
            for(int i=0;i<680;i++) {
                var band=band((start+i/10*10)%24000);
                double up=band.steer(sea,body(lead),v,.009*Math.sin(i*.09),0,0);
                double follow=band.steer(sea,body(wing),w,Math.clamp((lead.y-wing.y)*.11,-.068,.068),0,0);
                assertTrue(Math.abs(up)<=.03&&Math.abs(follow)<=.03);
                // PelagicFish.swim and travelInWater in a straight, open lane.
                v=v.lerp(new Vec3(0,up,.059),.32);
                w=w.lerp(new Vec3(0,follow,.059),.32);
                lead=lead.add(v);
                wing=wing.add(w);
                v=v.scale(.96);
                w=w.scale(.96);
                assertTrue(Math.abs(lead.y-wing.y)<.5);
                assertTrue(lead.y>52&&lead.y<60);
            }
            double expected=start==12000?59.5:52.5;
            assertEquals(expected,lead.y,.09);
            assertEquals(expected,wing.y,.09);
        }
    }
}
