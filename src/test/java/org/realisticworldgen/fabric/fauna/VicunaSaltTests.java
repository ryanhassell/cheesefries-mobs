package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;
import static org.junit.jupiter.api.Assertions.*;

class VicunaSaltTests {
    @Test void anEmptySearchReadsOnlyTheTwoCandidateHeightsAndSkipsUnloadedColumns() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        int[] reads={0};
        var ground=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->{
                    BlockPos pos=(BlockPos)args[0];
                    return switch(method.getName()) {
                        case "hasChunkAt"->pos.getX()<16;
                        case "getBlockState"->{
                            assertTrue(pos.getX()<16);
                            assertTrue(pos.getY()==63||pos.getY()==64);
                            reads[0]++;
                            yield (pos.getY()==63?Blocks.DIRT:Blocks.AIR).defaultBlockState();
                        }
                        default->throw new AssertionError(method.getName());
                    };
                });
        var sites=new SaigaRoute.Sites(ground,Blocks.CALCITE,Blocks.SNOW);
        assertNull(sites.reserve(new Vec3(15.5,64,-.5),new Spots.Claims(),new UUID(5,7),RandomSource.create(12),0));
        assertTrue(reads[0]>0&&reads[0]<=2*11*6);
    }

    @Test void aCenteredStanceKeepsTheSameFaceAndFootClaims() {
        var cell=new BlockPos(15,64,-16);
        for(int layers=0;layers<=3;layers++)for(var side:Direction.Plane.HORIZONTAL) {
            var salt=layers==0?cell.below():cell;
            var feet=cell.relative(side);
            var saiga=new SaigaRoute.Site(salt,feet,Vec3.atBottomCenterOf(cell).relative(side,.845),layers);
            var site=VicunaSaltGoal.center(saiga);
            assertEquals(salt,site.salt());
            assertEquals(feet,site.feet());
            assertEquals(layers,site.layers());
            assertEquals(1,site.stand().distanceTo(Vec3.atBottomCenterOf(cell)),.0001);
            assertTrue(VicunaSaltGoal.planted(site.stand().relative(side,.079),site.stand()));
            assertFalse(VicunaSaltGoal.planted(site.stand().relative(side,.081),site.stand()));
            assertFalse(VicunaSaltGoal.planted(site.stand().add(0,.01,0),site.stand()));
        }
    }
}
