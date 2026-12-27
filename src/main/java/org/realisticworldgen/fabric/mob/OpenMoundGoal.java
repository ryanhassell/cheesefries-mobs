package org.realisticworldgen.fabric.mob;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.TermiteLife;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.EnumSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** R318, R366. TEARING A HOLE IN THE FLANK OF A TERMITE MOUND AND LICKING THE TERMITES OUT OF IT.
 *
 *  R318's whole clause: "tears a hole in the flank of a mound and licks out the termites, then moves on. The mounds it
 *  has opened stay opened, and the termites rebuild them over time, so the same field shows fresh damage, old scars
 *  and repairs."
 *
 *  <h2>It works the FLANK, low down, and not the top</h2>
 *  The goal looks for a mound block that has AIR beside it at or near the animal's own height and MORE MOUND behind
 *  it, because that is where a hole gets you into the nursery and the top of a spire does not. An animal that tore the
 *  crest off would leave a field of decapitated mounds, which is both wrong and the kind of thing that reads as a
 *  machine having been through.
 *
 *  <h2>What it leaves is a HOLE and a SCAR, not a missing block</h2>
 *  The wall block comes out and the block behind it is marked as a scar, which is the block that rebuilds itself over
 *  the following days. So the damage has an AGE a player can read, and a field shows every stage of it at once. That
 *  is why the scar exists as a block at all -- see {@code TermiteScarBlock}.
 *
 *  <h2>It goes back to an old hole by preference</h2>
 *  A scar at {@code REPAIR} 2 or more is reopened before fresh wall, because a half-healed scar is softer than cured wall and
 *  a real animal goes back to a mound it knows. That is what makes one mound in a field carry several generations of
 *  damage while its neighbour is untouched, which is what the requirement's "fresh damage, old scars and repairs" actually
 *  looks like on the ground. A scar under 2 is still being repaired and its mound is passed over.
 *
 *  <h2>TM-3: it finds a mound of a colony, works it as its {@link Style} says, and leaves it worked</h2>
 *  {@link MoundFinder} picks the mound (a colony first, then one mound of it, claimed at capacity 1); the goal walks there in
 *  legs of at most {@link MoundFinder#LEG} blocks and runs {@link #find} only about that mound. A mound with a scar under
 *  {@code REPAIR} 2 is WORKED and passed over, so the holes in a colony stay at most {@code HOLES} x its mounds however many
 *  bodies come. A REAL hole (air) is torn only where {@link TermiteLife#inside} is already true of the cell, which TM-2b
 *  proved closes again; everywhere else, and for a {@link Style} that is not deep, the wall block becomes a scar at
 *  {@code REPAIR} 0 and no air is made.
 *
 *  <h2>A stocked body may open a mound (AB-2b exemption, D1)</h2>
 *  AB-2b's rule is "no lasting world change". A stocked animal here may tear: the hole closes by design
 *  ({@code TermiteLifeTests}, and {@code MoundFinderTests}' steady state) and the worked rule bounds how many are open, so
 *  what it leaves is a scar that heals, like a field the colony is rebuilding. A stocked animal taking a live worker (TM-M2)
 *  is a small persistent change that heals by refill. {@code DigBurrowGoal} stays guarded: a burrow stays. The exemption is
 *  listed in {@code LandStockGuardTests}.
 *
 *  Cheap: a look at most every {@link #LOOK_EVERY} ticks and only when the animal is hungry (cached colonies, at most one
 *  cold cell and one cold tile, at most three mounds read), then a counter and a block write or two. */
public final class OpenMoundGoal extends Goal {
    /** How often it may look for a mound, how far the shell fallback looks, and how close it works. */
    public static final int LOOK_EVERY=120,RANGE=16,REACH=2;
    /** How long tearing the wall open takes, and how long it feeds once it is through. A breach is WORK -- a player
     *  coming over the rise sees an animal with its claws in a mound, not a block changing. */
    public static final int TEAR_TICKS=80,FEED_TICKS=110;
    /** How many holes it opens before it moves on, which is R318's "then moves on". */
    public static final int HOLES=2;
    /** How far up a mound the flank is worth working, in blocks over the ground the mound stands on. */
    public static final int FLANK_HIGH=3;
    /** The scar stage from which a scar is reopened; under it the mound is worked and left alone. */
    public static final int REOPEN_FROM=MoundFinder.REOPEN_FROM;
    /** Radius of the wall search about a mound once the body is at it, and the walk's give-up in ticks. */
    public static final int AT_MOUND=4,WALK_GIVE_UP=1800;
    /** How many times a look that found nothing is repeated with nothing avoided ({@link #lookFrom}). */
    public static final int RELOOKS=12;

    /** How one kind of body works a mound: ticks to tear and to feed, holes a bout, how many of them it takes in one colony
     *  before it moves on ({@code stay}), whether a REAL hole (air) may be torn at a cell where {@link TermiteLife#inside}
     *  holds, and whether the comb is eaten. {@code PANGOLIN} is today's work (it leaves a colony after its first hole);
     *  {@code SIP} is the giant anteater's (TM-B1, design 4.4): short, one scar a go, three sips in a colony and it moves
     *  on, no air, no comb. */
    public record Style(int tear,int feed,int holes,int stay,boolean deep,boolean takesComb) {
        public static final Style PANGOLIN=new Style(TEAR_TICKS,FEED_TICKS,HOLES,1,true,true);
        public static final Style SIP=new Style(40,60,3,3,false,false);
    }
    /** Called when it has fed. {@code drops} is true when something was really taken (a real hole), so the animal may leave
     *  some of it on the ground; a shallow sip takes nothing and drops nothing. */
    public interface Fed {void fed(BlockPos at,boolean drops);}
    /** TM-M2: called once on every tear (a real hole or a shallow scar), with the torn cell, so the termites of a nest near it can
     *  come out. The goal still names no block and no termite class: whoever wires it decides what a tear means. */
    public interface Tear {void torn(ServerLevel level,BlockPos at);}

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    /** What a mound's wall, its nursery and its healing scar are, so this goal names no block of its own. */
    private final Predicate<BlockState> wall,comb,scar;
    /** The scar's stage, 0 (last night) to 3 (about to be wall again). */
    private final ToIntFunction<BlockState> repairOf;
    /** What the wall becomes when it is torn: the scar that rebuilds. */
    private final java.util.function.Supplier<BlockState> scarred;
    private final Style style;
    private final Fed fed;
    private final Tear tearConsumer;
    private BlockPos at;
    private int timer,opened,walking,leg;
    private final MoundSearchClock search=new MoundSearchClock();
    private boolean through,real;
    /** The mound it is walking to, the colony it fed at last (the leave rule) and the one mound it found nothing in. */
    private MoundFinder.Pick plan;
    private ColonyWalk approach;

    /** Optional lower-priority walk for anteaters on the edge of a colony. */
    public Goal approachColony() {
        if(approach==null)approach=new ColonyWalk(mob,hungry,speed);
        return approach;
    }
    private long avoid,skip;
    private BlockPos claimed;
    private int approachTicks;
    private BlockPos reachedWall;

    // A wide adult may reach the near wall while its assigned stand point
    // is still on the opposite side. Look for a flank it can work from here.
    private BlockPos withinReach() {
        if(approach==null||plan==null)return null;
        var mound=plan.mound();
        if(Math.hypot(mob.getX()-mound.x(),mob.getZ()-mound.z())>mound.reach()+REACH+2)return null;
        var level=mob.level();
        var eye=mob.getEyePosition();
        // clip() traverses the intervening cells even on a diagonal across a chunk corner.
        var feet=mob.blockPosition();
        if(!level.hasChunksAt(feet.offset(-2,0,-2),feet.offset(2,0,2)))return null;
        var grid=survey((ServerLevel)level);
        BlockPos best=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(var cell:BlockPos.betweenClosed(mob.blockPosition().offset(-2,-1,-2),mob.blockPosition().offset(2,1,2))) {
            if(Math.hypot(cell.getX()+.5-mound.x(),cell.getZ()+.5-mound.z())>mound.reach()+1.5)continue;
            var state=level.getBlockState(cell);
            if(!wall.test(state)&&!(scar.test(state)&&reopen(repairOf,state)))continue;
            if(!airBeside(grid,cell.getX(),cell.getY(),cell.getZ()))continue;
            var center=net.minecraft.world.phys.Vec3.atCenterOf(cell);
            if(eye.distanceToSqr(center)>=nearest)continue;
            var hit=level.clip(new net.minecraft.world.level.ClipContext(eye,center,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,mob));
            if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK
                    ||!cell.equals(hit.getBlockPos())||eye.distanceToSqr(hit.getLocation())>REACH*REACH)continue;
            // A collider ray ignores vines and fluids. Don't let one blocked
            // face displace a slightly farther flank that can actually be used.
            if(!clearSipLine(eye,cell,level::getBlockState))continue;
            best=cell.immutable();
            nearest=eye.distanceToSqr(center);
        }
        return best;
    }
    private final net.minecraft.util.RandomSource legs=net.minecraft.util.RandomSource.create();

    public OpenMoundGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,java.util.function.BooleanSupplier hungry,
            Predicate<BlockState> wall,Predicate<BlockState> comb,Predicate<BlockState> scar,ToIntFunction<BlockState> repairOf,
            java.util.function.Supplier<BlockState> scarred,Style style,Fed fed) {
        this(mob,busy,speed,hungry,wall,comb,scar,repairOf,scarred,style,fed,null);
    }
    /** As above, with a consumer called on each tear (TM-M2); null is none. */
    public OpenMoundGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,java.util.function.BooleanSupplier hungry,
            Predicate<BlockState> wall,Predicate<BlockState> comb,Predicate<BlockState> scar,ToIntFunction<BlockState> repairOf,
            java.util.function.Supplier<BlockState> scarred,Style style,Fed fed,Tear tearConsumer) {
        this.tearConsumer=tearConsumer;
        this.mob=mob;this.busy=busy;this.speed=speed;this.hungry=hungry;
        this.wall=wall;this.comb=comb;this.scar=scar;this.repairOf=repairOf;this.scarred=scarred;this.style=style;this.fed=fed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // AB-2b EXEMPT, not guarded (D1; see the class comment and LandStockGuardTests).
    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(!search.due(mob.tickCount)||!hungry.getAsBoolean()) return false;
        search.started(mob.tickCount);
        return choose(true);
    }
    @Override public boolean canContinueToUse() {return (at!=null||plan!=null)&&opened<style.holes();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;opened=0;through=false;walking=0;leg=0;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);}
    @Override public void stop() {
        if(plan!=null&&opened>0) avoid=plan.colony().id();
        release();
        at=null;plan=null;through=false;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    /** Picks the next target: a mound of a colony (then the walk finds the wall), or on a level with no planet the nearest
     *  wall in the shell of today. Returns whether it has one. */
    private boolean choose(boolean fresh) {
        var level=(ServerLevel)mob.level();
        release();
        plan=null;at=null;approachTicks=0;reachedWall=null;
        var planet=MobSpawns.planet(level);
        if(planet==null) {at=find(mob.blockPosition(),RANGE,null);return at!=null;}
        var source=MoundFinder.of(TermiteMounds.of(planet));
        var result=lookFrom(source,reader(level),mob.getRandom(),mob.getX(),mob.getZ(),
                avoid,skip,Spots.Claims.of(level),mob.getUUID(),level.getGameTime());
        // A tile still cold: look again soon, the next look draws the next one.
        if(result.pending()&&result.pick()==null&&fresh) search.pending();
        if(fresh&&approach!=null) {
            // Do not wait indefinitely on cold tiles when the first known mound
            // is outside the loaded world. Feeding still preempts the walk.
            approach.offer(result.pick()==null
                    ?DryApproach.choose(level,source,mob.getX(),mob.getZ(),avoid,skip,this::hasWall):null);
        }
        if(result.pick()==null) return false;
        plan=result.pick();walking=0;leg=0;
        var m=plan.mound();
        claimed=new BlockPos((int)Math.floor(m.x()),m.base(),(int)Math.floor(m.z()));
        return true;
    }
    /** {@link MoundFinder#look} with the leave rule made safe (TM-B1): the colony a body fed at last is avoided, but when the avoided
     *  colony is not the only one near and the others have no mound within reach of the body, the look finds nothing and the body
     *  would never feed again until it strayed. So when the look found nothing, drew nothing cold and was not pending, it looks
     *  again with nothing avoided, up to {@link #RELOOKS} times (the colony is drawn by softmax on distance, so a retry may pick the
     *  colony it left, which is better than none). A retry is made only while the looks before it drew nothing, so the
     *  one-cold-draw budget of a look holds. */
    public static MoundFinder.Result lookFrom(MoundFinder.Source source,MoundFinder.Reader reader,net.minecraft.util.RandomSource random,
            double x,double z,long avoid,long skip,Spots.Claims claims,java.util.UUID who,long now) {
        var result=MoundFinder.look(source,reader,random,x,z,avoid,skip,claims,who,now);
        for(int again=0;again<RELOOKS&&result.pick()==null&&avoid!=0&&!result.pending()&&result.coldCells()==0&&result.coldTiles()==0;again++)
            result=MoundFinder.look(source,reader,random,x,z,0,skip,claims,who,now);
        return result;
    }
    private void release() {
        if(claimed!=null&&mob.level() instanceof ServerLevel level) Spots.Claims.of(level).release(claimed,LooseSpots.MOUND,mob.getUUID());
        claimed=null;
    }
    /** Gives the mound up: this body found nothing in it (mined, or all water), so it is not picked again. */
    private void dropPlan() {
        if(plan!=null) skip=plan.mound().seed();
        release();plan=null;at=null;
    }

    // The route planner must see a wall that the animal can actually open.
    // Many short mounds are surrounded by soil on all four sides.
    private boolean hasWall(TermiteMounds.Mound m) {
        var p=BlockPos.containing(m.x(),m.base(),m.z());
        var level=(ServerLevel)mob.level();
        int radius=Math.min(AT_MOUND,(int)Math.ceil(m.reach())+1)+1;
        // Include the air check just outside the search box. A distant colony
        // may still be approached before its terrain is available to inspect.
        if(!level.hasChunkAt(p.offset(-radius,0,-radius))||!level.hasChunkAt(p.offset(radius,0,radius))
                ||!level.hasChunkAt(p.offset(-radius,0,radius))||!level.hasChunkAt(p.offset(radius,0,-radius)))return true;
        return exposedWall(survey(level),m,wall,scar,repairOf);
    }

    static boolean exposedWall(TermiteLife.Grid grid,TermiteMounds.Mound m,Predicate<BlockState> wall,
                               Predicate<BlockState> scar,ToIntFunction<BlockState> repair) {
        var p=BlockPos.containing(m.x(),m.base(),m.z());
        int radius=Math.min(AT_MOUND,(int)Math.ceil(m.reach())+1);
        for(var cell:BlockPos.betweenClosed(p.offset(-radius,-1,-radius),p.offset(radius,FLANK_HIGH+1,radius))) {
            int x=cell.getX(),y=cell.getY(),z=cell.getZ();
            var state=grid.get(x,y,z);
            if(!wall.test(state)&&!(scar.test(state)&&reopen(repair,state))) continue;
            if(Math.hypot(x+.5-m.x(),z+.5-m.z())<=m.reach()+1.5&&airBeside(grid,x,y,z))return true;
        }
        return false;
    }

    /** What a mound looks like now, read from its flank in loaded chunks: {@link #leastRepair}. */
    private MoundFinder.Reader reader(ServerLevel level) {
        var grid=org.realisticworldgen.fabric.TermiteScarBlock.grid(level);
        return m->{
            int r=(int)Math.ceil(m.reach())+(approach==null?1:2);
            int x0=(int)Math.floor(m.x())-r,x1=(int)Math.floor(m.x())+r,z0=(int)Math.floor(m.z())-r,z1=(int)Math.floor(m.z())+r;
            if(!level.hasChunkAt(new BlockPos(x0,m.base(),z0))||!level.hasChunkAt(new BlockPos(x1,m.base(),z0))
                    ||!level.hasChunkAt(new BlockPos(x0,m.base(),z1))||!level.hasChunkAt(new BlockPos(x1,m.base(),z1)))
                return MoundFinder.State.UNLOADED;
            if(approach!=null) {
                if(!DryApproach.clear(level,mob.getX(),mob.getZ(),m.x(),m.z()))return MoundFinder.State.UNLOADED;
                if(!hasWall(m))return MoundFinder.State.WORKED;
            }
            return MoundFinder.classify(leastRepair(grid,m,scar,repairOf));
        };
    }
    /** The least repair stage among the scars on a mound's flank, {@code -1} for none. An OPEN HOLE counts as stage 0: a tear whose
     *  neighbours were not wall leaves air and no scar, and the mound is still being worked. Over any grid. */
    public static int leastRepair(TermiteLife.Grid g,TermiteMounds.Mound m,Predicate<BlockState> scar,ToIntFunction<BlockState> repairOf) {
        int r=(int)Math.ceil(m.reach())+1,least=-1;
        int x0=(int)Math.floor(m.x())-r,x1=(int)Math.floor(m.x())+r,z0=(int)Math.floor(m.z())-r,z1=(int)Math.floor(m.z())+r;
        for(int y=m.base();y<=m.base()+FLANK_HIGH+1;y++) for(int z=z0;z<=z1;z++) for(int x=x0;x<=x1;x++) {
            var state=g.get(x,y,z);
            int stage;
            if(scar.test(state)) stage=repairOf.applyAsInt(state);
            else if(state.isAir()&&TermiteLife.inside(g,x,y,z)) stage=0;
            else continue;
            least=least<0?stage:Math.min(least,stage);
            if(least==0) return 0;
        }
        return least;
    }

    @Override public void tick() {
        var level=(ServerLevel)mob.level();
        if(at==null) {
            if(plan==null) return;
            walk(level);
            return;
        }
        if(approach!=null&&!level.hasChunkAt(at)) {
            // Losing sight of the chunk does not mean this mound has been worked.
            stop();
            return;
        }
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY()+.5,at.getZ()+.5);
        if(!mob.blockPosition().closerThan(at,REACH)&&!(at.equals(reachedWall)
                &&new net.minecraft.world.phys.AABB(at).distanceToSqr(mob.getEyePosition())<=REACH*REACH)) {
            if(approach!=null) {
                // Count the final approach even on a flat level or if pushed away mid-sip.
                // A temporary obstruction does not make the mound permanently unusable.
                if(++approachTicks>200 || (claimed!=null&&approachTicks%40==0
                        &&!Spots.Claims.of(level).refresh(claimed,LooseSpots.MOUND,mob.getUUID(),level.getGameTime()))) {
                    search.started(mob.tickCount);
                    stop();
                    return;
                }
                busy.setDoing(MobBehaviour.Doing.IDLE);
                busy.setDoingPhase(0);
                // Finish an interrupted sip only at its original scar.
                if(plan!=null&&!through&&approachTicks%5==1) {
                    var closer=withinReach();
                    if(closer!=null) {at=reachedWall=closer;return;}
                }
            }
            if(mob.getNavigation().isDone()) Spots.Mover.of(mob).pathTo(at,speed);
            return;
        }
        if(approach!=null) {
            // A clear far face can attract us, but never work through a blocked near face.
            var target=level.getBlockState(at);
            if(!(wall.test(target)||scar.test(target))||!clearSipLine(mob.getEyePosition(),at,
                    pos->level.hasChunkAt(pos)?level.getBlockState(pos):null)) {
                stop();
                return;
            }
        }
        mob.getNavigation().stop();
        if(timer%40==0&&claimed!=null) Spots.Claims.of(level).refresh(claimed,LooseSpots.MOUND,mob.getUUID(),level.getGameTime());
        int length=through?style.feed():style.tear();
        busy.setDoing(through?MobBehaviour.Doing.RAID:MobBehaviour.Doing.DIG);
        busy.setDoingPhase(timer/(float)length);
        // The spoil flies the whole time it is working, not at the end: a hole that appeared would be a block change.
        if(!through&&timer%6==0) level.levelEvent(2001,at,Block.getId(level.getBlockState(at)));
        if(++timer<length) return;
        timer=0;
        var grid=org.realisticworldgen.fabric.TermiteScarBlock.grid(level);
        if(!through) {
            var was=level.getBlockState(at);
            if(!wall.test(was)&&!scar.test(was)) {if(plan!=null) skip=plan.mound().seed();retarget();return;}
            real=wantsReal(grid,at.getX(),at.getY(),at.getZ(),style);
            // Never a hole that water beside it or over it would run into (RunningWater).
            if(real&&org.realisticworldgen.fabric.RunningWater.releases(level,at)) {if(plan!=null) skip=plan.mound().seed();retarget();return;}
            tear(grid,at.getX(),at.getY(),at.getZ(),real,wall,scarred.get());
            afterTear(level,at);
            var sound=real?SoundEvents.PACKED_MUD.breakSound():SoundEvents.PACKED_MUD.placeSound();
            level.playSound(null,at,sound.orElseThrow().value(),SoundSource.NEUTRAL,.9F,.75F);
            through=true;
            return;
        }
        // THROUGH: a real hole opens the nursery and the animal feeds on the comb, which is what leaves a mound visibly
        // gutted at the bottom rather than merely dented. A shallow sip takes none.
        BlockPos took=null;
        if(real&&style.takesComb()) {
            var nursery=nursery(level,at);
            if(nursery!=null&&org.realisticworldgen.fabric.RunningWater.releases(level,nursery)) nursery=null;
            if(nursery!=null) {
                level.removeBlock(nursery,false);
                level.setBlock(nursery,Blocks.AIR.defaultBlockState(),3);
                took=nursery;
            }
        }
        fed.fed(took!=null?took:at,real);
        level.playSound(null,at,SoundEvents.NETHER_WART_BREAK.value(),SoundSource.NEUTRAL,.7F,1.1F);
        opened++;through=false;
        retarget();
    }

    /** The leave rule, pure: whether a body that has opened {@code opened} holes in a colony leaves it (a pangolin after one, an
     *  anteater after three sips). */
    public static boolean leavesColony(Style style,int opened) {return opened>=style.stay();}

    /** After a hole, or when the wall is gone: the next one is a different mound (this one is worked now), or the bout is over. */
    private void retarget() {
        if(opened>=style.holes()) {
            // A bout that stays its whole length in one colony (an anteater's three sips) ends by leaving it.
            if(plan!=null&&style.stay()>=style.holes()) avoid=plan.colony().id();
            at=null;plan=null;return;
        }
        // The leave rule: a colony is left once the style's stay is spent (a pangolin after one hole).
        if(plan!=null&&leavesColony(style,opened)) avoid=plan.colony().id();
        if(!choose(false)) {opened=style.holes();at=null;plan=null;}
    }

    /** Walks to the stand point of the planned mound in legs of at most {@link MoundFinder#LEG} blocks, each a little off the
     *  straight line, and within {@link MoundFinder#NEAR} runs the wall search about that mound. */
    private void walk(ServerLevel level) {
        double sx=plan.standX(),sz=plan.standZ();
        mob.getLookControl().setLookAt(sx,mob.getEyeY(),sz);
        double dx=sx-mob.getX(),dz=sz-mob.getZ(),d=Math.hypot(dx,dz);
        if(++walking>WALK_GIVE_UP) {dropPlan();return;}
        if(walking%40==0&&claimed!=null) Spots.Claims.of(level).refresh(claimed,LooseSpots.MOUND,mob.getUUID(),level.getGameTime());
        if(approach!=null&&d<=MoundFinder.LEG&&walking%5==1) {
            at=reachedWall=withinReach();
            if(at!=null)return;
        }
        if(d<=MoundFinder.NEAR) {
            at=find(BlockPos.containing(sx,mob.getY(),sz),AT_MOUND,plan.mound());
            if(at==null) dropPlan();
            return;
        }
        if(!mob.getNavigation().isDone()&&leg++<80) return;
        leg=0;
        double[] next=MoundFinder.leg(mob.getX(),mob.getZ(),sx,sz,legs);
        double lx=next[0],lz=next[1];
        var spot=BlockPos.containing(lx,mob.getY(),lz);
        if(!level.hasChunkAt(spot)) {dropPlan();return;}
        int y=Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,spot.getX(),spot.getZ());
        Spots.Mover.of(mob).pathTo(Math.abs(y-mob.getY())<=6?spot.atY(y):spot,speed);
    }

    /** Whether a tear at this cell is a REAL hole: the style allows it and {@link TermiteLife#inside} is already true of the cell
     *  (D1). Anywhere else the tear is shallow. */
    public static boolean wantsReal(TermiteLife.Grid g,int x,int y,int z,Style style) {
        return style.deep()&&TermiteLife.inside(g,x,y,z);
    }

    /** The block changes of one tear over any grid, the same in the game and in a test. A REAL hole takes the wall block out and
     *  makes every wall block round it a fresh scar; a shallow one turns the block itself into a scar at {@code REPAIR} 0 and
     *  leaves no air. */
    public static void tear(TermiteLife.Grid g,int x,int y,int z,boolean real,Predicate<BlockState> wall,BlockState scarred) {
        if(!real) {g.set(x,y,z,scarred,3);return;}
        g.set(x,y,z,Blocks.AIR.defaultBlockState(),3);
        for(var side:Direction.values()) {
            int bx=x+side.getStepX(),by=y+side.getStepY(),bz=z+side.getStepZ();
            if(wall.test(g.get(bx,by,bz))) g.set(bx,by,bz,scarred,3);
        }
    }

    /** A block of nursery within reach of an opened hole. */
    private BlockPos nursery(ServerLevel level,BlockPos hole) {
        return nurseryIn(org.realisticworldgen.fabric.TermiteScarBlock.grid(level),hole,comb);
    }
    /** The nursery search over any grid: the first block {@code comb} accepts within 2 of the hole (1 up or down). The nest is never
     *  one, since a nest is not in {@code comb}. */
    public static BlockPos nurseryIn(TermiteLife.Grid g,BlockPos hole,Predicate<BlockState> comb) {
        for(int dy=-1;dy<=1;dy++) for(int dz=-2;dz<=2;dz++) for(int dx=-2;dx<=2;dx++) {
            int x=hole.getX()+dx,y=hole.getY()+dy,z=hole.getZ()+dz;
            if(comb.test(g.get(x,y,z))) return new BlockPos(x,y,z);
        }
        return null;
    }

    private BlockPos find(BlockPos from,int radius,TermiteMounds.Mound mound) {
        var level=(ServerLevel)mob.level();
        var grid=approach==null?org.realisticworldgen.fabric.TermiteScarBlock.grid(level):survey(level);
        return findIn(grid,from,radius,mound,wall,comb,scar,repairOf);
    }

    private static boolean apronGrass(BlockState state) {
        return state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_DRY_GRASS);
    }

    // Called only in reach. Follow the short line through actual cells, including
    // non-colliding hazards. A missing chunk is opaque even at a diagonal seam.
    static boolean clearSipLine(Vec3 eye,BlockPos target,Function<BlockPos,BlockState> read) {
        return BlockGetter.traverseBlocks(eye,Vec3.atCenterOf(target),target,(end,pos)->{
            if(end.equals(pos))return Boolean.TRUE;
            var state=read.apply(pos);
            if(state==null||!(state.isAir()||apronGrass(state)))return Boolean.FALSE;
            return null;
        },end->Boolean.FALSE);
    }

    // Only the anteater's inspection sees through the two grasses planted on the apron.
    // Keep real block states for repair, enclosure, collision rays, and the tear itself.
    private static TermiteLife.Grid survey(ServerLevel level) {
        return survey(org.realisticworldgen.fabric.TermiteScarBlock.grid(level),level::hasChunk);
    }

    interface Loaded {boolean at(int chunkX,int chunkZ);}

    static TermiteLife.Grid survey(TermiteLife.Grid blocks,Loaded loaded) {
        return new TermiteLife.Grid() {
            // One synchronous search spans at most 35 columns (RANGE plus the flank),
            // hence at most four chunks per axis. Never retain a load result between looks.
            int checked,present;
            @Override public BlockState get(int x,int y,int z) {
                int cx=x>>4,cz=z>>4,bit=1<<((cx&3)+4*(cz&3));
                if((checked&bit)==0) {
                    checked|=bit;
                    if(loaded.at(cx,cz))present|=bit;
                }
                if((present&bit)==0)return Blocks.BARRIER.defaultBlockState();
                var state=blocks.get(x,y,z);
                return apronGrass(state)?Blocks.AIR.defaultBlockState():state;
            }
            @Override public void set(int x,int y,int z,BlockState state,int flags) {
                throw new UnsupportedOperationException("Read-only mound survey");
            }
        };
    }
    /** A flank worth opening: mound wall with air outside it and more mound behind it, within {@code radius} of {@code from}
     *  and, when a mound is given, on that mound's own body. A scar is only worth reopening from stage
     *  {@link #REOPEN_FROM}; one under it belongs to a mound that is still being repaired and is passed over. A reopenable scar is
     *  preferred over fresh wall in the same shell, because it is softer and a real animal goes back to the hole it made.
     *  Over any grid, so a test runs the search the game runs. */
    public static BlockPos findIn(TermiteLife.Grid g,BlockPos from,int radius,TermiteMounds.Mound mound,Predicate<BlockState> wall,
                                  Predicate<BlockState> comb,Predicate<BlockState> scar,ToIntFunction<BlockState> repairOf) {
        BlockPos fresh=null,exposed=null;
        for(int r=0;r<=radius;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=0;dy<=FLANK_HIGH;dy++) {
                    int x=from.getX()+dx,y=from.getY()+dy,z=from.getZ()+dz;
                    if(mound!=null&&Math.hypot(x+.5-mound.x(),z+.5-mound.z())>mound.reach()+1.5) continue;
                    var state=g.get(x,y,z);
                    boolean old=scar.test(state);
                    if(old&&!reopen(repairOf,state)) continue;
                    if(!old&&!wall.test(state)) continue;
                    if(!flank(g,x,y,z,wall,comb,scar)) {
                        // A low mound is a shell one block thick and has no flank in this sense. Its wall is still a wall: only if no flank
                        // is found at all, a wall block with air beside it is worked, and it takes a shallow scar (no cell of it is inside).
                        if(exposed==null&&!old&&airBeside(g,x,y,z)) exposed=new BlockPos(x,y,z);
                        continue;
                    }
                    if(old) return new BlockPos(x,y,z);
                    if(fresh==null) fresh=new BlockPos(x,y,z);
                }
            }
            // An old scar anywhere in this shell beats fresh wall in the same one, but fresh wall close by beats a
            // scar twice as far: the shells are walked outward and the first shell with anything in it decides.
            if(fresh!=null) return fresh;
        }
        return exposed;
    }
    private static boolean airBeside(TermiteLife.Grid g,int x,int y,int z) {
        for(var side:Direction.Plane.HORIZONTAL) if(g.get(x+side.getStepX(),y,z+side.getStepZ()).isAir()) return true;
        return false;
    }
    /** Whether a block is on the OUTSIDE of a mound with body behind it: open air on one side and mound on the
     *  opposite side. The top of a spire has air above and mound below and is refused by the same test. */
    private static boolean flank(TermiteLife.Grid g,int x,int y,int z,Predicate<BlockState> wall,Predicate<BlockState> comb,Predicate<BlockState> scar) {
        for(var side:Direction.Plane.HORIZONTAL) {
            if(!g.get(x+side.getStepX(),y,z+side.getStepZ()).isAir()) continue;
            var behind=g.get(x-side.getStepX(),y,z-side.getStepZ());
            if(wall.test(behind)||comb.test(behind)||scar.test(behind)) return true;
        }
        return false;
    }
    /** Calls the tear consumer, if there is one (TM-M2). Called once on each tear, real or shallow. */
    public void afterTear(ServerLevel level,BlockPos torn) {
        if(tearConsumer!=null) tearConsumer.torn(level,torn);
    }
    public boolean hasTearConsumer() {return tearConsumer!=null;}
    /** Whether the animal is currently through a wall and feeding, which a model reads to open the mouth. */
    public boolean feeding() {return through;}
    /** Whether a scar is old enough to be reopened: stage {@link #REOPEN_FROM} or more. Younger ones are still being repaired. */
    public static boolean reopen(ToIntFunction<BlockState> repairOf,BlockState state) {return repairOf.applyAsInt(state)>=REOPEN_FROM;}
}
