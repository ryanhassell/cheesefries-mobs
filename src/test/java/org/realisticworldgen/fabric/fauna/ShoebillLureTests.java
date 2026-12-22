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

class ShoebillLureTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private int checks;
    private boolean westLoaded;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(!method.getName().equals("hasChunk"))throw new AssertionError("unexpected read "+method);
                checks++;
                int x=(int)args[0],z=(int)args[1];
                return z==-1&&(x==0||westLoaded&&x==-1);
            });

    @Test void aCachedPathStillIncludesTheOldChunkBehindTheFish() {
        var path=new Path(List.of(new Node(-1,62,-1),new Node(0,62,-1),new Node(1,62,-1)),
                new BlockPos(2,62,-1),true);
        westLoaded=true;
        assertTrue(Shoebill.loadedRoute(river,path));
        assertEquals(2,checks);
        path.advance();
        westLoaded=false;
        checks=0;
        assertFalse(Shoebill.loadedRoute(river,path),"trimPath reads the passed node at -1");
        assertEquals(1,checks);
        assertEquals(1,path.getNextNodeIndex(),"no path mutation");
    }

    @Test void anUnloadedDetourFailsButTheLocalRouteNeedsOnlyOneCheck() {
        var start=new Node(0,62,-1);
        var end=new Node(0,62,-3);
        var target=new BlockPos(0,62,-4);
        assertFalse(Shoebill.loadedRoute(river,new Path(List.of(start,new Node(-1,62,-2),end),target,true)));
        checks=0;
        assertTrue(Shoebill.loadedRoute(river,new Path(List.of(start,new Node(0,62,-2),end),target,true)));
        assertEquals(1,checks);
    }
}
