package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.WildebeestCrossingGoal.*;

class WildebeestFamilyCrossingTests {
    private static final UUID COW=new UUID(1,0),CALF=new UUID(1,1);
    private static final BlockPos BANK_POS=new BlockPos(0,64,0);

    private static Spots.Env env(Predicate<BlockPos> loaded) {
        return new Spots.Env() {
            public double topY(BlockPos p) {return p.getY()+1;}
            public boolean openAt(double x,double y,double z) {return true;}
            public boolean loaded(BlockPos p) {return loaded.test(p);}
        };
    }

    @Test void followsAcrossStraightReverseAndDiagonalChannelsOnSeparateCells() {
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
            if(x==0&&z==0) continue;
            double length=Math.hypot(x,z);
            var reach=new Reach(0,0,12*x,12*z,x/length,z/length);
            for(int seed=0;seed<20;seed++) {
                var claims=new Spots.Claims();
                var rng=RandomSource.create(seed);
                var adult=new Lane(BANK_POS,new BlockPos(14*x,64,14*z),28);
                assertTrue(claims.claim(adult.bank(),BANK,COW,1,0));
                var lane=beside(adult,reach,env(p->true),claims,CALF,rng,p->{
                    double along=reach.along(p.getX()+.5,p.getZ()+.5);
                    return p.getY()==64&&along>=-3&&along<=0;
                },p->p,0);
                assertNotNull(lane);
                assertNotEquals(adult.bank(),lane.bank());
                assertTrue(lane.bank().distSqr(adult.bank())<=8);
                assertEquals(2,claims.size());
                assertNotEquals(adult.exit(),lane.exit());
                assertTrue(lane.exit().distSqr(adult.exit())<=2);
                assertEquals(0,(lane.exit().getX()-adult.exit().getX())*x+(lane.exit().getZ()-adult.exit().getZ())*z);
                assertTrue(lane.delay()>=30&&lane.delay()<=34);
            }
        }
    }

    @Test void scoutAndFollowerLossCannotHoldCalfOrMoveItBeforeTheSplash() {
        var rng=RandomSource.create(847);
        var wave=new Wave(new Reach(0,0,12,0,1,0),10,rng);
        for(int delay:new int[]{0,1,28}) {
            var adult=new Lane(BANK_POS,new BlockPos(14,64,0),delay);
            var calf=beside(adult,wave.reach,env(p->true),new Spots.Claims(),CALF,rng,
                    p->p.getY()==64&&p.getX()==0,p->p,0);
            assertNotNull(calf);
            assertTrue(calf.delay()>=delay+2&&calf.delay()<=delay+6);
            assertEquals(wave.start+60+calf.delay(),wave.departure(false,calf.delay()));
        }
        wave.enter(wave.start+7);
        assertEquals(wave.start+41,wave.departure(false,34));
    }

    @Test void badLandingReturnsClaimForNormalHerdPlacementWithoutTouchingUnloadedColumns() {
        var adult=new Lane(BANK_POS,new BlockPos(14,64,0),12);
        var reach=new Reach(0,0,12,0,1,0);
        var only=BANK_POS.north();
        for(int mode=0;mode<3;mode++) {
            int problem=mode;
            var claims=new Spots.Claims();
            var rng=RandomSource.create(19);
            var env=env(p->problem!=0||p.getX()<10);
            assertTrue(claims.claim(adult.bank(),BANK,COW,1,0));
            var lane=beside(adult,reach,env,claims,CALF,rng,only::equals,p->{
                if(problem==0) fail("unloaded landing read");
                return problem==1?null:p.above(2);
            },0);
            assertNull(lane);
            assertTrue(claims.free(only,BANK,CALF,1,0));
            assertEquals(1,claims.size());
            assertEquals(only,bankCell(env,claims,CALF,only,rng,only::equals,0));
            assertEquals(2,claims.size());
        }
    }

    @Test void noOpenPlaceBesideMotherDoesNotStealAnExistingClaim() {
        var claims=new Spots.Claims();
        var adult=new Lane(BANK_POS,new BlockPos(14,64,0),12);
        assertTrue(claims.claim(adult.bank(),BANK,COW,1,0));
        assertTrue(claims.claim(BANK_POS.north(),BANK,new UUID(1,2),1,0));
        assertNull(beside(adult,new Reach(0,0,12,0,1,0),env(p->true),claims,CALF,RandomSource.create(47),
                p->p.equals(BANK_POS.north())||p.equals(BANK_POS.above()),p->fail("no lane"),0));
        assertEquals(2,claims.size());
    }
}
