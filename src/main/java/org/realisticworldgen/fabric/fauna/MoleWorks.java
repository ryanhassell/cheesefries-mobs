package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** SMALL FAUNA 2.6 (SF2-12). THE VIRTUAL MOLE: there is no mole underground. A mole lives its life in tunnels, and the sign of it
 *  is a line of molehills across a meadow; this lays that line without an entity to carry it.
 *
 *  <ul>
 *  <li>RUN: per player, in the stock's look while the mole's meadow is round them ({@link #onLook}), a run is extended: the next
 *      hill {@link #STEP_MIN} to {@link #STEP_MAX} blocks from the run's last, along a heading that turns up to
 *      {@link #TURN_DEGREES} degrees from the last one. A run ends after {@link #RUN_MAX} hills, or when no cell along its heading
 *      takes one, and the next look starts another a little way off.</li>
 *  <li>WHERE: the air cell above a grass block or dirt, with sky over it and nothing else in the cell. A plant, farmland, a path,
 *      snow or any block already there refuses it: a plant is never removed, so a meadow thick with grass has fewer hills than a bare one.</li>
 *  <li>HOW MANY: only with {@code mobGriefing} on; at most {@link #MAX_NEAR} within {@link #NEAR_RADIUS} of the player (counted from
 *      the level's list, {@link MoleWorksSavedData}, which holds at most {@link #LEVEL_CAP}, evicts its oldest at the cap and forgets a hill whose block has gone);
 *      at most {@link #PER_LOOK} a look, and only one look in {@link #LAY_ONE_IN} lays at all.</li>
 *  <li>DECAY: {@link MolehillBlock} (one in 50 per random tick).</li>
 *  </ul>
 *
 *  All the rules are over {@link Ground}, so a test hands a hand-built field and the game hands {@link LevelGround}. */
public final class MoleWorks {
    private MoleWorks() {}

    /** At most this many hills within {@link #NEAR_RADIUS} of a player, two a look, and the level's list is capped. */
    public static final int MAX_NEAR=12,NEAR_RADIUS=32,PER_LOOK=2,LEVEL_CAP=4096;
    /** The next hill is this far from the last (blocks), along a heading that turns at most this much (degrees). */
    public static final int STEP_MIN=2,STEP_MAX=4;
    public static final double TURN_DEGREES=40;
    /** Of the stock's looks (one per 100 ticks per player) one in this many lays a hill; the second hill of a look is one in three. */
    public static final int LAY_ONE_IN=4,SECOND_ONE_IN=3;
    /** A run is this long at most, and a cell is tried this many times before the run is given up. */
    public static final int RUN_MAX=8,ATTEMPTS=6;
    /** A new run starts this far from the player. */
    public static final int START_MIN=8,START_MAX=28;
    /** A mole that surfaces comes up from a hill at most this far from where the stock wanted it. */
    public static final int SURFACE_REACH=32;

    // ---------------------------------------------------------------- the list of placed hills

    /** The hills one level holds, in the order laid, capped at {@link #LEVEL_CAP} (the oldest goes when a new one comes). Plain data: the saved data wraps one. */
    public static final class Hills {
        private final LinkedHashSet<Long> set=new LinkedHashSet<>();
        private Runnable changed=()->{};
        public Hills() {}
        /** A load keeps the NEWEST {@link #LEVEL_CAP} (the list is in the order laid, so the tail), as {@link #add} would have left it. */
        Hills(Iterable<Long> packed) {
            var all=new ArrayList<Long>();
            for(long p:packed) all.add(p);
            for(int i=Math.max(0,all.size()-LEVEL_CAP);i<all.size();i++) set.add(all.get(i));
        }
        void onChange(Runnable changed) {this.changed=changed;}
        public int size() {return set.size();}
        public boolean contains(BlockPos pos) {return set.contains(pos.asLong());}
        public boolean full() {return set.size()>=LEVEL_CAP;}
        /** False only when it is already there. When the list is full the OLDEST hill is evicted first, so laying never stops (the
         *  evicted hill's block stays in the world and still decays; its {@link #remove} then simply returns false). */
        public boolean add(BlockPos pos) {
            long packed=pos.asLong();
            if(set.contains(packed)) return false;
            if(set.size()>=LEVEL_CAP) {
                var oldest=set.iterator();
                oldest.next();
                oldest.remove();
            }
            set.add(packed);
            changed.run();
            return true;
        }
        public boolean remove(BlockPos pos) {
            if(!set.remove(pos.asLong())) return false;
            changed.run();
            return true;
        }
        public List<BlockPos> all() {
            var out=new ArrayList<BlockPos>(set.size());
            for(long p:set) out.add(BlockPos.of(p));
            return out;
        }
        List<Long> packed() {return new ArrayList<>(set);}
        /** The hills within {@code radius} (a ball) of {@code centre}. */
        public List<BlockPos> near(BlockPos centre,int radius) {
            var out=new ArrayList<BlockPos>();
            long r2=(long)radius*radius;
            for(long p:set) {
                var pos=BlockPos.of(p);
                if(pos.distSqr(centre)<=r2) out.add(pos);
            }
            return out;
        }
    }

    // ---------------------------------------------------------------- the ground, as the works sees it

    /** What the works asks of the world. */
    public interface Ground {
        /** {@code mobGriefing}. */
        boolean griefing();
        /** Whether the chunk of a cell is loaded (an unloaded hill is not forgotten). */
        boolean loaded(BlockPos cell);
        /** Whether the cell holds a molehill. */
        boolean isHill(BlockPos cell);
        /** Whether the column is the mole's meadow (the planet's {@code moleMeadowColumn}). */
        boolean meadow(int x,int z);
        /** The cell just above the ground of a column, or null if the column is not loaded. */
        BlockPos cellAt(int x,int z);
        /** Whether the cell takes a hill: nothing but air in it and above it, grass or dirt under it, sky over it. */
        boolean canLay(BlockPos cell);
        void lay(BlockPos cell,int layers);
    }

    /** The real field: a level, the game rule and the planet's column rule. Works on any {@link Level}, so the tests' plain level too. */
    public static final class LevelGround implements Ground {
        public interface Columns {boolean meadow(int x,int z);}
        /** The y of the top solid block of a column (the game: the {@code MOTION_BLOCKING_NO_LEAVES} heightmap; a test may scan). */
        public interface Tops {int top(int x,int z);}
        private final Level level;
        private final boolean griefing;
        private final Columns columns;
        private final Tops tops;
        public LevelGround(Level level,boolean griefing,Columns columns) {this(level,griefing,columns,null);}
        public LevelGround(Level level,boolean griefing,Columns columns,Tops tops) {
            this.level=level;this.griefing=griefing;this.columns=columns;
            this.tops=tops!=null?tops:(x,z)->Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        }
        @Override public boolean griefing() {return griefing;}
        @Override public boolean loaded(BlockPos cell) {return level.isLoaded(cell);}
        @Override public boolean isHill(BlockPos cell) {return level.getBlockState(cell).getBlock() instanceof MolehillBlock;}
        @Override public boolean meadow(int x,int z) {return columns.meadow(x,z);}
        @Override public BlockPos cellAt(int x,int z) {
            if(!level.isLoaded(new BlockPos(x,64,z))) return null;
            return new BlockPos(x,tops.top(x,z)+1,z);
        }
        @Override public boolean canLay(BlockPos cell) {
            if(!level.isLoaded(cell)||!level.getBlockState(cell).isAir()||!level.getBlockState(cell.above()).isAir()) return false;
            var under=level.getBlockState(cell.below());
            return (under.is(Blocks.GRASS_BLOCK)||under.is(Blocks.DIRT))&&level.canSeeSky(cell);
        }
        @Override public void lay(BlockPos cell,int layers) {
            level.setBlock(cell,MoleContent.MOLEHILL.defaultBlockState().setValue(MolehillBlock.LAYERS,layers),3);
        }
    }

    // ---------------------------------------------------------------- a run

    /** One player's run of hills: the last, the heading it was laid along (radians), and how many there are. */
    public static final class Run {
        BlockPos last;
        double heading;
        int made;
        public BlockPos last() {return last;}
        public double heading() {return heading;}
        public int made() {return made;}
        void end() {last=null;made=0;}
    }

    private static boolean within(BlockPos a,BlockPos b,int radius) {return a.distSqr(b)<=(long)radius*radius;}

    /** The cell for the next hill of a run, or null. A run that has a last hill tries {@link #ATTEMPTS} cells along a heading within
     *  {@link #TURN_DEGREES} of its last, 2 to 4 blocks on; if none takes a hill, or the run is long enough, it ends and a new one
     *  starts {@link #START_MIN} to {@link #START_MAX} from the player. */
    static BlockPos next(Ground ground,Run run,BlockPos player,RandomSource random) {
        if(run.last!=null&&run.made<RUN_MAX&&within(run.last,player,NEAR_RADIUS)) {
            for(int t=0;t<ATTEMPTS;t++) {
                double heading=run.heading+(random.nextDouble()*2-1)*Math.toRadians(TURN_DEGREES);
                int step=STEP_MIN+random.nextInt(STEP_MAX-STEP_MIN+1);
                int x=run.last.getX()+(int)Math.round(Math.cos(heading)*step),z=run.last.getZ()+(int)Math.round(Math.sin(heading)*step);
                int dx=x-run.last.getX(),dz=z-run.last.getZ(),d2=dx*dx+dz*dz;
                if(d2<STEP_MIN*STEP_MIN||d2>STEP_MAX*STEP_MAX) continue;
                var cell=attempt(ground,x,z);
                if(cell!=null) {run.last=cell;run.heading=heading;run.made++;return cell;}
            }
            run.end();
        }
        for(int t=0;t<ATTEMPTS;t++) {
            double angle=random.nextDouble()*Math.PI*2;
            int r=START_MIN+random.nextInt(START_MAX-START_MIN+1);
            var cell=attempt(ground,player.getX()+(int)Math.round(Math.cos(angle)*r),player.getZ()+(int)Math.round(Math.sin(angle)*r));
            if(cell!=null) {run.last=cell;run.heading=random.nextDouble()*Math.PI*2;run.made=1;return cell;}
        }
        return null;
    }
    private static BlockPos attempt(Ground ground,int x,int z) {
        if(!ground.meadow(x,z)) return null;
        var cell=ground.cellAt(x,z);
        return cell!=null&&ground.canLay(cell)?cell:null;
    }

    /** One look for one player standing at {@code player}, whose mole meadow is round them: forgets the near hills whose block has
     *  gone, then, if the rules allow, lays up to {@link #PER_LOOK} hills of 1 to 3 layers. Returns the cells laid. */
    public static List<BlockPos> look(Ground ground,Hills hills,Run run,BlockPos player,RandomSource random) {
        if(!ground.griefing()) return List.of();
        for(var pos:hills.near(player,NEAR_RADIUS*2))
            if(ground.loaded(pos)&&!ground.isHill(pos)) hills.remove(pos);
        int near=hills.near(player,NEAR_RADIUS).size();
        if(near>=MAX_NEAR||random.nextInt(LAY_ONE_IN)!=0) return List.of();
        var laid=new ArrayList<BlockPos>();
        int most=random.nextInt(SECOND_ONE_IN)==0?PER_LOOK:1;
        while(laid.size()<most&&near+laid.size()<MAX_NEAR) {
            var cell=next(ground,run,player,random);
            if(cell==null) break;
            ground.lay(cell,1+random.nextInt(3));
            hills.add(cell);
            laid.add(cell);
        }
        return laid;
    }

    // ---------------------------------------------------------------- the nearest hill, for the mole that surfaces

    /** The hill nearest {@code around} within {@code radius} that is still a hill, or null. A hill whose block has gone is forgotten. */
    public static BlockPos nearestHill(Ground ground,Hills hills,BlockPos around,int radius) {
        BlockPos best=null;
        double bestD=Double.MAX_VALUE;
        for(var pos:hills.near(around,radius)) {
            if(ground.loaded(pos)&&!ground.isHill(pos)) {hills.remove(pos);continue;}
            if(!ground.loaded(pos)) continue;
            double d=pos.distSqr(around);
            if(d<bestD) {bestD=d;best=pos;}
        }
        return best;
    }

    // ---------------------------------------------------------------- the game's half

    /** Each player's run (server thread only); bounded, the eldest goes. */
    private static final Map<UUID,Run> RUNS=new LinkedHashMap<>(16,.75F,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID,Run> eldest) {return size()>64;}
    };
    static Map<UUID,Run> runs() {return RUNS;}

    public static boolean griefing(ServerLevel level) {return level.getGameRules().get(GameRules.MOB_GRIEFING);}

    static LevelGround groundOf(ServerLevel level,PlanetModel planet) {
        return new LevelGround(level,griefing(level),(x,z)->MobSpawns.moleMeadowColumn(planet,x,z));
    }

    /** Called from the stock's look, once per player per look, with whether the mole's meadow holds round them. */
    public static void onLook(ServerLevel level,ServerPlayer player,PlanetModel planet,boolean meadowHere) {
        if(!meadowHere||player.isSpectator()) return;
        var hills=MoleWorksSavedData.of(level).hills();
        var run=RUNS.computeIfAbsent(player.getUUID(),id->new Run());
        look(groundOf(level,planet),hills,run,player.blockPosition(),level.getRandom());
    }

    /** The stock row's block rule: some hill is within {@link #SURFACE_REACH} of the cell, so a mole has something to come up from. */
    public static boolean hillNear(ServerLevel level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        return nearestHill(groundOf(level,planet),MoleWorksSavedData.of(level).hills(),pos,SURFACE_REACH)!=null;
    }
}
