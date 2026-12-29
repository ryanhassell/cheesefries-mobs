package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.BurrowMouth;
import org.realisticworldgen.fabric.fauna.FlatSpriteContent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** MF-G0c (design/more-fauna/G0.md 0 and 3; RUN1 4.1, RUN2 4.2). A SETT: the set of drawn burrow mouths an animal group
 *  goes under at, shared by the badger (a bank with two or three mouths), the meerkat (a level warren of four to six ground
 *  holes) and any later digger. NOTHING IS DUG: a mouth is a {@link BurrowMouth} decal bound to an owner, exactly as the
 *  fennec's den (the fennec is frozen: {@code Fennec.denSite}/{@code ensureMouth} are copied in spirit here, never refactored).
 *
 *  <p>This class is the SITE RULE and the mouth layout, pure over {@link Ground} (a {@link Spots.Env} that also answers the
 *  few block questions the rule asks), so {@code SettTests} runs it on a fake world. {@link SettGoal} is the goal that uses a
 *  site; the caller's parameters ({@link Params}) say what ground a bank is and how many mouths there are.
 *
 *  <p>A BANK site: a standing cell with a face of earth beside it at foot level, earth behind the face, at least
 *  {@link Params#roof} solid blocks above the face (a bank, not a one-block step) and the sky within
 *  {@link Params#sky} blocks above it (a bank, not a cave), no water within {@link Params#waterClear} and no other mouth within
 *  {@link Params#spacing}. The main mouth is a {@code bank_hole} on that face; the others are 2 to 4 blocks from it, a second
 *  {@code bank_hole} on the same face or a {@code ground_hole} (with spoil) on the bank's top. The FLAT FALLBACK (no bank
 *  found): a level patch of open earth, ground holes only. */
public final class Sett {
    private Sett() {}

    /** The most mouths any caller may ask for (the badger asks 1 to 4, the meerkat 4 to 6). */
    public static final int MAX_MOUTHS=6;

    /** The block questions of the site rule. {@code earth} is the CALLER's idea of diggable ground (a badger: soil, sand,
     *  gravel, clay, never rock or a player's block), {@code solid} any full block. */
    public interface Ground extends Spots.Env {
        boolean earth(BlockPos pos);
        boolean solid(BlockPos pos);
        /** Air to stand or dig in: no collision and no fluid. */
        boolean passable(BlockPos pos);
        /** Open sky above this cell. */
        boolean sky(BlockPos pos);
        boolean water(BlockPos pos);
        /** Another animal's burrow mouth within {@code within} blocks of the cell. */
        boolean otherMouth(BlockPos pos,int within);
    }

    /** What kind of face a mouth sits on: a wall of the bank, or the ground (UP). */
    public enum FaceKind {BANK,GROUND}

    /** One mouth: the earth block {@code solid} and the {@code face} of it the decal is drawn on. */
    public record Mouth(BlockPos solid,Direction face) {
        /** The open cell in front of the mouth, where the animal stands to go under. */
        public BlockPos cell() {return solid.relative(face);}
        public FaceKind kind() {return face==Direction.UP?FaceKind.GROUND:FaceKind.BANK;}
        /** Where a decal is drawn. */
        public Vec3 point() {return BurrowMouth.surfacePoint(solid,face);}
    }

    /** A chosen sett: its centre cell, its mouths (never empty) and whether it is the flat fallback. */
    public record Site(BlockPos centre,List<Mouth> mouths,boolean flat) {
        public Site {mouths=List.copyOf(mouths);}
        public List<BlockPos> cells() {
            var out=new ArrayList<BlockPos>(mouths.size());
            for(var m:mouths) out.add(m.cell());
            return out;
        }
        /** The mouth whose standing cell is {@code cell}, or null. */
        public Mouth at(BlockPos cell) {
            for(var m:mouths) if(m.cell().equals(cell)) return m;
            return null;
        }
    }

    /** The caller's parameters. Defaults are the badger's (a bank, 2 to 3 mouths, spacing 32, the flat fallback). */
    public static final class Params {
        public EnumSet<FaceKind> faces=EnumSet.of(FaceKind.BANK,FaceKind.GROUND);
        /** Search radius and vertical window, and the column budget of the scan. */
        public int reach=24,dy=4,columns=900;
        /** A bank: solid blocks over the face, and the sky within this many blocks above the face. */
        public int roof=2,sky=4;
        /** No water within this many blocks of the standing cell. */
        public int waterClear=2;
        /** No other burrow mouth within this many blocks. */
        public int spacing=32;
        /** How many mouths, in all (1 to {@value #MAX}). */
        public int minMouths=2,maxMouths=3;
        /** The other mouths lie this far from the main mouth (a bank) or from the centre (flat), blocks, and at least
         *  {@link #apart} from one another. */
        public int ringMin=2,ringMax=4,apart=2;
        /** The flat fallback: on or off, the footprint half width (3 is a 7 x 7), and how much the ground may vary across it. */
        public boolean flat=true;
        public int flatHalf=1,flatTol=1;
        static final int MAX=MAX_MOUTHS;

        public Params faces(FaceKind... kinds) {faces=EnumSet.noneOf(FaceKind.class);Collections.addAll(faces,kinds);return this;}
        public Params reach(int reach,int dy) {this.reach=reach;this.dy=dy;return this;}
        public Params bank(int roof,int sky) {this.roof=roof;this.sky=sky;return this;}
        public Params waterClear(int blocks) {this.waterClear=blocks;return this;}
        public Params spacing(int blocks) {this.spacing=blocks;return this;}
        public Params mouths(int min,int max) {
            if(min<1||max<min||max>MAX_MOUTHS) throw new IllegalArgumentException("mouths "+min+" to "+max+" outside 1 to "+MAX_MOUTHS);
            this.minMouths=min;this.maxMouths=max;return this;
        }
        public Params ring(int min,int max,int apart) {this.ringMin=min;this.ringMax=max;this.apart=apart;return this;}
        public Params flat(boolean on,int half,int tol) {this.flat=on;this.flatHalf=half;this.flatTol=tol;return this;}
    }

    // ---------------------------------------------------------------- the site rule

    /** The direction a bank face lies from the standing cell {@code stand}, or null when the cell is no bank site. Pure over
     *  {@link Ground}; the cheap reads first, the entity query ({@code otherMouth}) last. */
    public static Direction bankFace(Ground g,Params p,BlockPos stand) {
        if(!p.faces.contains(FaceKind.BANK)) return null;
        if(!g.passable(stand)||!g.passable(stand.above())||!g.solid(stand.below())) return null;
        for(var d:Direction.Plane.HORIZONTAL) {
            if(bankAt(g,p,stand,d)) {
                if(!dryAround(g,stand,p.waterClear)) return null;
                if(g.otherMouth(stand,p.spacing)) return null;
                return d;
            }
        }
        return null;
    }
    /** The face test for one direction: earth in front and behind, a roof, the sky within reach above. */
    static boolean bankAt(Ground g,Params p,BlockPos stand,Direction d) {
        var face=stand.relative(d);
        if(!g.loaded(face)||!g.earth(face)) return false;
        var backing=face.relative(d);
        if(!g.loaded(backing)||!g.earth(backing)) return false;
        int k=1;
        while(k<=p.sky&&g.solid(face.above(k))) k++;
        // k is the first open cell above the face (1 = right on top). solidAbove = k-1 must reach the roof, and the cell
        // itself must be open and see the sky (a bank, not the ceiling of a cave).
        if(k>p.sky||k-1<p.roof) return false;
        return g.passable(face.above(k))&&g.sky(face.above(k));
    }
    /** A dry centre does not establish clearance across a chunk edge. Check each column before sampling fluid. */
    private static boolean dryAround(Ground g,BlockPos c,int r) {
        if(r<=0) return true;
        for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            var column=c.offset(dx,0,dz);
            if(!g.loaded(column)||g.water(column.below())||g.water(column)||g.water(column.above())) return false;
        }
        return true;
    }
    /** A cell a ground hole may be drawn at: open air over earth, open sky, no water close. */
    static boolean holeCell(Ground g,Params p,BlockPos cell) {
        return g.loaded(cell)&&g.passable(cell)&&g.earth(cell.below())&&g.sky(cell)&&dryAround(g,cell,Math.min(1,p.waterClear));
    }

    /** The surface of the ground at a column, near {@code y}: the standing cell within {@code tol}, or null. */
    private static BlockPos standingNear(Ground g,int x,int y,int z,int tol) {
        for(int o=0;o<=tol;o++) for(int sgn=-1;sgn<=1;sgn+=2) {
            if(o==0&&sgn==1) continue;
            var c=new BlockPos(x,y+o*sgn,z);
            if(g.loaded(c)&&g.passable(c)&&g.passable(c.above())&&g.solid(c.below())) return c;
        }
        return null;
    }
    /** The flat test: the centre is open earth under the sky and the 8 points of the footprint's rim stand within
     *  {@link Params#flatTol} of the centre's height. */
    static boolean flatAt(Ground g,Params p,BlockPos c) {
        if(!p.faces.contains(FaceKind.GROUND)) return false;
        if(!holeCell(g,p,c)||!g.passable(c.above())) return false;
        int h=p.flatHalf;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            if(dx==0&&dz==0) continue;
            if(standingNear(g,c.getX()+dx*h,c.getY(),c.getZ()+dz*h,p.flatTol)==null) return false;
        }
        if(!dryAround(g,c,p.waterClear)) return false;
        return !g.otherMouth(c,p.spacing);
    }

    /** Finds a sett near {@code from}: a bank within reach (the choice a softmax on distance, as every loose finder), else
     *  the flat fallback when the caller allows it. Null when there is neither. Run once and kept; never per tick. */
    public static Site find(Ground g,Params p,BlockPos from,RandomSource random) {
        if(p.faces.contains(FaceKind.BANK)) {
            var banks=Spots.scan(g,from,p.reach,p.dy,random,c->bankFace(g,p,c)!=null,Spots.K_DEFAULT,p.columns);
            var stand=LooseSpots.pickClaimed(random,banks,null,(byte)0,0,null,c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,0);
            if(stand!=null) {
                var d=bankFace(g,p,stand);
                if(d!=null) return bankSite(g,p,stand,d,random);
            }
        }
        if(p.flat&&p.faces.contains(FaceKind.GROUND)) {
            var flats=Spots.scan(g,from,p.reach,p.dy,random,c->flatAt(g,p,c),Spots.K_DEFAULT,p.columns);
            var centre=LooseSpots.pickClaimed(random,flats,null,(byte)0,0,null,c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,0);
            if(centre!=null) return flatSite(g,p,centre,random);
        }
        return null;
    }

    private static int count(Params p,RandomSource random) {
        return p.minMouths+(p.maxMouths>p.minMouths?random.nextInt(p.maxMouths-p.minMouths+1):0);
    }

    /** The bank layout: the main mouth on the face, the rest on the same face or on the bank's top. */
    static Site bankSite(Ground g,Params p,BlockPos stand,Direction d,RandomSource random) {
        var main=new Mouth(stand.relative(d),d.getOpposite());
        var mouths=new ArrayList<Mouth>();
        mouths.add(main);
        int want=count(p,random);
        var options=new ArrayList<Mouth>();
        // The same face: along the wall, where the same bank test holds.
        var along=d.getClockWise();
        for(int s=-p.ringMax;s<=p.ringMax;s++) {
            if(Math.abs(s)<p.ringMin) continue;
            var other=stand.relative(along,s);
            if(g.loaded(other)&&g.passable(other)&&g.passable(other.above())&&g.solid(other.below())&&bankAt(g,p,other,d)
                    &&dryAround(g,other,Math.min(1,p.waterClear)))
                options.add(new Mouth(other.relative(d),d.getOpposite()));
        }
        // The bank's top: ground holes with spoil on the cells above the face.
        if(p.faces.contains(FaceKind.GROUND)) {
            var face=stand.relative(d);
            int k=1;
            while(k<=p.sky&&g.solid(face.above(k))) k++;
            var top=face.above(k);
            for(int ahead=0;ahead<=p.ringMax;ahead++) for(int side=-p.ringMax;side<=p.ringMax;side++) {
                var cell=top.relative(d,ahead).relative(along,side);
                double dist=Math.sqrt(horizontalSq(cell,stand));
                if(dist<p.ringMin||dist>p.ringMax+1) continue;
                if(holeCell(g,p,cell)) options.add(new Mouth(cell.below(),Direction.UP));
            }
        }
        Collections.shuffle(options,new java.util.Random(random.nextLong()));
        for(var o:options) {
            if(mouths.size()>=want) break;
            if(apartFromAll(mouths,o,p.apart)) mouths.add(o);
        }
        return new Site(stand,mouths,false);
    }

    /** The flat layout: ground holes 2 to 4 blocks from the centre, at least {@link Params#apart} from each other. */
    static Site flatSite(Ground g,Params p,BlockPos centre,RandomSource random) {
        var options=new ArrayList<Mouth>();
        for(int dx=-p.ringMax;dx<=p.ringMax;dx++) for(int dz=-p.ringMax;dz<=p.ringMax;dz++) {
            double dist=Math.sqrt(dx*dx+dz*dz);
            if(dist<p.ringMin||dist>p.ringMax) continue;
            var cell=standingNear(g,centre.getX()+dx,centre.getY(),centre.getZ()+dz,p.flatTol);
            if(cell!=null&&holeCell(g,p,cell)) options.add(new Mouth(cell.below(),Direction.UP));
        }
        Collections.shuffle(options,new java.util.Random(random.nextLong()));
        var mouths=new ArrayList<Mouth>();
        int want=count(p,random);
        for(var o:options) {
            if(mouths.size()>=want) break;
            if(apartFromAll(mouths,o,p.apart)) mouths.add(o);
        }
        if(mouths.isEmpty()) mouths.add(new Mouth(centre.below(),Direction.UP));
        return new Site(centre,mouths,true);
    }
    private static double horizontalSq(BlockPos a,BlockPos b) {
        double dx=a.getX()-b.getX(),dz=a.getZ()-b.getZ();
        return dx*dx+dz*dz;
    }
    private static boolean apartFromAll(List<Mouth> chosen,Mouth m,int apart) {
        for(var c:chosen) if(horizontalSq(c.cell(),m.cell())+sq(c.cell().getY()-m.cell().getY())<(double)apart*apart) return false;
        return true;
    }
    private static double sq(double v) {return v*v;}

    // ---------------------------------------------------------------- the decals

    /** What binding the decals needs of a level, so {@link #ensureMouths(Decals,UUID,Site)} is tested on a fake. */
    public interface Decals {
        /** A decal owned by {@code owner} already sits on this mouth. */
        boolean bound(Mouth mouth,UUID owner);
        void bind(Mouth mouth,UUID owner);
    }

    /** Puts a decal on every mouth that has none of this owner's, and returns how many it made. Calling it again binds nothing
     *  (the fennec's {@code ensureMouth}, for a set). Cheap: a caller runs it once per 100 to 200 ticks, never per tick. */
    public static int ensureMouths(Decals decals,UUID owner,Site site) {
        int made=0;
        for(var m:site.mouths()) {
            if(decals.bound(m,owner)) continue;
            decals.bind(m,owner);
            made++;
        }
        return made;
    }

    /** The live decals of a server level: found by position and owner, made when missing (as {@code Fennec.ensureMouth}). */
    public static Decals decals(ServerLevel level) {
        return new Decals() {
            @Override public boolean bound(Mouth mouth,UUID owner) {
                var at=mouth.point();
                for(var m:level.getEntitiesOfClass(BurrowMouth.class,new AABB(at,at).inflate(.25)))
                    if(!m.isRemoved()&&owner.equals(m.owner())) return true;
                return false;
            }
            @Override public void bind(Mouth mouth,UUID owner) {
                var made=FlatSpriteContent.BURROW_MOUTH.create(level,EntitySpawnReason.TRIGGERED);
                if(made==null) return;
                made.bind(owner,mouth.solid(),mouth.face());
                level.addFreshEntity(made);
            }
        };
    }
    public static int ensureMouths(ServerLevel level,UUID owner,Site site) {return ensureMouths(decals(level),owner,site);}

    // ---------------------------------------------------------------- the live ground

    /** The level read through {@link Ground}. {@code earth} is the caller's diggable-ground rule (for a badger,
     *  {@code DigBurrowGoal::earth}). */
    public record LevelGround(Level level,Predicate<BlockState> earth) implements Ground {
        @Override public double topY(BlockPos pos) {return new Spots.LevelEnv(level).topY(pos);}
        @Override public boolean openAt(double x,double y,double z) {return new Spots.LevelEnv(level).openAt(x,y,z);}
        @Override public boolean loaded(BlockPos pos) {return level.hasChunkAt(pos);}
        @Override public boolean earth(BlockPos pos) {return earth.test(level.getBlockState(pos));}
        @Override public boolean solid(BlockPos pos) {return level.getBlockState(pos).isSolid();}
        @Override public boolean passable(BlockPos pos) {
            return level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()&&level.getFluidState(pos).isEmpty();
        }
        @Override public boolean sky(BlockPos pos) {return level.canSeeSky(pos);}
        @Override public boolean water(BlockPos pos) {return !level.getFluidState(pos).isEmpty();}
        @Override public boolean otherMouth(BlockPos pos,int within) {
            return !level.getEntitiesOfClass(BurrowMouth.class,new AABB(pos).inflate(within)).isEmpty();
        }
    }
}
