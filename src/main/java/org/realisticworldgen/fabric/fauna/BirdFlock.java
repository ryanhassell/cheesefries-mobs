package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.ArrayList;
import java.util.List;

/** SMALL FAUNA 2 (SF2-4, design 2.0.4 item 2). {@code BirdFlock}: ONE server entity stands for a whole flock of small birds
 *  (cave swiftlets, snow buntings), and the client draws the members ({@code FlockDraw}). A flock costs one body, no navigation
 *  and no goals: it is a {@link PathfinderMob} only so the food web, the stock and the spawn machinery treat it like any
 *  other small animal; {@code serverStep} drives it and nothing here ever builds a path.
 *
 *  <ul>
 *  <li><b>Modes.</b> {@link Mode#ROOST} (hanging on a ceiling or a wall: {@link #roost}), {@link Mode#FEED} (members on the ground
 *      in a 3 x 3 to 5 x 5 patch under the entity, hopping and pecking), {@link Mode#WHEEL} (tight flight round a moving centre) and
 *      {@link Mode#STREAM} (a precomputed list of air waypoints: {@link #beginStream}).</li>
 *  <li><b>Wheel.</b> The server steers the centre with velocity at {@link #WHEEL_SPEED}; it reads the {@code MOTION_BLOCKING}
 *      height round it every {@link #HEIGHT_EVERY} ticks and never lets the centre fall below {@link #CLEARANCE} above it. It
 *      stays within {@link #WHEEL_RADIUS} of where the wheel began, and ends by settling on a fresh feeding patch ({@link #onWheelEnd}).</li>
 *  <li><b>Flush.</b> A player within {@link #FLUSH_DISTANCE} (sneaking {@link #FLUSH_SNEAKING}) sends FEED to WHEEL.</li>
 *  <li><b>Patches.</b> A feeding patch is chosen from candidates the level offers, never within {@link #CLAIM_GAP} of a patch another
 *      flock holds, and picked at random among the rest (the design's {@code Spots.pick}; BN's {@code mob/Spots} is not on this
 *      branch yet, so the pick is the same shape written here).</li>
 *  <li><b>Not killable.</b> It is invulnerable; any hit, arrow or other damage is cancelled to nothing and sends it to WHEEL; it has no
 *      death animation, drops nothing and gives no XP. Commands that bypass invulnerability ({@code /kill}, the void) still remove it.</li>
 *  <li><b>Members are never entities.</b> The render contract is {@link #count}, {@link #mode}, {@link #seed}, {@link #roostFace}
 *      and {@link #patchSide}; nothing is kept per bird.</li>
 *  </ul> */
public abstract class BirdFlock extends PathfinderMob implements SmallFauna {
    public enum Mode {ROOST,FEED,WHEEL,STREAM}
    /** What a stream does at its last waypoint. */
    public enum End {ROOST,WHEEL,DISCARD,FEED}
    /** A precomputed stream: air waypoints in order, what happens at the end and, for {@link End#ROOST}, where. */
    public record Stream(List<Vec3> route,End end,BlockPos roostAt,Direction roostFace) {
        public Stream {route=List.copyOf(route);}
    }

    /** A flock is 6 to 40 birds. */
    public static final int COUNT_MIN=6,COUNT_MAX=40;
    /** Flush: a player this close sends FEED to WHEEL (blocks); a sneaking one must come this close. Looked for every {@link #FLUSH_EVERY} ticks. */
    public static final double FLUSH_DISTANCE=10,FLUSH_SNEAKING=5;
    public static final int FLUSH_EVERY=5;
    /** A feeding patch is 3 x 3 to 5 x 5. */
    public static final int PATCH_MIN=3,PATCH_MAX=5;
    /** A FEED flock looks for prey every {@link #PREY_LOOK} ticks and takes at most one every {@link #PREY_EVERY}. */
    public static final int PREY_LOOK=20,PREY_EVERY=100;
    /** Wheel: the terrain is read every {@link #HEIGHT_EVERY} ticks; the centre keeps {@link #CLEARANCE} blocks above it. */
    public static final int HEIGHT_EVERY=10,CLEARANCE=2;
    /** The centre's speed in blocks a tick: a wheel, a stream, and the last glide onto a patch. */
    public static final double WHEEL_SPEED=.28,STREAM_SPEED=.32,SETTLE_SPEED=.2;
    /** A wheel lasts this many ticks, then settles; the farthest it drifts from where it began (blocks). */
    public static final int WHEEL_MIN=160,WHEEL_MAX=320;
    /** The most ticks a flock steers for one patch (the longest honest flight is about 55 blocks at {@link #SETTLE_SPEED}, 275 ticks): a patch behind a tree or a wall is given up and the wheel goes on. */
    public static final int SETTLE_TIMEOUT=400;
    public static final double WHEEL_RADIUS=28;
    /** The most the heading turns in a tick (radians) and a waypoint counts as reached within this (blocks). */
    public static final double MAX_TURN=.07,WAYPOINT_REACH=2;
    /** A patch is picked from this many tries within {@link #PATCH_NEAR} to {@link #PATCH_FAR} blocks of the flock's area, and is kept
     *  this far (blocks) from any patch another flock holds. */
    public static final int PATCH_TRIES=14;
    public static final double PATCH_NEAR=4,PATCH_FAR=20,CLAIM_GAP=6.5;
    /** A flock keeps up to this many nests (nest duty: see {@link #nests}). */
    public static final int NESTS_MAX=4;

    private static final EntityDataAccessor<Byte> COUNT=SynchedEntityData.defineId(BirdFlock.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(BirdFlock.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FACE=SynchedEntityData.defineId(BirdFlock.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PATCH=SynchedEntityData.defineId(BirdFlock.class,EntityDataSerializers.BYTE);

    private boolean stocked;
    /** The wheel: heading (radians, x toward z), ticks left, where it began, the cached terrain height round the centre, and the patch it
     *  is settling on (null while it wheels). */
    private double heading;
    private int wheelLeft;
    private Vec3 anchor;
    private int groundY=Integer.MIN_VALUE;
    private Vec3 settleAt;
    private int settleTicks;
    private Stream stream;
    private int waypoint;
    private int nextTake;
    private final List<BlockPos> nests=new ArrayList<>();
    private int nestIndex;

    protected BirdFlock(EntityType<? extends BirdFlock> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,.1);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COUNT,(byte)12);
        data.define(MODE,(byte)Mode.FEED.ordinal());
        data.define(FACE,(byte)Direction.UP.get3DDataValue());
        data.define(PATCH,(byte)PATCH_MIN);
    }
    @Override protected void registerGoals() {} // a flock has no goals: serverStep drives it
    @Override public int getMaxSpawnClusterSize() {return 1;}

    // ---------------------------------------------------------------- the render contract

    /** How many birds the flock stands for (6 to 40). */
    public int count() {return entityData.get(COUNT);}
    protected int memberLimit() {return COUNT_MAX;}
    public void setCount(int count) {entityData.set(COUNT,(byte)Math.clamp(count,COUNT_MIN,memberLimit()));}
    /** Young birds join the flock: the count goes up, capped at 40 (BIRDS-NESTS 2.4). */
    public void fledge(int n) {setCount(count()+Math.max(0,n));}
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),0,Mode.values().length-1)];}
    protected final void setMode(Mode mode) {if(mode!=mode()) entityData.set(MODE,(byte)mode.ordinal());}
    /** A number every member's place is cut from: the same on both sides. */
    public int seed() {return getUUID().hashCode();}
    /** The side of the block the roost is on: UP is a ceiling, a horizontal direction a wall. */
    public Direction roostFace() {return Direction.from3DDataValue(entityData.get(FACE));}
    /** The side, in blocks, of the square feeding patch (3 to 5) centred on the entity. */
    public int patchSide() {return entityData.get(PATCH);}
    public Vec3 patchCentre() {return position();}

    // ---------------------------------------------------------------- the step

    /** All movement is the flock's own (serverStep); vanilla's travel does nothing. */
    @Override public void travel(Vec3 input) {}
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) serverStep();
    }
    /** One server tick of its own. Public so a test drives it without a server. */
    public void serverStep() {
        if(anchor==null) anchor=position();
        switch(mode()) {
            case WHEEL->wheelStep();
            case STREAM->streamStep();
            case FEED->feedStep();
            case ROOST->setDeltaMovement(Vec3.ZERO);
        }
    }
    private int stagger() {return (getUUID().hashCode()&0x7fffffff);}
    private boolean every(int ticks) {return ((tickCount+stagger())%ticks)==0;}

    // ---------------------------------------------------------------- feed, flush, prey

    private void feedStep() {
        var v=getDeltaMovement();
        if(onGround()||isInWater()) setDeltaMovement(Vec3.ZERO);
        else {setDeltaMovement(0,Math.max(v.y-.08,-1),0);move(MoverType.SELF,getDeltaMovement());}
        if(every(FLUSH_EVERY)) {
            var p=nearestFlusher();
            if(p!=null) startWheel(p.getX(),p.getZ());
        }
        if(mode()==Mode.FEED&&every(PREY_LOOK)) forage();
    }
    /** Pure: a player at squared distance {@code distanceSq} flushes a feeding flock within 10 blocks, or 5 when sneaking. */
    public static boolean flushes(double distanceSq,boolean sneaking) {
        double reach=sneaking?FLUSH_SNEAKING:FLUSH_DISTANCE;
        return distanceSq<=reach*reach;
    }
    private Player nearestFlusher() {
        return level().getNearestPlayer(getX(),getY(),getZ(),FLUSH_DISTANCE,e->e instanceof Player p&&!p.isSpectator()
                &&flushes(p.distanceToSqr(this),p.isShiftKeyDown()));
    }
    /** Whether the flock may eat just now (a species with a food-web row narrows it: ice worms on ice, say). */
    protected boolean canForage() {return true;}
    /** The prey rule, pure: one take at most every {@link #PREY_EVERY} ticks. */
    public static boolean mayTake(int tickCount,int nextTake) {return tickCount>=nextTake;}
    /** A FEED flock takes one prey from under its patch, at most one every {@link #PREY_EVERY} ticks: the first
     *  {@link MobBehaviour.Prey} in the patch's box that says the flock may take it (the food web's eats tag decides; a flock with no
     *  row takes nothing). Returns what it took, or null. */
    public Entity forage() {
        if(mode()!=Mode.FEED||!canForage()||!mayTake(tickCount,nextTake)) return null;
        double half=patchSide()/2.0;
        var box=new AABB(getX()-half,getY()-.5,getZ()-half,getX()+half,getY()+1.5,getZ()+half);
        for(var e:level().getEntitiesOfClass(Entity.class,box,x->x instanceof MobBehaviour.Prey)) {
            var prey=(MobBehaviour.Prey)e;
            if(!GroundForage.wild(e)||!prey.takeableBy(this)) continue;
            prey.taken(this);
            nextTake=tickCount+PREY_EVERY;
            return e;
        }
        return null;
    }

    // ---------------------------------------------------------------- the wheel

    /** Sends the flock into the air, away from a point (a flush, a hit). Already wheeling, it only wheels longer. */
    public void startWheel(double fromX,double fromZ) {
        wheelAway(fromX,fromZ);
    }
    // A failed approach must leave the route. A species' alarm response can fly to that same roost.
    private void wheelAway(double fromX,double fromZ) {
        boolean flying=mode()==Mode.WHEEL;
        if(flying) {wheelLeft=Math.max(wheelLeft,WHEEL_MIN/2);return;}
        if(anchor==null) anchor=position();
        setMode(Mode.WHEEL);
        setNoGravity(true);
        stream=null;settleAt=null;
        double away=Math.atan2(getZ()-fromZ,getX()-fromX);
        heading=Double.isNaN(away)?random.nextDouble()*Math.PI*2:away+(random.nextDouble()-.5)*.9;
        wheelLeft=WHEEL_MIN+random.nextInt(WHEEL_MAX-WHEEL_MIN+1);
        groundY=Integer.MIN_VALUE;
        setDeltaMovement(Math.cos(heading)*WHEEL_SPEED*.5,.2,Math.sin(heading)*WHEEL_SPEED*.5);
    }
    /** Pure: the heading change of a tick, always within {@link #MAX_TURN}, smooth, and a little different for every flock. */
    public static double turnRate(int seed,int tick) {
        double phase=(seed&0xffff)/65535.0*Math.PI*2;
        return MAX_TURN*(.65*Math.sin(tick*.031+phase)+.35*Math.sin(tick*.083+phase*1.7));
    }
    /** Pure: {@code from} turned toward {@code to} by at most {@code step} radians (the short way). */
    public static double approachAngle(double from,double to,double step) {
        double d=Math.atan2(Math.sin(to-from),Math.cos(to-from));
        return from+Math.clamp(d,-step,step);
    }
    /** Pure: the vertical speed that eases height {@code y} toward {@code groundY + CLEARANCE + band} and never lets the flock sink
     *  toward the ground: at most .1 a tick either way. */
    public static double climb(double y,int groundY,double band) {
        double target=groundY+CLEARANCE+Math.max(.5,band);
        return Math.clamp((target-y)*.12,-.1,.1);
    }
    /** The terrain height at a column: the first free block above {@code MOTION_BLOCKING}. A test replaces it. */
    protected int surfaceAt(int x,int z) {
        if(!level().hasChunkAt(new BlockPos(x,0,z))) return blockPosition().getY()-3;
        return Heights.free(level(),Heightmap.Types.MOTION_BLOCKING,x,z);
    }
    private void readGround() {
        double dx=Math.cos(heading),dz=Math.sin(heading);
        int best=Integer.MIN_VALUE;
        for(int step=0;step<=2;step++) // here, 3 blocks ahead and 6 ahead
            best=Math.max(best,surfaceAt(Mth.floor(getX()+dx*3*step),Mth.floor(getZ()+dz*3*step)));
        groundY=best;
    }
    /** The terrain height the wheel is steering by (read every {@link #HEIGHT_EVERY} ticks), for a test. */
    public int groundY() {return groundY;}
    public double heading() {return heading;}

    private void wheelStep() {
        if(groundY==Integer.MIN_VALUE||every(HEIGHT_EVERY)) readGround();
        double speed=WHEEL_SPEED;
        if(settleAt!=null) {
            heading=approachAngle(heading,Math.atan2(settleAt.z-getZ(),settleAt.x-getX()),.14);
            speed=SETTLE_SPEED;
            // an obstacle on the way (or too long a flight): give the patch up, turn off it and wheel on; a later wheel end picks again
            if(horizontalCollision||++settleTicks>SETTLE_TIMEOUT||!level().hasChunkAt(BlockPos.containing(settleAt))) {
                if(horizontalCollision) heading+=1.2;
                settleAt=null;settleTicks=0;
                wheelLeft=WHEEL_MIN;
                speed=WHEEL_SPEED;
            }
        } else {
            if(anchor!=null&&Math.hypot(getX()-anchor.x,getZ()-anchor.z)>WHEEL_RADIUS)
                heading=approachAngle(heading,Math.atan2(anchor.z-getZ(),anchor.x-getX()),.05);
            else heading+=turnRate(seed(),tickCount);
            if(horizontalCollision) heading+=1.2;
            if(--wheelLeft<=0) {
                onWheelEnd();
                if(!isAlive()||mode()!=Mode.WHEEL) return;
            }
        }
        double band=1.5+((seed()>>>8)&7)*.35;
        double vy;
        if(settleAt!=null) {
            double above=getY()-settleAt.y;
            vy=Math.clamp(-above*.12,-.1,.1);
            if(Math.hypot(settleAt.x-getX(),settleAt.z-getZ())>3) vy=Math.max(vy,climb(getY(),groundY,band));
        } else vy=climb(getY(),groundY,band);
        var v=new Vec3(Math.cos(heading)*speed,vy,Math.sin(heading)*speed);
        flyBy(v);
        if(settleAt!=null&&Math.hypot(settleAt.x-getX(),settleAt.z-getZ())<1.3&&getY()-settleAt.y<1.2) {
            if(settleAt.y-getY()<1.2&&landable(BlockPos.containing(settleAt))) land(settleAt);
            else {settleAt=null;settleTicks=0;wheelLeft=WHEEL_MIN;}
        }
        else if(settleAt==null) {
            // the floor: never below CLEARANCE over the ground the last read found
            double floor=groundY+CLEARANCE;
            if(getY()<floor) liftAboveSurface(floor);
        }
    }
    /** What the flock does when its wheel is over: look for a patch and settle on it; with none in reach, wheel on. */
    protected void onWheelEnd() {
        var patch=pickPatch(random);
        if(patch==null) {wheelLeft=WHEEL_MIN;return;}
        settleAt=patch;settleTicks=0;
    }
    /** Where the flock settles, for a test (null while it wheels). */
    public Vec3 settleAt() {return settleAt;}
    public int wheelLeft() {return wheelLeft;}

    void liftAboveSurface(double floor) {setPos(getX(),floor,getZ());}
    void flyBy(Vec3 v) {
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        float yaw=yawOf(v.x,v.z);
        setYRot(yaw);yRotO=yaw;yBodyRot=yaw;yHeadRot=yaw;
    }
    /** Pure: the entity yaw (degrees) of a horizontal heading (forward is -sin, cos). */
    public static float yawOf(double vx,double vz) {
        return (float)Math.toDegrees(Math.atan2(-vx,vz));
    }

    // ---------------------------------------------------------------- patches

    /** The point the flock's feeding is round: where it was put or began its wheel. */
    public Vec3 area() {return anchor==null?position():anchor;}
    public void setArea(Vec3 area) {anchor=area;}

    /** A good place for a patch: free air to stand in and a floor that holds a bird (not water, not leaves). A test replaces it. */
    protected boolean landable(BlockPos at) {
        var level=level();
        if(!level.hasChunkAt(at)) return false;
        var below=level.getBlockState(at.below());
        return level.getBlockState(at).getCollisionShape(level,at).isEmpty()&&level.getFluidState(at).isEmpty()
                &&below.isFaceSturdy(level,at.below(),Direction.UP)&&level.getFluidState(at.below()).isEmpty();
    }
    /** The patch centres other flocks hold within reach of {@code near}: their positions, one box query. */
    protected List<Vec3> claimedPatches(Vec3 near) {
        var claimed=new ArrayList<Vec3>();
        double reach=PATCH_FAR*2+CLAIM_GAP;
        for(var other:level().getEntitiesOfClass(BirdFlock.class,new AABB(near.x-reach,near.y-reach,near.z-reach,near.x+reach,near.y+reach,near.z+reach),
                f->f!=this&&f.isAlive())) {
            claimed.add(other.settleAt!=null?other.settleAt:other.position());
        }
        return claimed;
    }
    /** Where to feed next: candidates round the area (a ring, each tried at a random bearing), those a bird can stand on and no player is
     *  near, then {@link #choosePatch} among them. Null when none is. */
    public Vec3 pickPatch(RandomSource random) {
        var centre=area();
        var candidates=new ArrayList<Vec3>();
        for(int i=0;i<PATCH_TRIES;i++) {
            double angle=random.nextDouble()*Math.PI*2,r=PATCH_NEAR+random.nextDouble()*(PATCH_FAR-PATCH_NEAR);
            int x=Mth.floor(centre.x+Math.cos(angle)*r),z=Mth.floor(centre.z+Math.sin(angle)*r);
            var at=new BlockPos(x,surfaceAt(x,z),z);
            if(!landable(at)) continue;
            var spot=new Vec3(at.getX()+.5,at.getY(),at.getZ()+.5);
            var player=level().getNearestPlayer(spot.x,spot.y,spot.z,FLUSH_DISTANCE+2,e->e instanceof Player p&&!p.isSpectator());
            if(player!=null) continue;
            candidates.add(spot);
        }
        return choosePatch(candidates,claimedPatches(centre),random);
    }
    /** Pure: of the {@code candidates} not within {@link #CLAIM_GAP} of a {@code claimed} patch, one at random; null for none. */
    public static Vec3 choosePatch(List<Vec3> candidates,List<Vec3> claimed,RandomSource random) {
        var free=new ArrayList<Vec3>();
        for(var c:candidates) {
            boolean taken=false;
            for(var k:claimed) if(Math.hypot(c.x-k.x,c.z-k.z)<CLAIM_GAP) {taken=true;break;}
            if(!taken) free.add(c);
        }
        return free.isEmpty()?null:free.get(random.nextInt(free.size()));
    }
    /** Lands on a patch: FEED, on the ground there, a patch of 3 to 5 blocks a side. */
    public void land(Vec3 at) {
        setPos(at.x,at.y,at.z);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(false);
        settleAt=null;
        entityData.set(PATCH,(byte)(PATCH_MIN+random.nextInt(PATCH_MAX-PATCH_MIN+1)));
        nextTake=tickCount+40;
        setMode(Mode.FEED);
    }

    // ---------------------------------------------------------------- roost and stream

    /** Hang the flock in the cell {@code pos} (feet on the cell's floor, its box the cell) on its {@code face} (UP: a ceiling above it;
     *  a horizontal side: a wall). */
    public void roost(BlockPos pos,Direction face) {
        setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        hang(face);
    }
    final void hang(Direction face) {
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        entityData.set(FACE,(byte)face.get3DDataValue());
        settleAt=null;stream=null;
        setMode(Mode.ROOST);
    }
    /** Fly a precomputed route of air waypoints: swiftlets into a pit or a cave, out to the sky. */
    public void beginStream(Stream stream) {
        if(stream.route().isEmpty()) throw new IllegalArgumentException("a stream needs a waypoint");
        this.stream=stream;
        waypoint=0;settleAt=null;
        setNoGravity(true);
        setMode(Mode.STREAM);
    }
    public Stream stream() {return stream;}
    public int waypoint() {return waypoint;}
    boolean reachedWaypoint(Vec3 to) {return to.length()<WAYPOINT_REACH;}
    private void streamStep() {
        if(stream==null) {startWheel(getX()+1,getZ());return;} // a stream lost over a reload becomes a wheel
        var target=stream.route().get(waypoint);
        var to=target.subtract(position());
        if(reachedWaypoint(to)) {
            if(++waypoint>=stream.route().size()) {finishStream();return;}
            target=stream.route().get(waypoint);
            to=target.subtract(position());
        }
        // A departure can point beyond the loaded sky. A landing route must still have a loaded waypoint.
        if(stream.end()!=End.DISCARD&&!level().hasChunkAt(BlockPos.containing(target))) {
            wheelAway(getX()+1,getZ());
            return;
        }
        var want=to.length()<1e-6?Vec3.ZERO:to.normalize().scale(STREAM_SPEED);
        flyBy(getDeltaMovement().lerp(want,.25));
    }
    // Feeding needs a floor. A roost can hang from a ceiling or a wall.
    private boolean canLand(Stream route) {
        var at=route.roostAt();
        if(at==null||!level().hasChunkAt(at)
                ||position().distanceToSqr(Vec3.atBottomCenterOf(at))>WAYPOINT_REACH*WAYPOINT_REACH) return false;
        if(route.end()==End.FEED) return landable(at);
        return route.roostFace()!=null&&level().getFluidState(at).isEmpty()
                &&level().getBlockState(at).getCollisionShape(level(),at).isEmpty();
    }
    private void finishStream() {
        var done=stream;
        stream=null;
        if((done.end()==End.FEED||done.end()==End.ROOST)&&!canLand(done)) {
            wheelAway(getX()+1,getZ());
            return;
        }
        switch(done.end()) {
            case FEED->land(Vec3.atBottomCenterOf(done.roostAt()));
            case ROOST->roost(done.roostAt(),done.roostFace());
            case DISCARD->discard();
            case WHEEL->{setMode(Mode.FEED);startWheel(getX()+1,getZ());}
        }
    }

    // ---------------------------------------------------------------- nests (plumbing: the laying waits for BN's Nests.lay)

    /** Up to {@link #NESTS_MAX} nest positions the flock keeps (saved); false when full or already kept. */
    public boolean addNest(BlockPos pos) {
        if(nests.size()>=NESTS_MAX||nests.contains(pos)) return false;
        nests.add(pos.immutable());
        return true;
    }
    protected void releaseNest(BlockPos at) {nests.remove(at);}
    public List<BlockPos> nests() {return List.copyOf(nests);}
    /** The next nest to visit, in turn; null when it keeps none. */
    public BlockPos nextNest() {
        if(nests.isEmpty()) return null;
        return nests.get(nestIndex++%nests.size());
    }

    // ---------------------------------------------------------------- not killable

    /** Invulnerable but still pickable, so a hit lands (and sends it to WHEEL). */
    @Override public boolean isInvulnerable() {return true;}
    /** Any damage is cancelled to nothing and wheels the flock; what bypasses invulnerability ({@code /kill}, the void) removes it. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {discard();return true;}
        var from=source.getEntity();
        if(from!=null) startWheel(from.getX(),from.getZ());else startWheel(getX()+1,getZ());
        return false;
    }
    @Override protected int getBaseExperienceReward(ServerLevel level) {return 0;}
    @Override public boolean isPushable() {return false;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return null;}
    @Override protected SoundEvent getDeathSound() {return null;}
    @Override protected SoundEvent getAmbientSound() {return null;}

    // ---------------------------------------------------------------- where it comes from, saved

    /** A count rolled evenly in {@code min..max} and kept inside 6..40. */
    public static int rollCount(RandomSource random,int min,int max) {
        int lo=Math.clamp(min,COUNT_MIN,COUNT_MAX),hi=Math.clamp(max,lo,COUNT_MAX);
        return lo+random.nextInt(hi-lo+1);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        anchor=position();
        entityData.set(PATCH,(byte)(PATCH_MIN+random.nextInt(PATCH_MAX-PATCH_MIN+1)));
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked flock is never written to a chunk unless something asked it to stay (a name tag). */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Count",count());
        output.putString("Mode",(mode()==Mode.STREAM?Mode.WHEEL:mode()).name());
        output.putInt("Face",roostFace().get3DDataValue());
        output.putInt("Patch",patchSide());
        var sb=new StringBuilder();
        for(var n:nests) sb.append(n.getX()).append(',').append(n.getY()).append(',').append(n.getZ()).append(';');
        output.putString("Nests",sb.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setCount(input.getIntOr("Count",12));
        entityData.set(FACE,(byte)Math.clamp(input.getIntOr("Face",1),0,5));
        entityData.set(PATCH,(byte)Math.clamp(input.getIntOr("Patch",PATCH_MIN),PATCH_MIN,PATCH_MAX));
        Mode saved;
        try {saved=Mode.valueOf(input.getStringOr("Mode","FEED"));} catch(IllegalArgumentException e) {saved=Mode.FEED;}
        setMode(saved==Mode.STREAM?Mode.WHEEL:saved);
        setNoGravity(mode()==Mode.ROOST||mode()==Mode.WHEEL);
        if(mode()==Mode.WHEEL) {wheelLeft=WHEEL_MIN;heading=random.nextDouble()*Math.PI*2;}
        nests.clear();
        for(var part:input.getStringOr("Nests","").split(";")) {
            var xyz=part.split(",");
            if(xyz.length!=3) continue;
            try {addNest(new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2])));}
            catch(NumberFormatException ignored) {}
        }
    }
}
