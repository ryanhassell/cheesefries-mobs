package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.GildedContent;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.PlanetModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** PF-D1b (design/prospecting-fauna/marmot.md). THE MARMOT COLONY PLAN: where a colony of 3 to 6 burrow mouths stands on montane grass, the
 *  bare spoil fan of 4 to 7 blocks at each mouth, and the one burrow line each mouth has, a heading and a dip, 8 blocks long.
 *
 *  <p><b>The cue.</b> Where any block on a mouth's line is a GOLD_LODE or EPITHERMAL_GOLD ORE part, 1 to 3 blocks of THAT mouth's fan are
 *  lean gilded gravel ({@link GildedContent#GRAVEL_LEAN}); the rest of every fan is coarse dirt and gravel. The fan lies at the mouth, so it is 0 to 8
 *  blocks to one side of the ore and never a mark over it.
 *
 *  <p><b>Rule zero, by construction.</b> {@link #plan} (sites, mouths, fans, lines) reads the colony seed and the column rule {@link Field} and NOTHING ELSE:
 *  no ore, no block. The ore is asked only by {@link #gilded}, which picks cells out of a fan the plan already made. Take every body away
 *  ({@link Ore} answering false) and the same plan stands, with no gilded cell: {@code MarmotSpoilTests}.
 *
 *  <p>Everything here is pure over three seams ({@link Field}, {@link Ground}, {@link Ore}) so the tests run it on a fake world; {@link #of} builds the
 *  planet's own. One colony per {@link #CELL}-block cell at most, so siting is a hash and one column read per cell, cached. */
public final class MarmotColonies {
    /** The side of one siting cell, blocks. */
    public static final int CELL=64;
    /** Cells that carry a colony where the column rule holds: this many in 100. */
    public static final int ACCEPT_PER_100=70;
    public static final int MOUTHS_MIN=3,MOUTHS_MAX=6,FAN_MIN=4,FAN_MAX=7,LINE=8,GILD_MIN=1,GILD_MAX=3;
    /** The dip of a line, degrees below the horizontal (lodes top out 2 to 12 down: a 15 to 50 degree line of 8 reaches 2 to 6 deep). */
    public static final double DIP_MIN=15,DIP_MAX=50;
    /** Mouths stand 3 to 9 blocks from the colony's centre and at least {@link #APART} from each other. */
    public static final int RING_MIN=3,RING_MAX=9,APART=5;
    // A mouth on the rim may point away from the centre for the entire burrow.
    static final int ORE_REACH=RING_MAX+LINE;

    /** Whether a column is montane grass a colony may stand on ({@code MarmotContent.colonyColumn}); asked once per cell, at its centre. */
    @FunctionalInterface public interface Field {boolean ground(int x,int z);}
    /** The surface height at a column, from the planet model (never from a chunk, so a neighbouring chunk agrees). */
    @FunctionalInterface public interface Ground {int surface(int x,int z);}
    /** Whether a block is an ORE part of a gold body (GOLD_LODE or EPITHERMAL_GOLD). */
    @FunctionalInterface public interface Ore {boolean gold(int x,int y,int z);}

    /** One mouth: its column, the heading (radians) and dip (radians below the horizontal) of its line, and its fan: the cells (x,z) of the spoil, the
     *  mouth's own first. */
    public record Mouth(int x,int z,double heading,double dip,List<int[]> fan) {
        public Mouth {fan=List.copyOf(fan);}
    }
    /** One colony: its cell, its centre column and 3 to 6 mouths. */
    public record Colony(int cellX,int cellZ,int x,int z,List<Mouth> mouths) {
        public Colony {mouths=List.copyOf(mouths);}
    }

    // ---------------------------------------------------------------- the hash

    private static long mix(long z) {
        z+=0x9E3779B97F4A7C15L;
        z=(z^(z>>>30))*0xBF58476D1CE4E5B9L;
        z=(z^(z>>>27))*0x94D049BB133111EBL;
        return z^(z>>>31);
    }
    private static double unit(long seed,long a,long b,long salt) {
        long h=mix(seed^mix(a*0x632BE59BD9B4E019L^mix(b*0x85157AF5D66D8415L^salt)));
        return (h>>>11)*0x1.0p-53;
    }

    // ---------------------------------------------------------------- the plan (no ore)

    /** The colony of a cell, or null: the cell's hash takes it ({@link #ACCEPT_PER_100}), its centre is at least 16 from every cell edge, the column rule
     *  holds at the centre and 3 mouths find room. Pure on the seed, the cell and the field. */
    public static Colony plan(long seed,int cellX,int cellZ,Field field) {
        if(unit(seed,cellX,cellZ,1)*100>=ACCEPT_PER_100) return null;
        int cx=cellX*CELL+16+(int)(unit(seed,cellX,cellZ,2)*(CELL-32)),cz=cellZ*CELL+16+(int)(unit(seed,cellX,cellZ,3)*(CELL-32));
        if(!field.ground(cx,cz)) return null;
        int want=MOUTHS_MIN+(int)(unit(seed,cellX,cellZ,4)*(MOUTHS_MAX-MOUTHS_MIN+1));
        long colonySeed=mix(seed^mix(cellX*0x9E3779B1L^mix(cellZ)));
        var mouths=new ArrayList<Mouth>();
        for(int k=0;k<64&&mouths.size()<want;k++) {
            double a=unit(colonySeed,k,0,5)*Math.PI*2,r=RING_MIN+unit(colonySeed,k,0,6)*(RING_MAX-RING_MIN);
            int mx=cx+(int)Math.round(Math.cos(a)*r),mz=cz+(int)Math.round(Math.sin(a)*r);
            boolean clear=true;
            for(var m:mouths) if(Math.abs(m.x()-mx)<APART&&Math.abs(m.z()-mz)<APART) {clear=false;break;}
            if(!clear) continue;
            int i=mouths.size();
            double heading=unit(colonySeed,i,1,7)*Math.PI*2;
            double dip=Math.toRadians(DIP_MIN+unit(colonySeed,i,1,8)*(DIP_MAX-DIP_MIN));
            mouths.add(new Mouth(mx,mz,heading,dip,fan(colonySeed,i,mx,mz,heading)));
        }
        return mouths.size()<MOUTHS_MIN?null:new Colony(cellX,cellZ,cx,cz,mouths);
    }

    /** The spoil fan of a mouth: the mouth's own cell and 3 to 6 more, 4 to 7 in all, thrown out BEHIND the line (the way the burrow does not go),
     *  a half disc of radius 2, picked by distance and a hash so no two fans are one shape. */
    static List<int[]> fan(long colonySeed,int index,int mx,int mz,double heading) {
        int n=FAN_MIN+(int)(unit(colonySeed,index,2,9)*(FAN_MAX-FAN_MIN+1));
        double dx=-Math.cos(heading),dz=-Math.sin(heading);
        var scored=new ArrayList<double[]>();
        for(int ox=-2;ox<=2;ox++) for(int oz=-2;oz<=2;oz++) {
            if(ox==0&&oz==0) continue;
            double along=ox*dx+oz*dz;
            if(along<-.3) continue;
            scored.add(new double[]{ox,oz,ox*ox+oz*oz-.6*along+unit(colonySeed,index*31+ox*7+oz,3,10)*2.2});
        }
        scored.sort((a,b)->Double.compare(a[2],b[2]));
        var out=new ArrayList<int[]>();
        out.add(new int[]{mx,mz});
        for(int i=0;i<scored.size()&&out.size()<n;i++) out.add(new int[]{mx+(int)scored.get(i)[0],mz+(int)scored.get(i)[1]});
        return out;
    }

    /** The cells of a mouth's line: {@link #LINE} blocks from the mouth, down the dip, as (x,y,z) with y under the surface at the mouth. */
    public static List<int[]> line(Mouth m,Ground ground) {
        int top=ground.surface(m.x(),m.z());
        var out=new ArrayList<int[]>();
        for(int i=1;i<=LINE;i++) {
            out.add(new int[]{m.x()+(int)Math.round(Math.cos(m.heading())*i*Math.cos(m.dip())),
                    top-(int)Math.round(i*Math.sin(m.dip())),m.z()+(int)Math.round(Math.sin(m.heading())*i*Math.cos(m.dip()))});
        }
        return out;
    }

    // ---------------------------------------------------------------- the ore reading

    /** Whether any block of the mouth's line is gold ore. */
    public static boolean onGold(Mouth m,Ground ground,Ore ore) {
        for(var c:line(m,ground)) if(ore.gold(c[0],c[1],c[2])) return true;
        return false;
    }
    /** The fan cells of this mouth that are lean gilded gravel: none when its line meets no gold, else 1 to 3 of its fan cells after the mouth's own
     *  (indices into {@link Mouth#fan}), chosen by the colony seed. */
    public static List<Integer> gilded(long seed,Colony colony,int mouth,Ground ground,Ore ore) {
        var m=colony.mouths().get(mouth);
        if(m.fan().size()<2||!onGold(m,ground,ore)) return List.of();
        long colonySeed=mix(seed^mix(colony.cellX()*0x9E3779B1L^mix(colony.cellZ())));
        int count=Math.min(m.fan().size()-1,GILD_MIN+(int)(unit(colonySeed,mouth,4,11)*(GILD_MAX-GILD_MIN+1)));
        var pool=new ArrayList<Integer>();
        for(int i=1;i<m.fan().size();i++) pool.add(i);
        var out=new ArrayList<Integer>();
        for(int k=0;k<count;k++) out.add(pool.remove((int)(unit(colonySeed,mouth*7+k,5,12)*pool.size())));
        return out;
    }
    /** Whether a fan cell is gravel (else coarse dirt): the colony seed alone. */
    public static boolean gravel(long seed,int x,int z) {return unit(seed,x,z,13)<.5;}

    // ---------------------------------------------------------------- the planet's colonies

    private final long seed;
    private final Field field;
    private final ConcurrentHashMap<Long,Optional<Colony>> cells=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long,List<List<Integer>>> gilds=new ConcurrentHashMap<>();
    private final Ground ground;
    private final java.util.function.Function<Colony,Ore> oreOf;

    public MarmotColonies(long seed,Field field,Ground ground,java.util.function.Function<Colony,Ore> oreOf) {
        this.seed=seed;this.field=field;this.ground=ground;this.oreOf=oreOf;
    }
    public long seed() {return seed;}

    /** The planet's own: the column rule {@link MarmotContent#colonyColumn}, the model's surface, and the gold bodies reaching the colony's box
     *  ({@code Deposits.near}, once per colony). */
    public static MarmotColonies of(PlanetModel model) {
        return model.deriveOnce(MarmotColonies.class,()->{
            var deposits=Deposits.of(model);
            return new MarmotColonies(model.seed,(x,z)->MarmotContent.colonyColumn(model,x,z),
                    (x,z)->(int)Math.floor(model.column(x,z).height()),
                    colony->oreOf(deposits.near(colony.x()-ORE_REACH,colony.z()-ORE_REACH,
                            colony.x()+ORE_REACH,colony.z()+ORE_REACH)));
        });
    }
    /** The ore reading of a list of bodies: a block is gold where a GOLD_LODE or EPITHERMAL_GOLD body's part there is ORE. */
    public static Ore oreOf(List<Deposit> bodies) {
        var gold=new ArrayList<Deposit>();
        for(var d:bodies) if(d.type==Deposits.Type.GOLD_LODE||d.type==Deposits.Type.EPITHERMAL_GOLD) gold.add(d);
        if(gold.isEmpty()) return (x,y,z)->false;
        return (x,y,z)->{
            for(var d:gold) if(d.part(x,y,z)==Deposits.Part.ORE) return true;
            return false;
        };
    }

    /** The colony of a cell (cached), or null. */
    public Colony colony(int cellX,int cellZ) {
        return cells.computeIfAbsent(((long)cellX<<32)^(cellZ&0xFFFFFFFFL),k->Optional.ofNullable(plan(seed,cellX,cellZ,field))).orElse(null);
    }
    /** The colonies whose centre lies within {@code reach} blocks of a column. */
    public List<Colony> near(int x,int z,int reach) {
        var out=new ArrayList<Colony>();
        for(int cz=Math.floorDiv(z-reach,CELL);cz<=Math.floorDiv(z+reach,CELL);cz++)
            for(int cx=Math.floorDiv(x-reach,CELL);cx<=Math.floorDiv(x+reach,CELL);cx++) {
                var c=colony(cx,cz);
                if(c!=null&&Math.abs(c.x()-x)<=reach&&Math.abs(c.z()-z)<=reach) out.add(c);
            }
        return out;
    }
    /** The gilded fan cells of every mouth of a colony (cached; asks {@code Deposits.near} once per colony). */
    public List<List<Integer>> gilds(Colony colony) {
        return gilds.computeIfAbsent(((long)colony.cellX()<<32)^(colony.cellZ()&0xFFFFFFFFL),k->{
            var ore=oreOf.apply(colony);
            var out=new ArrayList<List<Integer>>();
            for(int i=0;i<colony.mouths().size();i++) out.add(gilded(seed,colony,i,ground,ore));
            return out;
        });
    }

    // ---------------------------------------------------------------- laying it

    /** What the laying needs of a chunk: the top block's height of a column, a block, and a block write. */
    public interface Store {
        int top(int x,int z);
        BlockState get(int x,int y,int z);
        void set(int x,int y,int z,BlockState state);
    }
    /** Whether a top block is ground a fan may bare: grass, dirt, podzol or coarse dirt (a stony meadow and the gravelly hills' soil), or frozen peat (the fine ground of a
     *  patterned-ground cell, {@code PatternedGroundBlocks.fine}). Bare gravel, cobble, stone, ice and snow are not: a fan is laid on soil only. */
    public static boolean bareable(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)||state.is(Blocks.PODZOL)||state.is(Blocks.COARSE_DIRT)||state.is(org.realisticworldgen.fabric.WorldgenContent.FROZEN_PEAT);
    }
    /** The block of one fan cell: the mouth's own cell coarse dirt, every other plain cell coarse dirt or gravel (the colony seed), a gilded cell lean gilded gravel. */
    public static BlockState block(boolean gilded,boolean gravel) {
        return gilded?GildedContent.GRAVEL_LEAN.defaultBlockState():gravel?Blocks.GRAVEL.defaultBlockState():Blocks.COARSE_DIRT.defaultBlockState();
    }
    /** Lays the fans of every colony that reaches the chunk whose minimum corner is (minX,minZ): each cell inside the chunk whose top block is bareable. */
    public void lay(int minX,int minZ,Store store) {
        int cx=minX+8,cz=minZ+8;
        for(var colony:near(cx,cz,RING_MAX+8+CELL/2)) {
            List<List<Integer>> gilds=null;
            for(int i=0;i<colony.mouths().size();i++) {
                var m=colony.mouths().get(i);
                for(int f=0;f<m.fan().size();f++) {
                    int x=m.fan().get(f)[0],z=m.fan().get(f)[1];
                    if(x<minX||x>=minX+16||z<minZ||z>=minZ+16) continue;
                    int y=store.top(x,z);
                    if(!bareable(store.get(x,y,z))) continue;
                    if(gilds==null) gilds=gilds(colony);
                    store.set(x,y,z,block(gilds.get(i).contains(f),f!=0&&gravel(seed,x,z)));
                }
            }
        }
    }
}
