package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.WorldgenContent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** R304, R305, R366. DIGGING THE GROUND OVER FOR ROOTS, AND LEAVING THE GROUND TURNED.
 *
 *  Shared because two requirements ask for the same thing in the same words: R304's bear "digs up ground for roots,
 *  leaving churned earth" and R305's boar "turns over the forest floor for roots, bulbs and fungi, leaving churned
 *  patches of dirt that stay until the ground recovers". One goal, and the animal says what it leaves behind -- so a
 *  bear's diggings and a boar's rootings are the same mechanism and can be told apart by what they are made of.
 *
 *  <h2>What a player gets out of it</h2>
 *  R302: what an animal leaves has to be findable and worth finding. A dig leaves a patch of turned ground AND
 *  sometimes turns something up that an animal did not eat -- so a player who follows a fresh line of diggings is
 *  following an animal, and gets something for it. The line is real: the goal digs near its LAST dig by preference, so
 *  the patches come in a trail through a wood rather than scattered over it, which is what R168 asks of anything laid
 *  on the ground.
 *
 *  <h2>MORE FAUNA MF-B2 (the wild boar): five changes</h2>
 *  <ol>
 *  <li>WHAT A DIG TURNS UP is a {@code Function<BlockPos,ItemStack>} ({@code null} or empty = nothing); the old constructor keeps the
 *      hanging roots, one dig in {@link #FIND_ODDS}.</li>
 *  <li>{@link #diggable} REFUSES the animal's own churned earth and rich earth, so the trail does not dig itself again.</li>
 *  <li>{@link #pickCell}: up to {@link #CANDIDATES} cells per scan, one picked by softmax and CLAIMED under {@link LooseSpots#ROOT}
 *      (capacity 1), so twelve boars never go to one block.</li>
 *  <li>EVERY WRITE passes {@link NaturalSite} ({@code mobGriefing}, the natural whitelist, the per-chunk and per-day caps).</li>
 *  <li>A STOCKED body (and a patch under a closed canopy, which vanilla's regrowth never reaches) is written only through
 *      {@link SiteLedger}, reverted after {@link #REVERT_AFTER} ticks (lead decision D-W1; AB-2b's "no LASTING block").</li>
 *  </ol>
 *
 *  <h2>Cheap</h2>
 *  A search at most once every {@link #LOOK_EVERY} ticks, as expanding shells from the animal, and only when it is
 *  hungry. Digging itself is a counter and one block write at the end of it. */
public final class DigForageGoal extends Goal {
    /** How often it may look for ground, how far it looks, and how close it works. */
    public static final int LOOK_EVERY=140,RANGE=12,REACH=2;
    /** How long a dig takes, and how many it will make before it wanders off. A dig is WORK -- a player coming over
     *  the rise sees an animal with its head down in a hole, not a block changing. */
    public static final int DIG_TICKS=70,IN_A_ROW=4;
    /** How far from the last dig the next one is looked for first, so the patches come as a trail. */
    public static final int TRAIL=6;
    /** One dig in this many turns something up the animal does not eat, which is the player's share. */
    public static final int FIND_ODDS=4;
    /** The cells one scan keeps to choose among. */
    public static final int CANDIDATES=8;
    /** D-W1: a stocked body's patch (and one in the dark) is put back after two game days. */
    public static final long REVERT_AFTER=2*SiteLedger.DAY_TICKS;
    /** The ledger kind and the caps of the rooting: at most this many patches in a chunk and in a level on one game day. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("root",8,64);
    /** Vanilla's light level under which grass does not come back to a churned patch (see {@code ChurnedEarthBlock}). */
    public static final int GRASS_LIGHT=4;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    private final Supplier<BlockState> churned;
    private final java.util.function.Consumer<BlockPos> dug;
    private final Function<BlockPos,ItemStack> finds;
    private BlockPos at,last;
    private BlockState soil,cover;
    private int look,timer,made,walking;
    /** How long it will walk at one patch it cannot reach before it gives up. Without it the brown bear walked at an
     *  unreachable patch for the whole of a ten-minute watch (BehaviourSmoke), and never did anything else. */
    public static final int WALK_LIMIT=200;

    /** @param churned what the turned ground is made of -- churned earth for a bear, the same for a boar's rooting.
     *  @param dug called at each finished dig, so the animal can eat, drop a root, or remember the place. */
    public DigForageGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                         java.util.function.BooleanSupplier hungry,Supplier<BlockState> churned,
                         java.util.function.Consumer<BlockPos> dug) {
        this(mob,busy,speed,hungry,churned,dug,null);
    }
    /** @param finds what a finished dig turns up on the patch, or null / an empty stack for nothing; a null function is the
     *  old behaviour (hanging roots, one dig in {@link #FIND_ODDS}). */
    public DigForageGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                         java.util.function.BooleanSupplier hungry,Supplier<BlockState> churned,
                         java.util.function.Consumer<BlockPos> dug,Function<BlockPos,ItemStack> finds) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.hungry=hungry;this.churned=churned;this.dug=dug;
        this.finds=finds!=null?finds:cell->hangingRoots(mob.getRandom());
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }
    /** The old find: hanging roots, one dig in {@link #FIND_ODDS}; an empty stack otherwise. */
    public static ItemStack hangingRoots(RandomSource random) {
        return random.nextInt(FIND_ODDS)==0?new ItemStack(Items.HANGING_ROOTS):ItemStack.EMPTY;
    }

    @Override public boolean canUse() {
        // D-W1: a stocked animal MAY dig, but every write of it is booked in the SiteLedger and put back (see write()).
        if(mob.level().isClientSide()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!hungry.getAsBoolean()) return false;
        if(!NaturalSite.griefing((ServerLevel)mob.level())) return false; // nothing would be written, so do not walk to it
        return selectPatch();
    }
    private boolean selectPatch() {
        at=find();
        if(at==null) return false;
        soil=mob.level().getBlockState(at);
        cover=mob.level().getBlockState(at.above());
        return true;
    }
    @Override public boolean canContinueToUse() {return at!=null&&made<IN_A_ROW&&walking<WALK_LIMIT;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;made=0;walking=0;busy.setDoing(MobBehaviour.Doing.DIG);}
    @Override public void stop() {
        release();
        at=null;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }
    private void release() {
        if(at!=null) Spots.Claims.of(mob.level()).release(at,LooseSpots.ROOT,mob.getUUID());
    }

    @Override public void tick() {
        if(at==null) return;
        var level=(ServerLevel)mob.level();
        if(!level.isLoaded(at)||!NaturalSite.griefing(level)
                ||!unchanged(soil,cover,level.getBlockState(at),level.getBlockState(at.above()))
                ||(mob.tickCount%20==0||timer==DIG_TICKS-1)
                &&!Spots.Claims.of(level).refresh(at,LooseSpots.ROOT,mob.getUUID(),level.getGameTime())) {
            release();at=null;return;
        }
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY(),at.getZ()+.5);
        if(!mob.blockPosition().closerThan(at,REACH)) {
            if(timer>0) {timer=0;busy.setDoingPhase(0);}
            if(walking++%20==0&&mob.getNavigation().isDone()) Spots.Mover.of(mob).pathTo(at,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.DIG);
        busy.setDoingPhase(timer/(float)DIG_TICKS);
        // The spoil flies the whole time it is digging, not at the end: a hole that appeared would be a block change.
        if(timer%7==0) level.levelEvent(2001,at,Block.getId(level.getBlockState(at)));
        if(++timer<DIG_TICKS) return;
        timer=0;made++;walking=0;
        var was=level.getBlockState(at);
        boolean wrote=false;
        if(diggable(was)&&!was.is(churned.get().getBlock())) {
            wrote=write(level,at,was,churned.get());
            if(wrote) {
                level.playSound(null,at,SoundEvents.ROOTED_DIRT.breakSound().orElseThrow().value(),SoundSource.NEUTRAL,.8F,.8F);
                // MF-V1: the boar's snuffle is laid under the break (wild_boar.md 8).
                if(mob instanceof org.realisticworldgen.fabric.fauna.WildBoar) org.realisticworldgen.fabric.fauna.FaunaVoice.say(mob,"wild_boar","root",1F);
                var found=finds.apply(at);
                if(found!=null&&!found.isEmpty()) Block.popResource(level,at.above(),found);
                dug.accept(at);
                last=at;
            }
        }
        // A refused write (mobGriefing off, a built block near, a cap, a full book) ends the bout: it would be refused again.
        release();
        at=null;
        if(wrote&&made<IN_A_ROW&&hungry.getAsBoolean()) selectPatch();
    }

    // ---------------------------------------------------------------- the write

    static boolean unchanged(BlockState soil,BlockState cover,BlockState now,BlockState above) {
        return soil==now&&cover==above;
    }

    /** What a finished dig does with its cell. */
    public enum Outcome {
        /** Nothing is written. */
        REFUSED,
        /** The block is turned; the ground (or grass) puts it back by itself. */
        WRITE,
        /** The block is turned and booked in the {@link SiteLedger} to be put back after {@link #REVERT_AFTER}. */
        WRITE_AND_BOOK
    }
    /** The pure rule: a {@link NaturalSite} refusal writes nothing; a body that must be ledgered writes only when the book has room. */
    public static Outcome outcome(NaturalSite.Verdict verdict,boolean mustBook,boolean bookFull) {
        if(verdict==null||!verdict.ok()) return Outcome.REFUSED;
        if(!mustBook) return Outcome.WRITE;
        return bookFull?Outcome.REFUSED:Outcome.WRITE_AND_BOOK;
    }
    /** Whether a patch must be booked: a stocked body's always (AB-2b: no LASTING block), and one where grass cannot come back. */
    public static boolean mustBook(boolean stocked,int lightAbove) {return stocked||lightAbove<GRASS_LIGHT;}
    /** Books a patch to be put back after {@link #REVERT_AFTER}; false when the book is full. */
    public static boolean book(SiteLedger ledger,BlockPos pos,BlockState made,BlockState was,long now) {
        return ledger.schedule(pos,made,was,now+REVERT_AFTER,QUOTA.kind());
    }
    private boolean write(ServerLevel level,BlockPos pos,BlockState was,BlockState made) {
        var ledger=SiteLedger.of(level);
        long now=level.getGameTime();
        boolean must=mustBook(LandStock.stocked(mob),level.getMaxLocalRawBrightness(pos.above()));
        boolean full=must&&!ledger.booked(pos)&&ledger.size()>=SiteLedger.MAX_REVERTS;
        var out=outcome(NaturalSite.check(level,pos,QUOTA),must,full);
        return turn(out,ledger,pos,now,was,made,()->level.getBlockState(pos),state->level.setBlock(pos,state,3));
    }

    /** A failed write pays no food, loot or quota. Never roll back over a different block. */
    static boolean turn(Outcome out,SiteLedger ledger,BlockPos pos,long now,BlockState was,BlockState made,
                        Supplier<BlockState> read,Predicate<BlockState> put) {
        if(out==Outcome.REFUSED||read.get()!=was||!put.test(made)||read.get()!=made) return false;
        if(ledger.count(QUOTA.kind(),NaturalSite.chunk(pos),SiteLedger.day(now))
                &&(out!=Outcome.WRITE_AND_BOOK||book(ledger,pos,made,was,now))) return true;
        if(read.get()==made) put.test(was);
        return false;
    }

    /** Ground worth turning over: the soil and the grass of a forest floor. Never a player's farmland, never a path,
     *  never gravel or sand -- a dig that ate a crop field would be a boar's whole other behaviour and R305 gives that
     *  one its own rule. */
    public static boolean diggable(BlockState state) {
        return (state.is(BlockTags.DIRT)||state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.PODZOL)
                ||state.is(Blocks.ROOTED_DIRT)||state.is(Blocks.MOSS_BLOCK))
                &&!state.is(Blocks.FARMLAND)&&!state.is(Blocks.DIRT_PATH)
                // MF-B2: churned earth and rich earth are in #dirt, and a trail that digs its own patches never leaves its spot.
                &&!state.is(WorldgenContent.CHURNED_EARTH)&&!state.is(WorldgenContent.RICH_EARTH);
    }

    /** Whether a cell is ground to root: diggable, with open air or a replaceable plant over it. */
    public static boolean ground(net.minecraft.world.level.BlockGetter level,BlockPos cell) {
        if(!diggable(level.getBlockState(cell))) return false;
        var above=level.getBlockState(cell.above());
        return above.isAir()||above.is(BlockTags.REPLACEABLE);
    }

    /** MF-B2. The pure choosing: up to {@link #CANDIDATES} cells from a scan that starts at a random place, one picked by softmax over the
     *  distance and CLAIMED under {@link LooseSpots#ROOT} (capacity 1). The old finder returned the first hit of a fixed-order scan,
     *  so a sounder converged on one block. Null when no cell is free. */
    public static BlockPos pickCell(Spots.Env env,Predicate<BlockPos> ok,Spots.Claims claims,UUID who,BlockPos from,int range,
                                    RandomSource random,long now) {
        var cells=Spots.scan(env,from,range,2,random,ok,CANDIDATES);
        return LooseSpots.pickClaimed(random,cells,claims,LooseSpots.ROOT,LooseSpots.ROOT_CAPACITY,who,
                c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,now);
    }

    /** Ground to dig, looked for near the LAST dig first so the patches come as a trail through a wood. */
    private BlockPos find() {
        var level=mob.level();
        // The trail only applies when the LAST dig is still within reach: an animal that has wandered off searches fresh
        // ground from where it now stands, rather than at a six-block radius round a hole it left behind.
        boolean onTrail=last!=null&&last.closerThan(mob.blockPosition(),RANGE);
        var from=onTrail?last:mob.blockPosition();
        var got=pickCell(new Spots.LevelEnv(level),cell->ground(level,cell),Spots.Claims.of(level),mob.getUUID(),from,
                onTrail?TRAIL:RANGE,mob.getRandom(),level.getGameTime());
        // Nothing near the trail: let the next look start fresh from wherever the animal has wandered to.
        if(got==null&&last!=null) last=null;
        return got;
    }
}
