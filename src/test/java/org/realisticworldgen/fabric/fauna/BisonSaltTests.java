package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class BisonSaltTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos face=new BlockPos(15,64,-16);
    private final BisonSalt visit=new BisonSalt(Blocks.CALCITE);
    private final HashMap<BlockPos,BlockState> changes=new HashMap<>();
    private BlockPos missing;
    private int reads;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt" -> !p.equals(missing);
                    case "getBlockState" -> {
                        assertNotEquals(missing,p);
                        reads++;
                        yield changes.getOrDefault(p,(p.equals(face)?Blocks.CALCITE:Blocks.AIR).defaultBlockState());
                    }
                    default -> throw new AssertionError(method.getName());
                };
            });

    @Test void muzzleCanReachTheSameFaceFromEveryDirection() {
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE})for(int yaw=0;yaw<360;yaw+=15) {
            double angle=Math.toRadians(yaw);
            var feet=Vec3.atBottomCenterOf(face.above()).add(.96*scale*Math.sin(angle),0,-.96*scale*Math.cos(angle));
            assertEquals(face,visit.contact(level,feet,yaw,scale));
            assertNull(visit.contact(level,feet.add(0,.125,0),yaw,scale));
            assertNull(visit.contact(level,feet.add(.3,0,0),yaw,scale));
        }
    }

    @Test void noPeekIntoMissingChunkOrThroughCover() {
        var feet=Vec3.atBottomCenterOf(face.above().north());
        missing=face;
        assertNull(visit.contact(level,feet,0,1));
        assertEquals(0,reads);
        missing=face.east().above();
        assertNull(visit.contact(level,feet,0,1));
        missing=null;
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.WHEAT,Blocks.SNOW,Blocks.STONE}) {
            changes.put(face.above(),block.defaultBlockState());
            assertNull(visit.contact(level,feet,0,1));
        }
        changes.clear();
        changes.put(face.above(2).west(),Blocks.STONE.defaultBlockState());
        assertNull(visit.contact(level,feet,0,1));
    }

    @Test void singleLayerClaimsThePileItselfOnlyOnClearSupportedGround() {
        // Same layer property and collision as the registered salt pile.
        var taste=new BisonSalt(Blocks.CALCITE,Blocks.SNOW);
        var pile=face.above();
        var feet=Vec3.atBottomCenterOf(pile.north());
        changes.put(face,Blocks.STONE.defaultBlockState());
        changes.put(pile,Blocks.SNOW.defaultBlockState());
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE}) {
            assertEquals(pile,taste.contact(level,feet,0,scale));
            assertNull(taste.contact(level,feet,90,scale));
            assertNull(taste.contact(level,feet.add(0,0,-1),0,scale));
        }
        assertNull(visit.contact(level,feet,0,1));
        missing=pile.east();
        assertNull(taste.contact(level,feet,0,1));
        missing=null;
        changes.put(pile.above(),Blocks.STONE.defaultBlockState());
        assertNull(taste.contact(level,feet,0,1));
        changes.remove(pile.above());
        for(var floor:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.CACTUS}) {
            changes.put(face,floor.defaultBlockState());
            assertNull(taste.contact(level,feet,0,1));
        }
        changes.put(face,Blocks.CALCITE.defaultBlockState());
        assertEquals(pile,taste.contact(level,feet,0,1));
        for(int n=2;n<=8;n++) {
            changes.put(pile,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n));
            assertNull(taste.contact(level,feet,0,1));
        }
        changes.remove(pile);
        assertEquals(face,taste.contact(level,feet,0,1));
    }

    @Test void noFallbackForMissingOrOrdinaryRock() {
        var feet=Vec3.atBottomCenterOf(face.above().north());
        assertNull(new BisonSalt(null).contact(level,feet,0,1));
        assertNull(new BisonSalt(Blocks.AIR).contact(level,feet,0,1));
        assertEquals(0,reads);
        changes.put(face,Blocks.QUARTZ_BLOCK.defaultBlockState());
        assertNull(visit.contact(level,feet,0,1));
        assertEquals(1,reads);
    }
}
