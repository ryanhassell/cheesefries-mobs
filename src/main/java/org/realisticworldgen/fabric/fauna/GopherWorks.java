package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Optional planet stocking. Only a live animal can disturb the soil. */
public final class GopherWorks {
    private GopherWorks() {}

    /** The column rule of the animal: plains, sunflower plains, savanna or prairie potholes at the surface, and not the mole's meadow. */
    public static boolean habitat(ServerLevel level,PlanetModel planet,int x,int z) {
        if(!level.isLoaded(new BlockPos(x,64,z))) return false;
        var at=new BlockPos(x,Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
        var biome=level.getBiome(at);
        if(!(biome.is(Biomes.PLAINS)||biome.is(Biomes.SUNFLOWER_PLAINS)||biome.is(Biomes.SAVANNA)||biome.is(FaunaBiomes.PRAIRIE_POTHOLES))) return false;
        return columnRule(true,MobSpawns.moleMeadowColumn(planet,x,z));
    }
    /** The column rule, pure: the gopher's biome clause holds and the mole's meadow does not. */
    static boolean columnRule(boolean biomeClause,boolean moleMeadow) {return biomeClause&&!moleMeadow;}

    public static void onLook(ServerLevel level,ServerPlayer player,PlanetModel planet) {
        var random=level.getRandom();
        if(player.isSpectator()||random.nextInt(80)!=0)return;
        if(!level.getEntitiesOfClass(PocketGopher.class,player.getBoundingBox().inflate(32)).isEmpty())return;
        for(int i=0;i<6;i++) {
            int x=player.getBlockX()+random.nextInt(41)-20,z=player.getBlockZ()+random.nextInt(41)-20;
            if(!habitat(level,planet,x,z))continue;
            var cell=new BlockPos(x,Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
            if(!GopherContent.digSite(level,cell)||player.distanceToSqr(x+.5,cell.getY(),z+.5)<36)continue;
            var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
            if(gopher==null)return;
            gopher.snapTo(x+.5,cell.getY(),z+.5,random.nextFloat()*360F,0);
            if(level.noCollision(gopher)&&level.addFreshEntity(gopher))return;
        }
    }
}
