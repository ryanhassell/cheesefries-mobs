package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RockContent;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeBurst;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.Sediment;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/** MORE FAUNA MF-B16 (design/more-fauna/cuttlefish.md 4 to 6). THE COMMON CUTTLEFISH'S RULES, PURE: nothing here touches an entity,
 *  so every rule is tested on a fake clock, a fake field or a handful of block states.
 *
 *  <ul>
 *  <li><b>The column</b> ({@link #cuttleBed}): sea 2 to 24 deep, thermal .05 to .40, over a sand, silt, clay, organic or gravel bed.</li>
 *  <li><b>The bed colour</b> ({@link #bedTone}, {@link #readBed}, {@link BedSense}): the first sturdy block at most
 *      {@link #READ_DOWN} below, and seagrass or kelp in the 3 x 1 x 3 over it, read at most once per {@link #READ_EVERY} ticks.</li>
 *  <li><b>The hunt</b> ({@link #takes}, {@link Appetite}): wild herring, cod and tropical fish; sated {@link #SATED_TICKS} after a meal.</li>
 *  <li><b>The fright</b> ({@link #threatened}, {@link Alarm}): the pale flash (DEIMATIC) at least {@link #DEIMATIC_MIN} ticks before the jet.</li>
 *  <li><b>The ink escape</b> ({@link Escape}): the first take or non-player bite with ink ready is cancelled; a player's hit always lands.</li>
 *  <li><b>Loose spots</b> ({@link #hoverCell}, {@link #settleCell}, {@link #pickPrey}): every destination through {@link LooseSpots}.</li>
 *  </ul> */
public final class CuttlefishRules {
    private CuttlefishRules() {}

    /** What the bed under it is: the four tones its skin follows. */
    public enum Tone {SAND,ROCK,MUD,WEED,OTHER}
    /** The colour states, in the order of the skin byte ({@link SkinStates}). CLOUDS is three client-chosen frames ({@link #cloudsFrame}). */
    public enum Skin {SAND,ROCK,MUD,WEED,PALE,CLOUDS}
    /** The render contract's states (cuttlefish.md 9), in the order of the mode byte. STRANDED is not a mode: it is "not in water". */
    public enum Mode {HOVER,SWIM,SETTLE,STALK,STRIKE,DEIMATIC,JET}

    // ---------------------------------------------------------------- the numbers (all from the page)

    /** The column: depth, and the bed it is not found over. */
    public static final int CUTTLE_LEAST=2,CUTTLE_MOST=24;
    /** The bed read: at most this many blocks down, at most this often. */
    public static final int READ_DOWN=8,READ_EVERY=20;
    /** A meal keeps it off the hunt this long. */
    public static final int SATED_TICKS=3000;
    /** The hunt: a scan at most this often, in one box of this half-size (blocks), the candidates examined, the creep (a share of
     *  cruise speed), the distance at which the tentacles go, the strike's length and the tick the take happens on, and the longest stalk. */
    public static final int SCAN_EVERY=20,MAX_CANDIDATES=SnapPreyGoal.MAX_CANDIDATES,STRIKE_TICKS=6,TAKE_TICK=3,STALK_GIVE_UP=200,
            HUNT_REST=60;
    public static final double SCAN_X=6,SCAN_Y=3,CREEP=.3,STRIKE_AT=1.3,STANDOFF=1.0;
    /** One strike in this many misses: the fish darts away at {@link #DART} (about four blocks under water's drag). */
    public static final int MISS_ONE_IN=3;
    public static final double DART=.4;
    /** The fright: a feared mob within {@link #FEARED_WITHIN}, a player faster than {@link #FAST} (blocks a tick) or sprinting within
     *  {@link #SPEED_WITHIN}, or any player within {@link #PLAYER_WITHIN}, flashes; a threat within {@link #JET_WITHIN} (or closing) jets. */
    public static final double FEARED_WITHIN=8,SPEED_WITHIN=6,PLAYER_WITHIN=2.5,FAST=.15,JET_WITHIN=3;
    /** The flash is held at least this long before a jet (and gives up after {@link #DEIMATIC_MAX}); the jet lasts {@link #JET_TICKS}; then
     *  {@link #FRIGHT_COOLDOWN} before it may flash again; a flash that ended without a jet rests {@link #FLASH_REST}. */
    public static final int DEIMATIC_MIN=10,DEIMATIC_MAX=60,JET_TICKS=12,FRIGHT_COOLDOWN=100,FLASH_REST=40;
    /** The jet's speed (blocks a tick, inference: the octopus's .6 re-derived for a body a third its size) and its heading jitter (rad). */
    public static final double JET_SPEED=.4,JET_JITTER=.6;
    /** The ink is ready this many ticks after the last use. */
    public static final int INK_COOLDOWN=600;
    /** The pseudomorph: 20 ink particles at once (the {@link StrikeBurst} event), then 4 more every 5 ticks for 40 ticks. */
    public static final int INK_NOW=20,INK_MORE=4,INK_EVERY=5,INK_FOR=40;
    /** A new hover point after a fright is at least this far from where it fled. */
    public static final double FLEE_FAR=8;
    /** Hover and settle searches: horizontal reach and vertical reach. */
    public static final int HOVER_R=8,HOVER_DY=3,SETTLE_R=6,SETTLE_DY=3;
    /** Hover holds 100 to 300 ticks; a settle rests 400 to 1200 after its 20 ticks of flicks. */
    public static final int HOVER_MIN=100,HOVER_MAX=300,REST_MIN=400,REST_MAX=1200,FLICK_TICKS=20,FLICK_PARTICLES=6;

    // ---------------------------------------------------------------- the column

    /** The column rule, pure: sea 2 to 24 deep, thermal at least {@link MobSpawns#SEAGRASS_COLDEST} (.05) and at most the warm band's
     *  edge (.40), over a sand, silt, clay, organic or gravel bed (never volcanic, carbonate, abyssal or evaporite). */
    public static boolean cuttleBed(double depth,double thermal,Sediment bed) {
        if(depth<CUTTLE_LEAST||depth>CUTTLE_MOST) return false;
        if(thermal<MobSpawns.SEAGRASS_COLDEST||thermal>Ecoregions.bandEdge(3)) return false;
        return bed==Sediment.SAND||bed==Sediment.SILT||bed==Sediment.CLAY||bed==Sediment.ORGANIC||bed==Sediment.GRAVEL;
    }

    // ---------------------------------------------------------------- the bed colour

    /** Seagrass, tall seagrass, kelp or its plant. */
    public static boolean weed(BlockState state) {
        return state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT);
    }
    /** The tone of a bed block, weed over it first. Sand family: sand; mud, clay, dirt, basalt, blackstone, deepslate: mud; any other
     *  rock block of the seabed (gravel, stone, cobble, calcite): rock; anything else: {@link Tone#OTHER} (keeps the last skin). */
    public static Tone bedTone(BlockState bed,boolean weedAbove) {
        if(weedAbove) return Tone.WEED;
        if(bed.is(BlockTags.SAND)||bed.is(Blocks.RED_SAND)) return Tone.SAND;
        if(bed.is(Blocks.MUD)||bed.is(Blocks.CLAY)||bed.is(Blocks.DIRT)||bed.is(Blocks.COARSE_DIRT)||bed.is(Blocks.PACKED_MUD)
                ||bed.is(Blocks.BASALT)||bed.is(Blocks.SMOOTH_BASALT)||bed.is(Blocks.BLACKSTONE)||bed.is(Blocks.DEEPSLATE)) return Tone.MUD;
        if(MobSpawns.rockBlock(bed)||bed.is(RockContent.GRAVELS_TAG)) return Tone.ROCK;
        return Tone.OTHER;
    }
    /** The skin a tone makes; {@link Tone#OTHER} keeps {@code last}. */
    public static Skin skinFor(Tone tone,Skin last) {
        return switch(tone) {
            case SAND->Skin.SAND;
            case ROCK->Skin.ROCK;
            case MUD->Skin.MUD;
            case WEED->Skin.WEED;
            case OTHER->last;
        };
    }
    /** The skin the bed under it makes (cuttlefish.md 5): weed over the bed gives WEED, the sand family SAND, mud and dark rock MUD, any
     *  other seabed rock ROCK, anything else keeps {@code last}. */
    public static Skin skinForBed(BlockState bed,boolean weedAbove,Skin last) {return skinFor(bedTone(bed,weedAbove),last);}

    /** What one bed read found: the block, where, and whether weed grows in the 3 x 1 x 3 over it. */
    public record Bed(BlockPos pos,BlockState state,boolean weed) {}

    /** The bed read: the first block with a sturdy top at most {@code maxDown} below {@code from} (1 to {@code maxDown}), and weed in
     *  the 3 x 1 x 3 ring just over it. Null when there is none. One column and nine blocks at most. */
    public static Bed readBed(LevelReader level,BlockPos from,int maxDown) {
        if(!level.hasChunksAt(from.offset(-1,-maxDown,-1),from.offset(1,0,1)))return null;
        var m=from.mutable();
        for(int i=1;i<=maxDown;i++) {
            m.set(from.getX(),from.getY()-i,from.getZ());
            var state=level.getBlockState(m);
            if(!state.isFaceSturdy(level,m,Direction.UP)) continue;
            var bed=m.immutable();
            boolean weed=false;
            for(int dx=-1;dx<=1&&!weed;dx++) for(int dz=-1;dz<=1&&!weed;dz++)
                weed=weed(level.getBlockState(m.set(bed.getX()+dx,bed.getY()+1,bed.getZ()+dz)));
            return new Bed(bed,state,weed);
        }
        return null;
    }

    /** The bed colour on a clock: it reads at most once per {@link #READ_EVERY} ticks (the first call reads at once), however often it is
     *  asked, and keeps the last bed skin when a read finds nothing it knows. */
    public static final class BedSense {
        private long last=Long.MIN_VALUE/2;
        private Skin skin;
        private int reads;
        public BedSense(Skin initial) {this.skin=initial;}
        /** The bed skin at game time {@code now}; {@code read} is called only when a read is due. */
        public Skin update(long now,Supplier<Bed> read) {
            if(now-last<READ_EVERY) return skin;
            last=now;
            reads++;
            var bed=read.get();
            if(bed!=null) skin=skinForBed(bed.state(),bed.weed(),skin);
            return skin;
        }
        public Skin skin() {return skin;}
        public int reads() {return reads;}
    }

    /** The comb jelly's way (client): which of the three CLOUDS frames to draw, so the bands stream with no extra sync. */
    public static int cloudsFrame(int tickCount,float individual) {return Math.floorMod(tickCount/3+(int)(individual*3F),3);}

    // ---------------------------------------------------------------- the hunt

    /** Whether it takes this prey (cuttlefish.md 6), pure: never a player, a kept animal (named, persistent or from a bucket) or one
     *  that is not wild; a vanilla cod or tropical fish through the vanilla rows (full size only); a mod fish through the food web's
     *  strict rule (it lists herring only, and the fish must fit its mouth). */
    public static boolean takes(String preyId,double scale,boolean edible,boolean player,boolean kept,boolean wild) {
        if(player||kept||!wild) return false;
        if(FoodWeb.takesVanilla(FoodWeb.CUTTLEFISH,preyId)) return scale<=1.0001;
        return SnapPreyGoal.strictAllows(FoodWeb.CUTTLEFISH,preyId,scale,edible,false);
    }
    /** What a meal of this prey feeds. */
    public static float worth(String preyId) {
        float vanilla=FoodWeb.vanillaWorth(FoodWeb.CUTTLEFISH,preyId);
        return vanilla>0F?vanilla:FoodWeb.worth(FoodWeb.CUTTLEFISH,preyId);
    }

    /** When it will not hunt: {@link #SATED_TICKS} after a meal. */
    public static final class Appetite {
        private long satedUntil=Long.MIN_VALUE;
        public boolean sated(long now) {return now<satedUntil;}
        public void ate(long now) {satedUntil=now+SATED_TICKS;}
        public long satedUntil() {return satedUntil;}
    }

    /** The velocity a missed fish darts away with: along the line from the cuttlefish, {@link #DART} long. */
    public static Vec3 dart(Vec3 hunter,Vec3 prey) {
        var away=prey.subtract(hunter);
        double len=away.length();
        if(len<1e-6) return new Vec3(DART,0,0);
        return away.scale(DART/len);
    }
    /** The tentacle's reach through a strike: out and back, 0 at both ends, 1 at the middle. */
    public static float tentacleAt(int age) {return tentacleAt((float)age);}
    public static float tentacleAt(float age) {
        if(age<=0||age>=STRIKE_TICKS) return 0F;
        return (float)Math.sin(Math.PI*age/STRIKE_TICKS);
    }

    // ---------------------------------------------------------------- the fright

    /** Whether something frightens it, pure: a feared mob within 8, a player within 6 faster than .15 a tick (or sprinting), any player
     *  within 2.5. Distances are infinite when there is none. */
    public static boolean threatened(double fearedDistance,double playerDistance,double playerSpeed,boolean sprinting) {
        if(fearedDistance<=FEARED_WITHIN) return true;
        if(playerDistance<=PLAYER_WITHIN) return true;
        return playerDistance<=SPEED_WITHIN&&(playerSpeed>=FAST||sprinting);
    }

    /** The flash and the jet as a state machine on a clock. Calm; on a threat DEIMATIC, held at least {@link #DEIMATIC_MIN} ticks; then,
     *  if the threat is within {@link #JET_WITHIN} or still closing, JET for {@link #JET_TICKS}; on any hurt, JET at once. A flash whose
     *  threat went away ends calm and rests {@link #FLASH_REST}; a jet is followed by {@link #FRIGHT_COOLDOWN}. */
    public static final class Alarm {
        public enum Phase {CALM,DEIMATIC,JET}
        private Phase phase=Phase.CALM;
        private int age;
        private long coolUntil=Long.MIN_VALUE;
        private int jets;

        public Phase phase() {return phase;}
        /** Ticks in the current phase. */
        public int age() {return age;}
        public int jets() {return jets;}
        /** One tick. {@code distance} is the nearest threat's, {@code closing} whether it is nearer than at the last sample. */
        public Phase tick(long now,boolean threatened,double distance,boolean closing,boolean hurt) {
            switch(phase) {
                case CALM->{
                    if(hurt) jet();
                    else if(threatened&&now>=coolUntil) {phase=Phase.DEIMATIC;age=0;}
                }
                case DEIMATIC->{
                    age++;
                    if(hurt) {jet();break;}
                    if(age>=DEIMATIC_MIN) {
                        if(threatened&&(distance<=JET_WITHIN||closing)) jet();
                        else if(!threatened) {phase=Phase.CALM;age=0;coolUntil=now+FLASH_REST;}
                        else if(age>=DEIMATIC_MAX) {phase=Phase.CALM;age=0;coolUntil=now+FRIGHT_COOLDOWN;}
                    }
                }
                case JET->{
                    age++;
                    if(age>=JET_TICKS) {phase=Phase.CALM;age=0;coolUntil=now+FRIGHT_COOLDOWN;}
                }
            }
            return phase;
        }
        private void jet() {phase=Phase.JET;age=0;jets++;}
    }

    // ---------------------------------------------------------------- the ink escape

    /** Who struck it. */
    public enum By {PLAYER,MOB,OTHER}
    /** What a strike did: whether it was cancelled (the take failed), whether ink was spent, whether it jets. */
    public record Verdict(boolean cancelled,boolean inked,boolean jet) {}

    /** The ink: ready {@link #INK_COOLDOWN} ticks after the last use. With ink ready the first take (or the first bite of a mob) is
     *  cancelled and it lives; a player's hit always lands (it still inks and jets); anything else (a fall, drowning) is not a strike. */
    public static final class Escape {
        private final StrikeBurst ink=new StrikeBurst(INK_COOLDOWN);
        public StrikeBurst ink() {return ink;}
        public Verdict struck(long now,By by) {
            return switch(by) {
                case PLAYER->new Verdict(false,ink.fire(now),true);
                case MOB->{boolean inked=ink.fire(now);yield new Verdict(inked,inked,true);}
                case OTHER->new Verdict(false,false,false);
            };
        }
    }

    // ---------------------------------------------------------------- loose spots

    /** A cell to hover in: water with water over it and a sturdy bed one or two blocks under it. */
    public static boolean hoverable(Predicate<BlockPos> water,Predicate<BlockPos> floor,BlockPos cell) {
        return water.test(cell)&&water.test(cell.above())&&(floor.test(cell.below())||floor.test(cell.below(2)));
    }
    /** A cell to settle in: water, and a soft bed right under it. */
    public static boolean settleable(Predicate<BlockPos> water,Predicate<BlockPos> softFloor,BlockPos cell) {
        return water.test(cell)&&softFloor.test(cell.below());
    }
    /** A hover cell: softmax over the near ones, claimed ({@link LooseSpots#HOVER}, two to a cell). */
    public static BlockPos hoverCell(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,LooseSpots.HOVER,LooseSpots.HOVER_CAPACITY,who,from,HOVER_R,HOVER_DY,random,valid,now);
    }
    /** A settle cell: claimed as a bed ({@link LooseSpots#BED}, one to a cell). */
    public static BlockPos settleCell(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,LooseSpots.BED,LooseSpots.BED_CAPACITY,who,from,SETTLE_R,SETTLE_DY,random,valid,now);
    }
    /** A prey, softmax over the near ones that nobody else stalks, claimed at its cell ({@link LooseSpots#PREY}, one stalker to a fish).
     *  Null when every fish in reach is taken. */
    public static <P> P pickPrey(RandomSource random,List<? extends P> found,ToDoubleFunction<P> distSq,Function<P,BlockPos> cellOf,
                                 Spots.Claims claims,UUID who,long now) {
        var got=LooseSpots.prey(random,found,distSq,SCAN_X+2,p->claims.free(cellOf.apply(p),LooseSpots.PREY,who,LooseSpots.PREY_CAPACITY,now));
        if(got==null) return null;
        return claims.claim(cellOf.apply(got),LooseSpots.PREY,who,LooseSpots.PREY_CAPACITY,now)?got:null;
    }

    /** Ticks of a hover hold, drawn from 100 to 300. */
    public static int hoverTicks(RandomSource random) {return HOVER_MIN+random.nextInt(HOVER_MAX-HOVER_MIN+1);}
    /** Ticks of a settle's rest, drawn from 400 to 1200. */
    public static int restTicks(RandomSource random) {return REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);}
}
