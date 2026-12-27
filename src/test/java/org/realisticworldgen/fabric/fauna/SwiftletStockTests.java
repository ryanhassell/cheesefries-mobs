package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class SwiftletStockTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // Six clear blocks under a two-block roof, with a pit open to the east.
    static final BlockPos CELL=new BlockPos(-1,40,15);
    static final class Hall implements SwiftletPlan.World {
        boolean loaded=true;
        int mouth=3;
        BlockPos blocked;
        public boolean sky(int x,int y,int z) {return y>=surface(x,z);}
        public int surface(int x,int z) {return x>=mouth&&Math.abs(z-15)<=1?40:48;}
        public boolean stone(int x,int y,int z) {return y<40||surface(x,z)==48&&y>=46&&y<48;}
        public boolean air(int x,int y,int z) {return !stone(x,y,z)&&(blocked==null||!blocked.equals(new BlockPos(x,y,z)));}
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "getHeight" -> {
                        assertEquals(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,args[0]);
                        yield surface((int)args[1],(int)args[2]);
                    }
                    case "hasChunksAt" -> {
                        assertArrayEquals(new Object[]{-17,-1,15,31},args);
                        yield loaded;
                    }
                    case "getBlockState" -> {
                        assertTrue(loaded);
                        var p=(BlockPos)args[0];
                        yield (p.equals(blocked)?Blocks.WATER:stone(p.getX(),p.getY(),p.getZ())?Blocks.CALCITE:Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
        BlockPos spot() {
            return SmallFaunaStock.Rules.swiftletSpot(level,CELL);
        }
    }

    @Test void aSwiftletReachesTheCeilingBelowTheSurface() {
        var hall=new Hall();
        int surface=Heights.free(hall.level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,-1,15);
        assertEquals(48,surface);
        assertNull(SwiftletPlan.ceilingCell(hall,-1,surface,15));
        var start=hall.spot();
        assertEquals(CELL,start);
        var home=SwiftletPlan.ceilingCell(hall,start.getX(),start.getY(),start.getZ());
        assertEquals(CELL.above(5),home);
        var way=SwiftletPlan.way(hall,home,RandomSource.create(42));
        assertNotNull(way);
        assertEquals(home.east(4),way.mouth());
        assertNull(SwiftletPlan.ceilingCell(hall,3,40,15));
        hall.mouth=20;
        assertNull(SwiftletPlan.ceilingCell(hall,-1,40,15));
    }

    @Test void partialChunkWindowAndObstructedFlockBoxAreRefused() {
        var hall=new Hall();
        hall.loaded=false;
        assertNull(hall.spot());
        hall.loaded=true;
        hall.blocked=CELL.east().south();
        assertNull(hall.spot());
    }

    @Test void savedAndReturningFlocksNeedAShelteredUncontestedHome() {
        var hall=new Hall();
        var home=CELL.above(5);
        var self=new UUID(1,2);
        var other=new UUID(3,4);
        var claims=new Spots.Claims(SwiftletFlock.ROOST_CLAIM_TTL);
        hall.mouth=-1;
        assertFalse(SwiftletFlock.holdHome(hall,home,claims,self,0));
        assertFalse(claims.held(home,SwiftletFlock.ROOST_CLAIM,0));
        hall.mouth=3;
        hall.blocked=home;
        assertFalse(SwiftletFlock.holdHome(hall,home,claims,self,1));
        hall.blocked=null;
        assertFalse(SwiftletFlock.holdHome(hall,home.below(),claims,self,1));
        assertTrue(SwiftletFlock.holdHome(hall,home,claims,self,1));
        assertTrue(SwiftletFlock.holdHome(hall,home,claims,self,101));
        assertFalse(SwiftletFlock.holdHome(hall,home,claims,other,102));
        claims.release(home,SwiftletFlock.ROOST_CLAIM,self);
        assertTrue(SwiftletFlock.holdHome(hall,home,claims,other,103));
        assertFalse(SwiftletFlock.holdHome(hall,home,claims,self,104));
    }
}
