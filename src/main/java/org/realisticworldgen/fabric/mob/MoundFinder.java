package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.TermiteColonies;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/** TM-3, R318. WHERE A MOUND-BREAKER GOES: one mound of one colony, chosen cheaply, never the same one as the next body.
 *
 *  Mounds stand in colonies with wide empty country between them (TM-1), so the old shell scan of {@code RANGE} 16 round a
 *  body saw nothing from a few steps out, and two bodies in one spot picked the same block. This class is pure over a
 *  {@link Source} (colonies and tiles, some of them cold) and a {@link Reader} (what a mound's flank looks like now):
 *  <ul>
 *  <li>COLONIES FIRST. The colonies whose ellipse comes within {@link #SEARCH} of the body are read from the cache; only when
 *      none is known is the nearest cold colony cell drawn, one per look. One is picked by softmax on the distance to its
 *      ellipse, never the colony the body fed at last (that is the leave rule), unless it is the only one.</li>
 *  <li>THEN THAT COLONY'S TILES, and only those that touch it, from the cache; at most one cold tile is drawn per look, and
 *      only when fewer than {@link #MIN_CANDIDATES} mounds are known. A tile still cold is read on a later look
 *      ({@link Result#pending}). {@code TermiteMounds.near} is never called: after a reload every tile is cold and a call
 *      over 96 blocks draws nine to sixteen of them on the server thread.</li>
 *  <li>THEN THE MOUND, by softmax on the distance with a bonus for an old one, claimed at capacity 1 through
 *      {@link LooseSpots#pickClaimed} (kind {@link LooseSpots#MOUND}). A mound with a scar under {@code REPAIR} 2 is WORKED and
 *      is passed over: that is the whole bound on open holes, and it replaces a visited list. At most {@link #MAX_READS}
 *      mounds are read per look.</li>
 *  </ul>
 *  The goal walks to {@link Pick#standX} in legs of at most {@link #LEG} blocks (a path past FOLLOW_RANGE fails), on a
 *  hashed side of the mound. */
public final class MoundFinder {
    private MoundFinder() {}

    /** How far from the body a colony's edge or a mound may be, the longest walking leg, and how close the stand point has to
     *  be before the goal looks at the wall itself. */
    public static final int SEARCH=96,LEG=14,NEAR=6;
    /** Mounds known before a cold tile is drawn for more, and mounds read per look. */
    public static final int MIN_CANDIDATES=3,MAX_READS=3,TOP=8;
    /** Softmax temperatures in blocks, and the bonus an old mound is worth in blocks of distance. */
    public static final double COLONY_TEMP=40,MOUND_TEMP=10,OLD_BONUS=6;
    /** The scar stage from which a scar is reopened rather than passed over. */
    public static final int REOPEN_FROM=2;
    /** The largest edge factor of a colony (the ellipse is roughened by up to this much), so a tile test is never too tight. */
    private static final double EDGE_MAX=1+TermiteColonies.EDGE_AMP/2;

    /** What a mound's flank looks like: WHOLE (no scar), REOPENABLE (scars, all at {@link #REOPEN_FROM} or more), WORKED (a scar
     *  under it), UNLOADED (its chunks are not loaded, so nothing was read). */
    public enum State {WHOLE,REOPENABLE,WORKED,UNLOADED}

    /** The state of a mound from the least repair stage among its scars, {@code -1} for none. */
    public static State classify(int leastRepair) {
        if(leastRepair<0) return State.WHOLE;
        return leastRepair<REOPEN_FROM?State.WORKED:State.REOPENABLE;
    }

    /** Colonies and tiles, with the cold ones separated from the cached ones so a caller can count what a look draws. */
    public interface Source {
        /** A cell's colony if cached (the none marker included), else null. */
        TermiteColonies.Colony cachedCell(int cx,int cz);
        /** A cell's colony, drawn if cold. */
        TermiteColonies.Colony cell(int cx,int cz);
        /** A tile's mounds if cached, else null. */
        TermiteMounds.Mound[] cachedTile(int tx,int tz);
        /** A tile's mounds, drawn if cold. */
        TermiteMounds.Mound[] tile(int tx,int tz);
    }
    /** What one mound looks like now: at most {@link #MAX_READS} calls per look. */
    public interface Reader {State state(TermiteMounds.Mound mound);}

    /** The real thing. */
    public static Source of(TermiteMounds mounds) {
        var colonies=mounds.colonies();
        return new Source() {
            @Override public TermiteColonies.Colony cachedCell(int cx,int cz) {return colonies.cellIfCached(cx,cz);}
            @Override public TermiteColonies.Colony cell(int cx,int cz) {return colonies.cell(cx,cz);}
            @Override public TermiteMounds.Mound[] cachedTile(int tx,int tz) {return mounds.tileIfCached(tx,tz);}
            @Override public TermiteMounds.Mound[] tile(int tx,int tz) {return mounds.tile(tx,tz);}
        };
    }

    /** A chosen mound and where to stand to work it. */
    public record Pick(TermiteMounds.Mound mound,TermiteColonies.Colony colony,double standX,double standZ) {}
    /** One look: the pick (null for none), what it cost, and whether a tile of the colony is still cold. */
    public record Result(Pick pick,int coldCells,int coldTiles,int reads,boolean pending) {}

    /** One look from the body at (x, z). {@code avoid} is the colony it fed at last (0 for none), {@code skip} the seed of the one
     *  mound it found nothing in (0 for none); {@code claims} may be null. */
    public static Result look(Source source,Reader reader,RandomSource random,double x,double z,long avoid,long skip,
                              Spots.Claims claims,UUID who,long now) {
        int coldCells=0,coldTiles=0,reads=0;
        // ---- the colony
        var colonies=new ArrayList<TermiteColonies.Colony>();
        var cold=new ArrayList<int[]>();
        int reach=(int)Math.ceil(TermiteColonies.REACH+SEARCH);
        int cell=TermiteColonies.COLONY_CELL;
        for(int cz=Math.floorDiv((int)Math.floor(z)-reach,cell);cz<=Math.floorDiv((int)Math.floor(z)+reach,cell);cz++)
            for(int cx=Math.floorDiv((int)Math.floor(x)-reach,cell);cx<=Math.floorDiv((int)Math.floor(x)+reach,cell);cx++) {
                var c=source.cachedCell(cx,cz);
                if(c==null) cold.add(new int[]{cx,cz});
                else if(!c.none()&&gap(c,x,z)<=SEARCH) colonies.add(c);
            }
        if(colonies.isEmpty()&&!cold.isEmpty()) {
            cold.sort(Comparator.comparingDouble(k->Math.hypot((k[0]+.5)*cell-x,(k[1]+.5)*cell-z)));
            var c=source.cell(cold.get(0)[0],cold.get(0)[1]);
            coldCells++;
            if(!c.none()&&gap(c,x,z)<=SEARCH) colonies.add(c);
        }
        if(colonies.size()>1) {
            var others=new ArrayList<TermiteColonies.Colony>();
            for(var c:colonies) if(c.id()!=avoid) others.add(c);
            if(!others.isEmpty()) colonies=others;
        }
        if(colonies.isEmpty()) return new Result(null,coldCells,0,0,!cold.isEmpty()&&coldCells==0);
        var colony=pickColony(random,colonies,x,z);

        // ---- the tiles of that colony, cached first
        int tile=TermiteMounds.TILE_SIZE;
        double ex=EDGE_MAX*Math.sqrt(sq(colony.a()*colony.cos())+sq(colony.b()*colony.sin()));
        double ez=EDGE_MAX*Math.sqrt(sq(colony.a()*colony.sin())+sq(colony.b()*colony.cos()));
        int t0x=Math.floorDiv((int)Math.floor(Math.max(x-SEARCH,colony.x()-ex)),tile),t1x=Math.floorDiv((int)Math.floor(Math.min(x+SEARCH,colony.x()+ex)),tile);
        int t0z=Math.floorDiv((int)Math.floor(Math.max(z-SEARCH,colony.z()-ez)),tile),t1z=Math.floorDiv((int)Math.floor(Math.min(z+SEARCH,colony.z()+ez)),tile);
        var found=new ArrayList<TermiteMounds.Mound>();
        var coldTilesAt=new ArrayList<int[]>();
        for(int tz=t0z;tz<=t1z;tz++) for(int tx=t0x;tx<=t1x;tx++) {
            if(!tileTouches(colony,tx,tz)) continue;
            var got=source.cachedTile(tx,tz);
            if(got==null) coldTilesAt.add(new int[]{tx,tz});
            else gather(found,got,colony,x,z,skip);
        }
        // A mound another body holds is no candidate: counting it would leave a body beside a crowded colony with three known mounds, all
        // held, and no cold tile ever drawn for more (twelve bodies, ten mounds picked, the last two stranded for good).
        int open=found.size();
        if(claims!=null) for(var m:found)
            if(!claims.free(new BlockPos((int)Math.floor(m.x()),m.base(),(int)Math.floor(m.z())),LooseSpots.MOUND,who,LooseSpots.MOUND_CAPACITY,now)) open--;
        if(open<MIN_CANDIDATES&&!coldTilesAt.isEmpty()) {
            coldTilesAt.sort(Comparator.comparingDouble(k->Math.hypot((k[0]+.5)*tile-x,(k[1]+.5)*tile-z)));
            var first=coldTilesAt.get(0);
            // Drawing a tile reads the colony cells round it. A look draws a cold cell OR a cold tile, never both: first warm the cells
            // the tile needs, one a look, and draw the tile on the look that finds them all cached.
            var range=TermiteMounds.tileCellRange(first[0],first[1]);
            int[] missing=null;double near=1e18;
            for(int cz=range[2];cz<=range[3];cz++) for(int cx=range[0];cx<=range[1];cx++)
                if(source.cachedCell(cx,cz)==null) {
                    double d=Math.hypot((cx+.5)*cell-x,(cz+.5)*cell-z);
                    if(d<near) {near=d;missing=new int[]{cx,cz};}
                }
            if(missing==null) {
                coldTilesAt.remove(0);
                gather(found,source.tile(first[0],first[1]),colony,x,z,skip);
                coldTiles++;
            } else if(coldCells==0) {
                source.cell(missing[0],missing[1]);
                coldCells++;
            }
        }
        boolean pending=!coldTilesAt.isEmpty();
        if(found.isEmpty()) return new Result(null,coldCells,coldTiles,0,pending);

        // ---- the mound
        found.sort(Comparator.comparingDouble((TermiteMounds.Mound m)->-score(m,x,z)));
        var cells=new ArrayList<BlockPos>();
        var byCell=new HashMap<BlockPos,TermiteMounds.Mound>();
        for(var m:found) {
            if(cells.size()>=TOP) break;
            var at=new BlockPos((int)Math.floor(m.x()),m.base(),(int)Math.floor(m.z()));
            if(byCell.putIfAbsent(at,m)==null) cells.add(at);
        }
        while(reads<MAX_READS&&!cells.isEmpty()) {
            // After two misses, check the best remaining site in the last walking leg.
            // Keep the weighted draw when all nearby sites have been tried or claimed.
            List<BlockPos> choices=cells;
            if(reads==MAX_READS-1) {
                for(var cellPos:cells) {
                    var site=byCell.get(cellPos);
                    if(Math.hypot(site.x()-x,site.z()-z)>LEG) continue;
                    if(claims!=null&&!claims.free(cellPos,LooseSpots.MOUND,who,LooseSpots.MOUND_CAPACITY,now)) continue;
                    choices=List.of(cellPos);
                    break;
                }
            }
            var got=LooseSpots.pickClaimed(random,choices,claims,LooseSpots.MOUND,LooseSpots.MOUND_CAPACITY,who,
                    c->score(byCell.get(c),x,z),MOUND_TEMP,now);
            if(got==null) break;
            var m=byCell.get(got);
            reads++;
            var state=reader.state(m);
            if(state==State.WHOLE||state==State.REOPENABLE) return new Result(stand(m,colony,random),coldCells,coldTiles,reads,pending);
            if(claims!=null) claims.release(got,LooseSpots.MOUND,who);
            cells.remove(got);
        }
        return new Result(null,coldCells,coldTiles,reads,pending);
    }

    private static void gather(List<TermiteMounds.Mound> out,TermiteMounds.Mound[] tile,TermiteColonies.Colony colony,double x,double z,long skip) {
        for(var m:tile) {
            if(m.colony()!=colony.id()||m.seed()==skip) continue;
            if(Math.hypot(m.x()-x,m.z()-z)>SEARCH) continue;
            out.add(m);
        }
    }
    private static double score(TermiteMounds.Mound m,double x,double z) {
        return -Math.hypot(m.x()-x,m.z()-z)+(m.old()?OLD_BONUS:0);
    }
    private static double sq(double v) {return v*v;}

    /** How far a point is outside a colony's ellipse (0 inside), before the edge noise. */
    public static double gap(TermiteColonies.Colony c,double x,double z) {
        return Math.max(0,c.q(x,z)-1)*Math.min(c.a(),c.b());
    }
    /** Whether a tile can hold a mound of the colony: the nearest point of the tile is inside the ellipse at its widest edge. */
    public static boolean tileTouches(TermiteColonies.Colony c,int tx,int tz) {
        int t=TermiteMounds.TILE_SIZE;
        double nx=Math.max(tx*t,Math.min(c.x(),(tx+1)*t)),nz=Math.max(tz*t,Math.min(c.z(),(tz+1)*t));
        return c.q(nx,nz)<=EDGE_MAX;
    }
    private static TermiteColonies.Colony pickColony(RandomSource random,List<TermiteColonies.Colony> list,double x,double z) {
        if(list.size()==1) return list.get(0);
        double[] w=new double[list.size()];double total=0;
        for(int i=0;i<w.length;i++) {w[i]=Math.exp(-gap(list.get(i),x,z)/COLONY_TEMP);total+=w[i];}
        double roll=random.nextDouble()*total;
        for(int i=0;i<w.length;i++) {roll-=w[i];if(roll<=0) return list.get(i);}
        return list.get(w.length-1);
    }
    /** The end of the next walking leg from (x, z) toward (sx, sz): at most {@link #LEG} blocks (a path past FOLLOW_RANGE fails) and
     *  usually fewer, turned a little off the straight line while the stand point is still far, so two bodies bound for one place
     *  do not walk one line. */
    public static double[] leg(double x,double z,double sx,double sz,RandomSource random) {
        double dx=sx-x,dz=sz-z,d=Math.hypot(dx,dz);
        if(d<1e-6) return new double[]{x,z};
        double len=Math.min(d,LEG-random.nextInt(5));
        double turn=d>len+1?(random.nextDouble()-.5)*.7:0;
        double ux=dx/d,uz=dz/d,c=Math.cos(turn),s=Math.sin(turn);
        return new double[]{x+(ux*c-uz*s)*len,z+(ux*s+uz*c)*len};
    }
    /** A point on a hashed side of the mound, just outside its body. */
    static Pick stand(TermiteMounds.Mound m,TermiteColonies.Colony colony,RandomSource random) {
        double side=2*Math.PI*Noise.unit(m.seed()^0x57A7D5L)+(random.nextDouble()-.5)*.6;
        // Just outside the wall along that bearing at the first layer, so the wall search of radius 4 about it reaches the wall: reach() is a
        // bound for a bounding box and is often several blocks wider than the body.
        double surface=0,cx=Math.cos(side),cz=Math.sin(side);
        for(double t=0;t<=m.reach()+2;t+=.25)
            if(TermiteMounds.body(m,m.x()+cx*t,m.base()+1,m.z()+cz*t)!=TermiteMounds.Block.NONE) surface=t;
        double r=(surface>0?surface:m.reach())+1.5;
        return new Pick(m,colony,m.x()+Math.cos(side)*r,m.z()+Math.sin(side)*r);
    }
}
