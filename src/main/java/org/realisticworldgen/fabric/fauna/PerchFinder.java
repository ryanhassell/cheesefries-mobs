package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.ToDoubleFunction;

/** SF2-7. WHERE A PERCHING BIRD SITS: leaves, a fallen log, a trunk end, a fence post, a rock top, and for the wren a wall
 *  face. One finder per bird; every decision is pure over a {@link Site}, so it is tested on a grid without a world.
 *
 *  <ul>
 *  <li>It scans at most once every {@link #SCAN_EVERY} ticks (so at most 5 scans in any 200) inside a 12 x 6 x 12 box
 *      round the bird ({@link #BOX_R} horizontally, {@link #BOX_DY} vertically).</li>
 *  <li>It collects {@link Spots#K_DEFAULT} candidates with {@link Spots#scan} (random ring start, never the first hit
 *      alone), picks with {@link Spots#pick} (softmax over the best, claimed cells skipped, crowded cells less liked),
 *      and CLAIMS the support block through {@link Spots.Claims}: capacity 1 for a post, branch, leaf, rock top or wall
 *      face, 2 for a fallen log and 3 for a long one. Eight birds at a fence of eight posts therefore take eight posts,
 *      not one.</li>
 *  <li>It never returns a block centre: the point is {@link Spots#jitter}ed on the top face (or, on a wall, on the face
 *      itself), which is where the bird lands and where {@link Spots#approach} steers it.</li>
 *  <li>Nothing here changes a block.</li></ul> */
public final class PerchFinder {
    /** What a bird can sit on. {@code capacity} is how many birds one block holds at once. */
    public enum Kind {
        LEAF(1),BRANCH(1),POST(1),LOG_TOP(2),ROCK_TOP(1),WALL(1);
        public final int capacity;
        Kind(int capacity) {this.capacity=capacity;}
    }

    public static final int SCAN_EVERY=40,BOX_R=6,BOX_DY=3;
    /** The claim kind byte in {@link Spots.Claims} for a perch. */
    public static final byte CLAIM=20;
    /** How far from the block's middle the bird's point may fall on a top face, and how far off a wall face it sits. */
    public static final double POINT_R=.3,WALL_OFF=.14;
    /** Softmax temperature in score units: a species' weight is of this size, so a liked kind is likelier, not certain. */
    public static final double TEMP=1.5;
    /** Score a candidate loses for each bird already holding it (as {@code Spots.choose} does, scaled by the temperature). */
    public static final double CROWD=2.0*TEMP;

    /** The world as the finder reads it. {@code topY} and {@code openAt} come from {@link Spots.Env}. */
    public interface Site extends Spots.Env {
        /** The kind of perch the top face of {@code support} is, or null. */
        Kind kind(BlockPos support);
        /** For wall mode: the horizontal direction an open face of {@code support} looks, or null if it has none. */
        Direction wallFace(BlockPos support);
        /** Birds the block holds: a long fallen log takes 3. */
        default int capacity(BlockPos support,Kind kind) {return kind.capacity;}
    }

    /** One chosen perch: the support block, what it is, the wall face (wall mode, else null) and the exact point to land on. */
    public record Perch(BlockPos support,Kind kind,Direction face,Vec3 point) {}

    private final EnumSet<Kind> wanted;
    private final Spots.Claims claims;
    private final UUID who;
    private long lastScan=Long.MIN_VALUE/2;
    private int scans;
    private Perch held;

    public PerchFinder(EnumSet<Kind> wanted,Spots.Claims claims,UUID who) {this.wanted=wanted;this.claims=claims;this.who=who;}

    /** Scans made so far (tests count them). */
    public int scans() {return scans;}
    public Perch held() {return held;}
    public boolean due(long now) {return now-lastScan>=SCAN_EVERY;}

    /** A perch for this bird near {@code from}, or null when a scan is not due yet or nothing free is in the box. A
     *  new perch releases the old claim; the claim lasts {@link Spots#CLAIM_TTL} ticks, so call {@link #refresh} while
     *  the bird sits. {@code weight} adds to a candidate's score (a species' liking for a kind or a height). */
    public Perch find(Site site,BlockPos from,RandomSource random,long now,ToDoubleFunction<Perch> weight) {
        if(!due(now)) return null;
        lastScan=now;scans++;
        var current=held==null?null:held.support();
        var cells=Spots.scan(site,from,BOX_R,BOX_DY,random,c->{
            if(c.equals(current)) return false;
            var k=site.kind(c);
            if(k!=null&&wanted.contains(k)) return true;
            return wanted.contains(Kind.WALL)&&site.wallFace(c)!=null;
        },Spots.K_DEFAULT);
        for(int attempt=0;attempt<3&&!cells.isEmpty();attempt++) {
            var got=Spots.pick(random,cells,c->score(site,c,weight,now),TEMP,
                    c->claims.free(c,CLAIM,who,capacityOf(site,c),now));
            if(got==null) return null;
            if(claims.claim(got,CLAIM,who,capacityOf(site,got),now)) {
                if(current!=null) claims.release(current,CLAIM,who);
                held=build(site,got,random);
                return held;
            }
            cells=new ArrayList<>(cells);cells.remove(got);
        }
        return null;
    }

    private Kind kindOf(Site site,BlockPos c) {
        var k=site.kind(c);
        return k!=null&&wanted.contains(k)?k:Kind.WALL;
    }
    private int capacityOf(Site site,BlockPos c) {return site.capacity(c,kindOf(site,c));}
    private double score(Site site,BlockPos c,ToDoubleFunction<Perch> weight,long now) {
        // A preview perch (block middle, no face) lets a species weight read the kind and the height; the real point is
        // built after the pick.
        var preview=new Perch(c,kindOf(site,c),null,Vec3.atCenterOf(c));
        return (weight==null?0:weight.applyAsDouble(preview))-CROWD*claims.holders(c,CLAIM,who,now);
    }

    private Perch build(Site site,BlockPos support,RandomSource random) {
        var kind=kindOf(site,support);
        if(kind==Kind.WALL) {
            var face=site.wallFace(support);
            var side=face.getClockWise();
            double along=(random.nextDouble()*2-1)*POINT_R,up=(random.nextDouble()*2-1)*POINT_R;
            double off=.5+WALL_OFF;
            var p=new Vec3(support.getX()+.5+face.getStepX()*off+side.getStepX()*along,
                    support.getY()+.5+up,
                    support.getZ()+.5+face.getStepZ()*off+side.getStepZ()*along);
            return new Perch(support,kind,face,p);
        }
        return new Perch(support,kind,null,Spots.jitter(site,support,random,POINT_R));
    }

    /** Keep the claim alive while the bird sits. */
    public void refresh(long now) {if(held!=null) claims.refresh(held.support(),CLAIM,who,now);}
    /** Give the perch up (flush, nest, death). */
    public void release() {
        if(held!=null) claims.release(held.support(),CLAIM,who);
        held=null;
    }

    // ---------------------------------------------------------------- the live world

    /** The level as a {@link Site}: leaves, horizontal logs (fallen logs), vertical logs (trunk ends), fences and walls
     *  (posts), exposed rock, and rock faces for wall mode. */
    public record LevelSite(LevelReader level) implements Site {
        private Spots.Env env() {return new Spots.LevelEnv(level);}
        @Override public double topY(BlockPos pos) {return env().topY(pos);}
        @Override public boolean openAt(double x,double y,double z) {return env().openAt(x,y,z);}
        @Override public boolean loaded(BlockPos pos) {return level.hasChunkAt(pos);}

        private boolean airAt(BlockPos pos) {
            var s=level.getBlockState(pos);
            return s.getCollisionShape(level,pos).isEmpty()&&s.getFluidState().isEmpty();
        }
        static boolean rock(BlockState s) {
            return s.is(BlockTags.BASE_STONE_OVERWORLD)||s.is(BlockTags.TERRACOTTA)||s.is(Blocks.SANDSTONE)
                    ||s.is(Blocks.RED_SANDSTONE)||s.is(Blocks.TUFF)||s.is(Blocks.CALCITE)||s.is(MobSpawns.FIELD_MINERAL_FACES);
        }
        @Override public Kind kind(BlockPos support) {
            var s=level.getBlockState(support);
            if(s.isAir()||!airAt(support.above())) return null;
            if(s.is(BlockTags.LEAVES)) return Kind.LEAF;
            if(s.is(BlockTags.FENCES)||s.is(BlockTags.WALLS)) return Kind.POST;
            if(s.is(BlockTags.LOGS)) {
                var axis=s.hasProperty(RotatedPillarBlock.AXIS)?s.getValue(RotatedPillarBlock.AXIS):Direction.Axis.Y;
                return axis==Direction.Axis.Y?Kind.BRANCH:Kind.LOG_TOP;
            }
            if(rock(s)&&airAt(support.above(2))) return Kind.ROCK_TOP;
            return null;
        }
        private boolean openFace(BlockPos out) {
            return loaded(out)&&airAt(out)&&airAt(out.above());
        }
        /** A stopped flight need not have landed. Check the chosen face again before moving
         *  the body down from the approach cell, including the collision iterator's border. */
        boolean canGrip(Perch perch,AABB body,boolean arrived) {
            if(!arrived) return false;
            var step=perch.point().subtract(body.getCenter());
            // The normal approach ends within .55 of the cell above the jittered grip.
            if(step.lengthSqr()>4) return false;
            var sweep=body.expandTowards(step);
            var border=sweep.inflate(1);
            if(!level.hasChunksAt(BlockPos.containing(border.getMinPosition()),BlockPos.containing(border.getMaxPosition()))) return false;
            return rock(level.getBlockState(perch.support()))&&openFace(perch.support().relative(perch.face()))
                    &&level.noBlockCollision(null,sweep);
        }
        @Override public Direction wallFace(BlockPos support) {
            var s=level.getBlockState(support);
            if(!rock(s)) return null;
            int turn=Math.floorMod(support.getX()*31+support.getZ()*17+support.getY(),4);
            for(int i=0;i<4;i++) {
                var d=Direction.from2DDataValue((i+turn)%4);
                var out=support.relative(d);
                if(openFace(out)) return d;
            }
            return null;
        }
        @Override public int capacity(BlockPos support,Kind kind) {
            if(kind!=Kind.LOG_TOP) return kind.capacity;
            var axis=level.getBlockState(support).getValue(RotatedPillarBlock.AXIS);
            var along=axis==Direction.Axis.X?Direction.EAST:Direction.SOUTH;
            int run=1;
            for(var d:new Direction[]{along,along.getOpposite()}) {
                var p=support.relative(d);
                for(int i=0;i<2&&level.getBlockState(p).is(BlockTags.LOGS);i++) {run++;p=p.relative(d);}
            }
            return run>=3?3:2;
        }
    }
}
