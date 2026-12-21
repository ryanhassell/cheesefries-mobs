package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.SalmonRun;
import org.realisticworldgen.fabric.fauna.FoodWeb;

import java.util.EnumSet;

/** R304, R310, R366. STANDING IN THE SHALLOWS AT A RAPID OR THE FOOT OF A FALL AND TAKING A FISH WITH A SWIPE.
 *
 *  Shared, because it is the shape of several animals: R304's bear, and everything else that works a river's shallows
 *  for a fish that has to come past it. The goal owns the shape -- find a station where fast water shallows out, stand
 *  in it, WAIT, and strike at what comes within reach -- and the animal owns the pose and what it does with the fish.
 *
 *  <h2>The station, and why it is not "the nearest water"</h2>
 *  R304 is specific: "stands in the shallows AT A RAPID OR THE FOOT OF A WATERFALL". That is not a decoration, it is
 *  the whole reason the behaviour works -- fish are concentrated where the water is fast and shallow and they cannot
 *  get past, which is exactly where {@link org.realisticworldgen.fabric.mob.SalmonRunGoal} stacks them up. So the goal
 *  looks for a block that is BOTH standable shallow water AND has falling or fast water beside it, and refuses a quiet
 *  pond. A bear at a still lake would be a bear fishing in the wrong place, and a player would see that it was wrong.
 *
 *  <h2>The wait</h2>
 *  Most of this behaviour is standing still, as most of a heron is ({@link org.realisticworldgen.fabric.Heron}). That
 *  is the behaviour, not dead air, and it is also what makes it cost nothing: the fish query runs once every
 *  {@link #LOOK_EVERY} ticks over {@link #REACH} blocks, and everything else is a counter. */
public final class FishTheShallowsGoal extends Goal {
    /** How often it may look for a station, and how far it will go to one. */
    public static final int STATION_EVERY=160,STATION_RANGE=20;
    /** How often it looks for a fish within reach while it is standing there. */
    public static final int LOOK_EVERY=10;
    /** How far a swipe reaches, in blocks. An arm's length: it does not chase. */
    public static final double REACH=2.4;
    /** How long a swipe takes, and how long it stands at the station with nothing happening before it gives up. */
    public static final int SWIPE_TICKS=14,PATIENCE=900;
    /** How deep the water it will stand in. Shallows: it stands, it does not swim. */
    public static final int WADEABLE=2;
    /** How many blocks round a candidate are checked for fast water. */
    public static final int FAST_LOOK=3,ANCHOR_FAST_LOOK=5;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    private final java.util.function.Consumer<AbstractFish> took;
    /** R397. What it turned over when there was no fish coming past, or null where the animal does not eat eggs. */
    private final java.util.function.Consumer<BlockPos> robbed;
    private BlockPos station;
    private AbstractFish prey;
    private int look,station_look,swipe;
    /** The counters that decide whether the goal goes on: waited, walked and chewed ticks. Pure, so it is unit tested. */
    private final Progress progress=new Progress();
    /** The fish's stack while it is in the jaws. The catch is not eaten on the strike: the paw lands, the bear lifts it,
     *  and the salmon is in its jaws for {@link Meat#EAT_TICKS} while it chews. */
    private ItemStack held=ItemStack.EMPTY;
    private ItemStack displayed=ItemStack.EMPTY;
    /** Stations it gave up on (never reached, or waited at for the whole patience and nothing came), and until when. */
    private final Memory badStations=new Memory();
    /** True once this run has taken a fish or turned a nest over: a station that fed it is not an empty one. */
    private boolean fed;
    public static final int BAD_FOR=6000;

    /** The few stations an animal has given up on and the game time each is forgiven. Pure, so it is unit tested. */
    public static final class Memory {
        /** Capped: the oldest entry is recycled first, so a long-lived bear never grows the list. */
        public static final int SLOTS=16;
        private final BlockPos[] at=new BlockPos[SLOTS];
        private final long[] until=new long[SLOTS];
        private int next;
        public void remember(BlockPos pos,long forgivenAt) {at[next]=pos;until[next]=forgivenAt;next=(next+1)%SLOTS;}
        /** True when {@code pos} is within {@link #CLUSTER} of a station remembered and not yet forgiven at {@code now}. */
        public boolean blocks(BlockPos pos,long now) {
            for(int i=0;i<SLOTS;i++) if(at[i]!=null&&now<until[i]&&near(at[i],pos,CLUSTER)) return true;
            return false;
        }
    }
    /** A run at a station is EMPTY when it waited out the whole patience and nothing was taken. The old rule remembered only
     *  a walk that never arrived, so a bear that stood 900 ticks at a fishless rapid chose the same rapid again. */
    public static boolean shouldRemember(int walking,int waited,boolean fed) {
        return walking>=WALK_LIMIT||(waited>=PATIENCE&&!fed);
    }
    /** How far a swipe reaches: an arm's length from the water it stands in, further from a dry lip it leans out from. */
    public static final double LIP_REACH=4.0;
    public static double reach(boolean wading) {return wading?REACH:LIP_REACH;}
    /** Fewest fish that make a school: with this many in sight, a rapid with no fish at it is not a station. */
    public static final int MIN_SCHOOL=3;
    /** Whether the search may fall back to any rapid in range: only when no school is in sight. */
    public static boolean fallbackAllowed(int schoolSize) {return schoolSize<MIN_SCHOOL;}
    /** How many points are within {@code radius} of the best-surrounded one (0 for none). */
    public static int densestCount(java.util.List<net.minecraft.world.phys.Vec3> points,double radius) {
        int i=densest(points,radius);
        if(i<0) return 0;
        int n=0;
        for(var o:points) if(o.distanceToSqr(points.get(i))<=radius*radius) n++;
        return n;
    }
    /** How close counts as being at the station: the bear's block, not its centre, so a path that ends a block short is fine. */
    public static final double ARRIVE=2.0;
    /** How many fish this goal's animal has landed since it spawned, for a test and a report (not saved). */
    private int landed;
    public int landed() {return landed;}
    /** How long it will walk at a station it cannot reach before it gives the station up: a station across a gap a big
     *  animal cannot path through was walked at for ever, which is the fault that left a bear doing one thing all day. */
    public static final int WALK_LIMIT=300;

    /** The goal's three counters and the rules over them, with no world in them. The chew runs down on EVERY tick that
     *  holds a fish, wherever the animal is: a bear pushed off its station mid-chew used to take the walking branch, where
     *  the chew never fell, and then ignored patience, the walk limit and hunger for ever. */
    public static final class Progress {
        public enum Step {WALK,CHEW,CHEW_DONE,WAIT}
        public int waited,walking,chew;
        public void reset() {waited=0;walking=0;chew=0;}
        public void startChew(int ticks) {chew=ticks;}
        public void endChew() {chew=0;}
        public boolean canContinue(boolean hasStation,boolean hungry) {
            return chew>0||(hasStation&&waited<PATIENCE&&walking<WALK_LIMIT&&hungry);
        }
        /** One tick. Chewing wins over everything (and counts as walking while off the station, so the walk limit still
         *  bounds a bear that cannot get back), then walking to the station, then waiting at it. */
        public Step step(boolean atStation) {
            if(chew>0) {
                if(!atStation) walking++;
                return --chew<=0?Step.CHEW_DONE:Step.CHEW;
            }
            if(!atStation) {walking++;return Step.WALK;}
            waited++;
            return Step.WAIT;
        }
    }
    /** The displayed stack must still have its original item and components. */
    public static boolean holdsCatch(ItemStack hand,ItemStack held) {
        return !held.isEmpty()&&ItemStack.isSameItemSameComponents(hand,held);
    }
    /** True when {@code at} is within {@code radius} blocks (either axis) of any failed candidate: candidates beside one
     *  that failed are the same unreachable lip, and are not path-tested again. */
    public static boolean nearAny(java.util.List<BlockPos> failed,BlockPos at,int radius) {
        for(var f:failed) if(near(f,at,radius)) return true;
        return false;
    }
    private static boolean near(BlockPos f,BlockPos at,int radius) {
        return Math.abs(f.getX()-at.getX())<=radius&&Math.abs(f.getY()-at.getY())<=radius&&Math.abs(f.getZ()-at.getZ())<=radius;
    }
    /** @param took the fish it caught, handed to the animal: a bear eats it where it stands and gorges on it. */
    public FishTheShallowsGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                               java.util.function.BooleanSupplier hungry,java.util.function.Consumer<AbstractFish> took) {
        this(mob,busy,speed,hungry,took,null);
    }
    /** R397. The same goal for an animal that will also take EGGS.
     *
     *  A bear standing in a rapid with nothing coming past it turns the gravel over, and what it finds there is a
     *  redd. That is the requirement's own sentence -- "a bear (R304) turns them over" -- and it goes here rather than
     *  in a goal of its own because this goal is ALREADY the animal standing in the shallows of a spawning stream
     *  waiting for food; a second goal would be a second way to stand in the same water.
     *
     *  @param robbed the nest it turned over, or null for an animal that does not eat eggs. */
    public FishTheShallowsGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                               java.util.function.BooleanSupplier hungry,java.util.function.Consumer<AbstractFish> took,
                               java.util.function.Consumer<BlockPos> robbed) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.hungry=hungry;this.took=took;this.robbed=robbed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        // Ground navigation cannot answer a path request while the bear is falling.
        if(!mob.onGround()&&!mob.isInWater()) return false;
        if(--station_look>0) return false;
        station_look=STATION_EVERY;
        if(!hungry.getAsBoolean()) return false;
        station=findStation();
        return station!=null;
    }
    @Override public boolean canContinueToUse() {
        return progress.canContinue(station!=null,hungry.getAsBoolean());
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {progress.reset();swipe=0;prey=null;fed=false;busy.setDoing(MobBehaviour.Doing.FISH);}
    @Override public void stop() {
        if(station!=null&&shouldRemember(progress.walking,progress.waited,fed))
            badStations.remember(station,mob.level().getGameTime()+BAD_FOR);
        drop();
        station=null;prey=null;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(station==null) return;
        var level=(ServerLevel)mob.level();
        // A path can finish a block short of the lip. Only stop early for an actual
        // catch opportunity, then hold that position while waiting or swiping.
        double distance=mob.distanceToSqr(station.getX()+.5,station.getY(),station.getZ()+.5);
        boolean settled=distance<=.75*.75 || (distance<ARRIVE*ARRIVE
                && (swipe>0 || progress.waited>0 || nearestFish()!=null));
        var step=progress.step(settled);
        if(step==Progress.Step.CHEW||step==Progress.Step.CHEW_DONE) {
            mob.getNavigation().stop();
            chewing(level,step==Progress.Step.CHEW_DONE);
            return;
        }
        if(step==Progress.Step.WALK) {
            if(mob.getNavigation().isDone() && (progress.walking-1)%10==0) {
                // Use the same zero-tolerance path as reachable(). Coordinate-based
                // navigation can report success one block before the chosen bank.
                var path=mob.getNavigation().createPath(station,0);
                if(path!=null) mob.getNavigation().moveTo(path,speed);
            }
            busy.setDoing(MobBehaviour.Doing.FISH);
            return;
        }
        mob.getNavigation().stop();
        if(swipe>0) {
            busy.setDoing(MobBehaviour.Doing.SWIPE);
            busy.setDoingPhase(1-swipe/(float)SWIPE_TICKS);
            // The fish is taken at the BOTTOM of the swipe, not when it starts: a swipe that connected on its first
            // frame would land before the paw had moved, which is the thing that makes a strike read as a strike.
            if(--swipe==0) land(level);
            return;
        }
        busy.setDoing(MobBehaviour.Doing.FISH);
        // The wait. A look every half second over two and a half blocks, and nothing else at all.
        if(--look>0) return;
        look=LOOK_EVERY;
        prey=nearestFish();
        if(prey==null) {rob(level);return;}
        MobBehaviour.face(mob,prey);
        swipe=SWIPE_TICKS;
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.7F,.8F);
    }

    /** The paw comes down. It misses unless the fish is still in reach, which is what makes a fish that is moving hard
     *  to catch and a pool packed with them easy. */
    private void land(ServerLevel level) {
        busy.setDoing(MobBehaviour.Doing.FISH);
        double r=currentReach();
        if(prey==null||prey.level()!=level||!takeable(prey)||prey.distanceToSqr(mob)>r*r*1.4) {prey=null;return;}
        var caught=prey;prey=null;fed=true;
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH_HIGH_SPEED,SoundSource.NEUTRAL,.9F,1.1F);
        // The fish is lifted out and eaten where the bear stands: in the jaws, chewed, then gone. A bear that is full by
        // the time it has swallowed (or a goal that is stopped) simply drops it.
        landed++;
        took.accept(caught);
        showCatch(caught instanceof net.minecraft.world.entity.animal.fish.Salmon?Items.SALMON:Items.COD);
    }
    void showCatch(Item fish) {
        if(!mob.getMainHandItem().isEmpty()) return;
        held=new ItemStack(fish);
        displayed=held.copy();
        mob.setItemSlot(EquipmentSlot.MAINHAND,displayed);
        progress.startChew(Meat.EAT_TICKS);
        busy.setDoing(MobBehaviour.Doing.SCAVENGE);
    }
    /** Holding the fish and eating it: still, the head working, a chew sound and crumbs every quarter second. */
    private void chewing(ServerLevel level,boolean done) {
        busy.setDoing(MobBehaviour.Doing.SCAVENGE);
        busy.setDoingPhase(.5F+.5F*(float)Math.sin(progress.chew*.6));
        if(progress.chew%15==0&&!held.isEmpty()) Meat.chew(level,mob,held);
        if(done) {drop();busy.setDoing(MobBehaviour.Doing.FISH);busy.setDoingPhase(0);look=LOOK_EVERY;}
    }
    private void drop() {
        progress.endChew();
        // A replacement stack of the same fish belongs to whoever equipped it.
        var hand=mob.getMainHandItem();
        if(hand==displayed&&holdsCatch(hand,held))
            mob.setItemSlot(EquipmentSlot.MAINHAND,hand.getCount()==1?ItemStack.EMPTY:hand.copyWithCount(hand.getCount()-1));
        displayed=held=ItemStack.EMPTY;
    }

    /** R397. Nothing came past, so it turns the gravel over instead. The nest has to be within a paw's reach of where
     *  the animal is already standing, and it has to be UNGUARDED -- a hen over her own redd sees this animal off, and
     *  {@link org.realisticworldgen.fabric.Redds#rob} asks that before it takes anything. Costs nothing at all on a
     *  river with no redds in it, because the only thing it does then is read a few blocks it is standing in. */
    private void rob(ServerLevel level) {
        if(robbed==null||station==null) return;
        var nest=org.realisticworldgen.fabric.Redds.rob(level,station,org.realisticworldgen.fabric.Redds.ROB_REACH);
        if(nest==null) return;
        mob.getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.5,nest.getZ()+.5);
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.6F,.7F);
        fed=true;
        robbed.accept(nest);
    }

    /** The reach from where it stands now: wading, or leaning out from a dry lip. */
    private double currentReach() {return reach(mob.level().getFluidState(mob.blockPosition()).is(FluidTags.WATER));}
    /** A live fish the bear may take: a giant catfish is too big and lies on the bed, nothing in the mod takes it. */
    public static boolean takeable(AbstractFish fish) {
        // Apply the same protections at survey, swipe and landing, including a name given mid-swipe.
        return fish.isAlive()&&!fish.isPassenger()&&!fish.isVehicle()&&!fish.isNoAi()
                &&!FoodWeb.kept(fish)&&WildPrey.ok(fish)
                &&!(fish instanceof org.realisticworldgen.fabric.fauna.Catfish c&&c.isGiant());
    }

    private AbstractFish nearestFish() {
        double r=currentReach();
        AbstractFish best=null;double closest=r*r;
        for(var fish:mob.level().getEntitiesOfClass(AbstractFish.class,mob.getBoundingBox().inflate(r))) {
            if(!takeable(fish)) continue;
            double d=fish.distanceToSqr(mob);
            if(d<closest) {closest=d;best=fish;}
        }
        return best;
    }

    /** How far from a school of fish a station is looked for, how far a school is looked for, and how close fish pool into
     *  one school when choosing the densest. */
    public static final int ANCHOR_RANGE=8,FISH_LOOK=STATION_RANGE+8;
    public static final double SCHOOL=5.0;

    /** The index of the point with the most others within {@code radius} (itself included); ties go to the first. -1 for
     *  an empty list. Pure, so the choice of WHICH pool the bear goes to is tested without a world. */
    public static int densest(java.util.List<net.minecraft.world.phys.Vec3> points,double radius) {
        int best=-1,most=0;
        for(int i=0;i<points.size();i++) {
            int n=0;
            for(var other:points) if(other.distanceToSqr(points.get(i))<=radius*radius) n++;
            if(n>most) {most=n;best=i;}
        }
        return best;
    }
    /** The fish of the school the last anchor was chosen from: an anchored station must have one of them within a swipe. */
    private java.util.List<net.minecraft.world.phys.Vec3> school=java.util.List.of();
    /** True when any point is within {@code radius} (horizontally, and two blocks vertically) of {@code at}. */
    public static boolean anyWithin(java.util.List<net.minecraft.world.phys.Vec3> points,BlockPos at,double radius) {
        for(var p:points) {
            double dx=p.x-(at.getX()+.5),dz=p.z-(at.getZ()+.5);
            if(dx*dx+dz*dz<=radius*radius&&Math.abs(p.y-at.getY())<=2.5) return true;
        }
        return false;
    }
    /** Compare with the same three-dimensional reach used by the strike. */
    public static boolean canStrikeFrom(java.util.List<net.minecraft.world.phys.Vec3> points,BlockPos at,boolean wading) {
        double r=reach(wading);
        for(var p:points) if(p.distanceToSqr(at.getX()+.5,at.getY(),at.getZ()+.5)<r*r)return true;
        return false;
    }
    private BlockPos findStation() {
        var level=mob.level();
        var points=new java.util.ArrayList<net.minecraft.world.phys.Vec3>();
        var salmon=new java.util.ArrayList<SalmonStand.Fish>();
        for(var fish:level.getEntitiesOfClass(AbstractFish.class,mob.getBoundingBox().inflate(FISH_LOOK))) {
            if(!takeable(fish)||!fish.isInWater()) continue;
            points.add(fish.position());
            if(salmon.size()<SalmonStand.LIMIT&&fish instanceof Salmon&&!fish.isInvisible()
                    &&!fish.entityTags().contains(SalmonRun.FRY_TAG)
                    &&fish.distanceToSqr(mob)<=STATION_RANGE*STATION_RANGE)
                salmon.add(new SalmonStand.Fish(fish.position(),fish.getDeltaMovement().horizontalDistanceSqr()));
        }
        school=points;
        // RL-33. At most one extra path test, only for an occupied run or a swimming pair near a fall.
        if(!salmon.isEmpty()&&level.dimension()==Level.OVERWORLD&&mob.getBbWidth()<=1&&mob.getBbHeight()<=2) {
            long now=level.getGameTime();
            var at=SalmonStand.find(level,now,mob.position(),MobSpawns.planet(level)==null,salmon,
                    p->badStations.blocks(p,now),this::completePath);
            if(at!=null) return at;
        }
        int i=densest(points,SCHOOL);
        if(i>=0) {
            var anchor=BlockPos.containing(points.get(i));
            var near=search(anchor,ANCHOR_RANGE,true);
            // A school is in sight: a rapid with no fish at it is not a station (a bear fell back to one 12 blocks from the
            // falls the salmon were stacked at, waited the whole patience and chose it again). Wait for a better one.
            if(near!=null||!fallbackAllowed(densestCount(points,SCHOOL))) return near;
        }
        return search(mob.blockPosition(),STATION_RANGE,false);
    }
    /** Shallow water to stand in with fast or falling water beside it, or the dry lip of a pool too deep to wade (a
     *  plunge pool under a fall is often both deep and where the fish are): a rapid's tail or the foot of a fall, never a
     *  pond. Walked as expanding shells so the usual case is a few block reads. */
    private BlockPos search(BlockPos from,int range,boolean nearFish) {
        var cursor=new BlockPos.MutableBlockPos();
        long now=mob.level().getGameTime();
        var level=mob.level();
        // Loose: the candidates of the first shell that has any, and of the shells just beyond it, are gathered and then tried
        // in a random order, so two bears fishing one school do not stand on one block.
        var found=new java.util.ArrayList<BlockPos>();
        int firstShell=-1;
        for(int r=0;r<=range&&(firstShell<0||r<=firstShell+LOOSE_SHELLS)&&found.size()<LOOSE_CAP;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-4;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.hasChunkAt(cursor)||!standable(cursor)) continue;
                    if(badStations.blocks(cursor,now)) continue;
                    // Anchored on a school: the station has to be within a swipe's reach of some of it (a bank 12 blocks from the
                    // fish was stood at for the whole run with nothing ever in reach).
                    if(nearFish&&!canStrikeFrom(school,cursor,level.getFluidState(cursor).is(FluidTags.WATER))) continue;
                    if(!fastBeside(cursor,nearFish?ANCHOR_FAST_LOOK:FAST_LOOK)) continue;
                    if(found.size()<LOOSE_CAP) {found.add(cursor.immutable());if(firstShell<0) firstShell=r;}
                }
            }
        }
        java.util.Collections.shuffle(found,new java.util.Random(mob.getRandom().nextLong()));
        // A station the animal cannot path to is no station: a bear on the bank above a plunge pool walked at the lip below it
        // until the walk limit, again and again. Only the first few candidates are path-tested, and a failure is counted per
        // CLUSTER, not per block: the first ten blocks of one unreachable lip are one failure.
        var failed=new java.util.ArrayList<BlockPos>();
        for(var at:found) {
            if(nearAny(failed,at,CLUSTER)) continue;
            if(reachable(at)) return at;
            failed.add(at);
            if(failed.size()>=MAX_TRIED) return null;
        }
        return null;
    }
    /** How many candidates are gathered, and how many shells beyond the first with a candidate they are gathered from. */
    public static final int LOOSE_CAP=24,LOOSE_SHELLS=2;
    /** How many candidate stations are path-tested before the search gives up on this origin. */
    public static final int MAX_TRIED=10,CLUSTER=2;
    /** A path is only searched within the animal's FOLLOW_RANGE of it, so a station farther than that cannot be path-tested:
     *  it is accepted, and reached by the partial paths the navigation hands back as the animal gets closer (the walk
     *  limit and the bad-station memory bound it if it never is). Rejecting it would refuse every pool 20+ blocks away. */
    private boolean reachable(BlockPos at) {
        double follow=mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if(mob.distanceToSqr(at.getX()+.5,at.getY(),at.getZ()+.5)>(follow-3)*(follow-3)) return true;
        return completePath(at);
    }
    private boolean completePath(BlockPos at) {
        var path=mob.getNavigation().createPath(at,0);
        return path!=null&&path.canReach();
    }
    /** Water at the feet and shallow, or a dry block with water touching it; air at the head and solid under it. */
    private boolean standable(BlockPos.MutableBlockPos cursor) {
        var level=mob.level();
        if(!level.getBlockState(cursor.below()).isSolid()) return false;
        if(level.getFluidState(cursor).is(FluidTags.WATER)) return !level.getFluidState(cursor.above(WADEABLE)).is(FluidTags.WATER);
        if(!level.getFluidState(cursor).isEmpty()) return false;
        if(!level.getBlockState(cursor).getCollisionShape(level,cursor).isEmpty()||!level.getBlockState(cursor.above()).getCollisionShape(level,cursor.above()).isEmpty()) return false;
        // At a level bank the surface of the water is a fraction below the bear's feet.
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var edge=cursor.relative(side);
            if(!level.hasChunkAt(edge))continue;
            if(level.getFluidState(edge).is(FluidTags.WATER))return true;
            if(level.getBlockState(edge).getCollisionShape(level,edge).isEmpty()
                    &&level.getFluidState(edge.below()).is(FluidTags.WATER))return true;
        }
        return false;
    }
    /** Falling water within a few blocks: the mod's own falls are columns of water standing above the river's surface,
     *  so a block of water with water above it and air beside that is a sheet. This is also what tells a rapid from a
     *  pool without asking the model, which matters because a bear is standing in the river and not reading a map. */
    private boolean fastBeside(BlockPos at,int look) {
        var level=mob.level();
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-look;dx<=look;dx++) for(int dz=-look;dz<=look;dz++) {
            for(int dy=0;dy<=4;dy++) {
                cursor.set(at.getX()+dx,at.getY()+dy+1,at.getZ()+dz);
                if(!level.hasChunkAt(cursor))break;
                if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                // Water standing a block or more above the station's own surface is falling or heaped: fast water.
                if(dy>=1) return true;
                // Or water that is visibly flowing rather than a still source.
                if(!level.getFluidState(cursor).isSource()) return true;
            }
        }
        return false;
    }

    /** Where it is standing, for an animal that wants to draw itself in the water or remember a good pool. */
    public BlockPos station() {return station;}
}
