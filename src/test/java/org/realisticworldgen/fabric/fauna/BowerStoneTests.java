package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class BowerStoneTests {
    @Test void courtUsesOnlyLocalMaterials() {
        assertEquals(1,BowerStones.colour("realistic_worldgen","slate_garnet_ore"));
        assertEquals(2,BowerStones.colour("realistic_worldgen","malachite_speleothem"));
        assertEquals(2,BowerStones.colour("minecraft","copper_ore"));
        assertEquals(3,BowerStones.colour("minecraft","deepslate_lapis_ore"));
        assertEquals(4,BowerStones.colour("realistic_worldgen","gilded_sand"));
        assertEquals(4,BowerStones.colour("realistic_worldgen","gilded_gravel_lean"));
        assertEquals(5,BowerStones.colour("realistic_worldgen","selenite_cluster"));
        assertEquals(5,BowerStones.colour("realistic_worldgen","loose_pebbles"));
        assertEquals(0,BowerStones.colour("minecraft","gilded_blackstone"));
        assertEquals(0,BowerStones.colour("elsewhere","copper_ore"));
        assertEquals(0,BowerStones.colour("realistic_worldgen","stone_diamond_ore"));
    }
    @Test void pickedStoneMustStillBeThere() {
        var court=new BowerStones();
        var home=new BlockPos(4,56,-44);
        assertEquals(0,court.next(home,false,(a,x,z)->x==5?2:0));
        assertEquals(0,court.next(home,true,(a,x,z)->0));
        int found=0;
        for(int i=0;i<1200&&found==0;i++)found=court.next(home,true,(a,x,z)->x==52&&z==-44?4:0);
        assertEquals(4,found);
        assertEquals(0,court.next(home,true,(a,x,z)->fail("The bower is complete")));
        court.reset();
        assertEquals(2,court.next(home,true,(a,x,z)->2));
    }

    @Test void plainCourtFinishesOneSurvey() {
        var court=new BowerStones();
        var home=new BlockPos(-263,72,793);
        var seen=new HashSet<Long>();
        for(int i=0;i<1400;i++) {
            int start=seen.size();
            assertEquals(0,court.next(home,true,(a,x,z)->{
                var pos=new BlockPos(x,a.getY(),z);
                assertTrue(home.distSqr(pos)<=48*48);
                assertTrue(seen.add(pos.asLong()));
                return 0;
            }));
            assertTrue(seen.size()-start<=8);
        }
        assertEquals(7212,seen.size());
        assertEquals(0,court.next(home,true,(a,x,z)->fail("A plain court stays plain")));
    }

    @Test void onlyReleasedFloatsWithCourtColoursCount() {
        var home=new BlockPos(18,76,16);
        var floats=new String[]{"garnet","copper","lapis","gold"};
        for(int i=0;i<floats.length;i++) {
            String id="ore_float_"+floats[i];
            var court=new BowerStones();
            BowerStones.Field exposed=(a,x,z)->x==19&&z==16?BowerStones.colour("realistic_worldgen",id):0;
            assertEquals(0,court.next(home,false,exposed));
            assertEquals(i+1,court.next(home,true,exposed));
            assertEquals(0,BowerStones.colour("elsewhere",id));
            assertEquals(0,BowerStones.colour("minecraft",id));
            assertEquals(0,BowerStones.colour("realistic_worldgen",id+"_block"));
        }
        assertEquals(0,BowerStones.colour("realistic_worldgen","ore_float_iron"));
        assertEquals(0,BowerStones.colour("realistic_worldgen","ore_float_uranium"));
    }

    @Test void lostOrChangedFloatCannotColourTheCourt() {
        var home=new BlockPos(31,71,-14);
        var court=new BowerStones();
        for(String now:new String[]{"air","ore_float_copper"}) {
            court.reset();
            assertEquals(0,court.next(home,false,(a,x,z)->BowerStones.colour("realistic_worldgen","ore_float_gold")));
            assertEquals(0,court.next(home,true,(a,x,z)->BowerStones.colour("realistic_worldgen",now)));
            assertEquals(3,court.next(home,true,(a,x,z)->BowerStones.colour("realistic_worldgen","ore_float_lapis")));
        }
    }
}
