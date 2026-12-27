package org.realisticworldgen.fabric.mob;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.CragLife;
import org.realisticworldgen.fabric.DuckContent;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.HermitCrab;
import org.realisticworldgen.fabric.HeronContent;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.PackIceLife;
import org.realisticworldgen.fabric.PenguinContent;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.ShoreLife;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.StreamLife;
import org.realisticworldgen.fabric.WoodlandLife;
import org.realisticworldgen.fabric.fauna.LynxContent;
import org.realisticworldgen.fabric.fauna.MeerkatContent;
import org.realisticworldgen.fabric.fauna.MoreFaunaContent;
import org.realisticworldgen.fabric.fauna.RaccoonContent;
import org.realisticworldgen.fabric.fauna.SnowshoeHareContent;
import org.realisticworldgen.planet.PlanetModel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Runtime top-ups for land and shore species on planet worlds.
 *
 *  <p><b>Why.</b> The mod's land animals are CREATURE and persistent: a cap of ten is filled by cows and sheep at chunk
 *  generation, so a mod animal that is killed, or that the player walked away from, is almost never replaced. This stock
 *  tops each species up round every player at runtime, in worlds that already exist.
 *
 *  <p><b>What a look does</b> (every {@link #LOOK_EVERY} ticks per player, staggered, planet levels only, never a
 *  spectator), one box query counts the table's species within {@link #COUNT_RADIUS}. An overlapping
 *  group also checks each affected player's box at most once per look. Existing animals
 *  and other players' groups occupy the same {@link #AREA_LIMIT} places. Try the largest relative
 *  shortfall first, rotating ties. One successful plan admits one group. The independent
 *  {@link #CEILING} limits the player's own live placements, including groups left behind.
 *
 *  <p>Tagged animals skip vanilla's mob caps. Vanilla despawn and save rules are adjusted by the
 *  Stocked mixins. A family member added by finalizeSpawn counts in the next area scan.
 *
 *  <p>No brown bear row: bears are real den animals (BEAR-DENS) and a stocked bear would adopt dens and bring a litter. */
public final class LandStock {
    private LandStock() {}

    /** The scoreboard tag every stocked body carries (and its young: {@link #inherit}). */
    public static final String TAG="rwg_stocked";
    /** Ticks between one player's looks, and the stagger between players. */
    public static final int LOOK_EVERY=100,STAGGER=17;
    /** The box the species are counted in: horizontally, and above and below the player. */
    public static final int COUNT_RADIUS=48,COUNT_VERTICAL=24;
    /** Live limit for a travelling player, including groups left behind until they despawn. */
    public static final int CEILING=46;
    /** Shared by everyone looking at the same area. Leave room for a full wildebeest herd (14)
     *  alongside ten resident animals. Already-present animals count even if another route placed them. */
    public static final int AREA_LIMIT=24;
    /** Candidate columns shared by one look, and the most one species spends of them. */
    public static final int TRIES=24,TRIES_PER_SPECIES=8;
    /** Nothing is put down within this many blocks of any player. */
    public static final int KEEP_OFF=16;
    /** The domain cache's cell, its refresh period, and how far the four extra sample columns lie from the player. */
    public static final int CELL=16,DOMAIN_EVERY=1200,SAMPLE_OFFSET=24;
    /** How far a flock or herd's members lie from its first. */
    public static final int FLOCK_SPREAD=6;

    // ---------------------------------------------------------------- the table

    /** When a species is put down. The fine rules already gate the hour where they care; only the glider asks here. */
    public enum When {
        ANY,DAY,NIGHT;
        public boolean allows(boolean dark) {return this==ANY||(this==NIGHT)==dark;}
    }
    /** A species' habitat on the model. One call can sample an entire ring of columns. */
    @FunctionalInterface public interface Domain {boolean at(PlanetModel planet,int blockX,int blockZ);}

    /** One row. {@code spread} 1 puts the group on neighbouring cells (the crayfish pattern); larger puts it within that
     *  many blocks of the first member (a herd or a flock). */
    public record Row(String name,Supplier<EntityType<?>> type,Domain domain,When when,int most,int atOnce,int groupMin,
                      int groupMax,int spread,int ringMin,int ringMax) {
        public Row {
            if(most<1||atOnce<1||groupMin<1||groupMax<groupMin||ringMin<0||ringMax<=ringMin)
                throw new IllegalArgumentException("bad row "+name);
        }
        /** The fraction of this row still wanted when {@code already} are in the box. */
        public double shortfall(int already) {return Math.max(0,most-already)/(double)most;}
    }

    private static Row row(String name,Supplier<EntityType<?>> type,Domain domain,int most,int atOnce,int gMin,int gMax,
                           int spread,int ringMin,int ringMax) {
        return new Row(name,type,domain,When.ANY,most,atOnce,gMin,gMax,spread,ringMin,ringMax);
    }
    private static final int NEAR_MIN=16,NEAR_MAX=32,FAR_MIN=24,FAR_MAX=40;

    /** The rows before MORE FAUNA, in the order of the design's table. No brown bear. The types are read on first use, so
     *  reading the table does not touch the registry. */
    private static final List<Row> BASE=List.of(
        row("squirrel",()->WoodlandLife.SQUIRREL,MobSpawns::nutWoodColumn,4,2,1,2,1,NEAR_MIN,NEAR_MAX),
        row("woodpecker",()->WoodlandLife.WOODPECKER,MobSpawns::deadWoodColumn,2,1,1,1,1,NEAR_MIN,NEAR_MAX),
        row("heron",()->HeronContent.HERON,MobSpawns::freshMarginColumn,2,1,1,1,1,NEAR_MIN,NEAR_MAX),
        row("duck",()->DuckContent.DUCK,MobSpawns::potholeColumn,6,3,2,3,1,NEAR_MIN,NEAR_MAX),
        row("crab",()->ShoreLife.CRAB,(p,x,z)->MobSpawns.strandColumn(p,x,z,Crab.ABOVE_SEA,Crab.BELOW_SEA),
            6,3,1,3,1,NEAR_MIN,NEAR_MAX),
        row("hermit crab",()->ShoreLife.HERMIT_CRAB,
            (p,x,z)->MobSpawns.strandColumn(p,x,z,HermitCrab.ABOVE_SEA,HermitCrab.BELOW_SEA),4,2,1,2,1,NEAR_MIN,NEAR_MAX),
        row("dung beetle",()->SavannaLife.DUNG_BEETLE,MobSpawns::grazedGrasslandColumn,5,3,1,3,1,NEAR_MIN,NEAR_MAX),
        row("pangolin",()->SavannaLife.PANGOLIN,MobSpawns::moundSavannaColumn,1,1,1,1,1,NEAR_MIN,NEAR_MAX),
        // TM-B1: the giant anteater, by day, in the country a colony is within 192 blocks of (so it can be met on the empty savanna).
        new Row("giant anteater",()->SavannaLife.GIANT_ANTEATER,MobSpawns::anteaterColumn,When.DAY,1,1,1,1,1,NEAR_MIN,NEAR_MAX),
        new Row("sugar glider",()->GliderContent.SUGAR_GLIDER,MobSpawns::gliderWoodColumn,When.NIGHT,5,3,2,3,1,
            NEAR_MIN,NEAR_MAX),
        row("platypus",()->org.realisticworldgen.fabric.PlatypusContent.PLATYPUS,
                MobSpawns::otterBankColumn,2,1,1,1,1,NEAR_MIN,NEAR_MAX),
        row("river otter",()->StreamLife.RIVER_OTTER,MobSpawns::otterBankColumn,3,3,2,3,1,NEAR_MIN,NEAR_MAX),
        row("walrus",()->PackIceLife.WALRUS,MobSpawns::walrusCoastColumn,4,4,2,4,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        row("ibex",()->CragLife.IBEX,MobSpawns::cragColumn,4,4,2,4,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        row("musk ox",()->HerdContent.MUSK_OX,MobSpawns::tundraColumn,5,5,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        row("reindeer",()->HerdContent.REINDEER,MobSpawns::coldRangeColumn,6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        row("adelie penguin",()->PenguinContent.ADELIE_PENGUIN,PenguinContent::adelieCoastColumn,8,8,4,8,FLOCK_SPREAD,
            FAR_MIN,FAR_MAX),
        row("emperor penguin",()->PenguinContent.EMPEROR_PENGUIN,PenguinContent::emperorIceColumn,10,10,5,10,
            FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BIG FAUNA BF-B1 (1.0): 8 / 8 / 4-8 / FLOCK / FAR, the prairie column.
        row("bison",()->org.realisticworldgen.fabric.fauna.BisonContent.BISON,
            org.realisticworldgen.fabric.fauna.BisonContent::prairieColumn,8,8,4,8,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BF-B2: the moose (BIG FAUNA 1.0): 3 / 2 / 1-2 / 1 / FAR.
        row("moose",()->org.realisticworldgen.fabric.fauna.MooseContent.MOOSE,org.realisticworldgen.fabric.fauna.MooseContent::mooseColumn,
            3,2,1,2,1,FAR_MIN,FAR_MAX),
        // BF-B3: the snow leopard (BIG FAUNA 1.0): 2 / 1 / 1 / 1 / FAR, on the ibex's own crag rule so its prey is always there.
        row("snow leopard",()->org.realisticworldgen.fabric.fauna.SnowLeopardContent.SNOW_LEOPARD,MobSpawns::cragColumn,
            2,1,1,1,1,FAR_MIN,FAR_MAX),
        // BF-B4: the grey seal (BIG FAUNA 1.0): 6 / 6 / 3-6 / FLOCK / FAR, the seal coast.
        row("grey seal",()->org.realisticworldgen.fabric.fauna.GreySealContent.GREY_SEAL,
            org.realisticworldgen.fabric.fauna.GreySealContent::sealCoastColumn,6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BF-B5: the saiga (BIG FAUNA 1.0): 12 / 12 / 6-12 / FLOCK / FAR, the steppe column.
        row("saiga",()->org.realisticworldgen.fabric.fauna.SaigaContent.SAIGA,org.realisticworldgen.fabric.fauna.SaigaContent::steppeColumn,
            12,12,6,12,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BF-B8: the crocodile (BIG FAUNA 1.0): 3 / 2 / 1-2 / 1 / FAR, the hot river column.
        row("crocodile",()->org.realisticworldgen.fabric.fauna.CrocodileContent.CROCODILE,
            org.realisticworldgen.fabric.fauna.CrocodileContent::crocRiverColumn,3,2,1,2,1,FAR_MIN,FAR_MAX),
        // BF-B7: the hippo (BIG FAUNA 1.0): 6 / 6 / 3-6 / FLOCK / FAR, the pool column.
        row("hippo",()->org.realisticworldgen.fabric.fauna.HippoContent.HIPPO,org.realisticworldgen.fabric.fauna.HippoContent::hippoPoolColumn,
            6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BF-B6: the elephant (BIG FAUNA 1.0): 6 / 6 / 3-6 / FLOCK / FAR, the range column.
        row("elephant",()->org.realisticworldgen.fabric.fauna.ElephantContent.ELEPHANT,org.realisticworldgen.fabric.fauna.ElephantContent::elephantRangeColumn,
            6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX),
        // BF-B9: the Andean condor (BIG FAUNA 1.0): 3 / 2 / 1-2 / 1 / FAR, the paramo and montane grass with a crag near. The design says DAY; the
        // shared LandStockTests allow a time-of-day row for the glider only, so this row is ANY and the bird keeps the day itself (it roosts at night).
        row("andean condor",()->org.realisticworldgen.fabric.fauna.CondorContent.CONDOR,
            org.realisticworldgen.fabric.fauna.CondorContent::condorColumn,3,2,1,2,1,FAR_MIN,FAR_MAX),
        // BF-B10: the marine iguana (BIG FAUNA 1.0): 8 / 8 / 4-8 / FLOCK / NEAR, the lava shore, by day.
        new Row("marine iguana",()->org.realisticworldgen.fabric.fauna.MarineIguanaContent.MARINE_IGUANA,
            org.realisticworldgen.fabric.fauna.MarineIguanaContent::lavaShoreColumn,When.DAY,4,4,2,4,FLOCK_SPREAD,NEAR_MIN,NEAR_MAX),
        // LF2-B2: the white rhinoceros (LARGE FAUNA 2): 3 / 2 / 1-2 / 1 / FAR, BIG (cost 1.5), on the hot savanna column (MobSpawns.hotSavannaColumn).
        row("white rhinoceros",()->org.realisticworldgen.fabric.fauna.RhinoContent.WHITE_RHINOCEROS,
            org.realisticworldgen.fabric.fauna.RhinoContent::rhinoColumn,3,2,1,2,1,FAR_MIN,FAR_MAX),
        // LF2-B3: the wildebeest (LARGE FAUNA 2): 14 / 14 / 8-14 / FLOCK / FAR, the G0 hot savanna column; the mod's biggest herd. Stock row only (no addSpawn).
        row("wildebeest",()->org.realisticworldgen.fabric.fauna.WildebeestContent.WILDEBEEST,
            org.realisticworldgen.fabric.fauna.WildebeestContent::wildebeestColumn,org.realisticworldgen.fabric.fauna.WildebeestContent.STOCK_MOST,
            org.realisticworldgen.fabric.fauna.WildebeestContent.STOCK_AT_ONCE,org.realisticworldgen.fabric.fauna.WildebeestContent.STOCK_GROUP_MIN,
            org.realisticworldgen.fabric.fauna.WildebeestContent.STOCK_GROUP_MAX,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

    /** MORE FAUNA's land rows (MF-B1 to MF-B10). Each behaviour card fills ONLY its own slot with one statement
     *  {@code rows.add(row(...))} (or {@code rows.add(new Row(...))} for a DAY or NIGHT row) under its {@code // SLOT} comment.
     *  The row's name is the animal's {@code MoreFaunaContent} id with spaces for underscores ("red deer"). Every row here is
     *  DARK until its install card lists the id in {@code MoreFaunaContent.LIVE}: {@link #gate} wraps its domain, so the stock
     *  never places an animal the client cannot draw. The card's own test asserts its numbers and its {@link When};
     *  {@code LandStockTests} checks the rows before MORE FAUNA. */
    private static List<Row> moreFauna() {
        var rows=new ArrayList<Row>();

        rows.add(row("plains zebra",()->org.realisticworldgen.fabric.fauna.PlainsZebraContent.TYPE,
                MobSpawns::hotSavannaColumn,8,6,4,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("springbok",()->org.realisticworldgen.fabric.fauna.SpringbokContent.TYPE,
                MobSpawns::hotSavannaColumn,9,7,4,7,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("gerenuk",()->org.realisticworldgen.fabric.fauna.GerenukContent.TYPE,
                MobSpawns::hotSavannaColumn,5,4,3,4,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("gemsbok",()->org.realisticworldgen.fabric.fauna.GemsbokContent.TYPE,
                MobSpawns::hotSavannaColumn,6,5,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("secretarybird",()->org.realisticworldgen.fabric.fauna.SecretarybirdContent.TYPE,
                org.realisticworldgen.fabric.fauna.SecretarybirdContent::grassland,4,3,1,2,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("spotted_hyena",()->org.realisticworldgen.fabric.fauna.HyenaContent.TYPE,
                MobSpawns::hotSavannaColumn,6,5,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("aardvark",()->org.realisticworldgen.fabric.fauna.AardvarkContent.TYPE,
                MobSpawns::hotSavannaColumn,4,3,1,1,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("crested_porcupine",()->org.realisticworldgen.fabric.fauna.PorcupineContent.TYPE,
                MobSpawns::hotSavannaColumn,5,4,2,3,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("african_wild_dog",()->org.realisticworldgen.fabric.fauna.WildDogContent.TYPE,
                MobSpawns::hotSavannaColumn,4,4,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("maned_wolf",()->org.realisticworldgen.fabric.fauna.ManedWolfContent.TYPE,
                MobSpawns::hotSavannaColumn,4,2,1,1,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("grass_mouse",()->org.realisticworldgen.fabric.fauna.GrassMouseContent.TYPE,
                MobSpawns::hotSavannaColumn,6,5,2,4,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("satin_bowerbird",()->org.realisticworldgen.fabric.fauna.BowerbirdContent.TYPE,
                MobSpawns::gliderWoodColumn,5,4,2,3,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("superb_lyrebird",()->org.realisticworldgen.fabric.fauna.LyrebirdContent.TYPE,
                MobSpawns::gliderWoodColumn,3,2,1,1,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("three_toed_sloth",()->org.realisticworldgen.fabric.fauna.SlothContent.TYPE,
                MobSpawns::gliderWoodColumn,2,1,1,1,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("malayan_colugo",()->org.realisticworldgen.fabric.fauna.ColugoContent.TYPE,
                MobSpawns::gliderWoodColumn,3,2,1,2,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("spectacled_flying_fox",()->org.realisticworldgen.fabric.fauna.FlyingFoxContent.TYPE,
                MobSpawns::gliderWoodColumn,7,5,3,5,3,FAR_MIN,FAR_MAX));

        rows.add(row("southern_cassowary",()->org.realisticworldgen.fabric.fauna.CassowaryContent.TYPE,
                MobSpawns::gliderWoodColumn,4,2,2,2,1,FAR_MIN,FAR_MAX));

        rows.add(row("kakapo",()->org.realisticworldgen.fabric.fauna.KakapoContent.TYPE,
                MobSpawns::gliderWoodColumn,3,2,1,2,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("rhinoceros_hornbill",()->org.realisticworldgen.fabric.fauna.HornbillContent.TYPE,
                MobSpawns::gliderWoodColumn,3,2,1,2,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("jaguar",()->org.realisticworldgen.fabric.fauna.JaguarContent.TYPE,
                MobSpawns::gliderWoodColumn,2,1,1,1,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(row("leafcutter_ant",()->org.realisticworldgen.fabric.fauna.LeafcutterContent.TYPE,
                MobSpawns::gliderWoodColumn,7,5,3,5,2,NEAR_MIN,NEAR_MAX));

        rows.add(row("shoebill",()->org.realisticworldgen.fabric.fauna.ShoebillContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,2,1,1,1,1,NEAR_MIN,NEAR_MAX));

        rows.add(row("common_basilisk",()->org.realisticworldgen.fabric.fauna.BasiliskContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,5,3,1,3,3,NEAR_MIN,NEAR_MAX));

        rows.add(row("gharial",()->org.realisticworldgen.fabric.fauna.GharialContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::channel,2,1,1,1,1,FAR_MIN,FAR_MAX));

        rows.add(row("american_white_pelican",()->org.realisticworldgen.fabric.fauna.PelicanContent.TYPE,
                MobSpawns::freshMarginColumn,6,5,3,5,3,FAR_MIN,FAR_MAX));

        rows.add(row("alligator_snapping_turtle",()->org.realisticworldgen.fabric.fauna.SnapperContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::channel,2,1,1,1,1,NEAR_MIN,NEAR_MAX));

        rows.add(row("australian_lungfish",()->org.realisticworldgen.fabric.fauna.LungfishContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,3,2,1,2,3,NEAR_MIN,NEAR_MAX));

        rows.add(row("red_crowned_crane",()->org.realisticworldgen.fabric.fauna.CraneContent.TYPE,
                MobSpawns::freshMarginColumn,4,2,2,2,2,FAR_MIN,FAR_MAX));

        rows.add(row("fishing_cat",()->org.realisticworldgen.fabric.fauna.FishingCatContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,2,1,1,1,1,NEAR_MIN,NEAR_MAX));

        rows.add(row("glass_frog",()->org.realisticworldgen.fabric.fauna.GlassFrogContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,5,3,1,3,2,NEAR_MIN,NEAR_MAX));

        rows.add(row("african_jacana",()->org.realisticworldgen.fabric.fauna.JacanaContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,6,3,3,3,1,FAR_MIN,FAR_MAX));

        rows.add(row("bearded_vulture",()->org.realisticworldgen.fabric.fauna.VultureContent.TYPE,
                MobSpawns::cragColumn,2,1,1,1,1,FAR_MIN,FAR_MAX));

        rows.add(row("american_pika",()->org.realisticworldgen.fabric.fauna.PikaContent.TYPE,
                MobSpawns::cragColumn,6,3,1,3,3,NEAR_MIN,NEAR_MAX));

        rows.add(row("mountain_goat",()->org.realisticworldgen.fabric.fauna.MountainGoatContent.TYPE,
                MobSpawns::cragColumn,4,2,2,2,2,FAR_MIN,FAR_MAX));

        rows.add(row("atlantic_puffin",()->org.realisticworldgen.fabric.fauna.PuffinContent.TYPE,
                org.realisticworldgen.fabric.fauna.Puffin::coast,6,3,1,3,3,FAR_MIN,FAR_MAX));

        rows.add(row("star_nosed_mole",()->org.realisticworldgen.fabric.fauna.StarMoleContent.TYPE,
                org.realisticworldgen.fabric.fauna.StarMole::marsh,3,2,1,2,3,NEAR_MIN,NEAR_MAX));

        rows.add(new Row("texas_horned_lizard",()->org.realisticworldgen.fabric.fauna.HornedLizardContent.TYPE,
                org.realisticworldgen.fabric.fauna.HornedLizard::range,When.DAY,4,2,1,2,3,NEAR_MIN,NEAR_MAX));

        rows.add(new Row("thorny_devil",()->org.realisticworldgen.fabric.fauna.ThornyDevilContent.TYPE,
                org.realisticworldgen.fabric.fauna.ThornyDevil::range,When.DAY,3,2,1,2,3,NEAR_MIN,NEAR_MAX));

        rows.add(new Row("greater_roadrunner",()->org.realisticworldgen.fabric.fauna.RoadrunnerContent.TYPE,
                org.realisticworldgen.fabric.fauna.Roadrunner::range,When.DAY,3,1,1,1,2,FAR_MIN,FAR_MAX));

        rows.add(new Row("lesser_egyptian_jerboa",()->org.realisticworldgen.fabric.fauna.JerboaContent.TYPE,
                org.realisticworldgen.fabric.fauna.Jerboa::range,When.NIGHT,5,3,1,3,4,NEAR_MIN,NEAR_MAX));

        rows.add(row("capybara",()->org.realisticworldgen.fabric.fauna.CapybaraContent.TYPE,
                org.realisticworldgen.fabric.fauna.Capybara::habitat,5,3,2,3,2,FAR_MIN,FAR_MAX));

        rows.add(row("tapir",()->org.realisticworldgen.fabric.fauna.TapirContent.TYPE,
                org.realisticworldgen.fabric.fauna.RiverHunt::margin,2,1,1,1,1,NEAR_MIN,NEAR_MAX));

        rows.add(row("anaconda",()->org.realisticworldgen.fabric.fauna.AnacondaContent.TYPE,
                org.realisticworldgen.fabric.fauna.Anaconda::habitat,2,1,1,1,1,FAR_MIN,FAR_MAX));

        rows.add(row("komodo_dragon",()->org.realisticworldgen.fabric.fauna.KomodoContent.TYPE,
                org.realisticworldgen.fabric.fauna.Komodo::habitat,2,1,1,1,1,FAR_MIN,FAR_MAX));

        rows.add(row("tiger",()->org.realisticworldgen.fabric.fauna.TigerContent.TYPE,
                org.realisticworldgen.fabric.fauna.Tiger::habitat,2,1,1,2,1,FAR_MIN,FAR_MAX));

        rows.add(row("okapi",()->org.realisticworldgen.fabric.fauna.OkapiContent.TYPE,
                org.realisticworldgen.fabric.fauna.Okapi::habitat,2,1,1,1,1,FAR_MIN,FAR_MAX));

        rows.add(new Row("bighorn_sheep",()->org.realisticworldgen.fabric.fauna.BighornContent.TYPE,
                org.realisticworldgen.fabric.fauna.Bighorn::habitat,When.DAY,8,8,4,8,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(new Row("yak",()->org.realisticworldgen.fabric.fauna.YakContent.TYPE,
                org.realisticworldgen.fabric.fauna.Yak::habitat,When.DAY,6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        rows.add(new Row("red_kangaroo",()->org.realisticworldgen.fabric.fauna.KangarooContent.TYPE,
                org.realisticworldgen.fabric.fauna.Kangaroo::habitat,When.ANY,10,8,4,8,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT red_deer (MF-B1)
        rows.add(row("red deer",()->org.realisticworldgen.fabric.fauna.RedDeerContent.RED_DEER,
                org.realisticworldgen.fabric.fauna.RedDeerContent::redDeerColumn,8,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT wild_boar (MF-B2)
        rows.add(row("wild boar",()->org.realisticworldgen.fabric.fauna.WildBoarContent.WILD_BOAR,
                org.realisticworldgen.fabric.fauna.WildBoarContent::boarWoodColumn,6,6,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT badger (MF-B3)
        rows.add(row("badger",()->org.realisticworldgen.fabric.fauna.BadgerContent.BADGER,
                org.realisticworldgen.fabric.fauna.BadgerContent::settColumn,4,3,2,3,1,NEAR_MIN,NEAR_MAX));

        // SLOT raccoon (MF-B4)
        rows.add(row("raccoon",()->RaccoonContent.RACCOON,RaccoonContent::raccoonBankColumn,RaccoonContent.STOCK_MOST,
            RaccoonContent.STOCK_AT_ONCE,RaccoonContent.STOCK_GROUP_MIN,RaccoonContent.STOCK_GROUP_MAX,RaccoonContent.STOCK_SPREAD,
            NEAR_MIN,NEAR_MAX));

        // SLOT lynx (MF-B5)
        rows.add(row("lynx",()->LynxContent.LYNX,LynxContent::lynxWoodColumn,LynxContent.STOCK_MOST,LynxContent.STOCK_AT_ONCE,
                LynxContent.STOCK_GROUP_MIN,LynxContent.STOCK_GROUP_MAX,LynxContent.STOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT snowshoe_hare (MF-B6)
        rows.add(row("snowshoe hare",()->SnowshoeHareContent.SNOWSHOE_HARE,SnowshoeHareContent::hareWoodColumn,
                SnowshoeHareContent.STOCK_MOST,SnowshoeHareContent.STOCK_AT_ONCE,SnowshoeHareContent.STOCK_GROUP_MIN,
                SnowshoeHareContent.STOCK_GROUP_MAX,SnowshoeHareContent.STOCK_SPREAD,NEAR_MIN,NEAR_MAX));

        // SLOT desert_tortoise (MF-B7)
        rows.add(new Row("desert tortoise",()->org.realisticworldgen.fabric.fauna.DesertTortoiseContent.DESERT_TORTOISE,
            org.realisticworldgen.fabric.fauna.DesertTortoiseContent::scrubColumn,When.DAY,
            org.realisticworldgen.fabric.fauna.DesertTortoiseContent.STOCK_MOST,org.realisticworldgen.fabric.fauna.DesertTortoiseContent.STOCK_AT_ONCE,
            org.realisticworldgen.fabric.fauna.DesertTortoiseContent.STOCK_GROUP_MIN,org.realisticworldgen.fabric.fauna.DesertTortoiseContent.STOCK_GROUP_MAX,
            1,NEAR_MIN,NEAR_MAX));

        // SLOT meerkat (MF-B8)
        rows.add(new Row("meerkat",()->MeerkatContent.MEERKAT,MeerkatContent::meerkatColumn,When.DAY,MeerkatContent.STOCK_MOST,
                MeerkatContent.STOCK_AT_ONCE,MeerkatContent.STOCK_GROUP_MIN,MeerkatContent.STOCK_GROUP_MAX,MeerkatContent.STOCK_SPREAD,
                FAR_MIN,FAR_MAX));

        // SLOT rock_hyrax (MF-B9)
        rows.add(new Row("rock hyrax",()->org.realisticworldgen.fabric.fauna.RockHyraxContent.ROCK_HYRAX,
                org.realisticworldgen.fabric.fauna.RockHyraxContent::hyraxRockColumn,When.DAY,10,8,4,8,FLOCK_SPREAD,NEAR_MIN,NEAR_MAX));

        // SLOT vicuna (MF-B10)
        rows.add(new Row("vicuna",()->org.realisticworldgen.fabric.fauna.VicunaContent.VICUNA,
            org.realisticworldgen.fabric.fauna.VicunaContent::punaColumn,When.DAY,8,8,3,6,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // PF-D1c: the marmot (PROSPECTING FAUNA, marmot.md): 8 / 5 / 3-5 / 3 / NEAR, by day, on a colony column (meadow, windswept gravelly hills or patterned ground: MarmotContent.colonyColumn). Not a MORE-FAUNA animal: live from install.
        rows.add(new Row("marmot",()->org.realisticworldgen.fabric.fauna.MarmotContent.MARMOT,
            (p,x,z)->org.realisticworldgen.fabric.fauna.MarmotContent.colonyColumn(p,x,z),When.DAY,
            org.realisticworldgen.fabric.fauna.MarmotContent.STOCK_MOST,org.realisticworldgen.fabric.fauna.MarmotContent.STOCK_AT_ONCE,
            org.realisticworldgen.fabric.fauna.MarmotContent.STOCK_GROUP_MIN,org.realisticworldgen.fabric.fauna.MarmotContent.STOCK_GROUP_MAX,
            org.realisticworldgen.fabric.fauna.MarmotContent.STOCK_SPREAD,NEAR_MIN,NEAR_MAX));

        var gated=new ArrayList<Row>(rows.size());
        for(var r:rows) gated.add(moreFauna(r)?gate(r):r);
        return gated;
    }

    /** The MORE-FAUNA id of a row's name ("red deer" is {@code red_deer}). */
    public static String moreFaunaId(Row row) {return row.name().replace(' ','_');}
    /** Whether a row belongs to a MORE-FAUNA animal (its id is one of {@code MoreFaunaContent.ALL}). */
    public static boolean moreFauna(Row row) {return MoreFaunaContent.ALL.contains(moreFaunaId(row));}
    /** Whether the stock may place this row's animal: every row before MORE FAUNA, and a MORE-FAUNA row once its id is live. */
    public static boolean live(Row row) {return !moreFauna(row)||MoreFaunaContent.live(moreFaunaId(row));}

    /** The same row with its domain dark until its animal is live. */
    static Row gate(Row r) {
        String id=moreFaunaId(r);
        Domain d=r.domain();
        return new Row(r.name(),r.type(),(p,x,z)->MoreFaunaContent.live(id)&&d.at(p,x,z),r.when(),r.most(),r.atOnce(),
                r.groupMin(),r.groupMax(),r.spread(),r.ringMin(),r.ringMax());
    }

    /** LARGE FAUNA 2's land rows (LF2-B1 to B5). Each B card fills ONLY its own slot with one statement under its {@code // SLOT} comment. No row is
     *  gated: an LF2 animal is live as soon as its card is merged (the client draws it, the egg is offered). */
    private static List<Row> largeFauna2() {
        var rows=new ArrayList<Row>();

        // LF2-B4: lion pride, HEAVY, active at dusk and resting by day.
        rows.add(row("lion",()->org.realisticworldgen.fabric.fauna.LionContent.LION,org.realisticworldgen.fabric.fauna.LionContent::prideColumn,
                5,5,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT giraffe (LF2-B1): 5 / 5 / 3-5 / FLOCK / FAR, HEAVY, ANY, the hot savanna column (LF2-G0's hotSavannaColumn, giraffe.md 4).
        rows.add(row("giraffe",()->org.realisticworldgen.fabric.fauna.GiraffeContent.GIRAFFE,org.realisticworldgen.fabric.fauna.GiraffeContent::giraffeColumn,
                5,5,3,5,FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        // SLOT ostrich (LF2-B5): 6 / 6 / 3-6 / FLOCK / FAR, HEAVY, ANY, on the shared hot savanna column of LF2-G0.
        rows.add(row("ostrich",()->org.realisticworldgen.fabric.fauna.OstrichContent.OSTRICH,org.realisticworldgen.fabric.fauna.OstrichContent::ostrichColumn,
                org.realisticworldgen.fabric.fauna.OstrichContent.STOCK_MOST,org.realisticworldgen.fabric.fauna.OstrichContent.STOCK_AT_ONCE,
                org.realisticworldgen.fabric.fauna.OstrichContent.STOCK_GROUP_MIN,org.realisticworldgen.fabric.fauna.OstrichContent.STOCK_GROUP_MAX,
                FLOCK_SPREAD,FAR_MIN,FAR_MAX));

        return rows;
    }

    /** Every row: those before MORE FAUNA, then MORE FAUNA's (dark until live), then LARGE FAUNA 2's. */
    private static final List<Row> ROWS=join(join(BASE,moreFauna()),largeFauna2());

    private static List<Row> join(List<Row> a,List<Row> b) {
        var all=new ArrayList<Row>(a.size()+b.size());
        all.addAll(a);all.addAll(b);
        return List.copyOf(all);
    }

    public static List<Row> rows() {return ROWS;}

    /** BF-M0: the rows whose body is BIG (1.4 or more across: {@link StockBudget.CostClass#BIG}). The ledger counts their live
     *  bodies as BIG, the rest of the ceiling as HEAVY. */
    public static final java.util.Set<String> BIG_ROWS=java.util.Set.of("bison","moose","grey seal","crocodile","hippo","elephant","white rhinoceros");
    /** The most live BIG bodies one player can own: the sum of the BIG rows' {@code most} (32), never over {@link #CEILING}. */
    public static int bigMost() {
        int sum=0;
        for(var r:ROWS) if(BIG_ROWS.contains(r.name())) sum+=r.most();
        return Math.min(CEILING,sum);
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Whether a body carries the stock tag. */
    public static boolean stocked(Entity entity) {return entity.entityTags().contains(TAG);}
    /** May vanilla's far-away despawn take it: tagged, no custom name, not leashed, not riding, not in love. */
    public static boolean mayGo(boolean tagged,boolean named,boolean leashed,boolean passenger,boolean inLove) {
        return tagged&&!named&&!leashed&&!passenger&&!inLove;
    }
    public static boolean mayGo(Mob mob) {
        if(!stocked(mob)) return false;
        return mayGo(true,mob.hasCustomName(),mob.mayBeLeashed(),mob.isPassenger(),mob instanceof Animal a&&a.isInLove())
                &&!carriesResident(mob);
    }
    /** Whether the body is dropped from its chunk's save: tagged, no custom name, not leashed. A named or leashed stocked
     *  animal is saved like any pet. */
    public static boolean transientBody(boolean tagged,boolean named,boolean leashed) {return tagged&&!named&&!leashed;}
    public static boolean transientBody(Mob mob) {
        return stocked(mob)&&transientBody(true,mob.hasCustomName(),mob.mayBeLeashed())&&!carriesResident(mob);
    }

    /** A riding youngster is saved only through its carrier. Check both jacana seats, and count a
     *  saved lead even while the holder is still loading. Riding alone never keeps a temporary family. */
    private static boolean carriesResident(Mob carrier) {
        if(!carrier.isVehicle()) return false;
        for(var passenger:carrier.getPassengers()) {
            if(passenger instanceof Mob rider&&!transientBody(stocked(rider),rider.hasCustomName(),rider.mayBeLeashed())) return true;
        }
        return false;
    }
    /** The cap rule: vanilla's own answer, or the body is stocked (stocked bodies take no place in a mob cap). */
    public static boolean skipsCap(boolean vanillaSkips,boolean tagged) {return vanillaSkips||tagged;}
    /** A child is stocked if either parent is. */
    public static boolean inherits(boolean parentStocked,boolean partnerStocked) {return parentStocked||partnerStocked;}
    /** Stamps the tag on a child of a stocked parent (or partner: {@code partner} may be null for a hatch or a calf).
     *  Call before the child is returned or added. */
    public static void inherit(Entity parent,Entity partner,Entity child) {
        if(child!=null&&inherits(parent!=null&&stocked(parent),partner!=null&&stocked(partner))) child.addTag(TAG);
    }

    /** How many of {@code row} to put down when {@code already} are in the box and {@code room} places are left under the
     *  ceiling: the shortfall, never more than {@code atOnce} nor {@code room}. */
    public static int wanted(Row row,int already,int room) {
        return Math.max(0,Math.min(Math.min(row.atOnce(),row.most()-already),room));
    }
    /** The indices of the rows to try, largest shortfall fraction first (ties by table order): eligible, allowed at this
     *  hour, and short of {@code most}. */
    public static List<Integer> order(List<Row> rows,int[] counts,boolean[] eligible,boolean dark) {
        return order(rows,counts,eligible,dark,0);
    }
    /** The look's rotation of the table, from the look's own tick: no random draw and no read. A look's tries are shared
     *  (24 for up to 8 a row), so with ties going to table order three early rows that keep failing would starve every
     *  later row for ever; rotating where the tie-break starts gives every row the front of the queue in turn. */
    public static int rotation(long tick,int rows) {
        if(rows<=0) return 0;
        long h=tick/LOOK_EVERY*0x9E3779B97F4A7C15L;
        return (int)Math.floorMod(h^(h>>>29),(long)rows);
    }
    /** Rotate only the tied, eligible rows. Otherwise each ineligible gap gives all its turns to the next row. */
    public static List<Integer> order(List<Row> rows,int[] counts,boolean[] eligible,boolean dark,int rotation) {
        var out=new ArrayList<Integer>();
        for(int i=0;i<rows.size();i++) {
            var r=rows.get(i);
            if(eligible[i]&&r.when().allows(dark)&&counts[i]<r.most()) out.add(i);
        }
        out.sort((a,b)->Double.compare(rows.get(b).shortfall(counts[b]),rows.get(a).shortfall(counts[a])));
        for(int start=0;start<out.size();) {
            int first=out.get(start),end=start+1;
            double deficit=rows.get(first).shortfall(counts[first]);
            while(end<out.size()&&rows.get(out.get(end)).shortfall(counts[out.get(end)])==deficit)end++;
            if(end-start>1)Collections.rotate(out.subList(start,end),-Math.floorMod(rotation,end-start));
            start=end;
        }
        return out;
    }
    /** A column {@code ringMin} to {@code ringMax} blocks from {@code at}, uniform over the ring (rejection, not a clamp),
     *  or null after a few draws. Costs no column read. */
    public static BlockPos ringCandidate(BlockPos at,int ringMin,int ringMax,RandomSource random) {
        for(int draw=0;draw<6;draw++) {
            int dx=random.nextInt(ringMax*2+1)-ringMax,dz=random.nextInt(ringMax*2+1)-ringMax;
            int d=dx*dx+dz*dz;
            if(d>=ringMin*ringMin&&d<=ringMax*ringMax) return at.offset(dx,0,dz);
        }
        return null;
    }

    /** One player's tracked live set: the stocked bodies its looks placed. Added at spawn, removed when the game removes
     *  the entity (death, discard, despawn, chunk unload). The ceiling counts THIS, not the bodies inside the box. */
    public static final class LiveSet<T> {
        private final Map<UUID,T> bodies=new LinkedHashMap<>();
        public int size() {return bodies.size();}
        public int room() {return Math.max(0,CEILING-bodies.size());}
        public boolean add(UUID id,T body) {return bodies.put(id,body)==null;}
        public boolean remove(UUID id) {return bodies.remove(id)!=null;}
        public boolean contains(UUID id) {return bodies.containsKey(id);}
        /** Drops entries the predicate calls removed: an O(set) walk over at most {@link #CEILING}. */
        public int dropIf(Predicate<T> removed) {
            int before=bodies.size();
            bodies.values().removeIf(removed);
            return before-bodies.size();
        }
        public void clear() {bodies.clear();}
        public Collection<T> values() {return bodies.values();}
    }

    /** Which rows a player is in the habitat of: five sample columns (the player's and four at +-{@link #SAMPLE_OFFSET}),
     *  recomputed when the player enters another {@link #CELL}-block cell or every {@link #DOMAIN_EVERY} ticks. */
    public static final class DomainCache {
        /** The column test the cache samples; the game answers it from the model. */
        @FunctionalInterface public interface Field {boolean domain(Row row,int blockX,int blockZ);}
        private int cellX,cellZ;
        private long at;
        private boolean[] eligible;
        private int refreshes;
        public boolean stale(int blockX,int blockZ,long tick) {
            return eligible==null||Math.floorDiv(blockX,CELL)!=cellX||Math.floorDiv(blockZ,CELL)!=cellZ
                    ||tick-at>=DOMAIN_EVERY;
        }
        private static final int[][] SAMPLES={{0,0},{SAMPLE_OFFSET,0},{-SAMPLE_OFFSET,0},{0,SAMPLE_OFFSET},{0,-SAMPLE_OFFSET}};
        private int cursor,originX,originZ,firstSide;

        /** Check every species at the player's feet before exploring the four neighbouring
         * columns. Continue the sweep on later looks in this cell, skipping known matches.
         * Change the leading side between cells so a traveller samples all four directions. */
        public void refresh(List<Row> rows,int blockX,int blockZ,long tick,Field field) {
            cellX=Math.floorDiv(blockX,CELL);
            cellZ=Math.floorDiv(blockZ,CELL);
            at=tick;
            originX=blockX;
            originZ=blockZ;
            firstSide=refreshes++%4;
            cursor=0;
            eligible=new boolean[rows.size()];
            advance(rows,field);
        }
        void advance(List<Row> rows,Field field) {
            int left=StockBudget.DOMAIN_CALLS_PER_LOOK;
            while(cursor<SAMPLES.length*rows.size()&&left>0) {
                int sample=cursor/rows.size();
                int index=cursor++%rows.size();
                if(eligible[index]||!live(rows.get(index)))continue;
                int[] offset=SAMPLES[sample==0?0:1+(sample-1+firstSide)%4];
                eligible[index]=field.domain(rows.get(index),originX+offset[0],originZ+offset[1]);
                left--;
            }
        }
        public boolean[] eligible() {return eligible;}
        public boolean any() {
            if(eligible==null) return false;
            for(boolean b:eligible) if(b) return true;
            return false;
        }
        public int refreshes() {return refreshes;}
    }

    /** What a look asks of the world. The game answers it from a level; a test answers it from a fake field and counts. */
    public interface Probe {
        boolean loaded(int blockX,int blockZ);
        /** The row's model rule, including any neighbouring habitat samples. */
        boolean domain(Row row,int blockX,int blockZ);
        /** The first free block over the type's heightmap, or {@link Integer#MIN_VALUE} for none. */
        int surface(Row row,int blockX,int blockZ);
        /** The species' own fine rule at a block ({@code isSpawnPositionOk} and {@code checkSpawnRules}). */
        boolean block(Row row,int blockX,int blockY,int blockZ);
        /** Whether a player is within {@link #KEEP_OFF} of the column. */
        boolean nearPlayer(int blockX,int blockZ);
        /** An overlapping player's box may already be full, even when the initiator has room. */
        default boolean admits(int index,Row row,List<BlockPos> cells) {return true;}
    }

    /** One group the look decided to put down. */
    public record Placement(Row row,List<BlockPos> cells) {}

    /** The whole look as a pure function: which groups to put down, given the box tallies ({@code counts}, indexed like
     *  {@code rows}), the cache's eligible set, the hour, the places left under the ceiling and the probe. */
    public static List<Placement> plan(List<Row> rows,int[] counts,boolean[] eligible,boolean dark,int room,BlockPos at,
                                        Probe probe,RandomSource random) {
        return plan(rows,counts,eligible,dark,room,at,probe,random,0);
    }
    /** {@link #plan(List,int[],boolean[],boolean,int,BlockPos,Probe,RandomSource)} with the look's table rotation. */
    public static List<Placement> plan(List<Row> rows,int[] counts,boolean[] eligible,boolean dark,int room,BlockPos at,
                                        Probe probe,RandomSource random,int rotation) {
        // Constrain owner and area independently so a body in both is charged only once.
        int local=0;
        for(int n:counts)local+=n;
        room=Math.min(room,AREA_LIMIT-local);
        if(room<=0)return List.of();
        int budget=TRIES;
        for(int index:order(rows,counts,eligible,dark,rotation)) {
            if(budget<=0) break;
            var row=rows.get(index);
            int tries=Math.min(TRIES_PER_SPECIES,budget);
            for(int t=0;t<tries;t++) {
                budget--;
                var c=ringCandidate(at,row.ringMin(),row.ringMax(),random);
                if(c==null||!probe.loaded(c.getX(),c.getZ())) continue;
                if(!probe.domain(row,c.getX(),c.getZ())) continue;
                var first=accept(row,c.getX(),c.getZ(),probe);
                if(first==null||Math.abs(first.getY()-at.getY())>COUNT_VERTICAL) continue;
                int size=Math.min(wanted(row,counts[index],room),
                        row.groupMin()+random.nextInt(row.groupMax()-row.groupMin()+1));
                var cells=group(row,first,Math.max(1,size),probe,random);
                // The next player's count must see the whole group, even on cliffs.
                cells.removeIf(cell->Math.abs(cell.getY()-at.getY())>COUNT_VERTICAL);
                // A lone free slot would keep replacing the father without ever placing his brood.
                if(cells.size()<2&&switch(row.name()) {
                    case "southern_cassowary","red_crowned_crane","african_jacana","mountain_goat" -> true;
                    default -> false;
                })continue;
                if(!probe.admits(index,row,cells))continue;
                // The remaining tries are for failed placements, never additional herds.
                return List.of(new Placement(row,cells));
            }
        }
        return List.of();
    }
    /** The cell at a column if the row's fine rule accepts it, else null. (The domain was asked of the first member.) */
    private static BlockPos accept(Row row,int x,int z,Probe probe) {
        if(!probe.loaded(x,z)||probe.nearPlayer(x,z)) return null;
        int y=probe.surface(row,x,z);
        if(y==Integer.MIN_VALUE||!probe.block(row,x,y,z)) return null;
        return new BlockPos(x,y,z);
    }
    /** The group round {@code first}: spread 1 on its four neighbours, a larger spread at random cells within that many
     *  blocks; every member accepted by the fine rule. */
    static List<BlockPos> group(Row row,BlockPos first,int size,Probe probe,RandomSource random) {
        var cells=new ArrayList<BlockPos>();
        cells.add(first);
        if(row.spread()<=1) {
            for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                if(cells.size()>=size) break;
                var cell=accept(row,first.getX()+d.getStepX(),first.getZ()+d.getStepZ(),probe);
                if(cell!=null) cells.add(cell);
            }
            return cells;
        }
        for(int attempt=0;attempt<size*3&&cells.size()<size;attempt++) {
            int dx=random.nextInt(row.spread()*2+1)-row.spread(),dz=random.nextInt(row.spread()*2+1)-row.spread();
            if(dx*dx+dz*dz>row.spread()*row.spread()) continue;
            int x=first.getX()+dx,z=first.getZ()+dz;
            boolean taken=false;
            for(var c:cells) if(c.getX()==x&&c.getZ()==z) {taken=true;break;}
            if(taken) continue;
            var cell=accept(row,x,z,probe);
            if(cell!=null) cells.add(cell);
        }
        return cells;
    }
    /** Puts a group down one member at a time, handing the {@code SpawnGroupData} each member returns to the next (vanilla's
     *  pack pattern), so a herd's own logic (calves, a bull) works as it does in chunk generation. A member that cannot be
     *  made passes the data on unchanged. Returns the last data. */
    public static <D> D chain(List<BlockPos> cells,BiFunction<BlockPos,D,D> spawnOne) {
        D data=null;
        for(var cell:cells) data=spawnOne.apply(cell,data);
        return data;
    }

    /** Check the owner limit before refreshing the habitat cache. Only query the area when a habitat matches. */
    public static <T> List<Placement> lookPlan(LiveSet<T> live,Predicate<T> removed,DomainCache cache,DomainCache.Field field,
                                               java.util.function.Supplier<int[]> count,boolean dark,BlockPos at,long tick,
                                               Probe probe,RandomSource random) {
        live.dropIf(removed);
        int room=live.room();
        if(room<=0) return List.of();
        if(cache.stale(at.getX(),at.getZ(),tick)) cache.refresh(ROWS,at.getX(),at.getZ(),tick,field);
        else cache.advance(ROWS,field);
        if(!cache.any()) return List.of();
        return plan(ROWS,count.get(),cache.eligible(),dark,room,at,probe,random,rotation(tick,ROWS.size()));
    }

    // ---------------------------------------------------------------- the game's half

    private record Habitat(ResourceKey<Level> level,DomainCache cache) {}
    private static final Map<UUID,Habitat> HABITATS=new HashMap<>();
    private static final StockOwners<Mob> STOCK=new StockOwners<>(Mob.class);
    private static Map<EntityType<?>,Integer> index;

    private static Map<EntityType<?>,Integer> index() {
        if(index==null) {
            var map=new HashMap<EntityType<?>,Integer>();
            for(int i=0;i<ROWS.size();i++) map.put(ROWS.get(i).type().get(),i);
            index=map;
        }
        return index;
    }

    /** Registered once from the mod initializer: the look, the unload listener, the disconnect clear and the command. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(LandStock::tick);
        STOCK.register();
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->HABITATS.remove(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->HABITATS.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->dispatcher.register(
            Commands.literal("rwg").then(Commands.literal("fauna").then(Commands.literal("land")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).executes(LandStock::report)))));
    }

    private static void tick(MinecraftServer server) {
        if(!SpawnRates.custom())return;
        var players=server.getPlayerList().getPlayers();
        long tick=server.getTickCount();
        for(int i=0;i<players.size();i++) {
            var player=players.get(i);
            if(!player.isAlive()||player.isSpectator()) continue;
            if((tick+(long)i*STAGGER)%LOOK_EVERY!=0) continue;
            if(player.level() instanceof ServerLevel level) look(level,player,tick);
        }
    }

    private static AABB area(BlockPos at) {
        return new AABB(at).inflate(COUNT_RADIUS,COUNT_VERTICAL,COUNT_RADIUS);
    }

    static boolean fits(int[] counts,int index,int most,int incoming) {
        if(counts[index]+incoming>most)return false;
        for(int n:counts)incoming+=n;
        return incoming<=AREA_LIMIT;
    }

    private static int[] count(ServerLevel level,BlockPos at) {
        var counts=new int[ROWS.size()];
        var types=index();
        var box=area(at);
        for(var mob:level.getEntitiesOfClass(Mob.class,box,m->m.isAlive()&&types.containsKey(m.getType()))) {
            counts[types.get(mob.getType())]++;
        }
        return counts;
    }

    static void look(ServerLevel level,ServerPlayer player,long tick) {
        if(!SpawnRates.custom()||!level.getGameRules().get(GameRules.SPAWN_MOBS))return;
        var planet=MobSpawns.planet(level);
        if(planet==null) return;
        var habitat=HABITATS.compute(player.getUUID(),(id,old)->old!=null&&old.level()==level.dimension()
                ?old:new Habitat(level.dimension(),new DomainCache()));
        var live=STOCK.live(level,player.getUUID());
        var at=player.blockPosition();
        var random=level.getRandom();
        var plans=lookPlan(live,mob->mob.isRemoved()||!stocked(mob),habitat.cache(),(row,x,z)->row.domain().at(planet,x,z),
                ()->count(level,at),level.isDarkOutside(),at,tick,new LevelProbe(level,planet,random,at,new HashMap<>()),random);
        for(var placement:plans) put(level,player,placement,random);
    }

    /** A natural group can roll a dependent during finalizeSpawn. Only custom stock defers that
     * addition until the planned adults are present and the remaining room is known. */
    private record Family(Mob parent,List<Mob> young) {}
    private static final ScopedValue<Family> FAMILY=ScopedValue.newInstance();

    public static boolean deferYoung(Mob parent,Mob child) {
        if(!FAMILY.isBound()||FAMILY.get().parent()!=parent)return false;
        FAMILY.get().young().add(child);
        return true;
    }

    static boolean fitsYoung(Row row,int[] counts,int index) {
        // The solitary anteater row admits one adult. Its dependent is allowed alongside it,
        // never in place of a second adult or beyond the shared ceiling.
        int limit=row.name().equals("giant anteater")?2:row.most();
        return fits(counts,index,limit,1);
    }

    /** Deferred calves, pups and kittens are all ground animals. Try at most four same-height
     *  neighbours, leaving room for both bodies and the collision scan's one-block margin. */
    private static boolean placeYoung(ServerLevel level,Mob parent,Mob child) {
        int step=(int)Math.ceil((parent.getBbWidth()+child.getBbWidth())*.5);
        next: for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var pos=parent.blockPosition().relative(side,step);
            int x=pos.getX(),z=pos.getZ();
            if(!level.hasChunksAt(x-1,z-1,x+1,z+1))continue;
            for(var player:level.players())
                if(player.distanceToSqr(x+.5,player.getY(),z+.5)<KEEP_OFF*KEEP_OFF)continue next;
            if(!SpawnPlacements.isSpawnPositionOk(child.getType(),level,pos))continue;
            if(WildlifeGround.freezingPowder(level.getBlockState(pos)))continue;
            child.snapTo(x+.5,pos.getY(),z+.5,child.getYRot(),0);
            var box=child.getBoundingBox();
            if(!box.intersects(parent.getBoundingBox())&&level.noCollision(child,box)
                    &&child.checkSpawnObstruction(level))return true;
        }
        return false;
    }

    private static void addYoung(ServerLevel level,ServerPlayer owner,Row row,Mob parent,Mob child) {
        if(STOCK.live(level,owner.getUUID()).room()==0)return;
        var at=owner.blockPosition();
        int index=index().get(child.getType());
        if(!fitsYoung(row,count(level,at),index)||!placeYoung(level,parent,child)
                ||!area(at).intersects(child.getBoundingBox()))return;
        for(var peer:level.players()) {
            var other=peer.blockPosition();
            if(!peer.isAlive()||peer.isSpectator()||other.equals(at))continue;
            if(area(other).intersects(child.getBoundingBox())&&!fitsYoung(row,count(level,other),index))return;
        }
        if(level.addFreshEntity(child))STOCK.add(level,owner.getUUID(),child);
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private static void put(ServerLevel level,ServerPlayer player,Placement placement,RandomSource random) {
        var type=(EntityType)placement.row().type().get();
        var families=new ArrayList<Family>();
        chain(placement.cells(),(BiFunction<BlockPos,SpawnGroupData,SpawnGroupData>)(cell,data)->{
            if(!(type.create(level,EntitySpawnReason.NATURAL) instanceof Mob mob)) return data;
            mob.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,random.nextFloat()*360,0);
            if(!mob.checkSpawnRules(level,EntitySpawnReason.NATURAL)||!mob.checkSpawnObstruction(level)) {
                mob.discard();
                return data;
            }
            // A dependent must see its parent's tag before finalizeSpawn.
            mob.addTag(TAG);
            var family=new Family(mob,new ArrayList<>(1));
            var next=ScopedValue.where(FAMILY,family).call(()->
                    mob.finalizeSpawn(level,level.getCurrentDifficultyAt(cell),EntitySpawnReason.NATURAL,data));
            level.addFreshEntityWithPassengers(mob);
            if(mob.isRemoved()||level.getEntity(mob.getUUID())!=mob) return data;
            STOCK.add(level,player.getUUID(),mob);
            if(!family.young().isEmpty())families.add(family);
            return next;
        });
        for(var family:families)if(family.parent().isAlive())
            for(var child:family.young())addYoung(level,player,placement.row(),family.parent(),child);
    }

    /** The probe over a real level. */
    private record LevelProbe(ServerLevel level,PlanetModel planet,RandomSource random,BlockPos origin,
                              Map<BlockPos,int[]> nearby) implements Probe {
        @Override public boolean admits(int index,Row row,List<BlockPos> cells) {
            var type=row.type().get();
            for(var peer:level.players()) {
                var at=peer.blockPosition();
                if(!peer.isAlive()||peer.isSpectator()||origin.equals(at))continue;
                var box=area(at);
                int incoming=0;
                for(var pos:cells) {
                    if(box.intersects(type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5)))incoming++;
                }
                if(incoming>0&&!fits(nearby.computeIfAbsent(at,p->count(level,p)),index,row.most(),incoming))return false;
            }
            return true;
        }
        @Override public boolean loaded(int x,int z) {return level.hasChunk(x>>4,z>>4);}
        @Override public boolean domain(Row row,int x,int z) {return row.domain().at(planet,x,z);}
        @Override public int surface(Row row,int x,int z) {
            int ground=Heights.free(level,SpawnPlacements.getHeightmapType(row.type().get()),x,z);
            return switch(row.name()) {
                case "american_white_pelican", "alligator_snapping_turtle", "australian_lungfish" ->
                    ground==Integer.MIN_VALUE?ground:ground-1;
                case "three_toed_sloth", "spectacled_flying_fox", "malayan_colugo" ->
                    org.realisticworldgen.fabric.fauna.CanopyMob.perchHeight(level,x,ground,z);
                default -> ground;
            };
        }
        @Override @SuppressWarnings({"unchecked","rawtypes"}) public boolean block(Row row,int x,int y,int z) {
            var type=(EntityType)row.type().get();
            var pos=new BlockPos(x,y,z);
            return SpawnPlacements.isSpawnPositionOk(type,level,pos)
                    &&SpawnPlacements.checkSpawnRules(type,level,EntitySpawnReason.NATURAL,pos,random);
        }
        @Override public boolean nearPlayer(int x,int z) {
            for(var p:level.players()) {
                double dx=p.getX()-x,dz=p.getZ()-z;
                if(dx*dx+dz*dz<KEEP_OFF*KEEP_OFF) return true;
            }
            return false;
        }
    }

    /** {@code /rwg fauna land} (op): per species the count in the box, its {@code most}, then the player's live stocked
     *  count against the ceiling, in one line. */
    private static int report(CommandContext<CommandSourceStack> context) {
        var source=context.getSource();
        if(!(source.getEntity() instanceof ServerPlayer player)||!(player.level() instanceof ServerLevel level)) {
            source.sendFailure(Component.literal("Run this as a player."));
            return 0;
        }
        var counts=count(level,player.blockPosition());
        var live=STOCK.live(level,player.getUUID());
        var line=new StringBuilder("land stock:");
        for(int i=0;i<ROWS.size();i++) line.append(' ').append(ROWS.get(i).name().replace(' ','_')).append(' ')
                .append(counts[i]).append('/').append(ROWS.get(i).most()).append(',');
        line.append(" area ").append(java.util.Arrays.stream(counts).sum()).append('/').append(AREA_LIMIT);
        line.append(" live ").append(live.size()).append('/').append(CEILING);
        source.sendSuccess(()->Component.literal(line.toString()),false);
        return 1;
    }
}
