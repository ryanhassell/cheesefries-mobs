package org.realisticworldgen.fabric.fauna;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.BadgerSettVisit.Step.*;

class BadgerSettVisitTests {
    private static final UUID FIRST=new UUID(1,2),SECOND=new UUID(3,4);
    private static final BlockPos DOOR=new BlockPos(-2,64,3);
    private static final Sett.Mouth BANK=new Sett.Mouth(DOOR.west(),Direction.EAST);
    private static final Sett.Site HOME=new Sett.Site(DOOR,List.of(BANK),false);
    private static final Vec3 START=Vec3.atBottomCenterOf(DOOR.east(7));

    private static final class Bank implements Sett.Ground {
        BlockPos missing,blocked,flooded;
        boolean bank=true;
        public boolean loaded(BlockPos p) {return !p.equals(missing);}
        public boolean earth(BlockPos p) {check(p);return p.getY()==63||bank&&p.equals(BANK.solid());}
        public boolean solid(BlockPos p) {return earth(p);}
        public boolean passable(BlockPos p) {return !earth(p)&&!water(p)&&!p.equals(blocked);}
        public boolean water(BlockPos p) {check(p);return p.equals(flooded);}
        public double topY(BlockPos p) {return p.getY()+(earth(p)?1:0);}
        public boolean openAt(double x,double y,double z) {return passable(BlockPos.containing(x,y,z));}
        public boolean sky(BlockPos p) {throw new AssertionError("no resurvey");}
        public boolean otherMouth(BlockPos p,int r) {throw new AssertionError("no decal search");}
        void check(BlockPos p) {assertTrue(loaded(p),"read an unloaded cell");}
    }

    private static final class Walker implements Spots.Mover {
        Vec3 at=START;
        int paths,stops;
        public Vec3 position() {return at;}
        public boolean navigationDone() {return true;}
        public void pathTo(BlockPos block,double speed) {paths++;}
        public void stopPath() {stops++;}
        public void steerTo(Vec3 target,double speed) {at=target;}
    }

    @Test void onlyOneVisitPerTwelveMealsAndNoReplayAfterExpiry() {
        var a=new Badger.Appetite();
        for(int i=1;i<12;i++) {
            a.meal(i);
            assertFalse(a.takeReturn(i));
        }
        a.meal(12);
        assertTrue(a.takeReturn(13));
        assertFalse(a.takeReturn(14));
        assertTrue(a.sated(6011));
        assertFalse(a.sated(6012));
        for(int i=0;i<12;i++)a.meal(6100);
        assertFalse(a.takeReturn(12100));
        for(int i=0;i<12;i++)a.meal(12200);
        assertTrue(a.takeReturn(12201));
    }

    @Test void realApproachStopsNextToTheEntranceAndFinishesOneGroom() {
        var ground=new Bank();
        var claims=new Spots.Claims();
        var v=BadgerSettVisit.choose(HOME,ground,START,claims,FIRST,100);
        assertNotNull(v);
        assertEquals(DOOR.east(),v.patch);
        assertEquals(0,claims.holders(DOOR,LooseSpots.HIDE,null,100));
        assertEquals(0,claims.holders(DOOR,LooseSpots.BED,null,100));
        assertEquals(1,claims.holders(v.patch,LooseSpots.BED,null,100));
        assertNull(BadgerSettVisit.choose(HOME,ground,START,claims,SECOND,101));
        var walker=new Walker();
        var approach=Spots.approach(walker,v.target,.78);
        assertEquals(WALK,v.advance(approach.tick(),walker.at,true));
        assertEquals(1,walker.paths);
        walker.at=v.target.add(1,0,0);
        assertEquals(WALK,v.advance(approach.tick(),walker.at,false));
        assertEquals(v.target,walker.at);
        assertEquals(WALK,v.advance(approach.tick(),walker.at,false));
        for(int t=0;t<Badger.SETT_GROOM_TICKS;t++) {
            assertTrue(v.keep(HOME,ground,claims,FIRST,104+t));
            assertEquals(GROOM,v.advance(approach.tick(),walker.at,true));
            assertEquals(t/(float)Badger.SETT_GROOM_TICKS,v.phase(),.0001);
        }
        assertEquals(END,v.advance(approach.tick(),walker.at,true));
        assertTrue(walker.stops>0);
        v.release(claims,FIRST);
        assertNotNull(BadgerSettVisit.choose(HOME,ground,START,claims,SECOND,190));
    }

    @Test void flatSettAvoidsAllEntrancesEvenWhenTheNearestPatchIsAnotherDoor() {
        var g=new Bank();
        g.bank=false;
        var site=new Sett.Site(DOOR,List.of(new Sett.Mouth(DOOR.below(),Direction.UP),
                new Sett.Mouth(DOOR.east().below(),Direction.UP)),true);
        var v=BadgerSettVisit.choose(site,g,START,new Spots.Claims(),FIRST,10);
        assertNotNull(v);
        assertNull(site.at(v.patch));
        assertEquals(DOOR.east(2),v.patch);
    }

    @Test void alarmChangedHomeBlockedBankAndStolenClaimCancelTheVisit() {
        assertTrue(BadgerSettVisit.calm(.1F,Mind.Need.NONE));
        assertFalse(BadgerSettVisit.calm(.25F,Mind.Need.NONE));
        for(var need:List.of(Mind.Need.SAFETY,Mind.Need.THIRST,Mind.Need.REST))
            assertFalse(BadgerSettVisit.calm(0,need));
        for(int i=0;i<7;i++) {
            var g=new Bank();
            var claims=new Spots.Claims();
            var v=BadgerSettVisit.choose(HOME,g,START,claims,FIRST,0);
            var site=HOME;
            switch(i) {
                case 0 -> g.blocked=DOOR;
                case 1 -> g.flooded=v.patch;
                case 2 -> g.missing=BANK.solid();
                case 3 -> g.bank=false;
                case 4 -> site=null;
                case 5 -> g.blocked=v.patch.above();
                case 6 -> {
                    v.release(claims,FIRST);
                    assertTrue(claims.claim(v.patch,LooseSpots.BED,SECOND,1,1));
                }
            }
            assertFalse(v.keep(site,g,claims,FIRST,2),"interruption "+i);
            v.release(claims,FIRST);
            assertEquals(i==6?1:0,claims.holders(v.patch,LooseSpots.BED,null,3));
        }
    }

    @Test void noLongTripNoGroomOnAnotherLedgeOrAfterDrifting() {
        var ground=new Bank();
        assertNull(BadgerSettVisit.choose(HOME,ground,START.add(18,0,0),new Spots.Claims(),FIRST,0));
        assertNull(BadgerSettVisit.choose(null,ground,START,new Spots.Claims(),FIRST,0));
        for(int i=0;i<5;i++) {
            var v=BadgerSettVisit.choose(HOME,ground,START,new Spots.Claims(),FIRST,0);
            var arrived=Spots.State.ARRIVED;
            switch(i) {
                case 0 -> assertEquals(END,v.advance(arrived,v.target.add(0,-1,0),true));
                case 1 -> assertEquals(END,v.advance(Spots.State.GAVE_UP,START,true));
                case 2 -> {
                    for(int step=1;step<BadgerSettVisit.WALK_LIMIT;step++)
                        assertEquals(WALK,v.advance(Spots.State.MOVING,START,true));
                    assertEquals(END,v.advance(Spots.State.MOVING,START,true));
                }
                case 3,4 -> {
                    assertEquals(GROOM,v.advance(arrived,v.target,true));
                    assertEquals(END,v.advance(arrived,i==3?v.target.add(.5,0,0):v.target,i==3));
                }
            }
        }
    }
}
