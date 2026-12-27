package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SulfurBedTests {
    private static final BlockPos POOL=new BlockPos(3824,23,-3144);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // Test the additional site predicate only. All original spawnPool checks precede it.
    private boolean accepts(ResourceKey<Biome> biome,Block bed,Block cell,int neighbors,boolean sky,int daylight,int light) {
        var holder=Holder.Reference.createStandAlone(new HolderOwner<Biome>(){},biome);
        var level=(LevelAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelAccessor.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> holder;
                    case "canSeeSky" -> sky;
                    case "getBrightness" -> args[0]==LightLayer.SKY?daylight:light;
                    case "getBlockState" -> {
                        var p=(BlockPos)args[0];
                        if(p.equals(POOL))yield cell.defaultBlockState();
                        if(p.equals(POOL.below()))yield bed.defaultBlockState();
                        assertEquals(POOL.getY(),p.getY());
                        assertEquals(1,p.distManhattan(POOL));
                        boolean water=p.equals(POOL.west())&&neighbors>=1||p.equals(POOL.south())&&neighbors>=2;
                        yield (water?Blocks.WATER:Blocks.SULFUR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method.getName());
                });
        return SquatLobster.sulfurBed(level,POOL);
    }

    @Test void darkPoolOnSulfurInItsNamedBiome() {
        assertTrue(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,2,false,0,0));
        assertTrue(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,2,false,0,7));
        assertFalse(accepts(Biomes.DRIPSTONE_CAVES,Blocks.SULFUR,Blocks.WATER,2,false,0,0));
    }

    @Test void noExpansionToExposedOrLitSites() {
        assertFalse(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,2,true,0,0));
        assertFalse(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,2,false,1,0));
        assertFalse(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,2,false,0,8));
    }

    @Test void noExpansionToPuddlesWaterloggedBlocksOrOtherBeds() {
        for(int n=0;n<=1;n++)assertFalse(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,Blocks.WATER,n,false,0,0));
        for(var block:new Block[]{Blocks.AIR,Blocks.SULFUR,Blocks.OAK_SLAB})
            assertFalse(accepts(Biomes.SULFUR_CAVES,Blocks.SULFUR,block,2,false,0,0));
        for(var bed:new Block[]{Blocks.STONE,Blocks.POTENT_SULFUR,Blocks.MAGMA_BLOCK,Blocks.AIR})
            assertFalse(accepts(Biomes.SULFUR_CAVES,bed,Blocks.WATER,2,false,0,0));
    }
}
