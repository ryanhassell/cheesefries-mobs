package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WrenLandingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos rock=new BlockPos(-1,70,15);
    private final Map<BlockPos,Block> terrain=new HashMap<>();
    private BlockPos missing;
    private final PerchFinder.LevelSite site=new PerchFinder.LevelSite((LevelReader)Proxy.newProxyInstance(
            LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt"->!args[0].equals(missing);
                case "hasChunksAt"->missing==null;
                case "getBlockState"->{
                    assertNotEquals(missing,args[0],"unloaded read");
                    yield terrain.getOrDefault(args[0],Blocks.AIR).defaultBlockState();
                }
                case "noBlockCollision"->{
                    assertNull(missing);
                    yield terrain.keySet().stream().noneMatch(p->((AABB)args[1]).intersects(new AABB(p)));
                }
                default->throw new AssertionError(method);
            }));

    private PerchFinder.Perch wall(Direction face) {
        return new PerchFinder.Perch(rock,PerchFinder.Kind.WALL,face,WallHop.pointOn(rock,face,.17,-.23));
    }
    private AABB body(Direction face) {
        return AABB.ofSize(Vec3.atCenterOf(rock.relative(face)).add(0,.75,0),.25,.25,.25);
    }

    @Test void needsACompletedLocalFlightToTheChosenFace() {
        terrain.put(rock,Blocks.SANDSTONE);
        for(var face:Direction.Plane.HORIZONTAL) {
            var perch=wall(face);
            var box=body(face);
            assertTrue(site.canGrip(perch,box,true));
            assertFalse(site.canGrip(perch,box,false));
            assertFalse(site.canGrip(perch,box.move(8,0,0),true));
            var front=rock.relative(face);
            terrain.put(front,Blocks.GLASS);
            assertFalse(site.canGrip(perch,box,true),"another open face is no substitute");
            terrain.put(front,Blocks.WATER);
            assertFalse(site.canGrip(perch,box,true));
            terrain.remove(front);
            terrain.put(front.above(),Blocks.GLASS);
            assertFalse(site.canGrip(perch,box,true));
            terrain.remove(front.above());
        }
        terrain.clear();
        assertFalse(site.canGrip(wall(Direction.EAST),body(Direction.EAST),true));
    }

    @Test void checksTheWholeStepAndSkipsUnloadedFaces() {
        terrain.put(rock,Blocks.SANDSTONE);
        var east=wall(Direction.EAST);
        var start=body(Direction.EAST).move(0,0,1);
        assertTrue(site.canGrip(east,start,true));
        terrain.put(rock.east().south(),Blocks.GLASS); // below the start, beside the clear endpoint
        assertFalse(site.canGrip(east,start,true));
        terrain.remove(rock.east().south());
        for(var side:Direction.Plane.HORIZONTAL) if(side!=Direction.EAST) terrain.put(rock.relative(side),Blocks.GLASS);
        assertEquals(Direction.EAST,site.wallFace(rock));
        missing=rock.east();
        assertNull(site.wallFace(rock));
        assertFalse(site.canGrip(east,start,true));
        missing=rock;
        assertFalse(site.canGrip(east,start,true));
    }
}
