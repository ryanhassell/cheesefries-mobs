package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/** R304, R366. FINDING A DEN IN AUTUMN, AND SLEEPING THE WINTER THROUGH IN IT.
 *
 *  R304's last clause is the one that makes the bear an animal with a year rather than a wandering predator: "in autumn
 *  it finds a cave or a hollow under a windthrow, dens in it and sleeps the winter through, COMING OUT THIN IN SPRING".
 *  A player who walks the same wood in three seasons meets three different worlds, and the third one has no bears in
 *  it at all -- which is a thing you only notice because the other two did.
 *
 *  Shared because R329's badger, a marmot, a dormouse and anything else that overwinters wants exactly this shape: a
 *  place found before the cold, a long stillness in it, and an animal that comes out of it in a different condition
 *  from the one it went in with.
 *
 *  <h2>What counts as a den</h2>
 *  Two things, and they are the two R304 names. A CAVE: an air pocket under a solid roof with stone round it, dark,
 *  and big enough to lie in. A WINDTHROW HOLLOW: the space under a fallen trunk or a big root plate, which in this
 *  world means logs with air under them and ground round them. Both are looked for as expanding shells, once, in
 *  autumn -- the search is the most expensive thing this animal ever does and it does it once a year.
 *
 *  <h2>What it costs while it is asleep</h2>
 *  Almost exactly nothing. A denned animal runs one counter and no navigation, no look control and no searching; the
 *  goal holds MOVE, LOOK and JUMP so nothing else in the list can start. That is the point of writing hibernation as a
 *  goal rather than as a flag: everything else in the animal is switched off by the goal system itself. */
public final class DenGoal extends Goal {
    /** How often it thinks about denning in autumn, how far it will look, and how close counts as in. */
    public static final int THINK_EVERY=400,RANGE=40,IN=2;
    /** How dark a den has to be, and how much rock round a hole for it to be a cave rather than a dip. */
    public static final int DARK=7,ROCK=5;
    /** Natural materials shared by found shelters and woodland dens. */
    public static final TagKey<Block> DEN_FLOOR=TagKey.create(Registries.BLOCK,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"den_floor"));

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    /** Whether it is the time of year to be going in, and whether it is the time of year to be coming out. The animal
     *  answers both, so the goal never has to know what a year is. */
    private final java.util.function.BooleanSupplier denning,rousing;
    /** Told when it settles and when it wakes, so the animal can lose condition over the winter and come out thin. */
    private final java.util.function.Consumer<Boolean> slept;
    private final Backoff backoff=new Backoff();
    /** BD-2 (BEAR-DENS 5.2): set for an animal that dens beside another (a cub with its mother); null for one that does not. */
    private Companion companion;
    /** BD-2 (5.3): a den adopted asleep (the generated stock) skips the {@link #THINK_EVERY} wait and the search and starts under. */
    private boolean startDenned,preDenned;
    private BlockPos den;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a jittered point of the den cell, so a mother and her cubs do not stop on one block. */
    private Spots.Approach approach;
    private int think,walking;
    private boolean asleep,following;
    /** How long it will walk at a den it cannot reach before it gives the den up and looks again later. Without it a
     *  bear whose den lay across a gap it could not pass walked at it for the whole of an autumn watch
     *  (BehaviourSmoke: eleven thousand ticks in one unbroken DEN). */
    public static final int WALK_LIMIT=900;

    public DenGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                   java.util.function.BooleanSupplier denning,java.util.function.BooleanSupplier rousing,
                   java.util.function.Consumer<Boolean> slept) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;
        this.denning=denning;this.rousing=rousing;this.slept=slept;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    /** SN-13: the back-off of the den search (SEASONS 4.8). A search that finds nothing is not repeated for a game day, the retry
     *  looks over half the range, and after two misses the animal makes a day bed instead (no block is placed). Pure state, so it
     *  can be saved with the animal ({@code nextDenSearchTick}, {@code denMisses}) and tested without a level. */
    public static final class Backoff {
        /** Game ticks between two searches of an animal with no den. */
        public static final long DAY=24_000L;
        /** Misses after which the animal beds down in a day bed. */
        public static final int MISSES_FOR_BED=2;
        private long next;
        private int misses;

        public long nextSearchTick() {return next;}
        public int misses() {return misses;}
        public void restore(long nextSearchTick,int misses) {next=nextSearchTick;this.misses=Math.max(0,misses);}
        /** Whether a search is allowed at this game time. */
        public boolean due(long now) {return now>=next;}
        /** The range of the search that is due: the full range first, half of it on a retry. */
        public int radius(int range) {return misses==0?range:Math.max(1,range/2);}
        /** A search found nothing: not again for a game day. */
        public void miss(long now) {misses++;next=now+DAY;}
        /** A den was found (or the animal woke): the next autumn starts fresh. */
        public void reset() {misses=0;next=0;}
        /** Whether the animal has missed often enough to make a day bed. */
        public boolean wantsBed() {return misses>=MISSES_FOR_BED;}
    }

    public Backoff backoff() {return backoff;}

    /** BD-2 (BEAR-DENS 5.2). An animal that dens beside another, the way a cub dens beside its mother: it never runs the den search,
     *  its den is the {@link #spot} beside the leader's, and with no leader it searches a shorter {@link #range}. */
    public interface Companion {
        /** Whether it dens as a follower now (a cub whose mother is found). */
        boolean follows();
        /** The cell beside the leader's den this animal lies in, or null while the leader has none. */
        BlockPos spot(ServerLevel level);
        /** An early arrival watches the leader finish settling before curling up. */
        default boolean readyToSleep(BlockPos bed) {return true;}
        /** The search range of an animal with nobody to follow (a cub orphaned: 20). */
        default int range(int normal) {return normal;}
    }
    public DenGoal companion(Companion companion) {this.companion=companion;return this;}

    /** BD-7 (BEAR-DENS 5.4): whether the den the animal keeps is its own (placed in it, or chose it and slept in it). */
    private java.util.function.BooleanSupplier owned=()->false;
    public DenGoal owned(java.util.function.BooleanSupplier owned) {this.owned=owned;return this;}
    /** A den walked at and never reached is forgotten unless it is the animal's own: it retries at the next think. */
    public static boolean forgetsAfterFailedWalk(boolean owned) {return !owned;}
    /** An owned den is forgotten only when the animal stands at it ({@link #IN}) and it no longer passes {@code isDen} (dug out, opened up, lit). From afar it
     *  stays, and the (chunk-loading) question is never asked. */
    public static boolean ownedDenStays(boolean standingAtIt,boolean isDenNow) {return !standingAtIt||isDenNow;}

    /** BD-2 (5.3): the next goal tick starts the goal under, in the kept den, with no think wait and no {@code denning} question
     *  (the caller has already decided it is the den season). Used by {@code BrownBear#adoptDen} for a stocked family. */
    public void armDenned() {startDenned=true;}
    /** Whether the goal is armed to start asleep on the next goal tick (so a save taken straight after placing still says asleep). */
    public boolean armed() {return startDenned||preDenned;}

    /** Whether the animal is actually in its den and under: what a renderer and a spawn rule both want to know. */
    public boolean asleep() {return asleep;}
    public BlockPos den() {return den;}

    /** Terrain needed by the next read, including any part across a chunk edge. A ticket may still be loading. */
    private static boolean ready(ServerLevel level,BlockPos at,int margin) {
        var chunks=level.getChunkSource();
        int lastX=(at.getX()+margin)>>4,lastZ=(at.getZ()+margin)>>4;
        for(int x=(at.getX()-margin)>>4;x<=lastX;x++)
            for(int z=(at.getZ()-margin)>>4;z<=lastZ;z++)
                if(chunks.getChunkNow(x,z)==null) return false;
        return true;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(startDenned) {
            startDenned=false;
            den=keeps.kept();
            if(den!=null) {preDenned=true;return true;}
        }
        if(--think>0) return false;
        think=THINK_EVERY;
        if(!denning.getAsBoolean()) return false;
        var level=(ServerLevel)mob.level();
        if(companion!=null&&companion.follows()) {
            // A cub lies where its mother does: no search, no scan of the world, no kept den of its own.
            den=companion.spot(level);
            following=den!=null;
            return following;
        }
        den=keeps.kept();
        // Don't invalidate a saved den or start a jittered approach while its surroundings are unavailable.
        if(den!=null&&!ready(level,den,backoff.wantsBed()?BED_TRUNK:1)) {den=null;return false;}
        boolean valid;
        if(den!=null&&owned.getAsBoolean()) {
            boolean at=mob.blockPosition().closerThan(den,IN);
            valid=ownedDenStays(at,!at||isDen(level,den));
            if(!valid) keeps.keep(null);
        } else valid=den!=null&&(isDen(level,den)||backoff.wantsBed()&&isBedSpot(level,den));
        if(!valid) {
            den=null;
            long now=level.getGameTime();
            if(!backoff.due(now)) return false;
            den=find(backoff.radius(companion!=null?companion.range(RANGE):RANGE));
            if(den==null) {
                backoff.miss(now);
                if(backoff.wantsBed()) den=bedSpot(level);
                if(den==null) return false;
            } else backoff.reset();
            keeps.keep(den);
        }
        return true;
    }
    @Override public boolean canContinueToUse() {
        return den!=null&&!rousing.getAsBoolean()
                &&(asleep||walking<WALK_LIMIT&&(!following||companion.follows())&&approachReady());
    }
    private boolean approachReady() {
        var level=(ServerLevel)mob.level();
        return ready(level,den,following?0:1);
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        asleep=false;walking=0;busy.setDoing(MobBehaviour.Doing.DEN);
        if(preDenned) {
            preDenned=false;
            mob.getNavigation().stop();
            asleep=true;
            slept.accept(true);
            busy.setDoing(MobBehaviour.Doing.SLEEP);
        }
    }
    @Override public void stop() {
        // A den it walked at and never reached is forgotten, so the next search finds one it can get into.
        if(!asleep&&!following&&walking>=WALK_LIMIT&&forgetsAfterFailedWalk(owned.getAsBoolean())) keeps.keep(null);
        if(asleep) {slept.accept(false);backoff.reset();}
        if(den!=null) Spots.Claims.of(mob.level()).release(den,LooseSpots.CAVE,mob.getUUID());
        asleep=false;following=false;den=null;approach=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    /** Navigation can finish a block short of its destination. A cub has a
     * dedicated cell, so keep the final steering target inside that cell. */
    static boolean finishApproach(Vec3 position,BlockPos bed,boolean following,boolean pathDone) {
        return following&&pathDone&&Math.abs(position.y-bed.getY())<.5
                &&Spots.arrived(position,Vec3.atBottomCenterOf(bed),2.75);
    }

    /** A cub is .75 blocks wide. Keep all four feet in the chosen cell, even at a ledge. */
    static boolean inCubBed(Vec3 position,BlockPos bed,boolean grounded) {
        return grounded&&Math.abs(position.y-bed.getY())<.05
                &&Spots.arrived(position,Vec3.atBottomCenterOf(bed),.12);
    }

    @Override public void tick() {
        if(den==null) return;
        if(!asleep) {
            // Jitter can sample up to one column past the bed. Cubs walk to the exact centre instead.
            if(!approachReady()) {
                mob.getNavigation().stop();
                approach=null;
                return;
            }
            walkToDen();
            return;
        }
        // Asleep: one call a goal tick and nothing else. No navigation, no look, no search.
        busy.setDoing(MobBehaviour.Doing.SLEEP);
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
    }

    private boolean holdsBed() {
        return Spots.Claims.of(mob.level()).refresh(den,LooseSpots.CAVE,mob.getUUID(),mob.level().getGameTime());
    }

    private void walkToDen() {
        if(following&&walking%40==0&&(!cubFloor(mob.level(),den)||!holdsBed())) {
            walking=WALK_LIMIT;
            mob.getNavigation().stop();
            return;
        }
        if(approach==null) approach=Spots.approach(mob,following?Vec3.atBottomCenterOf(den)
                :Spots.jitter(new Spots.LevelEnv(mob.level()),den,mob.getRandom(),.8),speed);
        boolean arrived=following?inCubBed(mob.position(),den,mob.onGround())
                :mob.blockPosition().closerThan(den,IN)&&(approach.state()!=Spots.State.MOVING||Spots.arrived(mob,approach.target(),.9));
        if(!arrived) {
            walking+=2;
            busy.setDoing(MobBehaviour.Doing.DEN);
            if(finishApproach(mob.position(),den,following,mob.getNavigation().isDone())) {
                Spots.Mover.of(mob).steerTo(approach.target(),Spots.arrived(mob,approach.target(),.5)?speed*.45:speed);
            } else if(approach.tick()!=Spots.State.MOVING&&(following||!mob.blockPosition().closerThan(den,IN))) approach=null;
            return;
        }
        mob.getNavigation().stop();
        if(following) {
            walking+=2;
            if(!companion.readyToSleep(den)) return;
            if(!cubRoom(mob.level(),den,mob)||!holdsBed()) {
                walking=WALK_LIMIT;
                return;
            }
        }
        asleep=true;
        slept.accept(true);
        busy.setDoing(MobBehaviour.Doing.SLEEP);
    }

    /** How far from the animal it looks for a day bed it can walk to, and how near wood or leaves must be. */
    public static final int BED_RANGE=10,BED_COVER=4,BED_TRUNK=6;

    /** A day bed (SN-13): somewhere to lie under cover with no hole in the ground: standing room on solid ground, and a log,
     *  a mangrove root or a leaf block within {@link #BED_COVER} blocks above or beside it, or a log within {@link #BED_TRUNK}
     *  blocks (a tree trunk). Nothing is placed. */
    public static boolean isBedSpot(ServerLevel level,BlockPos pos) {
        if(!ready(level,pos,BED_TRUNK)) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        var c=new BlockPos.MutableBlockPos();
        for(int dx=-BED_COVER;dx<=BED_COVER;dx++) for(int dz=-BED_COVER;dz<=BED_COVER;dz++) for(int dy=0;dy<=BED_COVER;dy++) {
            if(covers(level.getBlockState(c.set(pos.getX()+dx,pos.getY()+dy,pos.getZ()+dz)))) return true;
        }
        for(int dx=-BED_TRUNK;dx<=BED_TRUNK;dx++) for(int dz=-BED_TRUNK;dz<=BED_TRUNK;dz++) for(int dy=-1;dy<=BED_COVER;dy++) {
            if(level.getBlockState(c.set(pos.getX()+dx,pos.getY()+dy,pos.getZ()+dz)).is(BlockTags.LOGS)) return true;
        }
        return false;
    }

    private static boolean covers(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)||state.is(Blocks.MANGROVE_ROOTS)||state.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    /** Where the animal lies up when it has no den: here if here is a bed spot, else the nearest bed spot within
     *  {@link #BED_RANGE}, looked for in expanding shells; null when there is none. */
    private BlockPos bedSpot(ServerLevel level) {
        var from=mob.blockPosition();
        if(isBedSpot(level,from)) return from;
        // Loose (BN-6): up to eight bed spots by a ring scan from a random start, one by softmax over the distance.
        return LooseSpots.nearby(new Spots.LevelEnv(level),Spots.Claims.of(level),LooseSpots.BED,LooseSpots.BED_CAPACITY,mob.getUUID(),from,
                BED_RANGE,3,mob.getRandom(),c->isBedSpot(level,c),level.getGameTime());
    }

    /** A cave or a windthrow hollow: air to lie in, a roof over it, dark, and either rock or fallen wood round it. */
    public boolean isDen(ServerLevel level,BlockPos pos) {
        if(!ready(level,pos,1)) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        // A roof: something solid within three blocks over it, or it is open sky and not a den at all.
        boolean roofed=false;
        for(int up=2;up<=4;up++) if(level.getBlockState(pos.above(up)).isSolid()) {roofed=true;break;}
        if(!roofed) return false;
        if(level.getMaxLocalRawBrightness(pos)>DARK) return false;
        int rock=0,wood=0;
        for(var side:net.minecraft.core.Direction.values()) {
            var state=level.getBlockState(pos.relative(side));
            if(rockFace(state::is)) rock++;
            if(state.is(BlockTags.LOGS)) wood++;
        }
        return enclosed(rock,wood);
    }

    /** A stone, soil or gravel face can enclose a sleeping spot. */
    public static boolean rockFace(Predicate<TagKey<Block>> in) {
        return in.test(BlockTags.BASE_STONE_OVERWORLD)||in.test(BlockTags.DIRT)||in.test(DEN_FLOOR);
    }
    /** Of the six faces of a cell, {@code rock} are rock and {@code wood} are logs: a cave (three rock faces and four with the wood) or
     *  a hollow (two logs). */
    public static boolean enclosed(int rock,int wood) {return rock>=3&&rock+wood>=ROCK-1||wood>=2;}

    // ---------------------------------------------------------------- a cub's cell beside its mother's den (BD-2, BEAR-DENS 5.2)

    /** The offsets within two blocks of a den cell, nearest first and, among equals, by x, then z, then y: a FIXED order, so the same
     *  world gives the same cell. The den cell itself is not in it. */
    public static final List<int[]> SPOT_ORDER=spotOrder();
    private static List<int[]> spotOrder() {
        var out=new ArrayList<int[]>();
        for(int dx=-2;dx<=2;dx++) for(int dy=-2;dy<=2;dy++) for(int dz=-2;dz<=2;dz++) {
            if(dx==0&&dy==0&&dz==0) continue;
            if(dx*dx+dy*dy+dz*dz<=4) out.add(new int[]{dx,dy,dz});
        }
        out.sort(Comparator.<int[]>comparingInt(o->o[0]*o[0]+o[1]*o[1]+o[2]*o[2]).thenComparingInt(o->o[0])
                .thenComparingInt(o->o[2]).thenComparingInt(o->o[1]));
        return List.copyOf(out);
    }
    /** How many of the nearest standing cells are used between cubs: littermates take different ones, three at most. */
    public static final int SPOT_SLOTS=3;
    /** The cell a cub lies in beside the den cell {@code sow}: of the first {@link #SPOT_SLOTS} standable cells in {@link #SPOT_ORDER}, the
     *  one {@code slot} picks (modulo how many there are); null when none stands. Pure over the {@code standable} question. */
    public static BlockPos chooseSpot(BlockPos sow,int slot,Predicate<BlockPos> standable) {
        var found=new ArrayList<BlockPos>(SPOT_SLOTS);
        for(var o:SPOT_ORDER) {
            var at=sow.offset(o[0],o[1],o[2]);
            if(standable.test(at)) {found.add(at);if(found.size()==SPOT_SLOTS) break;}
        }
        return found.isEmpty()?null:found.get(Math.floorMod(slot,found.size()));
    }
    /** The spot in a loaded level: air to lie in, over a solid floor or a {@code den_floor} block. */
    public static BlockPos cubSpot(ServerLevel level,BlockPos sow,int slot) {
        return chooseSpot(sow,slot,at->{
            if(!ready(level,at,0)) return false;
            if(!level.getBlockState(at).isAir()) return false;
            var floor=level.getBlockState(at.below());
            return floor.isSolid()||floor.is(DEN_FLOOR);
        });
    }

    /** Returning siblings can set off on the same tick. Hold each nook only for the walk;
     *  after the claim expires a sleeper's actual body still excludes it. */
    public static BlockPos reserveCubSpot(ServerLevel level,BlockPos sow,PathfinderMob cub) {
        return reserveCubSpot(sow,Spots.Claims.of(level),cub.getUUID(),level.getGameTime(),
                at->ready(level,at,0)&&cubRoom(level,at,cub));
    }

    static BlockPos reserveCubSpot(BlockPos sow,Spots.Claims claims,UUID who,long now,Predicate<BlockPos> usable) {
        for(var offset:SPOT_ORDER) {
            var at=sow.offset(offset[0],offset[1],offset[2]);
            if(claims.free(at,LooseSpots.CAVE,who,LooseSpots.CAVE_CAPACITY,now)&&usable.test(at)
                    &&claims.claim(at,LooseSpots.CAVE,who,LooseSpots.CAVE_CAPACITY,now)) return at;
        }
        return null;
    }

    static boolean cubFloor(BlockGetter level,BlockPos at) {
        if(!level.getBlockState(at).isAir()) return false;
        var below=at.below();
        var floor=level.getBlockState(below);
        return (floor.isSolid()||floor.is(DEN_FLOOR))&&floor.isFaceSturdy(level,below,Direction.UP)
                &&floor.getFluidState().isEmpty()&&!floor.is(Blocks.MAGMA_BLOCK)
                &&!floor.is(Blocks.CAMPFIRE)&&!floor.is(Blocks.SOUL_CAMPFIRE);
    }

    static boolean cubRoom(Level level,BlockPos at,PathfinderMob cub) {
        if(!level.getWorldBorder().isWithinBounds(at)||!cubFloor(level,at)) return false;
        var space=cub.getDimensions(cub.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(at));
        return level.getEntitiesOfClass(LivingEntity.class,space,e->e!=cub&&e.isAlive()&&!e.isSpectator()).isEmpty();
    }

    /** The den, looked for once a year: up to eight caves or hollows by a ring scan from a random start (down more than up because a den is
     *  under something), one by softmax over the distance, one animal to a den cell. BIRDS-NESTS 2.7 (BN-6): it was the first cell of a
     *  fixed ring scan, so every bear of a range that went looking in the same autumn took the same cave. This is the single most
     *  expensive thing the animal does, and it does it once in thirty-two days. */
    private BlockPos find(int range) {
        var level=(ServerLevel)mob.level();
        var from=mob.blockPosition();
        // The vertical window is -12..+4 of the animal; the scan is centred 4 below it with a reach of 8.
        var centre=from.below(4);
        return LooseSpots.nearby(new Spots.LevelEnv(level),Spots.Claims.of(level),LooseSpots.CAVE,LooseSpots.CAVE_CAPACITY,mob.getUUID(),centre,range,8,
                mob.getRandom(),c->c.getY()>=from.getY()-12&&c.getY()<=from.getY()+4&&isDen(level,c),
                level.getGameTime());
    }
}
