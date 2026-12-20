package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Optional planet stocking. Only a live animal can disturb the soil. */
public final class GopherWorks {
    private static final int VISIT_RADIUS=32;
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

    // The visit must be visible to the next count, even when the player is underground.
    static boolean inRange(AABB playerBox,Vec3 player,Vec3 site) {
        return playerBox.inflate(VISIT_RADIUS).contains(site)&&player.distanceToSqr(site)>=36;
    }

    static boolean fitsPeer(AABB playerBox,Vec3 player,Vec3 site,AABB incoming,
                            java.util.function.Predicate<AABB> occupied) {
        if(player.distanceToSqr(site)<36)return false;
        var watch=playerBox.inflate(VISIT_RADIUS);
        return !watch.intersects(incoming)||!occupied.test(watch);
    }

    public static void onLook(ServerLevel level,ServerPlayer player,PlanetModel planet) {
        var random=level.getRandom();
        if(!player.isAlive()||player.isSpectator()||random.nextInt(80)!=0)return;
        java.util.function.Predicate<AABB> occupied=box->!level.getEntitiesOfClass(PocketGopher.class,box).isEmpty();
        if(occupied.test(player.getBoundingBox().inflate(VISIT_RADIUS)))return;
        candidates:
        for(int i=0;i<6;i++) {
            int x=player.getBlockX()+random.nextInt(41)-20,z=player.getBlockZ()+random.nextInt(41)-20;
            if(!habitat(level,planet,x,z))continue;
            var cell=new BlockPos(x,Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
            var site=Vec3.atBottomCenterOf(cell);
            if(!inRange(player.getBoundingBox(),player.position(),site)||!GopherContent.digSite(level,cell))continue;
            var incoming=GopherContent.POCKET_GOPHER.getSpawnAABB(site.x,site.y,site.z);
            for(var peer:level.players()) {
                if(peer==player||!peer.isAlive()||peer.isSpectator())continue;
                if(!fitsPeer(peer.getBoundingBox(),peer.position(),site,incoming,occupied))continue candidates;
            }
            var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
            if(gopher==null)return;
            gopher.snapTo(x+.5,cell.getY(),z+.5,random.nextFloat()*360F,0);
            if(level.noCollision(gopher)&&level.addFreshEntity(gopher))return;
        }
    }
}
