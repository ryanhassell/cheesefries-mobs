package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;
import static org.junit.jupiter.api.Assertions.*;

class MoleCrabSwashTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos here=new BlockPos(15,63,6),wet=here.east().below(),dry=here.south();
    private final UUID crab=new UUID(1,3);
    private final Spots.Claims claims=new Spots.Claims();
    private final HashMap<BlockPos,Block> blocks=new HashMap<>();
    private boolean beach=true;
    private int missing=44,reads,biomes;
    private final LevelAccessor level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getSeaLevel"->63;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBiome"->{
                    biomes++;
                    yield Holder.Reference.createStandAlone(new HolderOwner<Biome>(){},beach?Biomes.BEACH:Biomes.RIVER);
                }
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    reads++;
                    yield blocks.getOrDefault(pos,Blocks.AIR).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private void shore() {
        blocks.put(here.below(),Blocks.SAND);
        blocks.put(wet,Blocks.WATER);
        blocks.put(wet.below(),Blocks.GRAVEL);
        blocks.put(dry.below(),Blocks.RED_SAND);
        blocks.put(dry.below().west(),Blocks.WATER);
    }

    private boolean at(BlockPos p) {return MoleCrabSwash.accepts(level,p);}

    private BlockPos pick(BlockPos from,Predicate<BlockPos> crowded,long now) {
        return MoleCrabSwash.pick(level,from,crab,RandomSource.create(23),claims,now,this::at,crowded);
    }

    @Test void vanillaBeachOffersTheHopThatThePlanetOnlyRuleMisses() {
        shore();
        assertTrue(VanillaHabitats.accepts("mole_crab","beach"));
        assertNull(MobSpawns.planet(level));
        assertFalse(MobSpawns.inSwash(level,wet));
        assertTrue(at(here));
        assertTrue(at(wet));
        assertTrue(at(dry));
    }

    @Test void oneHopOutAndOneBackPreferTheOtherSideOfTheSwash() {
        shore();
        assertEquals(wet,pick(here,p->false,0));
        assertEquals(1,claims.holders(wet.below(),MoleCrab.CLAIM_KIND,null,0));
        assertTrue(reads<160);
        var next=pick(wet,p->false,400);
        assertTrue(here.equals(next)||dry.equals(next));
        assertTrue(MoleCrab.hopRange(wet,next));
    }

    @Test void theSameChoiceRespectsThePairedSitePredicate() {
        shore();
        var paired=MoleCrabSwash.pick(level,here,crab,RandomSource.create(7),claims,0,dry::equals,p->false);
        assertEquals(dry,paired);
        assertNull(MoleCrabSwash.pick(level,here,crab,RandomSource.create(7),claims,400,p->false,p->false));
        assertEquals(0,biomes);
    }

    @Test void occupiedWaterFallsBackToTheWetBank() {
        shore();
        assertEquals(dry,pick(here,wet::equals,0));
        assertNull(pick(here,p->true,400));
    }

    @Test void anotherCrabsClaimWinsEvenOnThePreferredSide() {
        shore();
        assertTrue(claims.claim(wet.below(),MoleCrab.CLAIM_KIND,new UUID(1,4),1,0));
        assertEquals(dry,pick(here,p->false,1));
        assertEquals(1,claims.holders(wet.below(),MoleCrab.CLAIM_KIND,null,1));
    }

    @Test void noHopInlandOnRockOrOutsideTheBeach() {
        shore();
        beach=false;
        assertNull(pick(here,p->false,0));
        beach=true;
        blocks.put(wet.below(),Blocks.STONE);
        blocks.remove(dry.below().west());
        assertNull(pick(here,p->false,400));
        for(var floor:new Block[]{Blocks.RED_SAND,Blocks.SAND,Blocks.GRAVEL,Blocks.CLAY}) {
            blocks.put(wet.below(),floor);
            assertTrue(at(wet));
        }
    }

    @Test void exposedWaterOnlyAtTheShoreline() {
        shore();
        for(var obstacle:new Block[]{Blocks.ICE,Blocks.WATER,Blocks.STONE}) {
            blocks.put(wet.above(),obstacle);
            assertFalse(at(wet));
        }
        blocks.clear();
        for(int y:new int[]{60,64}) {
            var floor=new BlockPos(15,y,6);
            blocks.put(floor,Blocks.SAND);
            blocks.put(floor.above(),Blocks.WATER);
            assertFalse(at(floor.above()));
        }
    }

    @Test void aWallOrClosedDiagonalStopsTheHop() {
        shore();
        assertTrue(MoleCrabSwash.clear(level,here,here.north(2)));
        blocks.put(here.north(),Blocks.STONE);
        assertFalse(MoleCrabSwash.clear(level,here,here.north(2)));
        assertFalse(MoleCrabSwash.clear(level,here,here.north().east()));
        blocks.put(here.north(),Blocks.LAVA);
        assertFalse(MoleCrabSwash.clear(level,here,here.north(2)));
    }

    @Test void unloadedMarginSkipsBiomeWetSandAndSwashLookups() {
        shore();
        missing=1;
        assertFalse(MoleCrabSwash.ready(level,here,1));
        assertFalse(at(wet));
        assertFalse(at(here));
        assertNull(pick(here,p->false,0));
        assertEquals(0,biomes);
    }

    @Test void noLongJumpEvenWithAGenerousSitePredicate() {
        shore();
        for(var remote:new BlockPos[]{here,here.north(3),here.west().above(2),here.south(2).east(2)})
            assertNull(MoleCrabSwash.pick(level,here,crab,RandomSource.create(23),claims,0,remote::equals,p->false));
    }

    @Test void oneLocalQueryCoversEveryLegalCrowdBox() {
        var area=MoleCrabSwash.crowdBox(here).inflate(MoleCrab.HOP_MAX,MoleCrab.HOP_UP_DOWN,MoleCrab.HOP_MAX);
        for(int x=-2;x<=2;x++)for(int y=-1;y<=1;y++)for(int z=-2;z<=2;z++) {
            var to=here.offset(x,y,z);
            if(!MoleCrab.hopRange(here,to))continue;
            var box=MoleCrabSwash.crowdBox(to);
            assertTrue(area.minX<=box.minX&&area.minY<=box.minY&&area.minZ<=box.minZ);
            assertTrue(area.maxX>=box.maxX&&area.maxY>=box.maxY&&area.maxZ>=box.maxZ);
        }
    }

    @Test void cycleStillHasOneOpportunityAndAFullBurial() {
        var random=RandomSource.create(191);
        for(int i=0;i<64;i++) {
            int out=MoleCrab.outFor(random),buried=MoleCrab.buriedFor(random);
            assertTrue(out>=30&&out<=60);
            assertTrue(buried>=300&&buried<=800);
            assertEquals(out/2,MoleCrab.hopAtOf(out));
        }
    }
}
