package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RockHyraxSongTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos at=new BlockPos(15,75,9);
    private final Set<BlockPos> clear=new HashSet<>();
    private int reads;
    private final RockHyraxContent.Ground ground=new RockHyraxContent.Ground() {
        public boolean solid(int x,int y,int z) {throw new AssertionError();}
        public boolean rock(int x,int y,int z) {throw new AssertionError();}
        public boolean open(int x,int y,int z) {
            reads++;
            assertEquals(1,Math.abs(x-at.getX())+Math.abs(z-at.getZ()));
            assertTrue(y==75||y==74);
            return clear.contains(new BlockPos(x,y,z));
        }
    };

    @Test void facesAnOpenDropAndKeepsTheCurrentViewWhenPossible() {
        clear.add(at.west());
        clear.add(at.west().below());
        assertEquals(Direction.WEST,RockHyrax.songEdge(ground,at,Direction.SOUTH));
        clear.add(at.north());
        clear.add(at.north().below());
        assertEquals(Direction.NORTH,RockHyrax.songEdge(ground,at,Direction.NORTH));
        assertEquals(Direction.WEST,RockHyrax.songEdge(ground,at,Direction.WEST));
    }

    @Test void noFlatYardBlockedOpeningOrDiagonalDrop() {
        for(var side:Direction.Plane.HORIZONTAL) clear.add(at.relative(side));
        clear.add(at.south().west().below());
        assertNull(RockHyrax.songEdge(ground,at,Direction.EAST));
        assertEquals(4,reads);
        clear.remove(at.east());
        clear.add(at.east().below());
        assertNull(RockHyrax.songEdge(ground,at,Direction.EAST));
        assertEquals(9,reads);
    }
}
