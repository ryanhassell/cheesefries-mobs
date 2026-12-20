package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SaigaSaltTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos spot=new BlockPos(15,64,-16);
    private final Vec3 from=Vec3.atBottomCenterOf(spot.west(2));
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private BlockPos unloaded;
    private final Spots.Claims claims=new Spots.Claims();
    private final UUID first=new UUID(2,3),second=new UUID(5,6);

    // As in the elephant fixture, use vanilla equivalents of halite and the layered pile.
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        BlockPos p=(BlockPos)args[0];
        return switch(method.getName()) {
            case "hasChunkAt" -> !p.equals(unloaded);
            case "getBlockState" -> {
                assertNotEquals(unloaded,p);
                yield map.getOrDefault(p,(p.getY()<64?Blocks.DIRT:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });
    private final SaigaRoute.Sites sites=new SaigaRoute.Sites(level,Blocks.CALCITE,Blocks.SNOW);
    private SaigaRoute.Site find(UUID who) {
        return sites.reserve(from,claims,who,RandomSource.create(19),50);
    }

    @Test void oneVisitorReservesTheSaltAndStandingPlaceThenFreesBoth() {
        map.put(spot.below(),Blocks.CALCITE.defaultBlockState());
        var site=find(first);
        assertNotNull(site);
        assertEquals(spot.west(),site.feet());
        assertEquals(1,claims.holders(spot.below(),LooseSpots.LICK,second,50));
        assertEquals(1,claims.holders(site.feet(),SaigaRoute.STAND,second,50));
        assertNull(find(second));
        site.release(claims,first);
        assertEquals(0,claims.holders(site.feet(),SaigaRoute.STAND,second,51));
        assertEquals(site,find(second));
    }

    @Test void reachFollowsDryLayersAndAnyChangeInvalidatesThePose() {
        for(int n=1;n<=3;n++) {
            map.put(spot,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n));
            var site=find(first);
            assertNotNull(site);
            assertEquals(n,site.layers());
            assertTrue(site.planted(site.stand()));
            assertFalse(site.planted(site.stand().add(.04,0,0)));
            assertFalse(site.planted(site.stand().add(0,.02,0)));
            assertTrue(sites.valid(site));
            map.put(spot,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n+1));
            assertFalse(sites.valid(site));
            site.release(claims,first);
        }
        assertNull(find(first));
    }

    @Test void neighboursCannotChooseTheSameStandingSpaceBetweenTwoPiles() {
        var other=spot.west(2);
        map.put(spot,Blocks.SNOW.defaultBlockState());
        var middle=Vec3.atBottomCenterOf(spot.west());
        var a=sites.reserve(middle,claims,first,RandomSource.create(27),50);
        assertNotNull(a);
        assertEquals(spot.west(),a.feet());
        map.put(other,Blocks.SNOW.defaultBlockState());
        var b=sites.reserve(middle,claims,second,RandomSource.create(27),50);
        assertNotNull(b);
        assertEquals(other,b.salt());
        assertNotEquals(a.feet(),b.feet());
    }

    @Test void noStopForOrdinaryRockMissingColumnsOrUnsafeFooting() {
        assertNull(find(first));
        map.put(spot,Blocks.CALCITE.defaultBlockState());
        assertNull(find(first));
        map.put(spot.below(),Blocks.CALCITE.defaultBlockState());
        assertNull(find(first));
        map.clear();
        map.put(spot.below(),Blocks.CALCITE.defaultBlockState());
        unloaded=spot.below();
        assertNull(find(first));
        unloaded=null;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
            map.put(spot.relative(side).below(),Blocks.MAGMA_BLOCK.defaultBlockState());
        assertNull(find(first));
        map.put(spot.west().below(),Blocks.DIRT.defaultBlockState());
        map.put(spot.west(),Blocks.WATER.defaultBlockState());
        assertNull(find(first));
        map.remove(spot.west());
        assertNotNull(find(first));
    }
}
