package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;
import java.util.LinkedHashMap;

/** Exercise the actual generator, placement, entity admission and recount in the disposable test server. */
public class OuterSpawnGameTests {
    @GameTest(maxTicks=240)
    public void outerResidentsSpawnInLiveDimensions(GameTestHelper helper) {
        hold(helper,helper.getLevel().getServer().getLevel(Level.NETHER));
    }

    private static void hold(GameTestHelper helper,ServerLevel level) {
        var at=new BlockPos(40,Math.min(144,level.getMaxY()-3),40);
        boolean added=level.setChunkForced(2,2,true);
        awaitChunk(helper,level,at,added,90);
    }

    private static void awaitChunk(GameTestHelper helper,ServerLevel level,BlockPos at,boolean added,int left) {
        if(left>0&&!level.isPositionEntityTicking(at)) {
            helper.runAfterDelay(1,()->awaitChunk(helper,level,at,added,left-1));
            return;
        }
        try {
            helper.assertTrue(level.isPositionEntityTicking(at),"chunk never ticked in "+level.dimension());
            probe(helper,level,at);
        } finally {
            if(added)level.setChunkForced(2,2,false);
        }
        if(level.dimension()==Level.NETHER)hold(helper,level.getServer().getLevel(Level.END));
        else helper.succeed();
    }

    private static int ambientCount(ServerLevel level,BlockPos at) {
        var chunks=level.getChunkSource();
        var state=NaturalSpawner.createState(17*17,level,(key,accept)->{
            if(key==ChunkPos.pack(at))accept.accept(level.getChunk(2,2));
        },new LocalMobCapCalculator(chunks.chunkMap));
        return state.getMobCategoryCounts().getInt(MobCategory.AMBIENT);
    }

    private static void probe(GameTestHelper helper,ServerLevel level,BlockPos at) {
        boolean nether=level.dimension()==Level.NETHER;
        var floor=(nether?Blocks.NETHERRACK:Blocks.END_STONE).defaultBlockState();
        var original=new LinkedHashMap<BlockPos,BlockState>();
        var bounds=new AABB(at).inflate(6,0,6);
        var player=(ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        // A distance witness only. Connecting a client would request a full player view of terrain.
        player.setServerLevel(level);
        player.snapTo(at.offset(120,0,0),0,0);
        var seen=EnumSet.noneOf(OuterFaunaContent.Species.class);
        helper.assertTrue(level.getEntitiesOfClass(OuterFauna.class,bounds).isEmpty(),"occupied test platform");
        try {
            // Vanilla offsets each first candidate by up to five blocks. These packs are all singles.
            for(var cell:BlockPos.betweenClosed(at.offset(-5,-1,-5),at.offset(5,1,5))) {
                var pos=cell.immutable();
                var state=pos.getY()<at.getY()?floor:Blocks.AIR.defaultBlockState();
                var before=level.getBlockState(pos);
                if(before==state)continue;
                original.put(pos,before);
                level.setBlock(pos,state,Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            }
            var rows=level.getChunkSource().getGenerator().getMobsAt(level,level.structureManager(),MobCategory.AMBIENT,at);
            var biome=level.getBiome(at).unwrapKey().orElseThrow().identifier();
            for(var species:OuterFaunaContent.Species.values())
                helper.assertTrue(VanillaWildlife.contains(rows,species.type)==(species.nether==nether),
                        "live ambient list in "+biome+" for "+species.path);

            int baseline=ambientCount(level,at);
            level.players().add(player);
            // Check the full roster above deterministically. Report which animals the live random
            // rolls actually chose, without requiring any particular distribution or order.
            for(int i=0;i<48&&seen.size()<5;i++) {
                NaturalSpawner.spawnCategoryForPosition(MobCategory.AMBIENT,level,at);
                var live=level.getEntitiesOfClass(OuterFauna.class,bounds);
                if(live.isEmpty())continue;
                if(seen.isEmpty())helper.assertTrue(ambientCount(level,at)==baseline+live.size(),
                        "ambient recount missed natural residents in "+biome);
                for(var mob:live) {
                    helper.assertTrue(mob.species.nether==nether&&mob.isAlive()
                            &&level.getBlockState(mob.blockPosition().below())==floor,"bad natural placement "+mob.species);
                    seen.add(mob.species);
                    mob.discard();
                }
            }
            helper.assertTrue(!seen.isEmpty(),"no natural ambient spawns in "+biome);
            System.out.println("Live natural spawns in "+biome+" "+seen);
        } finally {
            level.players().remove(player);
            for(var mob:level.getEntitiesOfClass(OuterFauna.class,bounds))mob.discard();
            original.forEach((pos,state)->level.setBlock(pos,state,Block.UPDATE_SKIP_ALL_SIDEEFFECTS));
        }
    }
}
