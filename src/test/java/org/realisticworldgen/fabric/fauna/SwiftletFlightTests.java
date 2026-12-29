package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SwiftletFlightTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final AABB BODY=new AABB(-1,0,-1,1,1,1);
    private static final BlockPos HOME=new BlockPos(0,0,0);
    private static final SwiftletPlan.Way UPPER=new SwiftletPlan.Way(HOME,HOME.south(2),HOME.south(2).west(3),12,3);

    @Test void theBodyCanHangUnderTheSameStoneWithoutClippingTheShale() {
        // Medium 847, around 6861,91,729. The centre vine is clear. The north and east walls are not.
        var north=new AABB(HOME.north());
        var east=new AABB(1,0,-1,2,1,2);
        Predicate<AABB> fits=b->!b.intersects(north)&&!b.intersects(east);
        assertFalse(fits.test(BODY.move(Vec3.atBottomCenterOf(HOME))));
        var flight=SwiftletFlight.find(UPPER,BODY,fits);
        assertNotNull(flight);
        assertEquals(HOME,flight.way().roost());
        assertEquals(new Vec3(0,0,1),flight.feet());
        assertTrue(fits.test(BODY.move(flight.feet())));
        assertEquals(Vec3.atBottomCenterOf(UPPER.shaft()),flight.out().getLast());
        var flush=flight.startle();
        assertTrue(flush.getFirst().distanceTo(flight.feet())>1);
        assertEquals(flight.feet(),flush.getLast());
    }

    @Test void clearEndpointsDoNotMakeAOneCellSlitFlyable() {
        var left=new AABB(-8,0,2,-.01,1,2.5);
        var right=new AABB(1.01,0,2,8,1,2.5);
        Predicate<AABB> fits=b->!b.intersects(left)&&!b.intersects(right);
        var path=new SwiftletPlan.Way(HOME,HOME.south(3),HOME.south(4),8,1);
        assertTrue(fits.test(BODY.move(Vec3.atBottomCenterOf(HOME))));
        assertTrue(fits.test(BODY.move(Vec3.atBottomCenterOf(path.shaft()))));
        assertNull(SwiftletFlight.find(path,BODY,fits));
        assertNull(SwiftletFlight.link(BODY,new Vec3(.5,0,0),new Vec3(.5,0,4),fits));
        assertNull(SwiftletFlight.link(BODY,Vec3.ZERO,new Vec3(40,0,0),b->fail("out-of-range read")));
    }

    @Test void aClearElbowIsReversedAndDoesNotReplaceTheSkyWaypoints() {
        var rock=new AABB(1.25,0,1.25,1.75,.5,1.75);
        Predicate<AABB> fits=b->!rock.intersects(b);
        var start=Vec3.ZERO;
        var end=new Vec3(3,0,3);
        var route=SwiftletFlight.link(BODY,start,end,fits);
        assertNotNull(route);
        assertEquals(3,route.size());
        for(int i=1;i<route.size();i++)
            assertTrue(fits.test(BODY.move(route.get(i-1)).expandTowards(route.get(i).subtract(route.get(i-1)))));
        var flight=SwiftletFlight.find(UPPER,BODY,box->true);
        var home=Vec3.atBottomCenterOf(HOME);
        var shaft=Vec3.atBottomCenterOf(UPPER.shaft());
        var mouth=Vec3.atBottomCenterOf(UPPER.mouth());
        var sky=shaft.add(0,15,0);
        var outbound=List.of(home,mouth,shaft,sky);
        assertEquals(home,flight.feet());
        assertEquals(outbound,flight.join(outbound,true));
        assertEquals(outbound.reversed(),flight.join(outbound.reversed(),false));
    }

    @Test void aLongAscentRejectsTheTightShoulderEarlyAndClimbsFromTheFloor() {
        var shale=new AABB(-2,27,-1,2,28,-.5);
        var end=new Vec3(.5,27,.5);
        int[] probes={0};
        var route=SwiftletFlight.link(BODY,Vec3.ZERO,end,b->{
            probes[0]++;
            return !b.intersects(shale);
        });
        assertNotNull(route);
        assertEquals(Vec3.ZERO,route.getFirst());
        assertEquals(end,route.getLast());
        assertTrue(probes[0]<27,"a blocked diagonal should fail before a full sweep");
        for(int i=1;i<route.size();i++) {
            var from=route.get(i-1);
            assertFalse(shale.intersects(BODY.move(from).expandTowards(route.get(i).subtract(from))));
        }
    }

    @Test void chunkEdgesAreCheckedBeforeCollisionLookups() {
        var visited=new HashSet<Integer>();
        var level=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelReader.class},
                (p,method,args)->switch(method.getName()) {
                    case "getMinY" -> -64;
                    case "getHeight" -> 384;
                    case "hasChunk" -> {int cx=(int)args[0];visited.add(cx);yield cx==0;}
                    default -> throw new AssertionError(method);
                });
        assertTrue(SwiftletFlight.loaded(level,BODY.move(8,70,8)));
        assertFalse(SwiftletFlight.loaded(level,BODY.move(1,70,8)));
        assertFalse(SwiftletFlight.loaded(level,BODY.move(14,70,8)));
        assertEquals(Set.of(-1,0,1),visited);
        assertFalse(SwiftletFlight.loaded(level,BODY.move(8,320,8)));
    }

    @Test void longCrossingsAreNotTimedOutButStationaryStreamsAreBounded() {
        var watch=new SwiftletFlight.Progress();
        for(int i=0;i<800;i++) assertTrue(watch.advances(0,40-i*.04));
        for(int i=0;i<SwiftletFlight.Progress.STALLED;i++) assertTrue(watch.advances(1,4+i%2));
        assertFalse(watch.advances(1,4));
        assertTrue(watch.advances(2,4));
        watch.reset();
        assertTrue(watch.advances(2,4));
    }

    @Test void sameFirstChoiceThenOnlyAnotherFreeCeilingFromTheOriginalSearch() {
        var w=new SwiftletStockTests.Hall();
        var from=SwiftletStockTests.CELL;
        var first=SwiftletPlan.pickRoost(w,from,RandomSource.create(847),cell->true);
        assertNotNull(first);
        var attempted=new java.util.ArrayList<BlockPos>();
        var replacement=SwiftletPlan.pickRoost(w,from,RandomSource.create(847),cell->true,way->{
            assertFalse(attempted.contains(way.roost()));
            attempted.add(way.roost());
            return way.equals(first)?null:way;
        });
        assertNotNull(replacement);
        assertEquals(List.of(first.roost(),replacement.roost()),attempted);
        var blocked=new HashSet<BlockPos>();
        assertNull(SwiftletPlan.pickRoost(w,from,RandomSource.create(847),c->!first.roost().equals(c),way->{
            assertNotEquals(first.roost(),way.roost());
            assertTrue(blocked.add(way.roost()));
            return null;
        }));
        assertTrue(blocked.contains(replacement.roost())&&blocked.size()<12);
    }

    @Test void theSkyOriginAlsoHasToPassNaturalSpawnDistances() {
        var at=new Vec3(6886.733,105,756.315);
        assertFalse(SwiftletFlock.naturalEntry(at,new Vec3(6885.5,100,758.5),null));
        assertFalse(SwiftletFlock.naturalEntry(at,new Vec3(6865.5,-26,753.5),null));
        var observer=new Vec3(6823.5,82,761.5);
        assertTrue(SwiftletFlock.naturalEntry(at,observer,null));
        assertFalse(SwiftletFlock.naturalEntry(at,observer,BlockPos.containing(at)));
        assertFalse(SwiftletFlock.naturalEntry(at,at.add(0,24,0),null));
        assertTrue(SwiftletFlock.naturalEntry(at,at.add(0,24.01,0),null));
        assertTrue(SwiftletFlock.naturalEntry(at,at.add(0,128,0),null));
        assertFalse(SwiftletFlock.naturalEntry(at,at.add(0,128.01,0),null));
    }

    @Test void aWholeSearchSharesTheCeilingBudgetAndAFlushIsNotASpiral() {
        int[] n={0};
        var limited=SwiftletFlight.bounded(b->{n[0]++;return true;});
        for(int i=0;i<SwiftletFlight.MAX_PROBES;i++) assertTrue(limited.test(BODY));
        for(int i=0;i<50;i++) assertFalse(limited.test(BODY));
        assertEquals(SwiftletFlight.MAX_PROBES,n[0]);
        var flight=SwiftletFlight.find(UPPER,BODY,b->true);
        var alarm=List.of(Vec3.atBottomCenterOf(UPPER.shaft()),Vec3.atBottomCenterOf(HOME));
        assertSame(alarm,flight.join(alarm,false));
    }
}
