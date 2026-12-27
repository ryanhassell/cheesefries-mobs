package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.Geology;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AntGarnetTests {
    private static Deposit pipe(int y,boolean barren) {
        return new Deposit(Deposits.Type.KIMBERLITE_PIPE,21,.5,.5,y,18,130,barren?0:.008,0,
                0,0,26,0,false,false,Geology.Province.CRATON);
    }

    @Test void barrenCapsCountButDeepOrMissingPipesNeverDo() {
        var hill=new AntHills.Hill(0,0,9,0);
        for(boolean barren:new boolean[]{false,true}) {
            assertEquals(3,AntHills.studs(hill,List.of(pipe(94,barren)),(x,z)->100));
            assertEquals(0,AntHills.studs(hill,List.of(pipe(93,barren)),(x,z)->100));
        }
        assertEquals(0,AntHills.studs(hill,List.of(),(x,z)->fail("No pipe should read no terrain")));
    }

    @Test void removingDepositsKeepsTheClearingAndRemovesEveryGrain() {
        var pipe=pipe(99,true);
        int hills=0,red=0;
        for(int seed=0;seed<64;seed++)for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++) {
            var h=AntHills.candidate(seed,x*16,z*16);
            if(h==null)continue;
            hills++;
            assertTrue(h.radius()>=8&&h.radius()<=16);
            assertTrue(Math.floorMod(h.x(),16)>=3&&Math.floorMod(h.x(),16)<=12);
            assertTrue(Math.floorMod(h.z(),16)>=3&&Math.floorMod(h.z(),16)<=12);
            int grade=AntHills.studs(h,List.of(pipe),(a,b)->100);
            assertTrue(grade>=0&&grade<=3);
            if(grade>0) {
                red++;
                boolean found=false;
                for(int i=-h.radius();i<=h.radius();i++)for(int j=-h.radius();j<=h.radius();j++)
                    if(i*i+j*j<=h.radius()*h.radius()&&pipe.part(h.x()+i,99,h.z()+j)==Deposits.Part.CAP)found=true;
                assertTrue(found);
            }
            var bare=AntHills.candidate(seed,x*16,z*16);
            assertEquals(h,bare);
            assertEquals(0,AntHills.studs(bare,List.of(),(a,b)->100));
        }
        assertTrue(hills>1500&&hills<2100);
        assertTrue(red>0&&red<hills/10);
        System.out.println("ANT_SURVEY hills="+hills+" studded="+red+" removed=0");
    }

    @Test void openCountryOnlyAndNeverOnTermites() {
        for(String id:List.of("minecraft:plains","minecraft:savanna","minecraft:badlands","realistic_worldgen:stony_desert")) {
            assertTrue(AntHills.hillColumn(id,false));
            assertFalse(AntHills.hillColumn(id,true));
        }
        assertFalse(AntHills.hillColumn("minecraft:forest",false));
    }

    @Test void daylightTrailSharesTheSpriteCap() {
        assertTrue(AntHills.active(6000,false));
        assertFalse(AntHills.active(6000,true));
        assertFalse(AntHills.active(18000,false));
        assertTrue(AntHills.room(FlatSprite.NEAR_CAP-1,0));
        assertFalse(AntHills.room(FlatSprite.NEAR_CAP,0));
        assertFalse(AntHills.room(4,4));
    }

    @Test void realPlainsBenchRetainsAFullTwoWayTrailInEveryOrientation() {
        // Small 852, (-887, -2886). Heights run west to east, then north to south.
        var hill=AntHills.candidate(852,-896,-2896);
        assertEquals(new AntHills.Hill(-887,-2886,15,0),hill);
        int[] bank={
                0,166,166,166,0,
                165,165,165,166,166,
                165,165,165,165,165,
                164,164,164,165,165,
                0,164,164,164,0
        };
        for(int turn=0;turn<4;turn++) {
            assertTrue(AntHills.terrace(bank,165));
            int[] rotated=new int[25];
            for(int i=0;i<25;i++)rotated[i%5*5+4-i/5]=bank[i];
            bank=rotated;
        }
        assertEquals(0,AntHills.studs(hill,List.of(),(x,z)->fail("No pipe")));
    }

    @Test void brokenLaneCliffAndReverseStepAreNotBenches() {
        int[] bank=new int[25];
        java.util.Arrays.fill(bank,80);
        assertTrue(AntHills.terrace(bank,80));
        for(int i=0;i<10;i++)bank[i]=81;
        assertTrue(AntHills.terrace(bank,80));
        bank[10]=79;
        assertFalse(AntHills.terrace(bank,80));
        bank[10]=80;
        bank[2]=82;
        assertFalse(AntHills.terrace(bank,80));
        bank[2]=80;
        assertFalse(AntHills.terrace(bank,80));
        bank[2]=81;
        bank[12]=79;
        assertFalse(AntHills.terrace(bank,80));
    }
}
