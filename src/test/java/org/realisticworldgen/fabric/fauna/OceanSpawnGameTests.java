package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.realisticworldgen.fabric.GreatWhales;

import java.lang.reflect.Proxy;

/** Force a vanilla ocean biome without changing the saved test biome palette. All water and
 * block queries, including the complete spawn column, still use the real level. */
public class OceanSpawnGameTests {
    @GameTest
    public void largeCetaceansNeedRoomInVanillaOceans(GameTestHelper helper) {
        var level=helper.getLevel();
        var ocean=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DEEP_OCEAN);
        var view=(ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->{
                    if(method.getName().equals("getBiome")) return ocean;
                    return method.invoke(level,args);
                });
        var bottom=helper.absolutePos(new BlockPos(2,15,2));
        var saved=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        try {
            for(int i=-1;i<=22;i++) {
                var site=bottom.above(i);
                saved.put(site,level.getBlockState(site));
                level.setBlock(site,(i==-1?Blocks.STONE:Blocks.AIR).defaultBlockState(),2);
            }
            for(int depth=1;depth<=22;depth++) {
                level.setBlock(bottom.above(depth-1),Blocks.WATER.defaultBlockState(),2);
                for(int y:new int[]{0,depth/2,depth-1}) {
                    var site=bottom.above(y);
                    helper.assertTrue(allowed(view,GreatWhales.WHALE,site)==(depth>=22),
                            "whale at depth "+depth+" offset "+y);
                    helper.assertTrue(allowed(view,GreatWhales.ORCA,site)==(depth>=12),
                            "orca at depth "+depth+" offset "+y);
                }
            }
            level.setBlock(bottom.above(11),Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED,true),2);
            helper.assertFalse(allowed(view,GreatWhales.WHALE,bottom.above(14)),"a waterlogged slab splits the column");
            helper.assertFalse(allowed(view,GreatWhales.ORCA,bottom.above(6)),"shallow water under a slab");
        } finally {
            saved.forEach((site,state)->level.setBlock(site,state,2));
        }
        helper.succeed();
    }

    private static boolean allowed(ServerLevelAccessor view,EntityType<?> type,BlockPos pos) {
        return VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,pos,view.getLevel().getRandom(),()->false);
    }
}
