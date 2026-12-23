package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.IceShelves;
import static org.realisticworldgen.fabric.fauna.SmallFaunaStock.*;
import static org.junit.jupiter.api.Assertions.*;

class IceWormHabitatTests {
    private static IceShelves.At ice(IceShelves.Part part,double bed,boolean crack,int water) {
        return new IceShelves.At(null,part,87.5,34.2,bed,0,0,crack,null,water,0,false,0,null);
    }

    @Test void buntingsVisitOnlyTheFirmExposedTopOfAFloatingShelf() {
        int dry=Integer.MIN_VALUE;
        var shelf=ice(IceShelves.Part.SHELF,7,false,dry);
        assertTrue(FaunaTwoDomains.buntingShelf(shelf));
        assertFalse(FaunaTwoDomains.buntingShelf(null));
        assertFalse(FaunaTwoDomains.buntingShelf(ice(IceShelves.Part.BERG,7,false,dry)));
        assertFalse(FaunaTwoDomains.buntingShelf(ice(IceShelves.Part.APRON,7,false,dry)));
        assertFalse(FaunaTwoDomains.buntingShelf(ice(IceShelves.Part.SHELF,34,false,dry)));
        assertFalse(FaunaTwoDomains.buntingShelf(ice(IceShelves.Part.SHELF,7,true,dry)));
        assertFalse(FaunaTwoDomains.buntingShelf(ice(IceShelves.Part.SHELF,7,false,87)));
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.ICE,Blocks.PACKED_ICE,Blocks.BLUE_ICE,Blocks.SNOW_BLOCK}) {
            assertTrue(FaunaTwoDomains.buntingSurface(shelf,87,block.defaultBlockState()));
            assertFalse(FaunaTwoDomains.buntingSurface(shelf,33,block.defaultBlockState()));
        }
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.POWDER_SNOW,Blocks.WATER,Blocks.STONE,Blocks.AIR})
            assertFalse(FaunaTwoDomains.buntingSurface(shelf,87,block.defaultBlockState()));
    }

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void polarSpeciesCanStandInASingleDustingButNeverInAPowderDrift() {
        var snow=Blocks.SNOW.defaultBlockState();
        for(String id:new String[]{"ice_worm","ptarmigan","bunting_flock","stoat","frostling"}) {
            assertTrue(VanillaWildlife.snowAtFeet(id,snow));
            assertFalse(VanillaWildlife.snowAtFeet(id,snow.setValue(SnowLayerBlock.LAYERS,2)));
            assertFalse(VanillaWildlife.snowAtFeet(id,Blocks.POWDER_SNOW.defaultBlockState()));
            assertFalse(VanillaWildlife.snowAtFeet(id,Blocks.SNOW_BLOCK.defaultBlockState()));
        }
        assertFalse(VanillaWildlife.snowAtFeet("lizard",snow));
    }

    @Test void daylightWeatherFollowsEachWormAcrossTheShowerEdge() {
        var dry=new BlockPos(15,80,0);
        var wet=dry.east(8);
        for(var phase:new Precipitation[]{Precipitation.SNOW,Precipitation.RAIN}) {
            BlockRule weather=(level,p)->FaunaTwoRows.Gate.iceWormOpen(
                    IceWorm.dim(6000,IceWorm.wetPhase(p.equals(wet)?phase:Precipitation.NONE)),-2);
            var worms=new Species("ice_worm","ice_worm",MobCategory.MISC,Pool.ICE_WORMS,Spot.LAND,
                    null,(level,p)->p.getY()==80,weather,24,6,3,6,8,32);
            assertTrue(worms.readyNear(null,dry));
            assertTrue(worms.acceptsAt(null,wet,false));
            assertTrue(worms.readyNear(null,wet));
            assertFalse(worms.acceptsAt(null,dry,false));
            assertTrue(worms.acceptsAt(null,dry,true));
            assertFalse(worms.acceptsAt(null,wet.above(),true));

            boolean falling=IceWorm.wetPhase(phase);
            assertTrue(IceWorm.stays(IceWorm.openOnIce(false,6000,falling,-2),true));
            assertFalse(IceWorm.daylightRetreat(80,true,false,6000,falling,-2));
            assertTrue(IceWorm.daylightRetreat(80,true,false,6000,IceWorm.wetPhase(Precipitation.NONE),-2));
            for(double air:new double[]{-8,6})assertFalse(FaunaTwoRows.Gate.iceWormOpen(falling,air));
        }
    }

    @Test void otherSpeciesStillCheckTimeOnlyAtThePlayer() {
        var player=new BlockPos(0,65,0);
        var row=new Species("other","other",MobCategory.MISC,Pool.SHARED,Spot.LAND,
                null,(level,p)->true,(level,p)->p.equals(player),4,2,1,2,8,32);
        assertTrue(row.readyNear(null,player));
        assertFalse(row.readyNear(null,player.east()));
        assertTrue(row.acceptsAt(null,player.east(),false));
    }

    @Test void fixedBiomesAndPlanetWeatherKeepDifferentTemperatureRules() {
        for(String biome:new String[]{"frozen_peaks","ice_spikes","deep_frozen_ocean","frozen_ocean"})
            assertTrue(VanillaHabitats.accepts("ice_worm",biome));
        assertFalse(VanillaHabitats.accepts("ice_worm","desert"));
        for(double fixed:new double[]{-22.5,7.5}) {
            assertTrue(IceWorm.openOnIce(true,18000,false,fixed));
            assertFalse(IceWorm.openOnIce(true,6000,false,fixed));
            assertTrue(IceWorm.openOnIce(true,6000,true,fixed));
            assertFalse(IceWorm.openOnIce(false,18000,false,fixed));
        }
        assertTrue(IceWorm.openOnIce(false,18000,false,-2));
        assertFalse(IceWorm.stays(true,false));
    }
}
