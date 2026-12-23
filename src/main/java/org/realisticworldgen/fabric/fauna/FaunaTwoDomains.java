package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.IceShelves;
import org.realisticworldgen.planet.PlanetModel;

public final class FaunaTwoDomains {
    private FaunaTwoDomains() {}

    /** grass top with sky, a trunk within 16 (column half). */
    public static boolean meadowColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.meadowColumn(planet,blockX,blockZ);}
    /** grass top with sky, a trunk within 16 (block half). */
    public static boolean inMeadow(ServerLevel level,BlockPos pos) {return MobSpawns.inMeadow(level,pos);}

    /** SF2-10 (BIRDS-NESTS 2.11, A5): a robin is stocked only where it can breed: the meadow rule AND a hollow-bearing wood within its
     *  28-block nest reach (column half). */
    public static boolean robinColumn(PlanetModel planet,int blockX,int blockZ) {
        return meadowColumn(planet,blockX,blockZ)&&hollowWoodNear(planet,blockX,blockZ);
    }
    /** The meadow's block test (block half): the wood is a column question, answered by the model. */
    public static boolean inRobin(ServerLevel level,BlockPos pos) {return inMeadow(level,pos);}
    /** The nest reach of the robin and the hummingbird, and the two radii the wood is sampled at. */
    public static final int HOLLOW_REACH=28,HOLLOW_NEAR=14;
    /** Whether {@link org.realisticworldgen.planet.TreeHollows#rate} is above zero at the column or at eight points on a ring of
     *  {@link #HOLLOW_NEAR} and {@link #HOLLOW_REACH} (alternating): nine pure model reads, early out at the first hit. */
    public static boolean hollowWoodNear(PlanetModel planet,int blockX,int blockZ) {
        return hollowWoodNear((x,z)->org.realisticworldgen.planet.TreeHollows.rate(planet,x,z)>=org.realisticworldgen.planet.TreeHollows.FLOOR,blockX,blockZ);
    }
    /** The same probe over any wood test (x, z), so a test pins the reach and the bearings on a synthetic wood. */
    public static boolean hollowWoodNear(java.util.function.BiPredicate<Integer,Integer> wood,int blockX,int blockZ) {
        if(wood.test(blockX,blockZ)) return true;
        for(int k=0;k<8;k++) {
            double r=k%2==0?HOLLOW_NEAR:HOLLOW_REACH,a=k*Math.PI/4;
            if(wood.test(blockX+(int)Math.round(r*Math.cos(a)),blockZ+(int)Math.round(r*Math.sin(a)))) return true;
        }
        return false;
    }

    /** grass/podzol/coarse dirt/moss/leaf litter, a trunk or bush within 6 (column half). */
    public static boolean hedgeColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.hedgeColumn(planet,blockX,blockZ);}
    /** grass/podzol/coarse dirt/moss/leaf litter, a trunk or bush within 6 (block half). */
    public static boolean inHedge(ServerLevel level,BlockPos pos) {return MobSpawns.inHedge(level,pos);}

    /** meadow and soft soil, not a pothole (column half). */
    public static boolean moleMeadowColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.moleMeadowColumn(planet,blockX,blockZ);}
    /** meadow and soft soil, not a pothole (block half). */
    public static boolean inMoleMeadow(ServerLevel level,BlockPos pos) {return MobSpawns.inMoleMeadow(level,pos);}

    /** pondColumn within 16, thermal [-.30,.30] (column half). */
    public static boolean snakePondColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.snakePondColumn(planet,blockX,blockZ);}
    /** pondColumn within 16, thermal [-.30,.30] (block half). */
    public static boolean inSnakePond(ServerLevel level,BlockPos pos) {return MobSpawns.inSnakePond(level,pos);}

    /** fresh margin river/lake, a perch over 1-3 deep water, an earth face within 16 (column half). */
    public static boolean kingfisherColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.kingfisherColumn(planet,blockX,blockZ);}
    /** fresh margin river/lake, a perch over 1-3 deep water, an earth face within 16 (block half). */
    public static boolean inKingfisher(ServerLevel level,BlockPos pos) {return MobSpawns.inKingfisher(level,pos);}

    /** BN 2.11: a bird that nests in a tree hollow is stocked only where a hollow-bearing wood lies within its 28-block nest reach: the column's own
     *  {@code TreeHollows.rate} and eight points, four at radius 14 and four at radius 28 (nine pure model reads), any one above zero. */
    public static boolean hollowReach(java.util.function.ToDoubleBiFunction<Integer,Integer> rate,int blockX,int blockZ) {
        if(rate.applyAsDouble(blockX,blockZ)>0) return true;
        for(int r:new int[]{14,28}) {
            if(rate.applyAsDouble(blockX+r,blockZ)>0||rate.applyAsDouble(blockX-r,blockZ)>0
                    ||rate.applyAsDouble(blockX,blockZ+r)>0||rate.applyAsDouble(blockX,blockZ-r)>0) return true;
        }
        return false;
    }
    /** {@link #hollowReach} over the planet's own hollow rate. */
    public static boolean hollowReach(PlanetModel planet,int blockX,int blockZ) {
        return hollowReach((x,z)->org.realisticworldgen.planet.TreeHollows.rate(planet,x,z),blockX,blockZ);
    }
    /** a flower in BLOOM within 8 (column half). */
    public static boolean bloomColumn(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.bloomColumn(planet,blockX,blockZ)&&MobSpawns.hollowWoodNear(planet,blockX,blockZ);
    }
    /** a flower in BLOOM within 8 (block half). */
    public static boolean inBloom(ServerLevel level,BlockPos pos) {return MobSpawns.inBloom(level,pos);}

    /** slot canyon / tower karst / stone forest / crag; air beside a stone face 3+ high (column half). */
    public static boolean wrenWallColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.wrenWallColumn(planet,blockX,blockZ);}
    /** slot canyon / tower karst / stone forest / crag; air beside a stone face 3+ high (block half). */
    public static boolean inWrenWall(ServerLevel level,BlockPos pos) {return MobSpawns.inWrenWall(level,pos);}

    /** potholes / lomas / stony desert / grazed grassland; open bare ground (column half). */
    public static boolean owlGroundColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.owlGroundColumn(planet,blockX,blockZ);}
    /** potholes / lomas / stony desert / grazed grassland; open bare ground (block half). */
    public static boolean inOwlGround(ServerLevel level,BlockPos pos) {return MobSpawns.inOwlGround(level,pos);}

    /** tundra / cold range above treeline / patterned ground / thermokarst (column half). */
    public static boolean ptarmiganColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.ptarmiganColumn(planet,blockX,blockZ);}
    /** tundra / cold range above treeline / patterned ground / thermokarst (block half). */
    public static boolean inPtarmigan(ServerLevel level,BlockPos pos) {return MobSpawns.inPtarmigan(level,pos);}

    /** tiankeng / tower karst / stone forest; a roost ceiling with sky within 16 (column half). */
    public static boolean swiftletCaveColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.swiftletCaveColumn(planet,blockX,blockZ);}
    /** tiankeng / tower karst / stone forest; a roost ceiling with sky within 16 (block half). */
    public static boolean inSwiftletCave(ServerLevel level,BlockPos pos) {return MobSpawns.inSwiftletCave(level,pos);}

    /** The terrain column measures the seabed. A floating shelf has a separate, exposed surface. */
    static boolean buntingShelf(IceShelves.At ice) {
        return ice!=null&&ice.part()==IceShelves.Part.SHELF&&!ice.crack()&&ice.water()==Integer.MIN_VALUE
                &&Math.ceil(ice.keel())>Math.floor(ice.ground())+1;
    }
    public static boolean buntingColumn(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.buntingColumn(planet,blockX,blockZ)||buntingShelf(IceShelves.of(planet).at(blockX,blockZ));
    }
    static boolean buntingSurface(IceShelves.At ice,int floorY,BlockState floor) {
        return buntingShelf(ice)&&floorY==ice.top()&&(floor.is(Blocks.SNOW_BLOCK)||floor.is(Blocks.ICE)
                ||floor.is(Blocks.PACKED_ICE)||floor.is(Blocks.BLUE_ICE));
    }
    /** Retain the stock row's daylight gate and the inland open-ground checks. */
    public static boolean inBunting(ServerLevel level,BlockPos pos) {
        if(MobSpawns.inBunting(level,pos)) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null||!MobSpawns.freeCell(level,pos)||!level.canSeeSky(pos)) return false;
        return buntingSurface(IceShelves.of(planet).at(pos.getX(),pos.getZ()),pos.getY()-1,level.getBlockState(pos.below()));
    }

    /** cold sea 12+ deep or open water in a frozen sea (column half). */
    public static boolean krillSeaColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.krillSeaColumn(planet,blockX,blockZ);}
    /** cold sea 12+ deep or open water in a frozen sea (block half). */
    public static boolean inKrillSea(ServerLevel level,BlockPos pos) {return MobSpawns.inKrillSea(level,pos);}

    /** natron / soda lake or salar water (column half). */
    public static boolean brineWaterColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.brineWaterColumn(planet,blockX,blockZ);}
    /** natron / soda lake or salar water (block half). */
    public static boolean inBrineWater(ServerLevel level,BlockPos pos) {return MobSpawns.inBrineWater(level,pos);}

    /** glacier or ice shelf; top of ice with sky (column half). */
    public static boolean iceWormColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.iceWormColumn(planet,blockX,blockZ);}
    /** glacier or ice shelf; top of ice with sky (block half). */
    public static boolean inIceWorm(ServerLevel level,BlockPos pos) {return MobSpawns.inIceWorm(level,pos);}

    /** BEACH strand; wet sand within 1 of the water (column half). */
    public static boolean swashColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.swashColumn(planet,blockX,blockZ);}
    /** BEACH strand; wet sand within 1 of the water (block half). */
    public static boolean inSwash(ServerLevel level,BlockPos pos) {return MobSpawns.inSwash(level,pos);}

    /** stony shore or beach; shallow water over stone or a wall (column half). */
    public static boolean tidePoolColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.tidePoolColumn(planet,blockX,blockZ);}
    /** stony shore or beach; shallow water over stone or a wall (block half). */
    public static boolean inTidePool(ServerLevel level,BlockPos pos) {return MobSpawns.inTidePool(level,pos);}

    /** ocean 3-30 deep over rock, gravel, cobble or kelp (column half). */
    public static boolean rockySeabedColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.rockySeabedColumn(planet,blockX,blockZ);}
    /** ocean 3-30 deep over rock, gravel, cobble or kelp (block half). */
    public static boolean inRockySeabed(ServerLevel level,BlockPos pos) {return MobSpawns.inRockySeabed(level,pos);}

    /** ocean 2-12 deep beside seagrass or kelp (column half). */
    public static boolean seagrassColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.seagrassColumn(planet,blockX,blockZ);}
    /** ocean 2-12 deep beside seagrass or kelp (block half). */
    public static boolean inSeagrass(ServerLevel level,BlockPos pos) {return MobSpawns.inSeagrass(level,pos);}

    /** warm ocean beside coral, or a kelp forest (column half). */
    public static boolean reefKelpColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.reefKelpColumn(planet,blockX,blockZ);}
    /** warm ocean beside coral, or a kelp forest (block half). */
    public static boolean inReefKelp(ServerLevel level,BlockPos pos) {return MobSpawns.inReefKelp(level,pos);}

    /** hydrothermal vents; water beside a smoker chimney (column half). */
    public static boolean ventChimneyColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.ventChimneyColumn(planet,blockX,blockZ);}
    /** hydrothermal vents; water beside a smoker chimney (block half). */
    public static boolean inVentChimney(ServerLevel level,BlockPos pos) {return MobSpawns.inVentChimney(level,pos);}

    /** bioluminescent bay water 2+ deep (column half). */
    public static boolean bioBayColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.bioBayColumn(planet,blockX,blockZ);}
    /** bioluminescent bay water 2+ deep (block half). */
    public static boolean inBioBay(ServerLevel level,BlockPos pos) {return MobSpawns.inBioBay(level,pos);}

    /** brine water 0.2 to 1.5 deep, or its shore (column half). */
    public static boolean flamingoColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.flamingoColumn(planet,blockX,blockZ);}
    /** brine water 0.2 to 1.5 deep, or its shore (block half). */
    public static boolean inFlamingo(ServerLevel level,BlockPos pos) {return MobSpawns.inFlamingo(level,pos);}

    /** oasis pool or hot spring water, never a geyser (column half). */
    public static boolean pupfishColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.pupfishColumn(planet,blockX,blockZ);}
    /** oasis pool or hot spring water, never a geyser (block half). */
    public static boolean inPupfish(ServerLevel level,BlockPos pos) {return MobSpawns.inPupfish(level,pos);}

    /** hyperarid desert / gypsum dunes / yardangs; sand top (column half). */
    public static boolean fennecColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.fennecColumn(planet,blockX,blockZ);}
    /** hyperarid desert / gypsum dunes / yardangs; sand top (block half). */
    public static boolean inFennec(ServerLevel level,BlockPos pos) {return MobSpawns.inFennec(level,pos);}

    /** gypsum dunes / hyperarid desert; a dune flank (column half). */
    public static boolean duneColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.duneColumn(planet,blockX,blockZ);}
    /** gypsum dunes / hyperarid desert; a dune flank (block half). */
    public static boolean inDune(ServerLevel level,BlockPos pos) {return MobSpawns.inDune(level,pos);}

    /** hot and wet; jungle or tiankeng / tower karst floor under a canopy (column half). */
    public static boolean rainforestColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.rainforestColumn(planet,blockX,blockZ);}
    /** hot and wet; jungle or tiankeng / tower karst floor under a canopy (block half). */
    public static boolean inRainforest(ServerLevel level,BlockPos pos) {return MobSpawns.inRainforest(level,pos);}

    /** tepui summit rock (column half). */
    public static boolean tepuiSummitColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.tepuiSummitColumn(planet,blockX,blockZ);}
    /** tepui summit rock (block half). */
    public static boolean inTepuiSummit(ServerLevel level,BlockPos pos) {return MobSpawns.inTepuiSummit(level,pos);}

    /** fynbos plant or the ground beside one (column half). */
    public static boolean fynbosColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.fynbosColumn(planet,blockX,blockZ);}
    /** fynbos plant or the ground beside one (block half). */
    public static boolean inFynbos(ServerLevel level,BlockPos pos) {return MobSpawns.inFynbos(level,pos);}

    /** hot spring or geyser basin in a cell whose coldest daily mean is below 0 C (column half). */
    public static boolean snowMonkeyColumn(PlanetModel planet,int blockX,int blockZ) {return MobSpawns.snowMonkeyColumn(planet,blockX,blockZ);}
    /** hot spring or geyser basin in a cell whose coldest daily mean is below 0 C (block half). */
    public static boolean inSnowMonkey(ServerLevel level,BlockPos pos) {return MobSpawns.inSnowMonkey(level,pos);}

    /** The names of every rule, in the order of design 2.0.2: a test asserts each has both halves. */
    public static final java.util.List<String> RULES=java.util.List.of("meadow","hedge","moleMeadow","snakePond","kingfisher","bloom","wrenWall","owlGround","ptarmigan","swiftletCave","bunting","krillSea","brineWater","iceWorm","swash","tidePool","rockySeabed","seagrass","reefKelp","ventChimney","bioBay","flamingo","pupfish","fennec","dune","rainforest","tepuiSummit","fynbos","snowMonkey");
}
