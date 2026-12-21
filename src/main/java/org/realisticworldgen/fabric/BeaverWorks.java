package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.realisticworldgen.planet.DamArc;

/** R301. EVERYTHING A COLONY BUILDS, as block operations on a real world: the dam, the pond behind it, the lodge with
 *  its doorway under the water, the winter raft, the repair when a player breaks it, and the abandonment.
 *
 *  The goals ({@link org.realisticworldgen.fabric.mob.WorksGoal}) decide WHEN; this decides WHAT, and it is all here
 *  rather than in the goals so that a test can drive a whole colony's life in memory, without an entity, and check the
 *  numbers R301 is judged on -- how much the water rises, where it stops, what a breach drains, what is left behind.
 *
 *  <h2>The dam, course by course</h2>
 *  A dam is built in COURSES, each one a line of blocks at one height running across the channel from the keystone out
 *  to bank on both sides. A course is finished when both ends have reached bank; finishing one is what raises the
 *  crest by a block, and the crest is what the pond is filled to. So a wide channel costs more wood than a narrow one
 *  without anything having to say so, and a dam only ever holds back water it has actually been built up to.
 *
 *  The crest stops at {@link BeaverPond#RAISE_MOST} blocks over the bed the dam stands on, and it ALSO stops early
 *  whenever the pond that height would make comes back {@link BeaverPond.Plan#spilled} -- the country is too flat and
 *  the water would go further than a pond should. Both bounds are hard and neither is a tuning knob.
 *
 *  <h2>The lodge, and why its doorway is a hole in the middle of the floor</h2>
 *  R301: "a lodge of the same material with its entrance under water". A real lodge is a mound of stick and mud
 *  standing in the pond whose only way in is a plunge hole coming up inside it from under the water -- so that is
 *  exactly what {@link #lodgeBlocks} lays out: a ring of walls from the bed to over the waterline, a roof, and the
 *  CENTRE COLUMN LEFT AS WATER up to the crest with air above it. A beaver swims in under the wall, comes up the
 *  middle, and is inside a dry room. A player who breaks the roof off finds the room, which is the reward for
 *  bothering. */
public final class BeaverWorks {
    private BeaverWorks() {}

    /** How far from the dam a lodge is built, and how big the mound is: a three-by-three of wall round one column of
     *  chamber. Small, because it is built one log at a time by an animal, and because a lodge a player cannot see
     *  over is a building rather than an animal's nest. */
    public static final int LODGE_FROM_DAM=6,LODGE_REACH=18;
    /** How many blocks of wall one delivered log becomes. A log and the mud packed round it is three blocks of lodge,
     *  which is what makes a lodge cost about a third of what a dam does. */
    public static final int WALL_PER_LOG=3;
    /** How far a colony looks for its wood, and how few standing trees left in that circle means the place is worked
     *  out. R301's "abandons it when ... the wood round it runs out" is this number and nothing else. */
    public static final int WOOD_RANGE=24,WOOD_GONE=4;
    /** How often the wood is counted, in ticks. It is the most expensive thing a colony ever asks and it asks it about
     *  once every two in-game minutes. */
    public static final int COUNT_EVERY=2400;

    /** A place a dam will hold: the block the keystone goes in, and the way upstream. */
    public record Site(BlockPos keystone,Direction toward,int shape) {
        /** A site with the seeded default arch of its keystone ({@link DamArc.DamShape#of}): a beaver-founded dam, and
         *  an adopted one until the colony carries its own shape. */
        public Site(BlockPos keystone,Direction toward) {this(keystone,toward,BeaverPond.defaultShape(keystone));}
        /** The arch of this dam. */
        public DamArc.DamShape arch() {return DamArc.DamShape.unpack(shape);}
    }

    // ---------------------------------------------------------------- finding a place to dam

    /** R301's "a channel narrow and shallow enough to hold", as a search. Expanding shells out from the animal, for a
     *  bed block with water over it whose channel is short enough to wall across; the dam line is whichever horizontal
     *  axis has bank on both ends of it, and upstream is the other one, taken as the way the ground rises.
     *
     *  Done once per colony, and only by a beaver that has no dam, which is the only reason a search this wide is
     *  affordable at all. */
    public static Site findSite(LevelReader level,BlockPos from,int range) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=range;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-4;dy<=2;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.getBlockState(cursor).isSolid()) continue;
                    if(!level.getFluidState(cursor.above()).is(FluidTags.WATER)) continue;
                    var bed=cursor.immutable();
                    for(var along:BeaverPond.LINES) {
                        int span=BeaverPond.channel(level,bed,along);
                        if(span<=0) continue;
                        var toward=upstream(level,bed,along);
                        if(toward==null) continue;
                        // The pond at the first course must be a pond and not a flood, and it must HOLD: water the
                        // game would run is water this colony never lays (BeaverPond's class notes).
                        var plan=BeaverPond.planToRaise(level,bed.above(),toward,bed.getY()+1);
                        if(plan.spilled()||!plan.holds()||plan.size()<6) continue;
                        return new Site(bed.above(),toward);
                    }
                }
            }
        }
        return null;
    }

    /** Which side of the dam line the pond goes on: the way the valley floor RISES, because that is upstream, and
     *  water backs up into the higher ground. Null where both sides are the same, which is a pool rather than a
     *  stream and is no place for a dam. */
    private static Direction upstream(LevelReader level,BlockPos bed,Direction along) {
        var a=along.getClockWise();var b=a.getOpposite();
        int rise=0;
        var cursor=new BlockPos.MutableBlockPos();
        for(int step=2;step<=8;step++) {
            rise+=height(level,cursor,bed.relative(a,step))-height(level,cursor,bed.relative(b,step));
        }
        if(rise>2) return a;
        if(rise<-2) return b;
        return null;
    }
    private static int height(LevelReader level,BlockPos.MutableBlockPos cursor,BlockPos at) {
        for(int y=at.getY()+8;y>=at.getY()-8;y--) {
            if(!BeaverPond.drownable(level.getBlockState(cursor.set(at.getX(),y,at.getZ())))) return y;
        }
        return at.getY()-8;
    }

    // ---------------------------------------------------------------- building and repairing the dam

    /** The crest the dam has actually been built to: the highest course that is finished. */
    public static int crest(LevelReader level,Site site) {
        int y=site.keystone().getY()-1;
        for(int course=0;course<=BeaverPond.RAISE_MOST;course++) {
            if(!courseDone(level,site,site.keystone().getY()+course)) break;
            y=site.keystone().getY()+course;
        }
        return y;
    }
    /** Whether the course at this height is walled from bank to bank. */
    public static boolean courseDone(LevelReader level,Site site,int y) {
        return next(level,site,y)==null;
    }

    /** THE NEXT BLOCK OF DAM THAT IS MISSING at this height, working out from the keystone, or null if the course is
     *  finished. This one method is the building AND the repair: a course with a hole a player has just knocked in it
     *  answers exactly the way a course that has never been finished does, which is why R301's "repairs the dam when
     *  it is broken, including by a player" needed no code of its own. */
    public static BlockPos next(LevelReader level,Site site,int y) {
        // The course is DamArc's: the keystone's cell, then each side outwards along the arch, every side stopping at its
        // BANK -- the first cell at this height that is neither open water or air nor dam. The course is exactly the gap
        // between the two banks at its own height, so a dam in a V of a valley grows WIDER as it rises, as a real one
        // does, and never runs on across a ridge to some lower ground on the far side of it. (A bank is not skipped
        // because there is ground under the open block beyond it: a pond at that crest floods exactly that column, and
        // a course with a gap over a shoulder of bank leaks the pond down the valley through it.) DamShape.STRAIGHT is
        // the old single row.
        var cell=DamArc.nextOpen(site.arch(),BeaverPond.DAM_WIDE,BeaverPond.classify(level,site.keystone(),site.toward(),y,false));
        return cell==null?null:BeaverPond.cellAt(site.keystone(),site.toward(),y,cell);
    }

    /** Lays one block of dam and says whether it did. The keystone is marked on the first one, and every block of the
     *  line carries the way upstream, so a lone survivor of a broken dam still knows which way its pond lay. */
    public static boolean lay(LevelAccessor level,Site site,int y) {
        if(!mayBuild(level)) return false;
        var at=next(level,site,y);
        if(at==null) return false;
        boolean keystone=at.equals(site.keystone());
        var wet=level.getFluidState(at).is(FluidTags.WATER);
        // Laid into STANDING water, the block keeps it and gives it back when it comes out (BeaverDamBlock).
        level.setBlock(at,StreamLife.BEAVER_DAM.defaultBlockState()
                .setValue(BeaverDamBlock.TOWARD,site.toward())
                .setValue(BeaverDamBlock.KEYSTONE,keystone)
                .setValue(BeaverDamBlock.FAILING,false)
                .setValue(BeaverDamBlock.LOGS,0)
                .setValue(BeaverDamBlock.WATERLOGGED,level.getFluidState(at).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)),
                Block.UPDATE_ALL);
        if(wet) level.playSound(null,at,net.minecraft.sounds.SoundEvents.MUD.placeSound().orElseThrow().value(),
                net.minecraft.sounds.SoundSource.NEUTRAL,.8F,.9F);
        return true;
    }

    // ---------------------------------------------------------------- the caps (BV-3)

    /** THE CAP SPOTS of the crest course, in course order: the cells {@link DamArc#caps} marks on the finished course at
     *  {@code crest}, one block up. Empty where the course at {@code crest} is not finished, or below the keystone. Notch
     *  columns are never in it. Whatever stands in a spot is not looked at: {@link #nextCap} does that. */
    public static java.util.List<BlockPos> capSpots(LevelReader level,Site site,int crest) {
        if(crest<site.keystone().getY()||!courseDone(level,site,crest)) return java.util.List.of();
        var cells=DamArc.course(site.arch(),BeaverPond.DAM_WIDE,BeaverPond.classify(level,site.keystone(),site.toward(),crest,false));
        if(cells==null) return java.util.List.of();
        boolean[] caps=DamArc.caps(site.arch(),cells);
        var out=new java.util.ArrayList<BlockPos>();
        for(int i=0;i<caps.length;i++)
            if(caps[i]) out.add(BeaverPond.cellAt(site.keystone(),site.toward(),crest+1,cells.get(i)));
        return out;
    }
    /** Whether a cap may be laid in this spot now: dry open air over a dam block of the crest, and not already one. */
    private static boolean capFree(LevelReader level,BlockPos spot) {
        var state=level.getBlockState(spot);
        if(state.getBlock() instanceof BeaverDamCapBlock) return false;
        if(!BeaverPond.open(state)||!state.getFluidState().isEmpty()) return false;
        return level.getBlockState(spot.below()).getBlock() instanceof BeaverDamBlock;
    }
    /** THE NEXT CAP TO LAY on the finished crest course, or null where it is capped (or not finished). A cap is never a
     *  reason for the crest to rise and never a reason for a course to be called unfinished at its own height. */
    public static BlockPos nextCap(LevelReader level,Site site,int crest) {
        for(var spot:capSpots(level,site,crest)) if(capFree(level,spot)) return spot;
        return null;
    }
    /** Lays the cap in {@code at} if it is still the next one, and says whether it did. */
    public static boolean layCap(LevelAccessor level,Site site,int crest,BlockPos at) {
        if(!mayBuild(level)||at==null||!at.equals(nextCap(level,site,crest))) return false;
        level.setBlock(at,StreamLife.BEAVER_DAM_CAP.defaultBlockState(),Block.UPDATE_ALL);
        level.playSound(null,at,net.minecraft.sounds.SoundEvents.WOOD.placeSound().orElseThrow().value(),net.minecraft.sounds.SoundSource.NEUTRAL,.7F,.9F);
        return true;
    }

    /** How far the dam may still be raised: the crest it is at now against the three bounds -- three blocks over the
     *  bed, the first height at which the pond would spill out of the valley, and the first height at which it would
     *  not HOLD: where any block of it would stand beside air, a bush, a doorway or a chunk not loaded, and the game
     *  would run it. Returns the crest to build to next, or the current one where the dam is as high as it is going to
     *  get for now. */
    public static int nextCrest(LevelReader level,Site site,int crest) {
        int most=site.keystone().getY()+BeaverPond.RAISE_MOST;
        if(crest>=most) return crest;
        int want=crest+1;
        var plan=BeaverPond.planToRaise(level,site.keystone(),site.toward(),site.shape(),want);
        return plan.spilled()||!plan.holds()?crest:want;
    }

    // ---------------------------------------------------------------- the lodge

    /** BV-4. WHERE THE LODGE GOES: INSIDE THE DAM FOOT, beside the keystone. {@link DamArc#lodgeSpot} picks the column
     *  {@code s_L} (one of +-1, +-2, seeded) whose upstream face is level with its neighbours; the lodge's middle, the
     *  plunge column, stands one cell downstream of that face, and the returned position is the bed under it (the lodge's
     *  floor, as the traffic code has always kept it). Null until the dam has two finished courses, and where no column
     *  has a deep enough plunge on natural ground (the colony keeps building the dam and asks again). A column whose run
     *  is longer than one cell is skipped: the plunge would stand in the course. */
    public static BlockPos lodgeSite(LevelReader level,Site site,int crest) {
        if(crest<site.keystone().getY()+1) return null;
        var sh=site.arch();
        var t=site.toward();
        int sL=DamArc.lodgeSpot(sh,(s,v)->{
            if(DamArc.back(sh,s)+1!=v) return 0;
            int floor=plungeFloor(level,site,new DamArc.Cell(s,v),crest);
            return floor<0?0:crest-floor;
        });
        if(sL==Integer.MIN_VALUE) return null;
        var p=DamArc.plunge(sh,sL);
        return new BlockPos(BeaverPond.cellX(site.keystone(),t,p),plungeFloor(level,site,p,crest),BeaverPond.cellZ(site.keystone(),t,p));
    }
    /** The bed under a plunge cell (the first block down from the crest that is not the pond's to drown), or -1 where it
     *  is not natural ground. */
    private static int plungeFloor(LevelReader level,Site site,DamArc.Cell p,int crest) {
        int x=BeaverPond.cellX(site.keystone(),site.toward(),p),z=BeaverPond.cellZ(site.keystone(),site.toward(),p);
        var cursor=new BlockPos.MutableBlockPos();
        for(int y=crest;y>crest-BeaverPond.RAISE_MOST-BeaverPond.DAM_DEEP-2;y--) {
            if(BeaverPond.drownable(level.getBlockState(cursor.set(x,y,z)))) continue;
            return BeaverPond.naturalFloor(level.getBlockState(cursor))?y:-1;
        }
        return -1;
    }
    /** BV-4. Whether the lodge whose floor is {@code lodge} stands IN THE DAM of {@code site} (its middle is the plunge
     *  column of one of the columns +-1 and +-2), as opposed to an older pond lodge 6 to 20 blocks up the water, which
     *  every lodge call keeps treating exactly as before. Pure geometry: nothing is stored to tell the two apart. */
    public static boolean inDam(Site site,BlockPos lodge) {
        if(site==null||lodge==null) return false;
        var t=site.toward();
        int dx=lodge.getX()-site.keystone().getX(),dz=lodge.getZ()-site.keystone().getZ();
        int s=DamArc.sOf(dx,dz,t.getStepX(),t.getStepZ()),v=DamArc.vOf(dx,dz,t.getStepX(),t.getStepZ());
        return s!=0&&Math.abs(s)<=2&&v==DamArc.face(site.arch(),s)+1;
    }

    /** THE LODGE, AS A LIST OF BLOCKS, in the order they go down: the mound from the bed up, then the walls round the
     *  waterline, then the roof. The centre column is NOT in the list at or below the crest, and that hole is the
     *  underwater entrance -- the plunge hole a beaver comes up through into the dry chamber over it.
     *
     *  Laid out rather than built here, so the goal can put one log's worth down at a time and a half-built lodge is a
     *  real half-built lodge. */
    public static java.util.List<BlockPos> lodgeBlocks(BlockPos floor,int crest) {
        var out=new java.util.ArrayList<BlockPos>();
        // The mound: the ring of eight columns, from the bed up to a block over the water.
        for(int y=floor.getY()+1;y<=crest+1;y++)
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
                if(dx==0&&dz==0) continue;           // the middle is chamber and plunge hole
                out.add(new BlockPos(floor.getX()+dx,y,floor.getZ()+dz));
            }
        // Drawn in over the chamber: the four sides and not the corners, so the lodge is a dome and not a box.
        for(int[] d:SIDES) out.add(new BlockPos(floor.getX()+d[0],crest+2,floor.getZ()+d[1]));
        // And the vent on top, over the chamber: the crown the colony lives in.
        out.add(new BlockPos(floor.getX(),crest+3,floor.getZ()));
        return out;
    }
    private static final int[][] SIDES={{1,0},{-1,0},{0,1},{0,-1}};

    /** RL-19b. A way in: the block of the lodge's wall that is an entrance, and the side it opens on. */
    public record Entrance(BlockPos at,Direction out) {}
    /** RL-19b (design 3.11). THE LODGE'S TWO ENTRANCES: in the wall on the north and south sides of the mound, one block
     *  under the surface ({@code crest - 1}, or the first course over the bed where the water is shallower), facing out.
     *  They are positions OF the {@link #lodgeBlocks} wall, not extra ones: where the list names a wall block there, the
     *  colony lays an entrance block instead of plain lodge, and an old lodge that has plain lodge there is unfinished
     *  until it has been swapped (the deliberate retrofit; {@link #lodgeDone}). The dome (RL-35) will move them out to
     *  the 5x5 ring and keep these two sides and this height. */
    public static java.util.List<Entrance> entrances(BlockPos floor,int crest) {
        int y=Math.max(floor.getY()+1,crest-1);
        return java.util.List.of(new Entrance(new BlockPos(floor.getX(),y,floor.getZ()+1),Direction.SOUTH),
                new Entrance(new BlockPos(floor.getX(),y,floor.getZ()-1),Direction.NORTH));
    }
    /** BV-4. THE DAM-LODGE'S ONE ENTRANCE: in the dam's upstream face at {@code P + t} (the cell between the plunge column
     *  and the pond), at {@code crest - 1} or the first course over the bed, facing {@code toward} into the pond. The door
     *  is the pond water in front of it. Called without a direction ({@link #entrances(BlockPos,int)}) it is the old N/S
     *  pair of a pond lodge. */
    public static java.util.List<Entrance> entrances(BlockPos floor,int crest,Direction toward) {
        int y=Math.max(floor.getY()+1,crest-1);
        return java.util.List.of(new Entrance(new BlockPos(floor.getX()+toward.getStepX(),y,floor.getZ()+toward.getStepZ()),toward));
    }
    /** The entrances of this colony's lodge: one upstream mouth for a lodge in the dam, the old pair for a pond lodge. */
    public static java.util.List<Entrance> entrances(Site site,BlockPos floor,int crest) {
        return inDam(site,floor)?entrances(floor,crest,site.toward()):entrances(floor,crest);
    }
    /** The entrance at this position of this lodge, or null. */
    public static Entrance entranceAt(BlockPos floor,int crest,BlockPos at) {
        for(var entrance:entrances(floor,crest)) if(entrance.at().equals(at)) return entrance;
        return null;
    }
    /** The entrance at this position of this colony's lodge, or null. */
    public static Entrance entranceAt(Site site,BlockPos floor,int crest,BlockPos at) {
        for(var entrance:entrances(site,floor,crest)) if(entrance.at().equals(at)) return entrance;
        return null;
    }

    /** Lays up to {@link #WALL_PER_LOG} blocks of lodge and says whether the lodge is finished. The chamber over the
     *  plunge hole is emptied as the walls close round it, so the room is dry the moment it is roofed. The roof's middle
     *  is the VENT, where the colony lives ({@link BeaverLodgeVentBlock}); a roof raised with the water carries the
     *  colony up from the old vent to the new one. */
    public static boolean layLodge(LevelAccessor level,BlockPos floor,int crest) {
        return layPondLodge(level,floor,crest);
    }
    private static boolean layPondLodge(LevelAccessor level,BlockPos floor,int crest) {
        // mob_griefing false: nothing is laid, and "not finished" is the honest answer.
        if(!mayBuild(level)) return false;
        int laid=0;
        var crown=new BlockPos(floor.getX(),crest+3,floor.getZ());
        for(var at:lodgeBlocks(floor,crest)) {
            var state=level.getBlockState(at);
            var way=entranceAt(floor,crest,at);
            if(way!=null) {
                // RL-19b. An entrance position holds an entrance block. Plain lodge there is the old lodge's wall: it is
                // swapped in place (the retrofit), the same stuff, so no open space is needed for it.
                if(state.getBlock() instanceof BeaverLodgeEntranceBlock) continue;
                if(!(state.getBlock() instanceof BeaverLodgeBlock)&&!BeaverPond.open(state)) continue;
                level.setBlock(at,StreamLife.BEAVER_LODGE_ENTRANCE.defaultBlockState()
                        .setValue(BeaverLodgeEntranceBlock.FACING,way.out()),Block.UPDATE_ALL);
                if(++laid>=WALL_PER_LOG) return false;
                continue;
            }
            if(at.equals(crown)?state.getBlock() instanceof BeaverLodgeVentBlock:state.getBlock() instanceof BeaverLodgeBlock) continue;
            // OPEN, not drownable: a lodge is walled round a dead trunk standing in the pond, never through it.
            if(!BeaverPond.open(state)) continue;
            // Wet where it is built into STANDING water: a wall laid into a running trickle would make a source of it.
            boolean wet=level.getFluidState(at).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
            level.setBlock(at,at.equals(crown)?StreamLife.BEAVER_LODGE_VENT.defaultBlockState()
                    :StreamLife.BEAVER_LODGE.defaultBlockState().setValue(BeaverLodgeBlock.WATERLOGGED,wet),Block.UPDATE_ALL);
            if(++laid>=WALL_PER_LOG) return false;
        }
        if(laid>0) return false;
        // Finished: the chamber over the plunge hole is dry, and the plunge hole itself stays full of water.
        for(int y=crest+1;y<=crest+2;y++) {
            var at=new BlockPos(floor.getX(),y,floor.getZ());
            var state=level.getBlockState(at);
            if(state.getBlock() instanceof BeaverLodgeVentBlock) BeaverLodgeBlockEntity.handOver(level,at,crown);
            if(!state.isAir()) level.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }
        return true;
    }
    /** Whether a lodge stands here with its chamber roofed: what tells the colony to stop building and start storing. */
    public static boolean lodgeDone(LevelReader level,BlockPos floor,int crest) {
        return pondLodgeDone(level,floor,crest);
    }
    private static boolean pondLodgeDone(LevelReader level,BlockPos floor,int crest) {
        for(var at:lodgeBlocks(floor,crest)) {
            var state=level.getBlockState(at);
            // RL-19b. An entrance position is finished only with an entrance block in it: plain lodge there is an old
            // lodge, which the colony retrofits (so every existing colony sees its lodge unfinished once).
            if(entranceAt(floor,crest,at)!=null) {
                if(state.getBlock() instanceof BeaverLodgeEntranceBlock) continue;
                if(state.getBlock() instanceof BeaverLodgeBlock||BeaverPond.open(state)) return false;
                continue;
            }
            // A place the colony could not build -- a drowned trunk in the way -- does not hold the lodge open forever.
            if(!(state.getBlock() instanceof BeaverLodgeBlock)&&BeaverPond.open(state)) return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- the dam-lodge (BV-4)

    /** Lays up to {@link #WALL_PER_LOG} blocks of THIS COLONY'S lodge and says whether it is finished. A lodge in the dam
     *  ({@link #inDam}) is walled with DAM blocks (the ring and the hump over it, TOWARD the pond), has one entrance in the
     *  upstream face, and when the walls are closed its plunge column is filled with water to the crest and the chamber
     *  over it is emptied: the family lives in the dam foot. Any other lodge is the old pond lodge. */
    public static boolean layLodge(LevelAccessor level,Site site,BlockPos floor,int crest) {
        if(!inDam(site,floor)) return layPondLodge(level,floor,crest);
        if(!mayBuild(level)) return false;
        int laid=0;
        var crown=new BlockPos(floor.getX(),crest+3,floor.getZ());
        var toward=site.toward();
        for(var at:lodgeBlocks(floor,crest)) {
            var state=level.getBlockState(at);
            boolean wet=level.getFluidState(at).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
            if(entranceAt(site,floor,crest,at)!=null) {
                if(state.getBlock() instanceof BeaverLodgeEntranceBlock) continue;
                // the wall is dam stuff: a dam block here is swapped in place, open water gets the mouth directly
                if(!(state.getBlock() instanceof BeaverDamBlock)&&!BeaverPond.open(state)) continue;
                level.setBlock(at,StreamLife.BEAVER_LODGE_ENTRANCE.defaultBlockState()
                        .setValue(BeaverLodgeEntranceBlock.FACING,toward),Block.UPDATE_ALL);
                if(++laid>=WALL_PER_LOG) return false;
                continue;
            }
            if(at.equals(crown)) {
                if(state.getBlock() instanceof BeaverLodgeVentBlock||!BeaverPond.open(state)) continue;
                level.setBlock(at,StreamLife.BEAVER_LODGE_VENT.defaultBlockState(),Block.UPDATE_ALL);
                if(++laid>=WALL_PER_LOG) return false;
                continue;
            }
            if(state.getBlock() instanceof BeaverDamBlock||state.getBlock() instanceof BeaverLodgeBlock) continue;
            // a stick cap standing where the hump goes is part of the hump
            if(!BeaverPond.open(state)&&!(state.getBlock() instanceof BeaverDamCapBlock)) continue;
            level.setBlock(at,StreamLife.BEAVER_DAM.defaultBlockState()
                    .setValue(BeaverDamBlock.TOWARD,toward)
                    .setValue(BeaverDamBlock.KEYSTONE,false)
                    .setValue(BeaverDamBlock.FAILING,false)
                    .setValue(BeaverDamBlock.LOGS,0)
                    .setValue(BeaverDamBlock.WATERLOGGED,wet),Block.UPDATE_ALL);
            if(++laid>=WALL_PER_LOG) return false;
        }
        if(laid>0) return false;
        // Walls closed: the plunge column is water to the crest, the chamber over it is dry.
        for(int y=floor.getY()+1;y<=crest;y++) {
            var at=new BlockPos(floor.getX(),y,floor.getZ());
            if(BeaverPond.open(level.getBlockState(at))&&!level.getBlockState(at).is(Blocks.WATER))
                level.setBlock(at,Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);
        }
        for(int y=crest+1;y<=crest+2;y++) {
            var at=new BlockPos(floor.getX(),y,floor.getZ());
            var state=level.getBlockState(at);
            if(state.getBlock() instanceof BeaverLodgeVentBlock) BeaverLodgeBlockEntity.handOver(level,at,crown);
            if(!state.isAir()) level.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }
        return true;
    }
    /** Whether THIS COLONY'S lodge stands finished: for a lodge in the dam, every block of the ring and hump is dam or lodge
     *  (the one mouth an entrance block), the vent is on top and the plunge column is full of water to the crest. */
    public static boolean lodgeDone(LevelReader level,Site site,BlockPos floor,int crest) {
        if(!inDam(site,floor)) return pondLodgeDone(level,floor,crest);
        for(var at:lodgeBlocks(floor,crest)) {
            var state=level.getBlockState(at);
            var block=state.getBlock();
            if(entranceAt(site,floor,crest,at)!=null) {
                if(block instanceof BeaverLodgeEntranceBlock) continue;
                if(block instanceof BeaverDamBlock||block instanceof BeaverLodgeBlock||block instanceof BeaverDamCapBlock
                        ||BeaverPond.open(state)) return false;
                continue;
            }
            if(block instanceof BeaverDamBlock||block instanceof BeaverLodgeBlock) continue;
            // a place the colony could not build (a rock, a drowned trunk) does not hold the lodge open forever
            if(block instanceof BeaverDamCapBlock||BeaverPond.open(state)) return false;
        }
        var top=level.getBlockState(new BlockPos(floor.getX(),crest,floor.getZ()));
        return top.is(Blocks.WATER)||!BeaverPond.open(top);
    }
    /** The raft of THIS COLONY'S lodge: for a lodge in the dam, moored two blocks upstream of the entrance (three from the
     *  plunge column) on open pond water; otherwise the old water beside a pond lodge. */
    public static BlockPos raftSite(LevelReader level,Site site,BlockPos lodge,int crest) {
        if(!inDam(site,lodge)) return raftSite(level,lodge,crest);
        var t=site.toward();
        var at=new BlockPos(lodge.getX()+t.getStepX()*3,crest,lodge.getZ()+t.getStepZ()*3);
        if(!level.getFluidState(at).is(FluidTags.WATER)||!level.getBlockState(at.above()).isAir()) return null;
        return at;
    }

    // ---------------------------------------------------------------- the winter raft

    /** Where the raft is moored: the water beside the lodge. */
    public static BlockPos raftSite(LevelReader level,BlockPos lodge,int crest) {
        for(var way:Direction.Plane.HORIZONTAL) {
            var at=new BlockPos(lodge.getX()+way.getStepX()*2,crest,lodge.getZ()+way.getStepZ()*2);
            if(!level.getFluidState(at).is(FluidTags.WATER)) continue;
            if(!level.getBlockState(at.above()).isAir()) continue;
            return at;
        }
        return null;
    }
    /** One more branch pushed under, and whether the store is full. */
    public static boolean stock(LevelAccessor level,BlockPos raft) {
        if(!mayBuild(level)) return false;
        var state=level.getBlockState(raft);
        if(state.getBlock() instanceof BranchRaftBlock&&state.getValue(BranchRaftBlock.BRANCHES)>=BranchRaftBlock.MOST)
            return true;
        // Wet where it floats on standing water, and a raft keeps whatever it was: a store stocked on a drained pond is a
        // dry heap, not a new source of water where the pond used to be.
        boolean wet=state.getBlock() instanceof BranchRaftBlock?state.getValue(BranchRaftBlock.WATERLOGGED)
                :level.getFluidState(raft).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
        level.setBlock(raft,BranchRaftBlock.stock(state,wet),Block.UPDATE_ALL);
        return false;
    }

    // ---------------------------------------------------------------- running out of wood, and giving up

    /** How many standing trees are left within a colony's reach. Sampled on a lattice rather than walked block by
     *  block -- every third column, at the surface only -- because the answer only has to be good enough to tell a
     *  worked-out valley from a wood, and a full scan of a forty-eight block circle every two minutes is not a cost
     *  this mod is willing to pay for that. */
    public static int woodLeft(LevelReader level,BlockPos from) {
        int trees=0;
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-WOOD_RANGE;dx<=WOOD_RANGE;dx+=3) for(int dz=-WOOD_RANGE;dz<=WOOD_RANGE;dz+=3) {
            if(dx*dx+dz*dz>WOOD_RANGE*WOOD_RANGE) continue;
            for(int dy=4;dy>=-6;dy--) {
                var state=level.getBlockState(cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz));
                if(state.isAir()) continue;
                if(state.is(BlockTags.LOGS)) trees++;
                break;
            }
        }
        return trees;
    }

    /** R301's last clause begins here: "abandons it when the pond silts or the wood round it runs out, after which the
     *  dam fails". Every block of the dam is marked failing, which starts it random-ticking itself apart, and from
     *  there the pond drains through the ordinary breach path and the meadow is laid when the last course goes. */
    public static void abandon(LevelAccessor level,Site site) {
        if(!mayBuild(level)) return;
        var cells=DamArc.course(site.arch(),BeaverPond.DAM_WIDE,(s,v)->DamArc.OPEN);
        for(int course=0;course<=BeaverPond.RAISE_MOST;course++)
            for(var cell:cells) {
                var at=BeaverPond.cellAt(site.keystone(),site.toward(),site.keystone().getY()+course,cell);
                var state=level.getBlockState(at);
                if(!(state.getBlock() instanceof BeaverDamBlock)) continue;
                level.setBlock(at,state.setValue(BeaverDamBlock.FAILING,true),Block.UPDATE_ALL);
            }
    }

    /** THE BEAVER MEADOW: laid when the last block of a failed dam goes and the pond is off the ground. Called from
     *  the dam block's own removal, so it happens whether a colony starved out or a player took the wall apart and
     *  never let them build it back. */
    public static void meadow(LevelAccessor level,BlockPos keystone,Direction toward,int crest,net.minecraft.util.RandomSource random) {
        meadow(level,keystone,toward,BeaverPond.defaultShape(keystone),crest,random);
    }
    public static void meadow(LevelAccessor level,BlockPos keystone,Direction toward,int shape,int crest,net.minecraft.util.RandomSource random) {
        if(!mayBuild(level)) return;
        var plan=BeaverPond.basin(level,keystone,toward,shape,crest);
        BeaverPond.meadow(level,plan,BeaverPond.POND_MOST,random);
    }

    /** A pile of logs a colony cut and has not carried yet: a log lying ON the ground with air over it, which is what
     *  a felled trunk is and what a standing one never is. */
    public static boolean lyingLog(LevelReader level,BlockPos at) {
        if(!level.getBlockState(at).is(BlockTags.LOGS)) return false;
        if(level.getBlockState(at.above()).is(BlockTags.LOGS)) return false;
        return BeaverPond.naturalFloor(level.getBlockState(at.below()));
    }
    /** Whether a beaver may write a block on this level now: {@code minecraft:mob_griefing} (RIVER-LIFE 3.11). Every
     *  write in this class and in {@link BeaverPond} asks it first; a level that is not a server level has the rule on. */
    public static boolean mayBuild(LevelReader level) {return BeaverPond.mayBuild(level);}

    /** Whether a position lies on a trunk a colony felled: along the way the tree fell from its stump for its length, in
     *  the same column the lay path went through (it follows the ground by a block a step, so any height within the
     *  length of the stump's own). A log a player laid or dropped anywhere else is never listed. */
    public static boolean listed(java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos at) {
        for(var felling:fellings) {
            var stump=BlockPos.of(felling.stump());
            int along=(at.getX()-stump.getX())*felling.way().getStepX()+(at.getZ()-stump.getZ())*felling.way().getStepZ();
            if(along<1||along>felling.length()) continue;
            if(at.getX()!=stump.getX()+felling.way().getStepX()*along||at.getZ()!=stump.getZ()+felling.way().getStepZ()*along) continue;
            if(Math.abs(at.getY()-stump.getY())<=along) return true;
        }
        return false;
    }
    /** The nearest lying log of the listed fellings within reach of {@code near}, or null. Pure: the caller says what
     *  the colony felled. A player's logs are not in the list, so they are never taken. */
    public static BlockPos findLog(LevelReader level,java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos near,int range) {
        return find(level,fellings,near,range,at->lyingLog(level,at));
    }
    /** The felling a position lies on, or null: {@link #listed} for one tree, with the tree returned. */
    public static BeaverForestryLedger.Felling fellingAt(java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos at) {
        for(var felling:fellings) if(listed(java.util.List.of(felling),at)) return felling;
        return null;
    }
    /** A listed lying log a beaver may carry to the works (RL-21): a STRIPPED one; the bark is food and the stripped wood
     *  is the building material. While the forestry rule is off nothing is stripped, so repairs go on with the bark on. */
    public static boolean haulable(LevelReader level,BlockPos at,boolean forestryRule) {
        return lyingLog(level,at)&&(!forestryRule||StripMap.stripped(level.getBlockState(at)));
    }
    /** {@link #findLog} for the works: the nearest listed lying log that is {@link #haulable}. */
    public static BlockPos findHaulable(LevelReader level,java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos near,
                                        int range,boolean forestryRule) {
        return find(level,fellings,near,range,at->haulable(level,at,forestryRule));
    }
    /** The nearest listed lying log still to be stripped (RL-21), or null. */
    public static BlockPos findUnstripped(LevelReader level,java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos near,int range) {
        return find(level,fellings,near,range,at->lyingLog(level,at)&&StripMap.strippable(level.getBlockState(at)));
    }
    private static BlockPos find(LevelReader level,java.util.Collection<BeaverForestryLedger.Felling> fellings,BlockPos near,int range,
                                 java.util.function.Predicate<BlockPos> wanted) {
        if(fellings.isEmpty()||range<0) return null;
        // The last felling is saved and can be many chunks away. Check each chunk once, without waiting for it.
        int x0=(near.getX()-range)>>4,z0=(near.getZ()-range)>>4;
        boolean[][] ready=null;
        if(level instanceof ServerLevel server) {
            int x1=(near.getX()+range)>>4,z1=(near.getZ()+range)>>4;
            ready=new boolean[x1-x0+1][z1-z0+1];
            boolean any=false;
            for(int cx=x0;cx<=x1;cx++) for(int cz=z0;cz<=z1;cz++) {
                ready[cx-x0][cz-z0]=server.getChunkSource().getChunkNow(cx,cz)!=null;
                any|=ready[cx-x0][cz-z0];
            }
            if(!any) return null;
        }
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=range;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(r>0&&Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                int x=near.getX()+dx,z=near.getZ()+dz;
                if(ready!=null&&!ready[(x>>4)-x0][(z>>4)-z0]) continue;
                for(int dy=-3;dy<=3;dy++) {
                    cursor.set(x,near.getY()+dy,z);
                    if(wanted.test(cursor)&&listed(fellings,cursor)) return cursor.immutable();
                }
            }
        }
        return null;
    }
    /** The fellings of the given colony keys (the dam keystone's, and the region key a beaver felled under before it
     *  had a dam), newest last. */
    public static java.util.List<BeaverForestryLedger.Felling> fellingsOf(ServerLevel level,long... colonies) {
        var out=new java.util.ArrayList<BeaverForestryLedger.Felling>();
        var ledger=BeaverForestry.ledger(level);
        for(long key:colonies) out.addAll(ledger.fellings(key));
        return out;
    }
    /** The nearest haulable (stripped, RL-21) listed log on a live level, from the ledger of the given colonies; null while
     *  {@code mob_griefing} is off. */
    public static BlockPos findLog(ServerLevel level,BlockPos near,int range,long... colonies) {
        if(!mayBuild(level)) return null;
        return findHaulable(level,fellingsOf(level,colonies),near,range,BeaverForestry.forestryRule(level));
    }
    /** Takes one log off a felled trunk. The block goes; what the animal is carrying is its own state. With
     *  {@code mob_griefing} off nothing is taken. */
    public static BlockState take(LevelAccessor level,BlockPos log) {
        var was=level.getBlockState(log);
        tryTake(level,log);
        return was;
    }
    /** Caller has verified a haulable, ledger-listed log. Credit it only when removal succeeds. */
    public static boolean tryTake(LevelAccessor level,BlockPos log) {
        if(!mayBuild(level)) return false;
        // The water a waterlogged trunk stood in stays; nothing else becomes water.
        boolean wet=level.getFluidState(log).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
        return level.setBlock(log,wet?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
    }
    /** The axis a lying log was laid on, for the chips that come off it. */
    public static Direction.Axis axisOf(BlockState state) {
        return state.hasProperty(BlockStateProperties.AXIS)?state.getValue(BlockStateProperties.AXIS):Direction.Axis.Y;
    }
}
