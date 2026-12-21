package org.realisticworldgen.fabric.mob;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BeaverLodgeBlockEntity;
import org.realisticworldgen.fabric.BeaverLodgeVentBlock;

/** RL-33. An otter looking for prey remembers nearby vent addresses, never lodges or chunks. */
final class BeaverRefuge {
    private static final int RADIUS=6,RECHECK=10;
    private final ArrayList<BlockPos> vents=new ArrayList<>();
    private final Lodges lodges;
    private BlockPos origin;
    private int margin;
    private long expires;

    interface Lodges {
        void collect(int x,int z,int low,int high,List<BlockPos> found);
        boolean occupied(BlockPos vent);
    }

    record Loaded(PathfinderMob hunter) implements Lodges {
        @Override public void collect(int x,int z,int low,int high,List<BlockPos> found) {
            var level=(ServerLevel)hunter.level();
            var chunk=level.getChunkSource().getChunkNow(x,z);
            if(chunk==null||chunk.getBlockEntities().isEmpty()) return;
            int top=Math.min(level.getMaxY(),high)>>4;
            for(int y=Math.max(level.getMinY(),low)>>4;y<=top;y++) {
                var section=chunk.getSection(level.getSectionIndexFromSectionY(y));
                if(section.hasOnlyAir()||!section.maybeHas(s->s.getBlock() instanceof BeaverLodgeVentBlock)) continue;
                for(var entity:chunk.getBlockEntities().values())
                    if(entity instanceof BeaverLodgeBlockEntity lodge&&!lodge.isRemoved())
                        found.add(lodge.getBlockPos());
                return;
            }
        }

        @Override public boolean occupied(BlockPos vent) {
            var chunk=((ServerLevel)hunter.level()).getChunkSource().getChunkNow(vent.getX()>>4,vent.getZ()>>4);
            return chunk!=null&&chunk.getBlockEntities().get(vent) instanceof BeaverLodgeBlockEntity lodge
                    &&!lodge.isRemoved()&&lodge.count()>0;
        }
    }

    BeaverRefuge(Lodges lodges) {this.lodges=lodges;}

    private boolean stale(long now,BlockPos at) {
        return origin==null||now>=expires||Math.abs(at.getX()-origin.getX())>margin
                ||Math.abs(at.getY()-origin.getY())>margin||Math.abs(at.getZ()-origin.getZ())>margin;
    }

    void beginSearch() {origin=null;}

    boolean allows(long now,Vec3 hunter,Vec3 prey) {
        if(origin==null) survey(now,BlockPos.containing(hunter),ChaseFishGoal.RANGE);
        return !protects(hunter)&&!protects(prey);
    }

    // A selection covers every candidate once. On pursuit only the immediate surroundings matter.
    private void survey(long now,BlockPos at,int range) {
        vents.clear();
        origin=at;
        margin=range;
        expires=now+RECHECK;
        int reach=range+RADIUS;
        for(int x=(at.getX()-reach)>>4;x<=(at.getX()+reach)>>4;x++)
            for(int z=(at.getZ()-reach)>>4;z<=(at.getZ()+reach)>>4;z++)
                lodges.collect(x,z,at.getY()-reach,at.getY()+reach,vents);
    }

    /** Actual residents matter. A vent can empty, refill or disappear between consecutive strokes. */
    private boolean protects(Vec3 point) {
        for(var vent:vents)
            if(vent.distToCenterSqr(point)<=RADIUS*RADIUS&&lodges.occupied(vent)) return true;
        return false;
    }

    boolean interrupt(long now,Vec3 hunter,Vec3 prey,double take) {
        var from=BlockPos.containing(hunter);
        var to=BlockPos.containing(prey);
        // Even a freshly placed or reloaded vent protects the very first attempted catch.
        if(hunter.distanceToSqr(prey)<=take*take) survey(now,from,2);
        else if(stale(now,from)||stale(now,to)) {
            // Bound the query even if an outside command moved the quarry across the world.
            if(hunter.distanceToSqr(prey)>32*32) {
                survey(now,from,0);
                if(protects(hunter)) return true;
                survey(now,to,0);
            } else {
                var center=BlockPos.containing(hunter.lerp(prey,.5));
                survey(now,center,3+(int)Math.ceil(hunter.distanceTo(prey)*.5));
            }
        }
        return protects(hunter)||protects(prey);
    }
}
