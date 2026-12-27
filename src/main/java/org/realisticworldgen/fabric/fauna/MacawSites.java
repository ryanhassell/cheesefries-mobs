package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.Heights;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.RiverMargins;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Daily choice of an exposed bank, independent of where the flock finds a nest. */
public final class MacawSites {
    private MacawSites() {}
    public record Landing(BlockPos air,Direction face,boolean laterite) {
        public Landing(BlockPos air,Direction face) {this(air,face,false);}
    }
    public static final int MIN_CLAY=5;
    // Standalone Wildlife has clay but never registers the optional Worldgen mineral.
    private static final Identifier LATERITE=Identifier.fromNamespaceAndPath("realistic_worldgen","laterite");
    static boolean jungle(PlanetModel model,int x,int z) {
        if(!MobSpawns.jungleColumn(model,x,z))return false;
        var s=model.column(x,z);
        return s.riverWater()>model.config.seaLevel()+1&&s.channelDistance()<=5;
    }
    static boolean habitat(ServerLevel level,BlockPos at) {
        var model=MobSpawns.planet(level);
        if(model==null||canopy(level,at)==null)return false;
        for(int r=0;r<=60;r+=6)for(var side:Direction.Plane.HORIZONTAL) {
            var p=at.relative(side,r);
            var s=model.column(p.getX(),p.getZ());
            if(s.channelDistance()<.95&&s.riverWater()>model.config.seaLevel()+1&&Double.isFinite(s.water()))return true;
        }
        return false;
    }
    static BlockPos canopy(ServerLevel level,BlockPos from) {
        for(int r=0;r<=10;r+=2)for(int x=-r;x<=r;x+=2)for(int z=-r;z<=r;z+=2) {
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            var p=from.offset(x,0,z);
            if(!level.hasChunkAt(p))continue;
            int y=Heights.top(level,Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
            var leaf=p.atY(y);
            if(level.getBlockState(leaf).is(BlockTags.LEAVES)&&level.isEmptyBlock(leaf.above()))return leaf.above();
        }
        return null;
    }
    private static Block mineral(Level level,BlockPos pos) {
        if(!level.hasChunkAt(pos))return null;
        var block=level.getBlockState(pos).getBlock();
        return block==Blocks.CLAY||LATERITE.equals(BuiltInRegistries.BLOCK.getKey(block))?block:null;
    }
    private static boolean space(Level level,BlockPos air) {
        return level.hasChunkAt(air)&&level.isEmptyBlock(air)&&level.isEmptyBlock(air.above());
    }
    /** A saved flock remembers the wall direction. Read its mineral from the current bank. */
    static Landing restore(Level level,BlockPos air,Direction face) {
        if(!face.getAxis().isHorizontal()||!space(level,air))return null;
        var block=mineral(level,air.relative(face));
        return block==null?null:new Landing(air,face,block!=Blocks.CLAY);
    }
    // The flock descends from above. A branch over the first open face must not hide
    // the other side of this same cut. Only the approach needs an open sky column.
    private static Landing exposed(Level level,BlockPos pos,Block block,boolean approach,Set<BlockPos> occupied) {
        for(var side:Direction.Plane.HORIZONTAL) {
            var air=pos.relative(side);
            // At a bend two mineral blocks can face the same air cell. Keep the earlier
            // bird there and try the remaining sides of this block before giving up.
            if(!occupied.contains(air)&&space(level,air)&&(!approach||level.canSeeSky(air.above())))return new Landing(air,side.getOpposite(),block!=Blocks.CLAY);
        }
        return null;
    }
    /** A patch needs five places on the same material. Two walls at a corner can share one air cell. */
    public static List<Landing> faces(Level level,BlockPos centre) {
        return faces(level,centre,Integer.MAX_VALUE);
    }
    /** The renderer seats birds in search order. Stop once every visible member has a place. */
    static List<Landing> faces(Level level,BlockPos centre,int limit) {
        return faces(level,centre,limit,null);
    }
    // Use the synced wall for the lead bird, even if another side opens during the visit.
    static List<Landing> faces(Level level,BlockPos centre,int limit,Direction wall) {
        if(limit<=0)return List.of();
        var block=mineral(level,centre);
        if(block==null)return List.of();
        var anchor=wall==null?exposed(level,centre,block,false,Set.of()):restore(level,centre.relative(wall.getOpposite()),wall);
        return List.copyOf(faces(level,centre,block,limit,anchor));
    }
    private static List<Landing> faces(Level level,BlockPos centre,Block block,int limit,Landing anchor) {
        var out=new ArrayList<Landing>();
        var occupied=new HashSet<BlockPos>();
        for(int r=0;r<=6;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++) {
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            for(int h=-3;h<=3;h++) {
                if(i*i+j*j+h*h>36)continue;
                var pos=centre.offset(i,h,j);
                if(!level.hasChunkAt(pos)||!level.getBlockState(pos).is(block))continue;
                var face=pos.equals(centre)?anchor:exposed(level,pos,block,false,occupied);
                if(face!=null&&occupied.add(face.air())) {
                    out.add(face);
                    if(out.size()>=limit)return out;
                }
            }
        }
        return List.copyOf(out);
    }
    public static boolean holds(Level level,Landing site) {
        if(site==null||!site.equals(restore(level,site.air(),site.face()))||!level.canSeeSky(site.air().above()))return false;
        var centre=site.air().relative(site.face());
        var block=level.getBlockState(centre).getBlock();
        return faces(level,centre,block,MIN_CLAY,site).size()>=MIN_CLAY;
    }
    static Landing candidate(Level level,BlockPos pos,boolean clayOnly) {
        var block=mineral(level,pos);
        if(block==null||clayOnly&&block!=Blocks.CLAY)return null;
        var site=exposed(level,pos,block,true,Set.of());
        return site!=null&&faces(level,pos,block,MIN_CLAY,site).size()>=MIN_CLAY?site:null;
    }
    /** Loaded columns only. Check the existing river margin before descending through up to eight surface blocks. */
    public static Landing bank(ServerLevel level,BlockPos from) {
        var model=MobSpawns.planet(level);
        if(model==null)return null;
        return find(from,p->{
            if(!level.hasChunkAt(p))return null;
            int x=p.getX(),z=p.getZ();
            var s=model.column(x,z);
            if(!RiverMargins.margin(model,s,x,z))return null;
            return new Cut(Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),(int)Math.floor(s.riverWater()));
        },(pos,clayOnly)->candidate(level,pos,clayOnly));
    }
    record Cut(int top,int water) {}
    static Landing find(BlockPos from,Function<BlockPos,Cut> river,BiFunction<BlockPos,Boolean,Landing> check) {
        // PF-V2. Keep the first good laterite cut in reserve. A traditional clay visit wins
        // anywhere in the existing search without a second pass over the river margin.
        Landing fallback=null;
        for(int r=0;r<=40;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++) {
            if(Math.max(Math.abs(i),Math.abs(j))!=r||i*i+j*j>1600)continue;
            var p=from.offset(i,0,j);
            var cut=river.apply(p);
            if(cut==null)continue;
            for(int y=cut.top();y>Math.max(cut.top()-8,cut.water());y--) {
                var candidate=check.apply(p.atY(y),fallback!=null);
                if(candidate==null)continue;
                if(!candidate.laterite())return candidate;
                fallback=candidate;
            }
        }
        return fallback;
    }
}
