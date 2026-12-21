package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MarmotSpoilTests {
    private final BlockPos mouth=new BlockPos(-16,78,15);
    private final Identifier lip=Identifier.parse("minecraft:coarse_dirt");
    private final Identifier plain=Identifier.parse("minecraft:gravel");
    private final Identifier lean=Identifier.parse("realistic_worldgen:gilded_gravel_lean");

    @Test void fourImmediateNeighboursOnlyAndNoGuessingWhatIsBelow() {
        var cells=new HashMap<BlockPos,Identifier>();
        cells.put(mouth,lip);
        cells.put(mouth.north().west(),lean);
        cells.put(mouth.east(2),lean);
        cells.put(mouth.below(),lean);
        cells.put(mouth.south().above(),lean);
        var seen=new HashSet<BlockPos>();
        assertNull(MarmotSpoil.find(mouth,p->{
            assertEquals(mouth.getY(),p.getY());
            assertTrue(p.distSqr(mouth)<=1&&seen.add(p));
            return cells.get(p);
        }));
        assertEquals(5,seen.size());
    }

    @Test void freshSurfaceEvidenceBeatsPlainGravelAndDisappearsWhenBrushed() {
        var cells=new HashMap<BlockPos,Identifier>();
        cells.put(mouth,lip);
        cells.put(mouth.north(),plain);
        cells.put(mouth.west(),lean);
        assertEquals(new MarmotSpoil(mouth.west(),true),MarmotSpoil.find(mouth,cells::get));
        cells.put(mouth.west(),plain);
        assertFalse(MarmotSpoil.find(mouth,cells::get).gilded());
        cells.remove(mouth);
        assertNull(MarmotSpoil.find(mouth,p->{assertEquals(mouth,p);return cells.get(p);}));
    }

    @Test void aBurrowCrossingGoldOnlyShowsOnceSpoilIsActuallyPresent() {
        int adjacent=0,distant=0;
        for(int cell=0;cell<16;cell++) {
            var colony=MarmotColonies.plan(847,cell,-2,(x,z)->true);
            if(colony==null) continue;
            var m=colony.mouths().getFirst();
            var at=new BlockPos(m.x(),69,m.z());
            var hit=MarmotColonies.line(m,(x,z)->69).getLast();
            var cells=new HashMap<BlockPos,Identifier>();
            cells.put(at,lip);
            var indices=MarmotColonies.gilded(847,colony,0,(x,z)->69,
                    (x,y,z)->x==hit[0]&&y==hit[1]&&z==hit[2]);
            assertFalse(indices.isEmpty());
            assertNull(MarmotSpoil.find(at,cells::get));
            for(int i:indices) {
                var column=m.fan().get(i);
                var gravel=new BlockPos(column[0],69,column[1]);
                cells.put(gravel,lean);
                var cue=MarmotSpoil.find(at,cells::get);
                if(at.distSqr(gravel)==1) {
                    assertEquals(new MarmotSpoil(gravel,true),cue);
                    adjacent++;
                } else {
                    assertNull(cue);
                    distant++;
                }
                cells.remove(gravel);
            }
        }
        assertTrue(adjacent>0&&distant>0);
    }

    @Test void otherOresAndOtherModsAreNotMarmotSpoil() {
        for(String id:new String[]{"minecraft:gold_ore","minecraft:suspicious_gravel","minecraft:deepslate_gold_ore",
                "realistic_worldgen:gilded_gravel","other:gilded_gravel_lean","other:gravel"}) {
            assertNull(MarmotSpoil.find(mouth,p->p.equals(mouth)?lip:Identifier.parse(id)),id);
        }
    }
}
