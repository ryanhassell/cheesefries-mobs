package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.mob.Spots;

/** RL-33. Watch a run on planet rivers, or a visible shoal in an ordinary world. */
final class HeronRun {
    static final int RANGE=20,SCAN=100,REST=600,WALK=320,WATCH=100;
    record Site(BlockPos leap,BlockPos stand,HeronShoal.Survey shoal) {
        Site(BlockPos leap,BlockPos stand) {this(leap,stand,null);}
    }

    private long again,until,check;
    private Site site;
    private boolean watching;
    private Spots.Claims claims;
    private UUID bird;

    static boolean available(Heron.Work work,int fed,boolean carrying,boolean day,float fear) {
        return (work==Heron.Work.STAND||work==Heron.Work.WADE)&&day&&fed==0&&!carrying&&fear<.2F;
    }
    boolean due(long now) {return site==null&&now>=again;}
    boolean active() {return site!=null;}
    boolean watching() {return watching;}

    Site find(LevelReader river,Vec3 here,Spots.Claims cells,UUID who,long now) {
        return find(river,here,cells,who,now,null);
    }

    Site find(LevelReader river,Vec3 here,Spots.Claims cells,UUID who,long now,HeronShoal.Survey shoal) {
        if(!due(now)) return null;
        again=now+SCAN;
        var from=BlockPos.containing(here);
        var leap=shoal==null?SalmonRunHotspots.nearest(river,now,from,RANGE):HeronShoal.find(river,here,shoal);
        if(leap==null||from.getY()-leap.getY()<0||from.getY()-leap.getY()>1) return null;
        if(!river.hasChunkAt(leap)||!river.getBlockState(leap).is(Blocks.WATER)) return null;
        // A deeper pool may hold the fish. The bird needs a firm, single-block-deep shelf beside it.
        var pool=new BlockPos(leap.getX(),from.getY(),leap.getZ());
        var options=new ArrayList<BlockPos>();
        for(var p:BlockPos.betweenClosed(pool.offset(-2,0,-2),pool.offset(2,0,2))) {
            double d=p.distSqr(pool);
            if(d==0||d>5||p.distSqr(from)>RANGE*RANGE) continue;
            if(cells.free(p,BirdLife.SHALLOW,who,1,now)&&cells.free(p,ForageTrips.FORAGE,who,1,now))
                options.add(p.immutable());
        }
        // Nearest the leaps first, then shortest walk. A cut-off shelf need not rule out its neighbour.
        options.sort(Comparator.comparingDouble((BlockPos p)->p.distSqr(pool)).thenComparingDouble(p->p.distSqr(from)));
        int routes=0;
        for(var p:options) {
            if(!standable(river,p)||!open(river,p,pool)) continue;
            if(lane(river,here,Vec3.atBottomCenterOf(p))) return new Site(leap,p,shoal);
            if(++routes==4) break;
        }
        return null;
    }

    boolean begin(Site choice,Spots.Claims cells,UUID who,long now) {
        if(choice==null||active()||!cells.claim(choice.stand,BirdLife.SHALLOW,who,1,now)) return false;
        if(!cells.claim(choice.stand,ForageTrips.FORAGE,who,1,now)) {
            cells.release(choice.stand,BirdLife.SHALLOW,who);
            return false;
        }
        site=choice;
        bird=who;
        claims=cells;
        until=now+WALK;
        check=now;
        again=now+REST;
        return true;
    }

    boolean advance(LevelReader river,Vec3 here,long now) {
        if(!active()||now>=until) return false;
        Vec3 to=Vec3.atBottomCenterOf(site.stand);
        Vec3 delta=to.subtract(here);
        if(Math.abs(delta.y)>.45||delta.horizontalDistanceSqr()>(RANGE+1)*(RANGE+1)) return false;
        boolean arriving=!watching&&delta.horizontalDistanceSqr()<.35*.35;
        if(now>=check||arriving&&site.shoal!=null) {
            check=now+20;
            var pool=new BlockPos(site.leap.getX(),site.stand.getY(),site.leap.getZ());
            boolean present=site.shoal==null?SalmonRunHotspots.nearest(river,now,site.leap,0)!=null
                    :HeronShoal.remains(river,here,site);
            if(!present||!standable(river,site.stand)
                    ||!open(river,site.stand,pool)||!river.getBlockState(site.leap).is(Blocks.WATER)
                    ||!claims.refresh(site.stand,BirdLife.SHALLOW,bird,now)
                    ||!claims.refresh(site.stand,ForageTrips.FORAGE,bird,now)) return false;
        }
        if(watching) return delta.horizontalDistanceSqr()<.75*.75&&standable(river,site.stand);
        // Stop before a newly placed obstacle, drained cell or chunk edge, even mid-stride.
        Vec3 step=delta.horizontalDistanceSqr()>1?here.add(delta.normalize()):to;
        if(!lane(river,here,step)) return false;
        if(arriving) {
            watching=true;
            until=now+WATCH;
        }
        return true;
    }

    void end() {
        if(!active()) return;
        claims.release(site.stand,BirdLife.SHALLOW,bird);
        claims.release(site.stand,ForageTrips.FORAGE,bird);
        site=null;
        claims=null;
        bird=null;
        watching=false;
    }

    /** Only the targeted salmon can confirm its own breach. Station cues remain anonymous. */
    static boolean breach(LevelReader river,BlockPos bird,BlockPos fish,long now,UUID salmon) {
        if(salmon==null) return false;
        if(!river.hasChunksAt(BlockPos.min(bird,fish),BlockPos.max(bird,fish))) return false;
        for(var leap:SalmonRunHotspots.recent(river,now,salmon)) {
            if(now-leap.time()>Heron.STRIKE_TICKS) continue;
            var launch=BlockPos.of(leap.pos());
            if(Math.abs(launch.getY()-fish.getY())>2||launch.atY(fish.getY()).distSqr(fish)>4) continue;
            if(!river.getBlockState(fish).isAir()) return false;
            var below=river.getBlockState(fish.below());
            return below.is(Blocks.WATER)||below.isAir()&&river.getBlockState(fish.below(2)).is(Blocks.WATER);
        }
        return false;
    }

    /** Match the shallow-water pace of ForageTrips. Keep vertical physics and ease the last step. */
    static Vec3 wade(Vec3 from,Vec3 to,Vec3 motion) {
        Vec3 flat=to.subtract(from).multiply(1,0,1);
        Vec3 pace=flat.normalize().scale(Math.min(.075,flat.length()*.12));
        return motion.lerp(new Vec3(pace.x,motion.y,pace.z),.45);
    }

    private static boolean standable(LevelReader river,BlockPos p) {
        if(!river.hasChunkAt(p)||!river.getBlockState(p).is(Blocks.WATER)||!river.getBlockState(p.above()).isAir()) return false;
        var floor=p.below();
        return river.getBlockState(floor).isFaceSturdy(river,floor,Direction.UP);
    }

    /** No watching a leap through a boulder or through a solid sheet of ice. */
    private static boolean open(LevelReader river,BlockPos stand,BlockPos pool) {
        for(var p:BlockPos.betweenClosed(BlockPos.min(stand,pool),BlockPos.max(stand,pool)))
            if(!river.hasChunkAt(p)||!river.getBlockState(p).is(Blocks.WATER)||!river.getBlockState(p.above()).isAir()) return false;
        return true;
    }

    /** Exact width of the heron through the shallows, including turns past block corners. */
    private static boolean lane(LevelReader river,Vec3 from,Vec3 to) {
        int y=BlockPos.containing(from).getY();
        Vec3 a=new Vec3(from.x,y+.5,from.z),b=new Vec3(to.x,y+.5,to.z);
        var lo=BlockPos.containing(Math.min(a.x,b.x)-.35,y,Math.min(a.z,b.z)-.35);
        var hi=BlockPos.containing(Math.max(a.x,b.x)+.35,y,Math.max(a.z,b.z)+.35);
        if(!river.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var cell=new AABB(p).inflate(.35,0,.35);
            if((cell.contains(a)||cell.contains(b)||cell.clip(a,b).isPresent())&&!standable(river,p)) return false;
        }
        return true;
    }
}
