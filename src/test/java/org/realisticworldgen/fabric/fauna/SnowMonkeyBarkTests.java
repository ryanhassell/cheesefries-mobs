package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class SnowMonkeyBarkTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos at=new BlockPos(15,64,8);
    private final Vec3 feet=Vec3.atBottomCenterOf(at);
    private BlockState log=Blocks.SPRUCE_LOG.defaultBlockState();
    private boolean loaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                if(method.getName().equals("hasChunkAt")) return loaded||p.getX()<16;
                assertEquals("getBlockState",method.getName());
                assertTrue(loaded||p.getX()<16,"read an unloaded chunk");
                assertTrue(p.getY()==at.getY()&&p.distManhattan(at)==1,"read beyond adjacent faces");
                return p.equals(at.east())?log:Blocks.AIR.defaultBlockState();
            });

    @Test void onlyExposedBarkWithinReach() {
        var pick=SnowMonkey.barkBeside(level,feet);
        assertNotNull(pick);
        assertEquals(16,pick.face().x);
        assertEquals(feet.z,pick.face().z);
        assertTrue(pick.reachable(level,feet));
        assertNull(SnowMonkey.barkBeside(level,feet.add(.16,0,0)),"too close for the seated pose");
        assertNull(SnowMonkey.barkBeside(level,feet.add(-.2,0,0)));
        log=log.setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        assertNull(SnowMonkey.barkBeside(level,feet));
        log=Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        assertNull(SnowMonkey.barkBeside(level,feet));
        log=Blocks.SPRUCE_PLANKS.defaultBlockState();
        assertNull(SnowMonkey.barkBeside(level,feet));
    }

    @Test void aPickCannotFollowAMovedMonkeyOrSurviveAnUnloadOrReplacement() {
        var pick=SnowMonkey.barkBeside(level,feet);
        assertNotNull(pick);
        assertFalse(pick.reachable(level,feet.add(-.2,0,0)));
        loaded=false;
        assertFalse(pick.reachable(level,feet));
        assertNull(SnowMonkey.barkBeside(level,feet));
        loaded=true;
        log=Blocks.BIRCH_LOG.defaultBlockState();
        assertFalse(pick.reachable(level,feet));
        assertNotNull(SnowMonkey.barkBeside(level,feet));
    }
}
