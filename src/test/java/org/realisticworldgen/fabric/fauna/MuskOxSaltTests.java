package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxSaltTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos face=new BlockPos(15,64,0);
    private final HashMap<BlockPos,BlockState> blocks=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        return switch(method.getName()) {
            case "hasChunkAt" -> !p.equals(missing);
            case "getBlockState" -> {
                assertNotEquals(missing,p);
                yield blocks.getOrDefault(p,(p.getY()<64?Blocks.DIRT:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });
    private final SaigaRoute.Sites ground=new SaigaRoute.Sites(level,Blocks.CALCITE,Blocks.SNOW);

    @Test void aSingleStepOnLevelGroundKeepsTheHerdClose() {
        assertNull(MuskOxSalt.stance(null,Vec3.ZERO));
        for(int layers=0;layers<=2;layers++)for(var side:Direction.Plane.HORIZONTAL) {
            var salt=layers==0?face.below():face;
            var feet=face.relative(side);
            var from=Vec3.atBottomCenterOf(feet);
            var candidate=new SaigaRoute.Site(salt,feet,from,layers);
            var site=MuskOxSalt.stance(candidate,from);
            if(layers==2) {assertNull(site);continue;}
            assertNotNull(site);
            assertEquals(layers==0?1.15:1.43,site.stand().distanceTo(Vec3.atBottomCenterOf(face)),.0001);
            assertNotNull(MuskOxSalt.stance(candidate,site.stand().relative(side,.749)));
            assertNull(MuskOxSalt.stance(candidate,site.stand().relative(side,.751)));
            assertNull(MuskOxSalt.stance(candidate,site.stand().add(0,.02,0)));
        }
    }

    @Test void retainBothClaimsOnlyAtAnUnobstructedDryFace() {
        var from=Vec3.atBottomCenterOf(face.north());
        var first=new UUID(0,1);
        var second=new UUID(0,2);
        var claims=new Spots.Claims();
        blocks.put(face,Blocks.SNOW.defaultBlockState());
        var site=MuskOxSalt.stance(ground.reserve(from,claims,first,RandomSource.create(44),0),from);
        assertNotNull(site);
        assertTrue(MuskOxSalt.clear(ground,site));
        assertNull(ground.reserve(from,claims,second,RandomSource.create(44),0));
        missing=face.east();
        assertFalse(MuskOxSalt.clear(ground,site));
        missing=null;
        blocks.put(face.east().above(),Blocks.STONE.defaultBlockState());
        assertFalse(MuskOxSalt.clear(ground,site));
        blocks.remove(face.east().above());
        blocks.put(face.north(2).below(),Blocks.MAGMA_BLOCK.defaultBlockState());
        assertFalse(MuskOxSalt.clear(ground,site));
        blocks.remove(face.north(2).below());
        blocks.put(face,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,2));
        assertFalse(ground.valid(site));
        site.release(claims,first);
        var next=ground.reserve(from,claims,second,RandomSource.create(44),1);
        assertNotNull(next);
        assertEquals(site.feet(),next.feet());
        next.release(claims,second);
    }
}
