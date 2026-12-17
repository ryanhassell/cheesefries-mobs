package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.BearDens;
import org.realisticworldgen.planet.BearDens.Stock;

import java.util.ArrayList;
import java.util.List;

public final class BearDenFamilies {
    private BearDenFamilies() {}

    public enum Sex {FEMALE,MALE,ANY}

    /** One bear of a family, as data. {@code mother} is an index into the plan (-1 for none), {@code condition} -1 keeps the entity's own. */
    public record Member(Sex sex,boolean expecting,float condition,boolean baby,int age,int mother,int x,int y,int z,
                         boolean asleep,boolean persistent,boolean ownDen) {}

    /** The condition of a sow in her den, of a lone boar, and of a lone young bear (5.4a). */
    public static final float SOW_CONDITION=.8F,BOAR_CONDITION=.8F,YOUNG_CONDITION=.6F;

    /** The family a stock puts in a den. {@code bed} is the cell above the bed head, {@code nook} the cells a cub lies on (a den with none puts them
     *  on the bed cell: the cub goal re-chooses its spot beside her at runtime). {@code denSeason} is whether it is the time of year to be
     *  asleep; a family met out of season stands awake in its chamber and walks out by its own AI. {@code phase} is the local year phase
     *  (the cubs' age), {@code litterRoll} 0 to 19 ({@link BrownBear#litterOf}). Every bear is persistent and owns the den. */
    public static List<Member> plan(Stock stock,int[] bed,List<int[]> nook,boolean denSeason,float phase,int litterRoll) {
        var out=new ArrayList<Member>(4);
        switch(stock) {
            case EMPTY -> {}
            case SOW_WITH_CUBS -> {
                out.add(adult(Sex.FEMALE,false,SOW_CONDITION,bed,denSeason));
                int litter=BrownBear.litterOf(Math.floorMod(litterRoll,20));
                for(int i=0;i<litter;i++) {
                    int[] at=nook.isEmpty()?bed:nook.get(i%nook.size());
                    out.add(new Member(Sex.ANY,false,-1F,true,BrownBear.cubSpawnAge(phase),0,at[0],at[1],at[2],denSeason,true,true));
                }
            }
            // A pregnant sow is only pregnant in the season she is asleep in; out of it the entity's own year decides.
            case EXPECTING_SOW -> out.add(adult(Sex.FEMALE,denSeason,SOW_CONDITION,bed,denSeason));
            case LONE_BOAR -> out.add(adult(Sex.MALE,false,BOAR_CONDITION,bed,denSeason));
            case LONE_YOUNG -> out.add(adult(Sex.FEMALE,false,YOUNG_CONDITION,bed,denSeason));
        }
        return List.copyOf(out);
    }
    private static Member adult(Sex sex,boolean expecting,float condition,int[] at,boolean asleep) {
        return new Member(sex,expecting,condition,false,0,-1,at[0],at[1],at[2],asleep,true,true);
    }

    /** A cub born in the den (BrownBear#giveBirth), through the same record the generator's cubs use, so a born cub is persistent and owns the
     *  den by the same code path. Born asleep beside her. */
    public static Member bornCub(int x,int y,int z,float phase) {
        return new Member(Sex.ANY,false,-1F,true,BrownBear.cubSpawnAge(phase),-1,x,y,z,true,true,true);
    }

    /** Whether the chunk (chunk coordinates) places this den's family: the one holding the bed head, so exactly one chunk does, once. */
    public static boolean placesFamily(BearDens.Den den,int chunkX,int chunkZ) {return BearDens.holdsBedHead(den,chunkX,chunkZ);}

    /** The cells of a den's family: the bed cell is the cell above the bed head, the nook cells are {@link BearDens#nookCells}. */
    public static List<Member> planDen(BearDens.Den den,boolean denSeason,float phase,int litterRoll) {
        return plan(BearDens.stock(den),den.bed(),BearDens.nookCells(den),denSeason,phase,litterRoll);
    }
    /** The litter roll of a den, 0 to 19, from its stock seed (not the stock's own bits). */
    public static int litterRollOf(BearDens.Den den) {return (int)Math.floorMod(org.realisticworldgen.planet.Noise.mix(BearDens.stockSeed(den)^0x1B873593L),20L);}

    // ---------------------------------------------------------------- the stand check (BEAR-DENS 3.4: the family's cell reads the actual blocks)

    /** A read-only view of the blocks, so the check below needs no level. Returns null for a cell it cannot read (that cell fails). */
    @FunctionalInterface public interface BlockReader {net.minecraft.world.level.block.state.BlockState get(int x,int y,int z);}

    /** Whether a bear can stand and lie at (x,y,z): the cell and the cell above it have no collision shape and no fluid, and the cell below is
     *  {@code den_bedding} (the carve can leave the alcove or nook as rock beside a liquid, or refuse a chest, a spawner or bedrock). */
    public static boolean canStand(BlockReader blocks,int x,int y,int z) {
        var floor=blocks.get(x,y-1,z);
        if(floor==null||!floor.is(BearDenContent.DEN_BEDDING)) return false;
        for(int dy=0;dy<=1;dy++) {
            var s=blocks.get(x,y+dy,z);
            if(s==null||!s.getFluidState().isEmpty()||!s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty()) return false;
        }
        return true;
    }

    /** Whether the block column (x,z) lies in the chunk (chunk coordinates). */
    public static boolean inChunk(int x,int z,int chunkX,int chunkZ) {return Math.floorDiv(x,16)==chunkX&&Math.floorDiv(z,16)==chunkZ;}

    /** A reader that sees only the one chunk and returns null (the cell fails the stand check) everywhere else, so no family member is ever placed
     *  outside the bed-head chunk: nook cells reach four blocks from the bed head and cross the chunk edge when it lies within four of it. */
    public static BlockReader confinedTo(int chunkX,int chunkZ,BlockReader inner) {
        return (x,y,z)->inChunk(x,z,chunkX,chunkZ)?inner.get(x,y,z):null;
    }

    /** The members that can stand where the plan put them. A member that fails is skipped; if the first (the sow, or the lone bear) fails, nobody is
     *  placed, so no cub is orphaned. Mother indexes stay valid because the mother is always member 0 and always kept. */
    public static List<Member> admit(List<Member> members,BlockReader blocks) {
        if(members.isEmpty()||!canStand(blocks,members.get(0).x(),members.get(0).y(),members.get(0).z())) return List.of();
        var out=new ArrayList<Member>(members.size());
        out.add(members.get(0));
        for(int i=1;i<members.size();i++) {var m=members.get(i);if(canStand(blocks,m.x(),m.y(),m.z())) out.add(m);}
        return List.copyOf(out);
    }

    // ---------------------------------------------------------------- the thin shell (BD-11 calls it from PlanetChunkGenerator.spawnOriginalMobs)

    /** Whether it is the time of year for the family at {@code bed} to be asleep, read from the planet model and a season tick ALONE, so it is safe on a
     *  worldgen worker (BD-11's thread-safety verdict: {@link FaunaClimate#at} is server-thread only and is NOT used here). */
    public static boolean denSeasonAt(org.realisticworldgen.planet.PlanetModel model,long seasonTick,BlockPos bed) {
        var air=FaunaClimate.atModel(model,seasonTick,bed);
        return BrownBear.denningAt(air.localPhase(),SOW_CONDITION,air.tWeek(),air.annualMean(),air.mode());
    }

    /** Places the families of the dens whose bed head lies in the chunk being finished, as real entities into the proto chunk (5.4a). Runs on a worldgen
     *  worker, so it reads only the region, the planet model and {@link Seasons#tick} (documented safe on any thread): never {@code FaunaClimate#at}, a
     *  {@code ServerLevel} chunk or entity lookup, or the weather clock's saved data. */
    public static void place(WorldGenRegion region,BearDens dens) {
        var c=region.getCenter();
        var model=org.realisticworldgen.fabric.mob.MobSpawns.planet(region);
        if(model==null) return;
        for(var den:dens.in(c.getMinBlockX(),c.getMinBlockZ())) {
            if(!placesFamily(den,c.x(),c.z())) continue;
            var bedCell=den.bed();
            var bed=new BlockPos(bedCell[0],bedCell[1],bedCell[2]);
            long tick=Seasons.tick(region);
            float phase=FaunaClimate.atModel(model,tick,bed).localPhase();
            boolean denSeason=denSeasonAt(model,tick,bed);
            // Every member stays in this chunk: addFreshEntity files an entity under the chunk holding its cell, and on a neighbour that is already a
            // FULL LevelChunk that call is a silent no-op (LevelChunk.addEntity just returns), so a cub there would be adopted and then vanish.
            var members=admit(planDen(den,denSeason,phase,litterRollOf(den)),confinedTo(c.x(),c.z(),(x,y,z)->region.getBlockState(new BlockPos(x,y,z))));
            var made=new ArrayList<BrownBear>(members.size());
            for(var m:members) {
                var bear=BrownBearContent.BROWN_BEAR.create(region.getLevel(),EntitySpawnReason.STRUCTURE);
                if(bear==null) {made.add(null);continue;}
                var at=new BlockPos(m.x(),m.y(),m.z());
                bear.snapTo(m.x()+.5,m.y(),m.z()+.5,Math.floorMod(den.id*47,360),0F);
                bear.finalizeSpawn(region,region.getCurrentDifficultyAt(at),EntitySpawnReason.STRUCTURE,null);
                bear.settle(m,bed);
                if(m.mother()>=0&&m.mother()<made.size()&&made.get(m.mother())!=null) made.get(m.mother()).adopt(bear);
                made.add(bear);
            }
            for(var bear:made) if(bear!=null) region.addFreshEntity(bear);
        }
    }
}
