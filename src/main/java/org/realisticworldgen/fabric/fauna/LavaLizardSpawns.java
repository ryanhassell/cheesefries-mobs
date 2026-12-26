package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PotentSulfurBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PotentSulfurState;
import org.realisticworldgen.fabric.VolcanoContent;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.SulfurDressing;
import org.realisticworldgen.planet.SulfurFlats;
import org.realisticworldgen.planet.VolcanoClock;
import org.realisticworldgen.planet.Volcanoes;

import java.util.function.Predicate;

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

    /** The hot crust of a Sulfur Flats vent only reaches the dry lip immediately beside its source. */
    static boolean ventLedge(ServerLevel level,BlockPos pos,BlockState floor) {
        if(!floor.is(Blocks.SULFUR)&&!floor.is(WorldgenContent.GYPSUM)) return false;
        var planet=MobSpawns.planet(level);
        if(planet==null||!level.getBiome(pos).is(WorldgenContent.SULFUR_FLATS_BIOME)
                ||stockNight(level)||!level.getBlockState(pos).isAir()||!level.canSeeSky(pos)||level.isRainingAt(pos)) return false;
        int x=pos.getX(),z=pos.getZ();
        var field=SulfurFlats.of(planet).nearest(x,z);
        var vent=field==null?null:SulfurDressing.vent(field,x,z);
        if(vent==null||vent.geyser()) return false;
        int vx=(int)Math.floor(vent.x()),vz=(int)Math.floor(vent.z());
        if(Math.abs(x-vx)+Math.abs(z-vz)!=1||level.getChunkSource().getChunkNow(vx>>4,vz>>4)==null) return false;
        var face=new BlockPos(vx,pos.getY(),vz);
        return vent.kind()==SulfurDressing.Kind.CHIMNEY?openVent(level,face,vent.kind()):springBank(level,face.below(2))!=null;
    }

    static BlockPos springBank(ServerLevel level,BlockPos water) {
        return springBank(level,water,p->level.getWorldBorder().isWithinBounds(p)
                &&level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null);
    }

    /** Same exit at admission and at the surface. Only consider a dry, low mineral bank
     *  with clearance for the existing surfacing arc. The higher spawning shelf is not an exit. */
    static BlockPos springBank(BlockGetter level,BlockPos water,Predicate<BlockPos> ready) {
        if(water.getY()<=level.getMinY()||water.getY()+3>level.getMaxY()||!ready.test(water)
                ||!openVent(level,water.above(2),SulfurDressing.Kind.TERRACE)) return null;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var edge=water.relative(dir);
            if(!ready.test(edge)||!level.getBlockState(edge.above()).isAir()
                    ||!level.getBlockState(edge.above(2)).isAir()||!level.getBlockState(edge.above(3)).isAir()) continue;
            var crust=level.getBlockState(edge);
            if(crust.isAir()||!crust.getFluidState().isEmpty()) continue;
            if(crust.is(Blocks.SULFUR)||crust.is(WorldgenContent.GYPSUM)||crust.is(WorldgenContent.HALITE)) return edge.above();
        }
        return null;
    }

    /** At a chimney stand beside the dry opening. At a spring stay one block above the gas layer over the water. */
    static boolean openVent(BlockGetter level,BlockPos face,SulfurDressing.Kind kind) {
        if(!level.getBlockState(face.above()).isAir()) return false;
        var top=level.getBlockState(face);
        if(kind==SulfurDressing.Kind.CHIMNEY)
            return top.is(Blocks.POTENT_SULFUR)&&top.getValue(PotentSulfurBlock.STATE)==PotentSulfurState.DRY;
        if(!top.isAir()||!level.getBlockState(face.below()).isAir()) return false;
        var water=level.getBlockState(face.below(2));
        if(!water.is(Blocks.WATER)||!water.getFluidState().isSource()) return false;
        var bed=level.getBlockState(face.below(3));
        return bed.is(Blocks.POTENT_SULFUR)&&bed.getValue(PotentSulfurBlock.STATE)==PotentSulfurState.WET;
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
