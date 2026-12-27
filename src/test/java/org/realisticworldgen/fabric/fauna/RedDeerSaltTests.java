package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class RedDeerSaltTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos pile=new BlockPos(15,64,-16);
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        return switch(method.getName()) {
            case "hasChunkAt" -> !p.equals(missing);
            case "getBlockState" -> {
                assertNotEquals(missing,p);
                yield cells.getOrDefault(p,(p.getY()<64?Blocks.DIRT:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });
    // Same stand-ins for the registered minerals as SaigaSaltTests.
    private final SaigaRoute.Sites ground=new SaigaRoute.Sites(level,Blocks.CALCITE,Blocks.SNOW);

    @Test void deerAndOtherVisitorsShareTheSaltAndStandingPlace() {
        var book=new Spots.Claims();
        var first=new UUID(1,2);
        var second=new UUID(2,3);
        for(var side:Direction.Plane.HORIZONTAL) {
            var from=Vec3.atBottomCenterOf(pile.relative(side,3));
            assertNull(ground.reserve(from,book,first,RandomSource.create(9),1));
            cells.put(pile,Blocks.SNOW.defaultBlockState());
            var site=RedDeerSalt.stance(ground.reserve(from,book,first,RandomSource.create(9),2));
            assertEquals(pile.relative(side),site.feet());
            assertEquals(1.16,site.stand().distanceTo(Vec3.atBottomCenterOf(pile)),.0001);
            assertTrue(RedDeerSalt.room(ground,site));
            assertNull(ground.reserve(from,book,second,RandomSource.create(9),3));
            site.release(book,first);
            var next=ground.reserve(from,book,second,RandomSource.create(9),4);
            assertEquals(site.feet(),next.feet());
            next.release(book,second);
            cells.clear();
        }
    }

    @Test void requireSpaceForTheAntlersAndSupportForTheHindFeet() {
        cells.put(pile.below(),Blocks.CALCITE.defaultBlockState());
        var from=Vec3.atBottomCenterOf(pile.south(3));
        var site=ground.reserve(from,new Spots.Claims(),new UUID(1,2),RandomSource.create(7),0);
        assertNotNull(site);
        assertTrue(RedDeerSalt.room(ground,site));
        missing=pile.east();
        assertFalse(RedDeerSalt.room(ground,site));
        missing=null;
        cells.put(pile.north().above(2),Blocks.STONE.defaultBlockState());
        assertFalse(RedDeerSalt.room(ground,site));
        cells.remove(pile.north().above(2));
        cells.put(pile.south(2).below(),Blocks.AIR.defaultBlockState());
        assertFalse(RedDeerSalt.room(ground,site));
    }

    @Test void aBlockedNearSideStillLeavesAReachableFlankOfTheSameSalt() {
        var book=new Spots.Claims();
        var deer=new UUID(1,2);
        var other=new UUID(2,3);
        for(var side:Direction.Plane.HORIZONTAL)for(int n=0;n<=3;n++) {
            cells.clear();
            var face=n==0?pile.below():pile;
            cells.put(face,n==0?Blocks.CALCITE.defaultBlockState()
                    :Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n));
            var flank=side.getCounterClockWise();
            var from=Vec3.atBottomCenterOf(pile).relative(side,1.33).relative(flank,1.16);
            var closest=ground.plan(face,from,book,deer,0);
            assertEquals(pile.relative(side),closest.feet());
            if(n%2==0)cells.put(pile.relative(side,2).below(),Blocks.AIR.defaultBlockState());
            else cells.put(pile.relative(side,2).relative(side.getClockWise()).above(2),Blocks.OAK_LEAVES.defaultBlockState());
            assertFalse(RedDeerSalt.room(ground,closest));

            var site=RedDeerSalt.reserve(ground,from,book,deer,RandomSource.create(7),1);
            assertNotNull(site);
            assertEquals(face,site.salt());
            assertEquals(pile.relative(flank),site.feet());
            assertEquals(1.33,site.stand().distanceTo(from),.0001);
            assertTrue(ground.valid(site)&&RedDeerSalt.room(ground,site));
            assertFalse(book.held(closest.feet(),SaigaRoute.STAND,1));
            assertTrue(book.held(site.feet(),SaigaRoute.STAND,1));
            assertNull(ground.reserve(from,book,other,RandomSource.create(9),2));
            site.release(book,deer);
            assertEquals(0,book.size());
        }
    }

    @Test void noFallbackThroughUnloadedObstructedOrReservedSpace() {
        var book=new Spots.Claims();
        var other=new UUID(1,2);
        var deer=new UUID(2,3);
        var from=Vec3.atBottomCenterOf(pile.south(2));
        cells.put(pile,Blocks.SNOW.defaultBlockState());
        cells.put(pile.south(2).below(),Blocks.AIR.defaultBlockState());
        cells.put(pile.north(2).above(2),Blocks.STONE.defaultBlockState());
        missing=pile.west(2);
        assertTrue(book.claim(pile.east(),SaigaRoute.STAND,other,1,0));
        assertNull(RedDeerSalt.reserve(ground,from,book,deer,RandomSource.create(7),1));
        assertEquals(1,book.size());
        assertEquals(1,book.holders(pile.east(),SaigaRoute.STAND,deer,1));
        book.release(pile.east(),SaigaRoute.STAND,other);
        var next=RedDeerSalt.reserve(ground,from,book,deer,RandomSource.create(7),2);
        assertNotNull(next);
        assertEquals(pile.east(),next.feet());
        next.release(book,deer);
        assertEquals(0,book.size());
    }
}
