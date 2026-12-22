package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Mind.Need;
import org.realisticworldgen.fabric.mob.PushTreeGoal;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Elephant.Work.*;
import static org.realisticworldgen.fabric.fauna.ElephantBark.Stage.*;

class ElephantBarkTests {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final BlockPos log=new BlockPos(16,64,4);
    private final Vec3 feet=new Vec3(14.5,64,4.5);
    private final BlockState trunk=Blocks.ACACIA_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>(Map.of(log,trunk));
    private boolean loaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class},(o,m,a)->{
                if(m.getName().equals("hasChunksAt")) return loaded||((BlockPos)a[1]).getX()<16;
                if(!loaded) throw new AssertionError("access after unload: "+m);
                if(m.getName().equals("getBlockState")||m.getName().equals("getFluidState")) {
                    var state=blocks.getOrDefault(a[0],Blocks.AIR.defaultBlockState());
                    return m.getName().equals("getBlockState")?state:state.getFluidState();
                }
                return InvocationHandler.invokeDefault(o,m,a);
            });

    private ElephantBark offer() {return ElephantBark.offer(List.of(log),trunk,feet,100);}

    @Test void nearestOfferedHorizontalLogOnly() {
        var row=PushTreeGoal.layout(log.west(),Direction.EAST,4);
        assertNull(ElephantBark.offer(List.of(),trunk,feet,100));
        assertNull(ElephantBark.offer(row,Blocks.ACACIA_LOG.defaultBlockState(),feet,100));
        assertNull(ElephantBark.offer(row,trunk,feet.add(-1.01,0,0),100));
        assertNull(ElephantBark.offer(row,trunk,feet.add(0,1,0),100));
        assertEquals(log,ElephantBark.offer(row,trunk,feet.add(-1,0,0),100).log);
        assertEquals(log.east(3),ElephantBark.offer(row,trunk,feet.add(7,0,0),100).log);
    }

    @Test void oneBiteEachAndNoDoubleCredit() {
        var pusher=offer();
        var neighbour=offer();
        int wait=PushTreeGoal.PUSH_TICKS-PushTreeGoal.FALL_AT;
        for(int t=0;t<wait;t++) assertEquals(WAIT,pusher.step(level,feet,100+t,PUSH,true,Need.NONE));
        for(int t=1;t<=ElephantBark.BITE;t++) {
            var phase=t==ElephantBark.BITE?FINISH:CHEW;
            assertEquals(phase,neighbour.step(level,feet,100+t,IDLE,true,Need.HUNGER));
            assertEquals(phase,pusher.step(level,feet,99+wait+t,IDLE,true,Need.NONE));
            if(t<ElephantBark.BITE) assertEquals(CHEW,neighbour.step(level,feet,100+t,IDLE,true,Need.HUNGER));
        }
        assertEquals(STOP,neighbour.step(level,feet,100+ElephantBark.BITE,IDLE,true,Need.NONE));
        assertEquals(Map.of(log,trunk),blocks);
    }

    @Test void actualClipAndUnloadedEdgeInterruptBeforeEating() {
        for(var block:List.of(Blocks.STONE,Blocks.WATER)) {
            var b=offer();
            assertEquals(CHEW,b.step(level,feet,101,IDLE,true,Need.NONE));
            blocks.put(log.west(),block.defaultBlockState());
            assertEquals(STOP,b.step(level,feet,102,IDLE,true,Need.NONE));
            blocks.remove(log.west());
            assertEquals(STOP,b.step(level,feet,103,IDLE,true,Need.NONE));
        }
        var b=offer();
        for(int t=1;t<ElephantBark.BITE;t++) assertEquals(CHEW,b.step(level,feet,100+t,IDLE,true,Need.NONE));
        loaded=false;
        assertEquals(STOP,b.step(level,feet,100+ElephantBark.BITE,IDLE,true,Need.NONE));
        loaded=true;
        assertEquals(STOP,b.step(level,feet,101+ElephantBark.BITE,IDLE,true,Need.NONE));
    }

    @Test void disturbanceReplacementOrMissedWindowCancels() {
        for(var work:List.of(MOCK_CHARGE,RING,SALT,DUST,SPRAY,SLEEP,DRINK,WALK,DIG))
            assertEquals(STOP,offer().step(level,feet,101,work,true,Need.NONE));
        for(var need:List.of(Need.SAFETY,Need.THIRST,Need.REST))
            assertEquals(STOP,offer().step(level,feet,101,IDLE,true,need));
        assertEquals(STOP,offer().step(level,feet,101,IDLE,false,Need.NONE));
        assertEquals(STOP,offer().step(level,feet,301,IDLE,true,Need.NONE));
        assertEquals(STOP,offer().step(level,feet.add(-2,0,0),101,IDLE,true,Need.NONE));
        blocks.put(log,Blocks.STRIPPED_ACACIA_LOG.defaultBlockState());
        assertEquals(STOP,offer().step(level,feet,101,IDLE,true,Need.NONE));
    }
}
