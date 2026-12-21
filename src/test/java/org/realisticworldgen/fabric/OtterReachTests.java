package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;
import static org.junit.jupiter.api.Assertions.*;

public class OtterReachTests {
    @BeforeAll public static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(1.5,6.45,8.5);
    private int missing=Integer.MAX_VALUE;
    private BlockPos obstruction;
    private boolean vanilla;
    private double speed=.06;
    private final BiFunction<LevelReader,BlockPos,Vec3> flow=(level,pos)->{
        assertNotEquals(missing,pos.getX()>>4,"sample in unloaded chunk");
        return vanilla?null:new Vec3(speed,0,0);
    };
    private BlockState state(BlockPos p) {
        assertNotEquals(missing,p.getX()>>4,"read in unloaded chunk");
        if(p.equals(obstruction)) return Blocks.STONE.defaultBlockState();
        if(p.getY()>6) return Blocks.AIR.defaultBlockState();
        if(p.getY()<6||p.getZ()!=8) return Blocks.GRASS_BLOCK.defaultBlockState();
        if(!vanilla||p.getX()<=0) return Blocks.WATER.defaultBlockState();
        if(p.getX()>7) return Blocks.AIR.defaultBlockState();
        return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,p.getX());
    }
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->state((BlockPos)args[0]);
                case "getFluidState"->state((BlockPos)args[0]).getFluidState();
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void adultLeisureOnly() {
        assertTrue(RideCurrentGoal.willing(.7F,.02F,false,false,true,4000));
        assertTrue(RideCurrentGoal.willing(.7F,.8F,false,false,true,4000));
        assertFalse(RideCurrentGoal.willing(.6F,.02F,false,false,true,4000));
        assertFalse(RideCurrentGoal.willing(.7F,.22F,false,false,true,4000));
        assertFalse(RideCurrentGoal.willing(.7F,.02F,true,false,true,4000));
        assertFalse(RideCurrentGoal.willing(.7F,.02F,false,true,true,4000));
        assertFalse(RideCurrentGoal.willing(.7F,.02F,false,false,false,4000));
        assertFalse(RideCurrentGoal.willing(.7F,.02F,false,false,true,2479));
        assertEquals(1200,RideCurrentGoal.COOLDOWN);
    }

    @Test void softCurrentAndRoomToBreatheAndLand() {
        var pos=BlockPos.containing(START);
        assertEquals(pos.north().above(),OtterReach.shore(level,pos));
        assertNotNull(OtterReach.plan(level,START,.4,12,flow));
        assertNull(OtterReach.plan(level,START.add(0,0,.2),.4,12,flow),"bank clips body");
        for(double s:new double[]{0,.03,.085,.19,Double.NaN}) {
            speed=s;
            assertNull(OtterReach.plan(level,START,.4,12,flow));
        }
        speed=.06;
        obstruction=pos.east(15).above();
        assertNull(OtterReach.plan(level,START,.4,12,flow),"need 16 even for a short ride");
        obstruction=null;
        missing=1;
        assertNull(OtterReach.plan(level,START,.4,12,flow));
    }

    @Test void changingWaterEndsTheRideBeforeImpact() {
        var run=OtterReach.plan(level,START,.4,12,flow);
        var p=new Vec3(2.45,6.6,8.5);
        assertNotNull(run.next(level,p,.4,flow));
        obstruction=new BlockPos(3,6,8);
        assertNull(run.next(level,p,.4,flow));
        obstruction=obstruction.above();
        assertNull(run.next(level,p,.4,flow));
        obstruction=null;
        for(double s:new double[]{-.06,0,.11}) {
            speed=s;
            assertNull(run.next(level,p,.4,flow));
        }
        missing=1;
        assertNull(run.next(level,new Vec3(15.45,6.5,8.5),.4,(l,x)->new Vec3(.06,0,0)));
    }

    @Test void wildlifeRequiresActualMovingWater() {
        assertNull(OtterReach.current(level,BlockPos.containing(START)));
        vanilla=true;
        assertTrue(OtterReach.current(level,BlockPos.containing(START)).x>0);
        var first=BlockPos.containing(START);
        assertEquals(first,OtterReach.entry(level,first.north().above(),.4));
        assertNull(OtterReach.entry(level,first.north(2).above(),.4));
        assertNull(OtterReach.plan(level,START.add(4,0,0),.4,12,flow),"tail too shallow");
        missing=0;
        assertNull(OtterReach.current(level,BlockPos.containing(START)));
    }

    /** Step the production water and surface laws on real fluid states, without a world or entity. */
    public static List<Vec3> track(boolean vanilla,double speed) {
        setup();
        var river=new OtterReachTests();
        river.vanilla=vanilla;
        river.speed=speed;
        var run=OtterReach.plan(river.level,START,.4,12,river.flow);
        assertNotNull(run);
        var track=new ArrayList<Vec3>();
        var p=START;
        double dy=0;
        for(int t=0;t<550&&p.subtract(START).dot(run.direction())<run.distance();t++) {
            var v=run.next(river.level,p,.4,river.flow);
            assertNotNull(v,"stopped after "+t+" ticks");
            p=p.add(v.x,dy,v.z);
            track.add(p);
            var at=BlockPos.containing(p);
            var water=river.level.getFluidState(at);
            double top=at.getY()+water.getHeight(river.level,at);
            assertTrue(p.y>=6&&p.y<top);
            dy=RiverOtter.holdVelocity(dy*SwimControl.DRAG,p.y,RiverOtter.holdTarget(top,.42));
        }
        assertTrue(p.x-START.x>=run.distance());
        assertTrue(track.size()>=25);
        return track;
    }
}
