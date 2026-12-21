package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraGrazeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos grass=new BlockPos(-16,70,16);
    private BlockState top=Blocks.SHORT_GRASS.defaultBlockState(),soil=Blocks.DIRT.defaultBlockState();
    private boolean loaded=true;
    private int reads;
    private final LevelReader bank=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt"->loaded;
                case "getBlockState"->{
                    assertTrue(loaded);
                    reads++;
                    assertTrue(grass.equals(args[0])||grass.below().equals(args[0]));
                    yield grass.equals(args[0])?top:soil;
                }
                default->throw new AssertionError(method);
            });

    @Test void facesThePatchUnderTheMuzzle() {
        for(int turn=0;turn<4;turn++) {
            float yaw=90F*turn;
            var feet=Vec3.atBottomCenterOf(grass.relative(net.minecraft.core.Direction.fromYRot(yaw).getOpposite()));
            assertEquals(grass,Capybara.mouth(feet,yaw));
            assertNotEquals(grass,Capybara.mouth(feet,yaw+180));
        }
    }

    @Test void grassTuftsAndUncoveredTurfHaveDistinctClaims() {
        assertEquals(grass,Capybara.grass(bank,grass));
        top=Blocks.TALL_GRASS.defaultBlockState();
        assertEquals(grass,Capybara.grass(bank,grass));
        top=Blocks.AIR.defaultBlockState();
        assertNull(Capybara.grass(bank,grass));
        soil=Blocks.GRASS_BLOCK.defaultBlockState();
        assertEquals(grass.below(),Capybara.grass(bank,grass));
        for(var cover:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.WHEAT,Blocks.FIRE,Blocks.STONE,Blocks.SNOW}) {
            top=cover.defaultBlockState();
            assertNull(Capybara.grass(bank,grass));
        }
    }

    @Test void skipUnsupportedAndUnloadedGrass() {
        soil=Blocks.AIR.defaultBlockState();
        assertNull(Capybara.grass(bank,grass));
        loaded=false;
        reads=0;
        assertNull(Capybara.grass(bank,grass));
        assertEquals(0,reads);
    }
}
