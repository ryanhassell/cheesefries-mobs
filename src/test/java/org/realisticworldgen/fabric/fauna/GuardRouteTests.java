package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuardRouteTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private int checks;
    private final LevelReader local=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(!method.getName().equals("hasChunk")||args.length!=2)throw new AssertionError("unexpected read "+method);
                checks++;
                return (int)args[0]==0&&(int)args[1]==-1;
            });

    @Test void anOldNodeIsSafeOnlyWhenContinuingWithoutTrimming() {
        var path=new Path(List.of(new Node(-1,64,-3),new Node(0,64,-3),new Node(1,64,-3)),
                new BlockPos(2,64,-3),true);
        path.advance();
        assertFalse(GuardTarget.loaded(local,path,false,1));
        checks=0;
        assertTrue(GuardTarget.loaded(local,path,true,1));
        assertEquals(1,checks);
        assertEquals(1,path.getNextNodeIndex());
    }

    @Test void futureDetoursAndWideWalkingPointsMustBeLoaded() {
        var target=new BlockPos(1,64,-3);
        var detour=new Path(List.of(new Node(0,64,-4),new Node(-1,64,-3),new Node(0,64,-3)),target,true);
        assertFalse(GuardTarget.loaded(local,detour,true,0));
        var corner=new Path(List.of(new Node(14,64,-2),new Node(15,64,-1)),target,true);
        assertTrue(GuardTarget.loaded(local,corner,false,0),"boar centres in the last loaded cell");
        assertFalse(GuardTarget.loaded(local,corner,true,1),"moose steps into the opposite chunk");
    }
}
