package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.WorldgenContent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.realisticworldgen.fabric.Heights;

/** Ibex use individual salt faces. A bighorn band visits a ledge with six exposed faces
 *  or a player's salt pile. All searches read blocks already in loaded chunks. */
public final class MineralLicks {
    private MineralLicks() {}

    // A ticketed chunk can still be generating. A visit only uses terrain available on this tick.
    static boolean ready(LevelReader level,BlockPos at) {
        return level instanceof ServerLevel server
                ?server.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4)!=null
                :level.hasChunkAt(at);
    }

    public static boolean salty(BlockState state) {
        return state.is(WorldgenContent.HALITE)
                ||state.is(WorldgenContent.POINTED_HALITE)
                ||state.is(WorldgenContent.HALITE_CLUSTER)
                ||state.is(WorldgenContent.SALT_PILE);
    }

    static final int MIN_FACES=6, RADIUS=6;
    record Site(List<BlockPos> faces,boolean pile) {
        Site {faces=List.copyOf(faces);}
        boolean active(Predicate<BlockPos> exposed) {
            int left=pile?1:MIN_FACES;
            for(var p:faces) if(exposed.test(p)&&--left==0) return true;
            return false;
        }
        boolean exposed(LevelReader level,BlockPos p) {
            return ready(level,p)&&level.getBlockState(p).is(pile?WorldgenContent.SALT_PILE:WorldgenContent.HALITE)
                    &&level.getBlockState(p.above()).isAir();
        }
        BlockPos reserve(Spots.Claims claims,UUID who,RandomSource random,BlockPos from,long now,Predicate<BlockPos> exposed) {
            if(!active(exposed)) return null;
            // If already within licking distance, wait for one of those faces.
            // Taking a free face across a gap can strand two sheep on opposite sides.
            var candidates=faces.stream().filter(exposed).toList();
            var here=net.minecraft.world.phys.Vec3.atBottomCenterOf(from);
            var close=candidates.stream().filter(p->here.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(p))
                    <=LickGoal.AT*LickGoal.AT).toList();
            return LooseSpots.pickClaimed(random,close.isEmpty()?candidates:close,claims,
                    LooseSpots.LICK,LooseSpots.LICK_CAPACITY,who,p->-p.distSqr(from),.35,now);
        }
    }

    /** Prefer the nearest full ledge, measuring in the horizontal plane. Only a compact
     *  shelf qualifies. Keep at most twelve faces so rechecking a visit stays cheap. */
    static Site ledge(BlockPos from,List<BlockPos> rock) {
        if(rock.size()<MIN_FACES) return null;
        var centers=new ArrayList<>(rock);
        centers.sort(java.util.Comparator.comparingDouble(p->p.distSqr(from)));
        var byColumn=new java.util.HashMap<Long,BlockPos>();
        for(var p:rock) byColumn.put(BlockPos.asLong(p.getX(),0,p.getZ()),p);
        for(var center:centers) {
            var shelf=new ArrayList<BlockPos>();
            for(int dx=-RADIUS;dx<=RADIUS;dx++) for(int dz=-RADIUS;dz<=RADIUS;dz++) {
                if(dx*dx+dz*dz>RADIUS*RADIUS) continue;
                var p=byColumn.get(BlockPos.asLong(center.getX()+dx,0,center.getZ()+dz));
                if(p!=null&&Math.abs(p.getY()-center.getY())<=1&&center.distSqr(p)<=RADIUS*RADIUS) shelf.add(p);
                if(shelf.size()==12) return new Site(shelf,false);
            }
            if(shelf.size()>=MIN_FACES) return new Site(shelf,false);
        }
        return null;
    }

    /** One surface pass per planned visit. Avoid the cubic search used for solitary cliff faces. */
    static Site placed(LevelReader level,BlockPos from,int reach,int down,int up) {
        var rock=new ArrayList<BlockPos>();
        BlockPos pile=null;
        var at=new BlockPos.MutableBlockPos();
        int x0=from.getX()-reach,z0=from.getZ()-reach,x1=from.getX()+reach,z1=from.getZ()+reach;
        for(int cx=x0>>4;cx<=x1>>4;cx++) for(int cz=z0>>4;cz<=z1>>4;cz++) {
            if(!level.hasChunk(cx,cz)) continue;
            var chunk=level instanceof ServerLevel server?server.getChunkSource().getChunkNow(cx,cz)
                    :level.getChunk(cx,cz,ChunkStatus.FULL,false);
            if(chunk==null) continue;
            for(int x=Math.max(cx*16,x0);x<=Math.min(cx*16+15,x1);x++)
                for(int z=Math.max(cz*16,z0);z<=Math.min(cz*16+15,z1);z++) {
                    int y=Heights.top(chunk,Heightmap.Types.WORLD_SURFACE,x,z);
                    if(y<from.getY()-down||y>from.getY()+up) continue;
                    at.set(x,y,z);
                    var state=chunk.getBlockState(at);
                    if(!state.is(WorldgenContent.SALT_PILE)&&!state.is(WorldgenContent.HALITE)) continue;
                    if(!chunk.getBlockState(at.above()).isAir()) continue;
                    if(state.is(WorldgenContent.HALITE)) rock.add(at.immutable());
                    else if(pile==null||at.distSqr(from)<pile.distSqr(from)) pile=at.immutable();
                }
        }
        return pile==null?ledge(from,rock):new Site(List.of(pile),true);
    }

    public static BlockPos nearest(LevelReader level,BlockPos from,int reach,int down,int up) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=reach;r++) {
            BlockPos best=null;double closest=Double.MAX_VALUE;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(r>0&&Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz);
                if(!ready(level,cursor)) continue;
                for(int dy=-down;dy<=up;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!salty(level.getBlockState(cursor))) continue;
                    // A face has to be reachable to be licked: something with air over it, not a vein sealed in rock.
                    if(!level.getBlockState(cursor.above()).isAir()) continue;
                    double d=cursor.distSqr(from);
                    if(d<closest) {closest=d;best=cursor.immutable();}
                }
            }
            if(best!=null) return best;
        }
        return null;
    }

    /** BIRDS-NESTS 2.7 (BN-6). A salty face an animal will work, chosen LOOSELY: up to eight faces found by a ring scan from a
     *  random start (inside the vertical window), one by softmax over the distance, a face nobody else holds (capacity one).
     *  {@link #nearest} is the old first-nearest search: it sends every animal that thirsts for salt in the same tick to the same
     *  block. {@code isFace} is {@code salty and air over it}. Null when none is free. */
    public static BlockPos faceSpot(net.minecraft.world.level.LevelReader level,Spots.Claims claims,java.util.UUID who,BlockPos from,
                                    int reach,int down,int up,net.minecraft.util.RandomSource random,long now) {
        return faceSpot(new Spots.LevelEnv(level),c->isFace(level,c),claims,who,from,reach,down,up,random,now);
    }
    public static BlockPos faceSpot(Spots.Env env,java.util.function.Predicate<BlockPos> isFace,Spots.Claims claims,java.util.UUID who,
                                    BlockPos from,int reach,int down,int up,net.minecraft.util.RandomSource random,long now) {
        int lo=from.getY()-down,hi=from.getY()+up;
        return LooseSpots.nearby(env,claims,LooseSpots.LICK,LooseSpots.LICK_CAPACITY,who,from,reach,Math.max(down,up),random,
                c->c.getY()>=lo&&c.getY()<=hi&&isFace.test(c),now);
    }
    /** A salty face with air over it (reachable: not a vein sealed in rock). */
    public static boolean isFace(LevelReader level,BlockPos at) {
        return ready(level,at)&&salty(level.getBlockState(at))&&level.getBlockState(at.above()).isAir();
    }
}
