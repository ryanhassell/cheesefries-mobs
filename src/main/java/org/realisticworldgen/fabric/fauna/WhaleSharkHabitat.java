package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Terrain checks are independent of entity and item registration. */
public final class WhaleSharkHabitat {
    private WhaleSharkHabitat() {}

    @FunctionalInterface interface Reef {boolean at(int x,int z);}
    static boolean nearReef(double depth,double warmth,int x,int z,Reef reef) {
        if(depth<20||depth>60||warmth<MobSpawns.REEF_WARMEST_BAR)return false;
        for(int r=24;r<=48;r+=24) {
            int d=r==24?17:34;
            if(reef.at(x+r,z)||reef.at(x-r,z)||reef.at(x,z+r)||reef.at(x,z-r)
                    ||reef.at(x+d,z+d)||reef.at(x-d,z+d)||reef.at(x+d,z-d)||reef.at(x-d,z-d))return true;
        }
        return false;
    }
    public static boolean reefEdgeColumn(PlanetModel planet,int x,int z) {
        if(planet==null)return false;
        double depth=planet.config.seaLevel()-planet.column(x,z).height();
        return depth>=20&&depth<=60&&nearReef(depth,MobSpawns.thermal(planet,x,z),x,z,
                (rx,rz)->MobSpawns.reefKelpColumn(planet,rx,rz));
    }
}
