package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.WildebeestCrossingGoal.*;

class WildebeestRiverCallTests {
    private static final UUID FIRST=new UUID(100,1),OTHER=new UUID(100,2);
    private static final Reach REACH=new Reach(-1,0,12,0,1,0);
    private final Wave wave=new Wave(REACH,100,RandomSource.create(847));
    private final long when=wave.start-60;

    @Test void atMostTwoAdultsCallInAFullFrontAndNoDepartureChanges() {
        for(int seed=0;seed<32;seed++) {
            var rng=RandomSource.create(seed);
            var w=new Wave(REACH,0,rng);
            int calls=0;
            long first=0;
            for(long t=0;t<w.start+70;t++)for(int i=0;i<14;i++) {
                int slot=(seed+i)%14;
                w.present(t,new UUID(seed,slot),true);
                if(!w.listening(t))continue;
                if(!w.grunt(t,new UUID(seed,slot),new Vec3(0,0,slot)))continue;
                if(++calls==1)first=t;
                else assertEquals(first+24,t);
            }
            assertEquals(2,calls);
            assertEquals(w.start-72,first);
            assertEquals(w.start,w.departure(true,0));
            assertEquals(w.start+88,w.departure(false,28));
            w.enter(w.start+9);
            assertEquals(w.start+37,w.departure(false,28));
            var control=RandomSource.create(seed);
            control.nextInt(201);
            assertEquals(control.nextLong(),rng.nextLong());
        }
    }

    @Test void oneAnswerOnlyFromADifferentPlaceAndAnimal() {
        assertTrue(wave.grunt(when,FIRST,Vec3.ZERO));
        for(int t=1;t<=23;t++)wave.present(when+t,FIRST,true);
        assertFalse(wave.grunt(when+23,OTHER,new Vec3(0,0,2)));
        assertFalse(wave.grunt(when+24,FIRST,new Vec3(0,0,2)));
        assertFalse(wave.grunt(when+24,OTHER,new Vec3(0,0,.99)));
        wave.present(when+24,FIRST,true);
        assertFalse(wave.grunt(when+25,OTHER,new Vec3(0,0,12.01)));
        for(int t=25;t<=29;t++)wave.present(when+t,FIRST,true);
        assertTrue(wave.grunt(when+30,OTHER,new Vec3(0,0,12)));
        assertFalse(wave.grunt(when+30,new UUID(100,3),new Vec3(0,0,4)));
    }

    @Test void aStoppedCallersInvitationExpiresWithItsGoal() {
        assertTrue(wave.grunt(when,FIRST,Vec3.ZERO));
        wave.leave(OTHER);
        assertTrue(wave.listening(when+24));
        wave.leave(FIRST);
        assertFalse(wave.grunt(when+24,OTHER,new Vec3(0,0,1)));
        assertFalse(wave.listening(when+30));
    }

    @Test void lostOrFrightenedCallerSilencesTheSecondAnimal() {
        for(int reason=0;reason<3;reason++) {
            var w=new Wave(REACH,100,RandomSource.create(847));
            assertTrue(w.grunt(when,FIRST,Vec3.ZERO));
            for(int t=1;t<=23;t++) {
                if(reason==0&&t>=18||reason==1&&t==9)continue;
                w.present(when+t,FIRST,reason!=2||t!=16);
            }
            assertFalse(w.grunt(when+24,OTHER,new Vec3(0,0,3)));
        }
    }

    @Test void noAnswerDuringASplashOrAfterTheWindow() {
        assertTrue(wave.grunt(when,FIRST,Vec3.ZERO));
        assertFalse(wave.listening(when+31));
        wave.enter(when+23);
        assertFalse(wave.grunt(when+24,OTHER,new Vec3(0,0,2)));
    }

    @Test void lateAndEarlyArrivalsCannotOverlapThePlunge() {
        assertFalse(wave.listening(wave.start-73));
        assertFalse(wave.listening(wave.start-43));
        assertTrue(wave.grunt(wave.start-44,FIRST,Vec3.ZERO));
        for(int t=1;t<=29;t++)wave.present(wave.start-44+t,FIRST,true);
        assertTrue(wave.grunt(wave.start-14,OTHER,new Vec3(0,0,2)));
        for(int t=0;t<14;t++)assertFalse(wave.listening(wave.start-13+t));
    }
}
