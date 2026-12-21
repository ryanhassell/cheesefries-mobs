package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

/** MB-100. Geometry only, without a planet, chunks, bootstrap or live entities.
 * Cells recovered from qa/prospecting-fauna/census/sweeps-{size}-{seed}.txt, habitat a.
 * For each reported gold centre, keep only the unique possible nearest colony cell after
 * allowing 2.5 blocks for print rounding and rejecting cells closer than any other reported
 * minimum (same tolerance). Deduplicate per planet. These are inferred layouts, not a random
 * sample. Distances do NOT tell us whether a tunnel intersects ore.
 *
 * The archives report zero gold hits. First replay ordinary fans on level, exposed soil.
 * Then force ONE tip hit per trial as a control, never as evidence of natural gold. */
class MarmotCueReachTests {
    private static final Identifier DIRT=Identifier.parse("minecraft:coarse_dirt");
    private static final Identifier GRAVEL=Identifier.parse("minecraft:gravel");
    private static final Identifier LEAN=Identifier.parse("realistic_worldgen:gilded_gravel_lean");
    private static final MarmotColonies.Ground LEVEL=(x,z)->69;

    private record Reach(int mouths,int coloniesWithGravel,int plain,int amberIfHit,int adjacentFan) {}

    @Test void measuredLayoutsSeparateOreContactFromVisibility() {
        check("small-847",847,new int[][] {
                {-64,89}, {-50,91}, {46,-97}
        },new Reach(15,3,7,10,15));
        check("medium-847",847,new int[][] {
                {-336,-63}, {-336,-61}, {-301,-123}, {-277,318}, {-276,317}, {-265,361}, {-265,363}, {-238,-354},
                {-235,-379}, {-220,-361}, {-203,357}, {-196,-368}, {-146,356}, {3,-171}, {17,-171}, {48,-23},
                {51,-51}, {61,16}, {66,-119}, {68,-20}, {69,-111}, {70,-106}, {70,-104}, {80,-42},
                {80,-40}, {86,-54}, {92,-51}, {93,387}, {97,-64}, {172,344}, {189,-422}, {236,339},
                {237,339}, {238,194}, {241,196}, {243,179}, {243,180}, {276,-9}, {288,-4}, {289,-5},
                {305,396}, {306,397}, {310,440}, {397,-342}, {398,-340}, {400,-341}, {424,-382}
        },new Reach(214,46,162,161,214));
        check("small-5",5,new int[][] {
                {-58,-74}, {-56,-73}
        },new Reach(10,2,4,9,10));
        check("small-99",99,new int[][] {
                {48,83}, {60,-98}, {62,-105}, {67,90}, {69,-108}
        },new Reach(20,5,15,18,20));
    }

    private static void check(String name,long seed,int[][] cells,Reach expected) {
        int mouths=0,active=0,plain=0,amber=0,adjacent=0;
        for(var cell:cells) {
            var colony=MarmotColonies.plan(seed,cell[0],cell[1],(x,z)->true);
            assertNotNull(colony);
            int before=plain;
            for(int i=0;i<colony.mouths().size();i++) {
                var m=colony.mouths().get(i);
                var lip=new BlockPos(m.x(),69,m.z());
                mouths++;
                var surface=new HashMap<BlockPos,Identifier>();
                BlockPos edge=null;
                boolean hasGravel=false;
                for(int j=0;j<m.fan().size();j++) {
                    var p=m.fan().get(j);
                    var at=new BlockPos(p[0],69,p[1]);
                    boolean gravel=j!=0&&MarmotColonies.gravel(seed,p[0],p[1]);
                    surface.put(at,gravel?GRAVEL:DIRT);
                    if(at.distSqr(lip)==1) {
                        edge=at;
                        hasGravel|=gravel;
                    }
                }
                var ordinary=MarmotSpoil.find(lip,surface::get);
                assertEquals(hasGravel,ordinary!=null);
                if(ordinary!=null) {
                    assertFalse(ordinary.gilded());
                    plain++;
                }
                if(edge!=null) adjacent++;

                int[] tip=MarmotColonies.line(m,LEVEL).getLast();
                var indices=MarmotColonies.gilded(seed,colony,i,LEVEL,
                        (x,y,z)->x==tip[0]&&y==tip[1]&&z==tip[2]);
                assertFalse(indices.isEmpty());
                boolean touching=false;
                for(int index:indices) {
                    var p=m.fan().get(index);
                    var at=new BlockPos(p[0],69,p[1]);
                    surface.put(at,LEAN);
                    touching|=at.distSqr(lip)==1;
                }
                var cue=MarmotSpoil.find(lip,surface::get);
                assertEquals(touching,cue!=null&&cue.gilded());
                if(touching) amber++;
                // Diagnostic only. Swap one missed lean cell with an existing edge cell.
                // The control keeps the fan footprint and count of lean cells unchanged.
                if(!touching&&edge!=null) {
                    var p=m.fan().get(indices.getFirst());
                    var old=new BlockPos(p[0],69,p[1]);
                    surface.put(old,surface.get(edge));
                    surface.put(edge,LEAN);
                    assertEquals(new MarmotSpoil(edge,true),MarmotSpoil.find(lip,surface::get));
                }
                // No direct cue through a covered entrance or across a change of grade.
                assertNull(MarmotSpoil.find(lip,p->p.equals(lip)?null:surface.get(p)));
                assertNull(MarmotSpoil.find(lip,p->p.equals(lip)?DIRT:surface.get(p.below())));
            }
            if(plain>before) active++;
        }
        var measured=new Reach(mouths,active,plain,amber,adjacent);
        assertEquals(expected,measured,name);
    }
}
