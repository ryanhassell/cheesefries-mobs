package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.VolcanoContent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.VolcanoClock;
import org.realisticworldgen.planet.Volcanoes;

public final class LavaLizardSpawns {
    private LavaLizardSpawns() {}

    /** Blocks inside and outside the crest of a lava lake's rim that count as its rim. */
    public static final double RIM_IN=6,RIM_OUT=8;
    /** A cave's first eight blocks from its mouth are lit by the day; sky light falls one a block into the cave. */
    public static final int MOUTH_DEPTH=8,MOUTH_SKY_LIGHT=15-MOUTH_DEPTH;

    // ---------------------------------------------------------------- the column (model only)

    /** Whether an edifice of this kind and youth is ACTIVE (still alive; a flank cone never is). */
    public static boolean active(Volcanoes.Kind kind,double youth) {return VolcanoClock.activity(kind,youth)==VolcanoClock.Activity.ACTIVE;}
    /** Whether a column {@code gap} blocks out from the crest of the crater of an edifice with this summit is on the rim of a LAVA LAKE
     *  (NaN: the rim is breached there, no rim). */
    public static boolean lavaRim(int summit,double gap) {
        return summit==Volcanoes.LAVA_LAKE&&!Double.isNaN(gap)&&gap>=-RIM_IN&&gap<=RIM_OUT;
    }
    /** Whether a column's ground is a fresh smooth pahoehoe flow: a flow unit (age >= 0) younger than the fresh limit, of pahoehoe. */
    public static boolean freshFlow(double age,Volcanoes.Cover cover) {
        return age>=0&&age<Volcanoes.FRESH_FLOW&&cover==Volcanoes.Cover.PAHOEHOE;
    }

    /** What the model says about one column: an ACTIVE edifice's ground, and whether it is a lava lake's rim or a fresh flow. */
    public record Column(boolean rim,boolean flow) {
        public boolean any() {return rim||flow;}
    }
    public static final Column NONE=new Column(false,false);

    /** The model's answer for a block column. Cheap: one {@code place} lookup, and the ground only on a young active edifice. */
    public static Column column(PlanetModel planet,int blockX,int blockZ) {
        var volcanoes=planet.volcanoes;
        var place=volcanoes.place(blockX+.5,blockZ+.5);
        if(place==null) return NONE;
        var e=place.edifice();
        if(!active(e.kind(),e.youth())) return NONE;
        boolean rim=lavaRim(e.summit(),volcanoes.rimGap(e,blockX+.5,blockZ+.5));
        var ground=volcanoes.ground(blockX+.5,blockZ+.5);
        boolean flow=ground!=null&&freshFlow(ground.age(),ground.top());
        return new Column(rim,flow);
    }
    /** The stock row's column rule: the column is the ground of an ACTIVE edifice at all (rim, fresh flow, or the cave mouth the block rule finds). */
    public static boolean activeColumn(PlanetModel planet,int blockX,int blockZ) {
        var place=planet.volcanoes.place(blockX+.5,blockZ+.5);
        return place!=null&&active(place.edifice().kind(),place.edifice().youth());
    }

    // ---------------------------------------------------------------- the block

    /** Hot, bare, dark rock a lava lizard stands and basks on: the basalt family, the mod's pahoehoe and cinder, blackstone, obsidian, and
     *  MAGMA blocks (it is heat-proof). */
    public static boolean hotRock(BlockState s) {
        if(s.is(Blocks.MAGMA_BLOCK)||s.is(Blocks.BASALT)||s.is(Blocks.SMOOTH_BASALT)||s.is(Blocks.POLISHED_BASALT)
                ||s.is(Blocks.BLACKSTONE)||s.is(Blocks.OBSIDIAN)||s.is(VolcanoContent.PAHOEHOE_BASALT)) return true;
        return "cinder".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
    }

    /** What the block rule reads of one candidate cell. {@code skyLight} is the sky light AT the cell. */
    public record Site(boolean day,boolean raining,boolean openSky,int skyLight,boolean hotFloor,Column column,boolean volcanicCave) {}

    /** The cave-mouth clause: not under open sky, but the day has crept in at least to {@link #MOUTH_SKY_LIGHT}, in volcanic rock. */
    public static boolean caveMouth(boolean openSky,int skyLight,boolean volcanicCave) {
        return !openSky&&volcanicCave&&skyLight>=MOUTH_SKY_LIGHT;
    }
    /** The whole rule: by day, dry, in the sun, on hot rock, and at a rim, a fresh flow or a cave mouth. */
    public static boolean accepts(Site s) {
        if(!s.day()||s.raining()||!s.hotFloor()) return false;
        if(s.openSky()) return s.column().any();
        return caveMouth(false,s.skyLight(),s.volcanicCave());
    }

    /** The stock row's block rule, from a level. {@code planet} comes from the level's generator (null away from a planet: no spawn). */
    public static boolean site(ServerLevel level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        var floor=level.getBlockState(pos.below());
        if(!hotRock(floor)) return false;
        boolean sky=level.canSeeSky(pos);
        var column=column(planet,pos.getX(),pos.getZ());
        int light=sky?15:level.getBrightness(LightLayer.SKY,pos);
        boolean cave=!sky&&activeColumn(planet,pos.getX(),pos.getZ());
        return accepts(new Site(!stockNight(level),level.isRainingAt(pos),sky,light,true,column,cave));
    }
    private static boolean stockNight(ServerLevel level) {return SmallFaunaStock.Rules.night(level);}
}
