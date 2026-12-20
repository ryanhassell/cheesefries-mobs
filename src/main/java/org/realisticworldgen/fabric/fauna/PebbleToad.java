package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.PebbleToadMist;
import org.realisticworldgen.fabric.TepuiRosetteBlock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** SMALL FAUNA 2.32 (SF2-37). The PEBBLE TOAD of a tepui summit: a black, warty, thumbnail toad that cannot hop and walks, slowly,
 *  over the bare rock and the rosettes. Threatened it tucks its limbs, stiffens into a ball and, where a drop is near, tumbles down
 *  the rock like a pebble, bouncing unhurt. It eats nothing in the mod and nothing eats it (the food web lists it for no hunter).
 *
 *  <ul>
 *  <li>WALK ({@link WalkAboutGoal}): attribute speed {@link #MOVEMENT_SPEED}, over {@link #standable} cells ({@link Spots}: a scan
 *      with a random start, a softmax pick and a claim of one, so they never all go to one block; a point inside the cell), with a
 *      rest between trips that is far longer at night.</li>
 *  <li>TUMBLE: a player or any other mob within {@link #THREAT} blocks is looked for every {@link #SENSE_EVERY} ticks ("1 in 4
 *      ticks"); finding one, the toad curls ({@link #BALL_TICKS} ticks to close; {@link #ball()} 0..1). If a DROP is within
 *      {@link #EDGE_REACH} blocks along the heading away from it (or {@link #TRY_OFFSET} radians either side) the ball is given a
 *      push of {@link #PUSH} blocks a tick toward the edge, every tick it is on the ground, and BOUNCES (the entity's own
 *      physics: on each landing it keeps {@link #BOUNCE_KEEP} of the speed it landed with, at most {@link #MAX_BOUNCES} times),
 *      rolling ({@link #roll()}). With no edge near it just curls in place. {@link #causeFallDamage} is always false.</li>
 *  <li>UNCURL: {@link #BALL_STILL_MIN} to {@link #BALL_STILL_MAX} ticks after it has come to rest it opens ({@code ball} 0) and
 *      walks; for {@link #GRACE} ticks it does not curl again (the thing that scared it may still be there).</li>
 *  <li>PEEP: {@link #peepVoice} in rain or a live fog layer at the toad's height.</li>
 *  </ul>
 *  Eats: nothing. Eaten by: nothing ({@link FoodWeb#PEBBLE_TOAD}). Drops: none.
 *
 *  THE RENDER CONTRACT (2.3 and 2.32): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #ball()}
 *  (0..1: the limbs tucked), {@link #roll()} (degrees, the angle it has rolled through; moves only while it is a ball and moving)
 *  and {@link #walk()} (0..1, how fast it is walking). */
public final class PebbleToad extends PathfinderMob implements Mind.Holder,SmallFauna {
    private static final EntityDataAccessor<Byte> BALL=SynchedEntityData.defineId(PebbleToad.class,EntityDataSerializers.BYTE);
    /** 0..100: how far through one peep (three throat pulses) it is, 0 when it is not calling (SF3 install SF2-60). */
    private static final EntityDataAccessor<Byte> PEEP=SynchedEntityData.defineId(PebbleToad.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.32
    public static final double MAX_HEALTH=2,MOVEMENT_SPEED=.12;
    /** A player or mob this near makes it curl; looked for every {@link #SENSE_EVERY} ticks. */
    public static final double THREAT=3;
    public static final int SENSE_EVERY=4;
    /** A drop is looked for this far along the escape heading, at these steps; the heading is tried, then this far either side. */
    public static final double EDGE_REACH=2,EDGE_STEP=.5,TRY_OFFSET=.61;
    /** A column this much lower than the toad's feet is a drop (a slope edge is a drop of a block); no floor within the look is one too. */
    public static final double DROP=.9;
    public static final int DROP_LOOK=10;
    /** The push toward the edge (blocks a tick), the share of landing speed kept at a bounce, and the bounces allowed. */
    public static final double PUSH=.25,BOUNCE_KEEP=.3;
    public static final int MAX_BOUNCES=3;
    /** A bounce too small to leave the ground (blocks a tick up) is not one. */
    public static final double BOUNCE_LEAST=.04;
    /** A tumble is given up after this many ticks (a ball stuck on a ledge settles). */
    public static final int TUMBLE_MAX=160;
    /** Ticks the limbs take to tuck, and the speed below which a ball is at rest (blocks a tick). */
    public static final int BALL_TICKS=6;
    public static final double AT_REST=.02;
    /** Ticks at rest before it uncurls, and the ticks after it opens during which it does not curl again. */
    public static final int BALL_STILL_MIN=60,BALL_STILL_MAX=120,GRACE=40;
    /** The radius it rolls on (blocks): the angle is distance over this. */
    public static final double BALL_RADIUS=.09;
    /** A walk: the cells it goes to are within {@link #SPOT_R} and {@link #SPOT_DY}; the rest between trips (day, night). */
    public static final int SPOT_R=5,SPOT_DY=1,TRIP_GIVE_UP=240;
    public static final int REST_MIN=40,REST_MAX=160,NIGHT_REST_MIN=400,NIGHT_REST_MAX=900;
    public static final double[] TRIP_LEAST={2.0,3.0};
    /** The walk is full at this many blocks a tick. */
    public static final double WALK_FULL=.10;
    /** The peep: ticks between, in rain or fog. */
    public static final int PEEP_MIN=100,PEEP_MAX=300;
    /** Ticks one peep lasts: the throat pulses three times over it. */
    public static final int PEEP_TICKS=18;
    /** Claim kind on {@link Spots.Claims} (the toad's own; a spot holds one toad). */
    public static final byte CLAIM_SPOT=52;
    /** What makes it curl: a player who is not a spectator, or any mob that is not another pebble toad. */
    public static final Predicate<Entity> THREATS=e->(e instanceof Player p&&!p.isSpectator())||(e instanceof Mob&&!(e instanceof PebbleToad));
    /** Keep the hook replaceable for other weather providers. */
    public static BiPredicate<Level,BlockPos> fogHere=PebbleToadMist::at;

    private boolean stocked;
    private Mind mind;
    private boolean curled,tumbling,airborne;
    private int ballLeft,tumbleTicks,bounces,grace,nextPeep,peepLeft;
    private Vec3 airVelocity=Vec3.ZERO;
    private double heading;
    private float ballAmount,roll,rollO,walk,walkO,gait,gaitO;
    private Entity threat;
    private long threatAt=Long.MIN_VALUE;

    public PebbleToad(EntityType<? extends PebbleToad> type,Level level) {
        super(type,level);
        nextPeep=rollPeep(random);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,8);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.PEBBLE_TOAD,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Ticks at rest before it uncurls, in [{@link #BALL_STILL_MIN}, {@link #BALL_STILL_MAX}]. */
    public static int rollStill(RandomSource random) {return BALL_STILL_MIN+random.nextInt(BALL_STILL_MAX-BALL_STILL_MIN+1);}
    /** The rest between trips: by day {@link #REST_MIN} to {@link #REST_MAX}; at night it sits (several times as long). */
    public static int rollRest(boolean night,RandomSource random) {
        return night?NIGHT_REST_MIN+random.nextInt(NIGHT_REST_MAX-NIGHT_REST_MIN+1):REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);
    }
    public static int rollPeep(RandomSource random) {return PEEP_MIN+random.nextInt(PEEP_MAX-PEEP_MIN+1);}
    /** Whether something at {@code distance} makes it curl. Inclusive at the edge. */
    public static boolean threatened(double distance) {return distance<=THREAT;}
    /** The velocity a bounce gives a body that landed with {@code landing}: {@link #BOUNCE_KEEP} of its speed, the fall turned up.
     *  Null when the bounce would be smaller than {@link #BOUNCE_LEAST} (it does not leave the ground), or when {@code bounces}
     *  already equals {@link #MAX_BOUNCES}. */
    public static Vec3 bounceFrom(Vec3 landing,int bounces) {
        if(bounces>=MAX_BOUNCES) return null;
        double up=-landing.y*BOUNCE_KEEP;
        if(up<BOUNCE_LEAST) return null;
        return new Vec3(landing.x*BOUNCE_KEEP,up,landing.z*BOUNCE_KEEP);
    }
    /** The push toward an edge along {@code heading} (radians, x toward z), {@link #PUSH} blocks a tick. */
    public static Vec3 pushAlong(double heading) {return new Vec3(Math.cos(heading)*PUSH,0,Math.sin(heading)*PUSH);}
    /** The angle (degrees) rolled by {@code distance} blocks on the ball. */
    public static float rollDegrees(double distance) {return (float)Math.toDegrees(distance/BALL_RADIUS);}
    /** 0..1: a walk of {@code speed} blocks a tick. */
    public static float walkAt(double speed) {return Math.clamp((float)(speed/WALK_FULL),0F,1F);}
    /** A stocked toad that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    /** Whether the cell is one a toad sits in: free to be in (no collision, no fluid; a rosette is) over a firm floor. */
    public static boolean standable(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        if(!level.getFluidState(cell).isEmpty()) return false;
        if(!(state.getBlock() instanceof TepuiRosetteBlock)&&!state.getCollisionShape(level,cell).isEmpty()) return false;
        var below=cell.below();
        if(!level.getFluidState(below).isEmpty()) return false;
        return level.getBlockState(below).isFaceSturdy(level,below,Direction.UP);
    }
    /** The y of the top of the floor in the column of (x, z) at or below {@code fromY}, looking down {@link #DROP_LOOK} cells; or
     *  {@link Double#NEGATIVE_INFINITY} when there is none. A fluid surface counts as a floor of its own (a pool is a drop of
     *  its depth, not a cliff, but nothing here takes a pebble toad to the water on purpose). */
    static double floorTop(LevelReader level,int x,int z,int fromY) {
        var cell=new BlockPos.MutableBlockPos();
        for(int dy=0;dy<=DROP_LOOK;dy++) {
            cell.set(x,fromY-dy,z);
            var state=level.getBlockState(cell);
            var shape=state.getCollisionShape(level,cell);
            if(!shape.isEmpty()) return cell.getY()+shape.max(Direction.Axis.Y);
        }
        return Double.NEGATIVE_INFINITY;
    }
    /** Whether a DROP lies within {@link #EDGE_REACH} blocks of (x, y, z) along {@code heading} (radians, x toward z): some column
     *  on the way has its floor {@link #DROP} or more below the toad's feet (or none within {@link #DROP_LOOK}). A column whose floor
     *  is a block or more ABOVE the feet is a wall: the look stops there and finds nothing. */
    public static boolean edgeAhead(LevelReader level,double x,double y,double z,double heading) {
        int feet=Mth.floor(y+1e-4);
        int ownX=Mth.floor(x),ownZ=Mth.floor(z);
        for(double d=EDGE_STEP;d<=EDGE_REACH+1e-9;d+=EDGE_STEP) {
            int cx=Mth.floor(x+Math.cos(heading)*d),cz=Mth.floor(z+Math.sin(heading)*d);
            if(cx==ownX&&cz==ownZ) continue;
            double top=floorTop(level,cx,cz,feet+1);
            if(top>y+DROP) return false;
            if(top<=y-DROP) return true;
        }
        return false;
    }
    /** The heading to tumble along: away from {@code awayHeading} first, then {@link #TRY_OFFSET} to one side and the other (the side
     *  chosen at random), the first that has a drop in reach; or NaN when none has (it curls in place). */
    public static double escapeHeading(LevelReader level,double x,double y,double z,double awayHeading,RandomSource random) {
        double side=random.nextBoolean()?1:-1;
        for(double off:new double[]{0,TRY_OFFSET*side,-TRY_OFFSET*side}) {
            if(edgeAhead(level,x,y,z,awayHeading+off)) return awayHeading+off;
        }
        return Double.NaN;
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BALL,(byte)0);
        data.define(PEEP,(byte)0);
    }
    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving now (a walk). */
    public float swim() {return walk;}
    /** 1 while it is curled (running from what scared it). */
    public float flee() {return curled?1F:0F;}
    /** 0..1: the limbs tucked in; 1 is a stiff ball. */
    public float ball() {return entityData.get(BALL)/100F;}
    /** Degrees: the angle it has rolled through (the client reads this to turn the ball). */
    public float roll() {return roll;}
    public float rollO() {return rollO;}
    /** 0..1: how fast it walks now. */
    public float walk() {return walk;}
    public float walkO() {return walkO;}
    /** 0..1: how far through the peep it is (the throat pulses three times over it); 0 when it is not calling. */
    public float peep() {return entityData.get(PEEP)/100F;}
    /** Blocks it has walked on its feet (a ball does not add), and the value one tick ago: the renderer's legs follow the DISTANCE, so
     *  a planted foot stays planted at any speed. Neither is synced; both sides step it the same way. */
    public float gait() {return gait;}
    public float gaitO() {return gaitO;}
    public boolean curled() {return curled;}
    public boolean tumbling() {return tumbling;}
    public int bounces() {return bounces;}
    public int ballLeft() {return ballLeft;}
    public int grace() {return grace;}
    public double tumbleHeading() {return heading;}

    // ---------------------------------------------------------------- what it senses

    /** Something near has been noticed (the senses call this; a test may too). Remembered for two sense intervals. */
    public void startled(Entity by) {
        threat=by;
        threatAt=level().getGameTime();
    }
    public Entity threat() {
        if(threat==null||!threat.isAlive()) return null;
        return level().getGameTime()-threatAt<=2*SENSE_EVERY?threat:null;
    }
    private Entity sense() {
        var found=MobBehaviour.nearest(this,THREAT,THREATS);
        return found!=null&&threatened(Math.sqrt(distanceToSqr(found)))?found:null;
    }
    boolean night() {return SmallFaunaStock.Rules.night(level().getDefaultClockTime());}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new CurlGoal());
        goalSelector.addGoal(2,new WalkAboutGoal());
        goalSelector.addGoal(3,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    int targetGoalCount() {return targetSelector.getAvailableGoals().size();}
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    /** CURL: holds the toad still (it takes the move flags) for as long as it is a ball. The ball itself is {@link #tumbleStep}'s. */
    public final class CurlGoal extends Goal {
        public CurlGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {return !isPassenger()&&(curled||(threat()!=null&&grace<=0&&!isInWater()));}
        @Override public boolean canContinueToUse() {return curled;}
        @Override public void start() {
            getNavigation().stop();
            if(!curled) {
                var from=threat();
                double away=from==null?random.nextDouble()*Math.PI*2:Math.atan2(getZ()-from.getZ(),getX()-from.getX());
                curlUp(away);
            }
        }
        @Override public void stop() {if(curled) uncurl();}
    }

    /** A trip over the rock: a loose spot each time (never one block for all), walked to, with a rest between trips that is far
     *  longer at night. */
    public final class WalkAboutGoal extends Goal {
        private int next=20,trip;
        private BlockPos cell;
        private Vec3 point;
        private Spots.Approach approach;
        public WalkAboutGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||isPassenger()||!onGround()||curled||isInWater()) return false;
            next=tickCount+rollRest(night(),random);
            var from=blockPosition();
            // a trip is at least two blocks; when the near ring is full (a crowd on one block) the next try asks for three
            for(double least:TRIP_LEAST) {
                cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SPOT,1,getUUID(),from,SPOT_R,SPOT_DY,random,
                        c->c.distSqr(from)>=least*least&&standable(level(),c),c->0.0,1.5,level().getGameTime());
                if(cell!=null) break;
            }
            if(cell==null) return false;
            point=Spots.jitter(env(),cell,random,.35);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(PebbleToad.this,point,1.0);
            trip=0;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return approach!=null&&!curled&&trip<TRIP_GIVE_UP&&approach.state()==Spots.State.MOVING;
        }
        @Override public void tick() {trip++;approach.tick();}
        @Override public void stop() {
            approach=null;point=null;
            getNavigation().stop();
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_SPOT,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
        public Vec3 point() {return point;}
    }

    // ---------------------------------------------------------------- the ball

    /** Curls up with its back to {@code awayHeading} (radians, x toward z, the way away from what scared it). A drop in reach
     *  along that heading (or {@link #TRY_OFFSET} to either side) starts a tumble; otherwise it just curls in place and rests. */
    public void curlUp(double awayHeading) {
        if(curled) return;
        curled=true;
        bounces=0;tumbleTicks=0;
        double h=escapeHeading(level(),getX(),getY(),getZ(),awayHeading,random);
        if(Double.isNaN(h)) {
            tumbling=false;
            ballLeft=rollStill(random);
            return;
        }
        heading=h;
        tumbling=true;
        ballLeft=0;
        float yaw=(float)(Math.toDegrees(h)-90.0);
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    public void uncurl() {
        curled=false;tumbling=false;ballLeft=0;bounces=0;
        grace=GRACE;
    }
    /** One tick of the ball (server): the ball tucks, the push toward the edge, the bounce on landing, the rest, the opening. */
    void tumbleStep() {
        if(grace>0&&!curled) grace--;
        float target=curled?1F:0F;
        if(ballAmount!=target) {
            ballAmount=target>ballAmount?Math.min(target,ballAmount+1F/BALL_TICKS):Math.max(target,ballAmount-1F/BALL_TICKS);
            byte b=(byte)Math.clamp(Math.round(ballAmount*100F),0,100);
            if(entityData.get(BALL)!=b) entityData.set(BALL,b);
        }
        boolean landed=onGround()&&airborne;
        if(curled) {
            if(tumbling) {
                tumbleTicks++;
                if(landed) {
                    var up=bounceFrom(airVelocity,bounces);
                    if(up!=null) {
                        bounces++;
                        setDeltaMovement(up);
                        setOnGround(false);
                        needsSync=true;
                    }
                }
                if(onGround()&&getDeltaMovement().y<=0) {
                    boolean push=tumbleTicks<TUMBLE_MAX&&edgeAhead(level(),getX(),getY(),getZ(),heading);
                    if(push) {
                        var v=pushAlong(heading);
                        setDeltaMovement(v.x,getDeltaMovement().y,v.z);
                        needsSync=true;
                    } else if(getDeltaMovement().horizontalDistance()<AT_REST||tumbleTicks>=TUMBLE_MAX) {
                        tumbling=false;
                        ballLeft=rollStill(random);
                    }
                }
            } else if(--ballLeft<=0) {
                uncurl();
            }
        }
        airborne=!onGround();
        if(airborne) airVelocity=getDeltaMovement();
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        stepMotion();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The roll and the walk follow how far it moved this tick, the same on both sides, so neither is synced. */
    public void stepMotion() {
        rollO=roll;walkO=walk;
        double moved=Math.sqrt((getX()-xo)*(getX()-xo)+(getZ()-zo)*(getZ()-zo));
        walk=curled||ball()>.5F?0F:walkAt(moved);
        if(ball()>.5F) roll=(roll+rollDegrees(moved))%360F;
        gaitO=gait;
        if(walk>0F) gait+=(float)moved;
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if(!curled&&grace<=0&&(tickCount+getId())%SENSE_EVERY==0) {
            var seen=sense();
            if(seen!=null) startled(seen);
        }
        tumbleStep();
        // Stop the throat pulses as soon as the toad starts to tuck.
        if(curled||ballAmount>0||isInWater()||isPassenger()||!isAlive()||(grace<=0&&threat()!=null)) {
            if(peepLeft>0) {
                peepLeft=0;
                entityData.set(PEEP,(byte)0);
            }
            return;
        }
        if(tickCount>=nextPeep) {
            nextPeep=tickCount+rollPeep(random);
            var pos=blockPosition();
            if(level().hasChunkAt(pos)&&(level().isRainingAt(pos)||(level().canSeeSky(pos)&&fogHere.test(level(),pos)))) {
                if(!isSilent())level().playSound(null,getX(),getY(),getZ(),peepVoice(),SoundSource.NEUTRAL,.25F,.95F+random.nextFloat()*.1F);
                peepLeft=PEEP_TICKS;
            }
        }
        if(peepLeft>0) {
            peepLeft--;
            byte at=peepLeft==0?0:(byte)Math.round(100F*(PEEP_TICKS-peepLeft)/PEEP_TICKS);
            if(entityData.get(PEEP)!=at) entityData.set(PEEP,at);
        }
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on the summit rock; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<PebbleToad> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    /** It tumbles down rock and is unhurt: a pebble toad takes no fall damage, whatever the drop. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}

    // ---------------------------------------------------------------- the voices (2.0.6): the peep is SF2-41b-i's

    /** HOOK ({@code pebble_toad.peep}): two tiny rising notes in rain or fog. */
    protected SoundEvent peepVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("pebble_toad","peep");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.PEBBLE_TOAD_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.PEBBLE_TOAD_DEATH;}
    @Override protected float getSoundVolume() {return .3F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
