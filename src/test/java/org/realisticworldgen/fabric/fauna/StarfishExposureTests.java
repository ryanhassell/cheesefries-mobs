package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.PlanetModel;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.StarfishExposure.*;

class StarfishExposureTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sevenArmsBelongOnlyToAnExplicitNewPurpleDecision() {
        var id="starfish";
        assertEquals(java.util.List.of("red","blue","ochre_orange","ochre_purple","shiny"),
                WildlifeMorphs.forms().get(id));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        var entry=FieldMarks.get(id,"shiny");
        assertEquals("Seven-armed",entry.label());
        assertEquals("ochre_purple",entry.host());
        assertEquals("https://inverts.wallawalla.edu/Echinodermata/Class%20Asteroidea/Pisaster_ochraceus.html",
                entry.reference());
        assertFalse(entry.lore()||entry.relative());
        assertEquals(entry.label(),RarePattern.get(id).label());
        assertEquals(entry.label(),WildlifeChecklist.label("starfish.shiny"));
        for(var variant:Starfish.Variant.values()) {
            var nativeKey=variant.name().toLowerCase(java.util.Locale.ROOT);
            assertNull(WildlifeMorphs.skinPalette(id,nativeKey));
            assertNotNull(FieldMarks.describe(id,nativeKey));
        }
        assertEquals(0,ShinyCharm.starfishCoat(null));
        for(int raw=Byte.MIN_VALUE;raw<=Byte.MAX_VALUE;raw++)
            assertEquals(raw==16?ShinyCharm.SHINY:0,ShinyCharm.starfishCoat((byte)raw),"slot "+raw);

        // A complete block of 1000 standard residues inside one native purple colour band.
        int natural=0,withCharm=0;
        for(int low=66000;low<67000;low++) {
            var uuid=new UUID(0x53544152,low);
            assertEquals(Starfish.Variant.OCHRE_PURPLE,Starfish.variantOf(Double.NaN,uuid));
            long draw=ShinyCharm.roll(uuid,false);
            if(draw==0) natural++;
            if(draw==0||ShinyCharm.bonusCandidate(draw)) withCharm++;
        }
        assertEquals(1,natural);
        assertEquals(4,withCharm);
    }

    @Test void shelterOnlyShiftsOneCoolOrangeSlotAndSkipsUnneededLookups() {
        int purple=0,orange=0;
        double cool=Math.nextDown(Starfish.WARM);
        for(int bits=0;bits<4;bits++) for(int band=0;band<8;band++) {
            var id=new UUID((long)band<<8,(long)bits<<16);
            for(double thermal:new double[]{Starfish.WARM,1,Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY})
                assertEquals(Starfish.variantOf(thermal,id),Starfish.settlementVariant(thermal,id,()->fail("no coast lookup")));
            var usual=Starfish.variantOf(cool,id);
            assertEquals(usual,Starfish.settlementVariant(cool,id,()->false));
            int[] checks={0};
            var local=Starfish.settlementVariant(cool,id,()->{checks[0]++;return true;});
            assertEquals(usual==local?0:1,checks[0]);
            if(usual!=local) {
                assertEquals(Starfish.Variant.OCHRE_ORANGE,usual);
                assertEquals(Starfish.Variant.OCHRE_PURPLE,local);
            }
            if(local==Starfish.Variant.OCHRE_PURPLE) purple++;
            if(local==Starfish.Variant.OCHRE_ORANGE) orange++;
        }
        assertEquals(18,purple);
        assertEquals(14,orange);
    }

    @Test void lowFetchNeedsACoastalTidePoolAtSeaLevel() {
        var config=new PlanetConfig(12288,32,8,.50,1.35,.25,63,PlanetConfig.Topology.BOUNDED,true,.4,.5);
        var planet=new PlanetModel(847,config);
        var pool=new BlockPos(1264,63,-2320);
        assertTrue(Starfish.shelteredCoast(planet,pool)); // stony shore
        assertTrue(Starfish.shelteredCoast(planet,new BlockPos(1648,62,3952))); // beach
        assertFalse(Starfish.shelteredCoast(planet,new BlockPos(-5328,63,2480))); // open stony shore
        assertFalse(Starfish.shelteredCoast(planet,new BlockPos(-4496,63,-2448))); // low fetch, deep seabed
        assertFalse(Starfish.shelteredCoast(planet,pool.above()));
        assertFalse(Starfish.shelteredCoast(planet,pool.below(3)));
        assertFalse(Starfish.shelteredCoast(null,pool));
    }

    private static final class Pool {
        final BlockPos cell=new BlockPos(-1,62,16);
        boolean loaded=true;
        BlockState water=Blocks.WATER.defaultBlockState();
        BlockState bed=Blocks.STONE.defaultBlockState();
        int reads;
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    if(method.getName().equals("hasChunkAt")) {
                        assertEquals(cell,args[0]);
                        return loaded;
                    }
                    assertTrue(loaded,"read an unloaded cell");
                    if(method.getName().equals("getBlockState")&&cell.below().equals(args[0])) return bed;
                    assertEquals(cell,args[0]);
                    reads++;
                    return switch(method.getName()) {
                        case "getFluidState" -> water.getFluidState();
                        case "getBlockState" -> water;
                        default -> throw new AssertionError(method.getName());
                    };
                });

        StarfishExposure check(StarfishExposure prior,boolean wall) {
            return prior.sample(level,cell,wall,p->level.getFluidState(p).is(Fluids.WATER));
        }
    }

    @Test void wallStarsClearTheBedBeforeNaturalAdmission() {
        for(int y:new int[]{62,63,64,-33}) for(var face:Direction.Plane.HORIZONTAL) {
            var cell=new BlockPos(-1,y,16);
            var box=FlatSprite.wallBox(Starfish.wallCentre(cell,face),face,Starfish.SIZE);
            // A full support block is checked by exact AABB intersection during natural placement.
            assertEquals((double)y,box.minY,face+" at "+y);
            assertFalse(box.intersects(new AABB(cell.below())));
            assertFalse(box.intersects(new AABB(cell.relative(face.getOpposite()))));
            assertTrue(box.intersects(new AABB(cell)));
        }
    }

    @Test void twoIntervalsInAirThenGoneEvenIfWatched() {
        assertEquals(40,FlatSprite.CHECK_EVERY);
        for(boolean wall:new boolean[]{true,false}) {
            Pool pool=new Pool();
            var state=pool.check(UNSEEN,wall);
            assertEquals(WET,state);
            pool.water=Blocks.AIR.defaultBlockState();
            for(var expected:new StarfishExposure[]{CURLED,DRYING,LOST}) {
                state=pool.check(state,wall);
                assertEquals(expected,state);
                assertEquals(expected!=LOST,state.curled());
                assertEquals(expected!=LOST,Starfish.stays(state!=LOST,true,Starfish.MAX_AGE,true));
            }
        }
    }

    @Test void aRefillReleasesTheArmAndResetsTheAllowance() {
        Pool pool=new Pool();
        for(var previous:new StarfishExposure[]{CURLED,DRYING}) {
            var wet=pool.check(previous,true);
            assertEquals(WET,wet);
            assertFalse(wet.curled());
            pool.water=Blocks.AIR.defaultBlockState();
            assertEquals(CURLED,pool.check(wet,true));
            pool.water=Blocks.WATER.defaultBlockState();
        }
    }

    @Test void noDryPlacementOrResurrection() {
        Pool pool=new Pool();
        pool.water=Blocks.AIR.defaultBlockState();
        assertEquals(LOST,pool.check(UNSEEN,false));
        pool.water=Blocks.WATER.defaultBlockState();
        assertEquals(LOST,pool.check(LOST,true));
    }

    @Test void lavaIceAndSolidFillNeverCountAsAir() {
        Pool pool=new Pool();
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.LAVA,Blocks.ICE,Blocks.STONE}) {
            pool.water=block.defaultBlockState();
            for(var previous:new StarfishExposure[]{WET,CURLED,DRYING})
                assertEquals(LOST,pool.check(previous,false));
        }
    }

    @Test void anUnloadedPoolNeitherDriesNorRefreshesAWallSprite() {
        Pool pool=new Pool();
        pool.loaded=false;
        for(var prior:values()) assertEquals(prior,pool.check(prior,true));
        assertEquals(0,pool.reads);
        pool.loaded=true;
        pool.water=Blocks.AIR.defaultBlockState();
        assertEquals(LOST,pool.check(DRYING,true));
    }

    @Test void steadyWaterNeedsOnlyTheOriginalFluidRead() {
        Pool pool=new Pool();
        var state=UNSEEN;
        for(int i=0;i<100;i++) state=pool.check(state,false);
        assertEquals(WET,state);
        assertEquals(100,pool.reads);
    }

    @Test void losingTheBedOrAgingOutStillWins() {
        Pool pool=new Pool();
        pool.water=Blocks.AIR.defaultBlockState();
        var state=pool.check(WET,false);
        assertTrue(state.curled());
        assertTrue(Starfish.stays(state!=LOST,Starfish.bedHolds(pool.level,pool.cell),40,false));
        pool.bed=Blocks.AIR.defaultBlockState();
        assertFalse(Starfish.stays(state!=LOST,Starfish.bedHolds(pool.level,pool.cell),40,true));
        assertFalse(Starfish.stays(state!=LOST,true,Starfish.MAX_AGE,false));
    }
}
