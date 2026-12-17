package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PROSPECTING FAUNA 2 (PF-D2b). THE VIRTUAL POCKET GOPHER: {@link MoleWorks} generalised over its {@link MoleWorks.Ground}. The runs, the counts,
 *  the steps and the decay are the mole's (about one mound per 400 ticks per player, at most {@link MoleWorks#MAX_NEAR} within
 *  {@link MoleWorks#NEAR_RADIUS}, 2 to 4 blocks apart along a bending heading); only the ground differs:
 *  <ul>
 *  <li>WHERE (columns): plains, sunflower plains, savanna and prairie potholes, and NEVER where the mole's meadow holds ({@code moleMeadowColumn}).</li>
 *  <li>WHERE (cell): the air cell above grass or dirt with sky over it ({@link GopherContent#moundColumn}); farmland, plants and paths refuse it.</li>
 *  <li>WHAT: a {@link GopherMoundBlock} whose ROCK and CHIPS are {@link GopherSpoil#read read} once, at laying, from the blocks under the cell.</li>
 *  <li>HOW MANY: only with {@code mobGriefing} on; with it off there are no mounds and no cue.</li>
 *  <li>THE ANIMAL: one laying look in {@link #SHOW_ONE_IN} a gopher shows its head at the new mound ({@link PocketGopher}).</li>
 *  </ul> */
public final class GopherWorks {
    private GopherWorks() {}

    /** Of the looks that lay a mound, one in this many has a gopher show its head at it. */
    public static final int SHOW_ONE_IN=20;
    /** No second gopher shows within this many blocks of a player while one is out. */
    public static final int SHOW_SPACING=32;

    /** The works' ground over a level: the mole's {@link MoleWorks.LevelGround} for the loaded test, the heights and the cell rules, with this block laid. */
    public static final class Ground implements MoleWorks.Ground {
        private final Level level;
        private final MoleWorks.LevelGround base;
        public Ground(Level level,boolean griefing,MoleWorks.LevelGround.Columns columns,MoleWorks.LevelGround.Tops tops) {
            this.level=level;
            this.base=new MoleWorks.LevelGround(level,griefing,columns,tops);
        }
        @Override public boolean griefing() {return base.griefing();}
        @Override public boolean loaded(BlockPos cell) {return base.loaded(cell);}
        @Override public boolean isHill(BlockPos cell) {return level.getBlockState(cell).getBlock() instanceof GopherMoundBlock;}
        @Override public boolean meadow(int x,int z) {return base.meadow(x,z);}
        @Override public BlockPos cellAt(int x,int z) {return base.cellAt(x,z);}
        @Override public boolean canLay(BlockPos cell) {return GopherContent.moundColumn(level,cell);}
        /** Reads the rock once (the blocks under the cell, 1 to 6 below the grass or dirt) and lays the mound that says so. */
        @Override public void lay(BlockPos cell,int layers) {
            var reading=GopherSpoil.read(level,cell.below());
            level.setBlock(cell,GopherContent.MOUND.stateOf(reading,layers),3);
        }
    }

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

    // ---------------------------------------------------------------- the game's half

    private static final Map<UUID,MoleWorks.Run> RUNS=new LinkedHashMap<>(16,.75F,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID,MoleWorks.Run> eldest) {return size()>64;}
    };

    static Ground groundOf(ServerLevel level,PlanetModel planet) {
        return new Ground(level,MoleWorks.griefing(level),(x,z)->habitat(level,planet,x,z),null);
    }

    /** One stock look for one player (the stock calls it once a look, 100 ticks). With {@code mobGriefing} off nothing is laid and nothing shows. */
    public static void onLook(ServerLevel level,ServerPlayer player,PlanetModel planet) {
        if(player.isSpectator()||!MoleWorks.griefing(level)) return;
        var at=player.blockPosition();
        if(!habitat(level,planet,at.getX(),at.getZ())) return;
        var mounds=GopherWorksSavedData.of(level).mounds();
        var run=RUNS.computeIfAbsent(player.getUUID(),id->new MoleWorks.Run());
        var laid=MoleWorks.look(groundOf(level,planet),mounds,run,at,level.getRandom());
        if(!laid.isEmpty()) show(level,player,laid.get(laid.size()-1),level.getRandom());
    }

    /** One laying look in {@link #SHOW_ONE_IN}: a gopher shows at the mound, unless one is already out near the player. */
    private static void show(ServerLevel level,ServerPlayer player,BlockPos mound,RandomSource random) {
        if(!showsAt(random)) return;
        if(!level.getEntitiesOfClass(PocketGopher.class,player.getBoundingBox().inflate(SHOW_SPACING)).isEmpty()) return;
        var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
        if(gopher==null) return;
        var state=level.getBlockState(mound);
        double top=state.getBlock() instanceof GopherMoundBlock?GopherMoundBlock.TEXELS[state.getValue(GopherMoundBlock.LAYERS)-1]/16D:0;
        gopher.setPos(mound.getX()+PocketGopher.PLUG_X,mound.getY()+top,mound.getZ()+PocketGopher.PLUG_Z);
        gopher.setYRot(random.nextFloat()*360F);
        level.addFreshEntity(gopher);
    }
    /** The one-in-twenty. */
    public static boolean showsAt(RandomSource random) {return random.nextInt(SHOW_ONE_IN)==0;}

    /** Every mound on the list near {@code centre}, still a mound. */
    public static List<BlockPos> mounds(ServerLevel level,BlockPos centre,int radius) {
        return GopherWorksSavedData.of(level).mounds().near(centre,radius);
    }
}
