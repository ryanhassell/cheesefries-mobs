package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxBrowseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos plant=new BlockPos(-16,70,16);
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        boolean loaded=missing==null||!p.atY(70).equals(missing);
        return switch(method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> {
                assertTrue(loaded);
                yield cells.getOrDefault(p,(p.getY()<70?Blocks.COARSE_DIRT:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });

    @Test void muzzleHasToMeetTheShrubAtTheRightHeightAndDistance() {
        cells.put(plant,Blocks.BUSH.defaultBlockState());
        for(boolean calf:new boolean[]{false,true})for(int yaw=0;yaw<360;yaw+=45) {
            double angle=Math.toRadians(yaw),reach=(calf?14:25)/16.0;
            var feet=Vec3.atBottomCenterOf(plant).add(Math.sin(angle)*reach,0,-Math.cos(angle)*reach);
            assertEquals(plant,MuskOx.shrubAt(level,feet,yaw,1,calf));
            assertNull(MuskOx.shrubAt(level,feet,yaw,1,!calf));
            assertNull(MuskOx.shrubAt(level,feet,yaw+180,1,calf));
            assertNull(MuskOx.shrubAt(level,feet.add(.34,0,0),yaw,1,calf));
            assertNull(MuskOx.shrubAt(level,feet.add(0,.1,0),yaw,1,calf));
            assertNull(MuskOx.shrubAt(level,feet,yaw,2,calf));
        }
    }

    @Test void livingDwarfShrubOnOpenDryGroundOnly() {
        var feet=new Vec3(-15.5,70,15);
        for(var block:List.of(Blocks.DEAD_BUSH,Blocks.SHORT_GRASS,Blocks.SWEET_BERRY_BUSH,Blocks.AZALEA,Blocks.WATER)) {
            cells.put(plant,block.defaultBlockState());
            assertNull(MuskOx.shrubAt(level,feet,0,1,false));
        }
        cells.put(plant,Blocks.BUSH.defaultBlockState());
        for(var obstacle:List.of(plant.above(),plant.north(),plant.north().above(),plant.below())) {
            cells.put(obstacle,(obstacle.equals(plant.below())?Blocks.WATER:Blocks.STONE).defaultBlockState());
            assertNull(MuskOx.shrubAt(level,feet,0,1,false));
            cells.remove(obstacle);
        }
        missing=plant;
        assertNull(MuskOx.shrubAt(level,feet,0,1,false));
        missing=plant.north();
        assertNull(MuskOx.shrubAt(level,feet,0,1,false));
    }
}
