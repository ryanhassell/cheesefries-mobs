package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.planet.FlyingFishWater;

/** R348. The flying fish of the warm and temperate open sea. It holds in the top few metres of blue water in a loose school,
 *  and what it does is a flight: a hard burst of the tail, out through the surface, the long pectorals thrown open, and
 *  ten to eighteen blocks of low glide over the water, the lower lobe of its tail dipped and sculling every
 *  time the glide sags, before it drops back in. The trigger is a predator's bow wave, which a boat makes exactly as a
 *  dorado does, and when one goes the school round it goes with it, so a boat crossing open water throws up a fan of them.
 *  At night a light on the water is the other trigger: they come to it and land in the boat that carries it, which is the
 *  easiest fish in the game for anyone who works out why.
 *
 *  It has no goals. It is in one of three states (in the water, in the air, flopping where it came down) and each is a few
 *  lines of arithmetic on its own velocity. The two searches it makes are small and periodic and neither runs while it is
 *  flying: a boat within {@link #SEE} blocks every {@link #LOOK} ticks, with a rider's lantern checked at night
 *  in that same query, and four light samples around its head. A lantern draws a single fish. A bow wave wakes
 *  the school once, on breaking the surface, by a single query of its own kind within
 *  {@link #SCHOOL} blocks. A tail about to touch the water checks only its own contact for a boat. */
public final class FlyingFish extends WaterAnimal implements Mind.Holder {
    /** In the water, in the air, or flopping on whatever it came down on. */
    public enum Action {WATER,AIR,FLOP}
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(FlyingFish.class,EntityDataSerializers.BYTE);
    /** Sent, where the jellyfish's pulse was not, because the sculling tail tip is a motion a player is meant to read from
     *  the boat and it is far too quick for the client to guess at from the state alone. */
    private static final EntityDataAccessor<Boolean> SCULLING=SynchedEntityData.defineId(FlyingFish.class,EntityDataSerializers.BOOLEAN);

    /** Blocks within which a moving boat is a predator, and the blocks a launch wakes. */
    public static final double SEE=9,SCHOOL=7;
    /** Ticks between one look for a boat and the next. */
    public static final int LOOK=10;
    /** Squared blocks a tick a boat must be making for its bow wave to lift a school: about .14 a tick, a rowed boat. */
    public static final double BOAT_WAY=.02;
    /** Block light at the fish's own head that draws it at night, and the blocks out it samples to find which way it lies. */
    public static final int LIGHT=7;
    public static final double LIGHT_STEP=4;
    /** The launch: blocks a tick along the heading, and up out of the water. */
    public static final double SPEED=.34,UP=.30;
    /** The glide: what it loses to gravity a tick, what it keeps of its speed, and the ticks and blocks one flight may last. */
    public static final double SINK=.0092,KEEP=.994;
    public static final int FLIGHT_MAX=80;
    public static final double REACH_MIN=10,REACH_MAX=18;
    /** A scull: the blocks over the water at which a dipped tail tip still reaches it, what one beat gives back, how long the
     *  beat shows, and how many a fish has in a flight. */
    public static final double SCULL_HEIGHT=.35,SCULL_LIFT=.052,SCULL_SPEED=1.035;
    // Lower-lobe contact on the eleven-unit rig, relative to the fish's feet.
    public static final double SCULL_AFT=.43,SCULL_GAP=.035;
    public static final int SCULL_SHOW=5,SCULLS=3;
    /** Ticks after a flight before the same fish will go up again. */
    public static final int REST=70;
    /** The band it holds in, in blocks under the surface, and the deep it drops to when it feeds or is startled. A flying
     *  fish is an animal of the top few metres, but the top few metres is a BAND it drifts within and not a ceiling it
     *  sticks to: it must be able to swim down, and it must have reasons to. */
    public static final double BAND_MIN=.9,BAND_MAX=4.5,DEEP_MIN=6,DEEP_MAX=12;
    /** The most of a block a tick the fish adds to its own rise or fall to reach the depth it wants. */
    public static final double HOLD=.022;
    /** Ticks one chosen depth lasts, least and most, and the ticks a startled or feeding fish stays deep. */
    public static final int DEPTH_MIN=80,DEPTH_MAX=240,DEEP_FOR=140;

    private FlyingFishFlight flight;
    private int scullShow,launchIn,rest,wander,depthFor;
    private double headingX=1,headingZ,wantDepth;
    private AbstractBoat carried,lantern;
    private double carryX,carryZ;
    /** Client only: how far it is into the glide, the scull and the flop, 0 to 1, now and last tick. */
    public float glide,glideO,scull,scullO,flop,flopO;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.FLYING_FISH,random);return mind;}
    public FlyingFish(EntityType<? extends FlyingFish> type,Level level) {
        super(type,level);
        wander=random.nextInt(40);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        chooseDepth();
        depthFor=random.nextInt(DEPTH_MAX);
    }

    /** The next depth this fish will hold, and for how long. Most of the time it is somewhere in the band just under the
     *  surface; one time in four it drops away to feed, because what it eats is deeper, and by day it holds deeper still --
     *  which is the other half of why a light on the water at night works at all. */
    private void chooseDepth() {
        boolean deep=random.nextInt(4)==0;
        double day=level().isBrightOutside()?1.6:1;
        wantDepth=deep?DEEP_MIN+random.nextDouble()*(DEEP_MAX-DEEP_MIN)
                :(BAND_MIN+random.nextDouble()*(BAND_MAX-BAND_MIN))*day;
        depthFor=DEPTH_MIN+random.nextInt(DEPTH_MAX-DEPTH_MIN);
    }
    /** Down, and stay down: what a startled fish does when it has not the breath to fly, and what one does after a flight. */
    private void goDeep() {
        wantDepth=DEEP_MIN+random.nextDouble()*(DEEP_MAX-DEEP_MIN);
        depthFor=DEEP_FOR+random.nextInt(DEEP_FOR);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3.0).add(Attributes.MOVEMENT_SPEED,.9);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,(byte)Action.WATER.ordinal());
        data.define(SCULLING,false);
    }
    public Action action() {return Action.values()[Math.clamp(entityData.get(ACTION),(byte)0,(byte)(Action.values().length-1))];}
    public boolean sculling() {return entityData.get(SCULLING);}
    private void setAction(Action action) {if(action()!=action) entityData.set(ACTION,(byte)action.ordinal());}
    private void setSculling(boolean sculling) {if(sculling()!=sculling) entityData.set(SCULLING,sculling);}
    /** Blocks flown so far in this flight: what the tests read. */
    public double flown() {return flight==null?0:flight.flown();}

    /** The coarse gate is the biome's spawner list, which is every warm and temperate ocean; the fine one is here. Near the
     *  surface, in the sea's own water, and in water {@link FlyingFishWater} calls a flying fish's, read on a planet of this
     *  mod from the model's own temperature and depth at that column. Off one (a vanilla world, another mod's dimension) the
     *  model is absent and the water and the depth are the whole rule, so the fish still behaves rather than never spawning. */
    public static boolean checkSpawnRules(EntityType<FlyingFish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(!surfaceWater(level,pos)) return false;
        var planet=PlanetWater.model(level);
        return planet==null||FlyingFishWater.water(planet.column(pos.getX(),pos.getZ()),planet.config.seaLevel());
    }

    /** Shared by planet placement and vanilla biome fallback. */
    public static boolean surfaceWater(LevelAccessor level,BlockPos pos) {
        int sea=level.getSeaLevel();
        return pos.getY()<=sea&&pos.getY()>=sea-6&&level.getFluidState(pos).is(FluidTags.WATER);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(scullShow>0&&--scullShow==0) setSculling(false);
        if(flight!=null) {advanceFlight();return;}
        if(action()==Action.FLOP) flopping();
        else inWater();
    }
    /** The client eases the glide and the scull rather than switching them, so the fins open over about a third of a second
     *  and the sculling tip fades in and out instead of snapping on. */
    private void ease() {
        glideO=glide;scullO=scull;flopO=flop;
        float wantGlide=action()==Action.AIR?1:0,wantScull=sculling()?1:0,wantFlop=action()==Action.FLOP?1:0;
        glide=Math.clamp(glide+Math.clamp(wantGlide-glide,-.16F,.16F),0,1);
        scull=Math.clamp(scull+Math.clamp(wantScull-scull,-.34F,.34F),0,1);
        flop=Math.clamp(flop+Math.clamp(wantFlop-flop,-.12F,.12F),0,1);
    }

    /** In the water: it holds at a depth it has chosen, wanders, and watches for what would lift it.
     *
     *  Second pass, from play. The first version asked {@code surfaceGap()<.6}, and surfaceGap walked up in WHOLE BLOCKS:
     *  the answer was 0 only once the fish's own block was already air, so on every other tick it was handed a push UP.
     *  There was no target depth anywhere in the animal, only a ceiling, and the sea's surface filled with fish while the
     *  water under them stayed empty. It now holds a depth it chooses for itself and steers to it, which means it can swim
     *  DOWN -- and it is given reasons to: it feeds deep, it goes deep when something startles it and it cannot fly, and it
     *  goes deep after every flight rather than bobbing where it landed. */
    private void inWater() {
        if(!isInWater()) {land();return;}
        if(rest>0) rest--;
        if(--depthFor<=0) chooseDepth();
        var v=getDeltaMovement();
        // The surface of the open sea is sea level, which is one field read rather than a walk up the water column, and
        // this animal lives nowhere else. Depth is positive downwards, so a fish shallower than it wants is pushed DOWN.
        double depth=level().getSeaLevel()-getY();
        double up=Math.clamp((depth-wantDepth)*.014,-HOLD,HOLD);
        if(depth<.35) up=-HOLD;
        if(--wander<=0) {
            wander=30+random.nextInt(50);
            double angle=Mth.atan2(headingZ,headingX)+(random.nextDouble()-.5)*1.6;
            headingX=Math.cos(angle);headingZ=Math.sin(angle);
        }
        setDeltaMovement((v.x+headingX*.012)*.86,(v.y+up)*.8,(v.z+headingZ*.012)*.86);
        faceHeading();
        if(launchIn>0&&--launchIn==0) {launch(false);return;}
        // R433: what it sees coming through the water -- a swimmer, an orca -- sends it up and away as a bow wave does,
        // or down when it has no flight left in it; its school goes with it.
        mind().tick(this);
        if(mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at&&at.distanceTo(position())<mind().flightFrom(this,mind().threat())) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.max(1e-3,Math.sqrt(dx*dx+dz*dz));
            double angle=Mth.atan2(dz/d,dx/d)+(random.nextDouble()-.5)*.8;
            headingX=Math.cos(angle);headingZ=Math.sin(angle);
            if(rest==0) {launch(true);return;}
            goDeep();
        }
        if(rest>0) return;
        if((tickCount+getId())%LOOK!=0) return;
        boolean nightLook=(tickCount+getId())%(LOOK*2)==0&&!level().isBrightOutside();
        checkBoats(nightLook);
        if(nightLook&&flight==null) toTheLight();
    }

    private boolean canFollowLight() {
        return !isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1&&launchIn==0
                &&FlyingFishLantern.calm(level().isBrightOutside(),hurtTime>0,
                        hasCustomName()||isPersistenceRequired(),mind().fear());
    }

    /** One boat query. A bow wave always wins, even over a nearer lantern. */
    private void checkBoats(boolean nightLook) {
        AbstractBoat best=null,lamp=null;
        double near=Double.MAX_VALUE,lightDistance=Double.MAX_VALUE;
        for(var e:level().getEntities(this,getBoundingBox().inflate(SEE),e->e instanceof AbstractBoat)) {
            var boat=(AbstractBoat)e;
            double d=boat.distanceToSqr(this);
            if(boat.getKnownMovement().horizontalDistanceSqr()>BOAT_WAY) {
                if(d<near) {near=d;best=boat;}
            } else if(nightLook&&best==null&&d<lightDistance&&canFollowLight()
                    &&FlyingFishLantern.inRange(position(),deck(boat))
                    &&FlyingFishLantern.lit(boat)) {
                lamp=boat;
                lightDistance=d;
            }
        }
        if(best!=null) {
            // Away from the boat and forward along its own course, so a school fans out ahead of it rather than scattering back.
            var way=best.getKnownMovement();
            double dx=getX()-best.getX(),dz=getZ()-best.getZ();
            double angle=Mth.atan2(way.z+dz*.6,way.x+dx*.6)+(random.nextDouble()-.5)*1.1;
            headingX=Math.cos(angle);headingZ=Math.sin(angle);
            launch(true);
            return;
        }
        if(lamp!=null&&FlyingFishLantern.clear(level(),position(),deck(lamp))) {
            var way=lamp.position().subtract(position()).multiply(1,0,1).normalize();
            headingX=way.x;headingZ=way.z;
            launch(false); // A single curious fish, no school alarm.
            if(flight!=null)lantern=lamp;
        }
    }

    static boolean onDeck(AABB fish,AABB hull) {
        return Math.abs(fish.minY-hull.maxY)<1e-5&&fish.maxX>hull.minX&&fish.minX<hull.maxX
                &&fish.maxZ>hull.minZ&&fish.minZ<hull.maxZ;
    }

    private static Vec3 deck(AbstractBoat boat) {
        return new Vec3(boat.getX(),boat.getBoundingBox().maxY,boat.getZ());
    }
    /** At night, a lantern or a torch out on the water. The fish reads the block light at its own head, and only if there is
     *  any to speak of does it read four samples round it and go up towards the brightest: five lookups, once a second at
     *  most, and none at all by day. */
    private void toTheLight() {
        int lit=level().getBrightness(LightLayer.BLOCK,blockPosition());
        if(lit<LIGHT) return;
        double bestX=0,bestZ=0;int best=lit;
        for(int k=0;k<4;k++) {
            double dx=k==0?LIGHT_STEP:k==1?-LIGHT_STEP:0,dz=k==2?LIGHT_STEP:k==3?-LIGHT_STEP:0;
            var sample=BlockPos.containing(getX()+dx,getY(),getZ()+dz);
            if(!level().hasChunk(sample.getX()>>4,sample.getZ()>>4))continue;
            int light=level().getBrightness(LightLayer.BLOCK,sample);
            if(light>best) {best=light;bestX=dx;bestZ=dz;}
        }
        if(best<=lit) return;
        double d=Math.sqrt(bestX*bestX+bestZ*bestZ);
        headingX=bestX/d;headingZ=bestZ/d;
        launch(true);
    }

    // Stay folded while rising. A wet fish that switches straight to AIR
    // would skip travel and land again before it ever moved.
    private void launch(boolean wake) {
        if(flight!=null||isNoAi()||isPassenger()||!isAlive()) return;
        boolean lead=wake&&launchIn==0;
        launchIn=0;
        double reach=REACH_MIN+random.nextDouble()*(REACH_MAX-REACH_MIN);
        flight=new FlyingFishFlight(headingX,headingZ,reach,lead,this::freeWater);
        faceHeading();
    }

    private boolean freeWater(Vec3 tip) {
        return level().getEntities(this,AABB.ofSize(tip,.36,.5,.36),e->e instanceof AbstractBoat).isEmpty();
    }

    private void breakSurface(boolean wake) {
        setAction(Action.AIR);
        // One breaking wave per school, even when the whole group takes flight.
        if(wake) playSound(AtmosphereContent.voice("flyingfish","break"),.44F,.97F+random.nextFloat()*.12F);
        if(!wake) return;
        for(var e:level().getEntities(this,getBoundingBox().inflate(SCHOOL),e->e instanceof FlyingFish f&&f.action()==Action.WATER&&f.launchIn==0&&f.rest==0)) {
            var other=(FlyingFish)e;
            if(other.flight!=null) {other.flight.joinSchool();continue;}
            double angle=Mth.atan2(headingZ,headingX)+(random.nextDouble()-.5)*.9;
            other.headingX=Math.cos(angle);other.headingZ=Math.sin(angle);
            other.launchIn=1+random.nextInt(5);
        }
    }

    private void advanceFlight() {
        boolean aloft=flight.airborne(),wet=isInWater();
        Vec3 aim=null;
        if(lantern!=null) {
            // Once clear of the water the trajectory is ballistic, even if the rider leaves.
            if(lantern.level()!=level()||!canFollowLight()||!FlyingFishLantern.lit(lantern)
                    ||(!wet&&!FlyingFishLantern.clear(level(),position(),deck(lantern)))) {
                // If the last push just cleared the water, drop the few
                // centimetres back under it without showing a deck flop.
                flight=null;
                lantern=null;
                setXRot(0);
                if(!isPassenger()&&!isVehicle())setDeltaMovement(0,wet?0:-.08,0);
                rest=REST;
                goDeep();
                return;
            }
            if(!wet)aim=deck(lantern);
        }
        var step=isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isRemoved()
                ?flight.next(level(),position(),getDeltaMovement(),wet,getScale(),aim):null;
        if(step==null) {
            // Preserve normal water re-entry. A blocked run or unloaded edge
            // must not carry the previous push into the next travel tick.
            if(!aloft||!wet) setDeltaMovement(Vec3.ZERO);
            land();
            return;
        }
        if(!aloft&&flight.airborne()) {
            lantern=null;
            breakSurface(flight.leadsSchool());
        }
        var v=step.velocity();
        if(v.lengthSqr()==0) {setDeltaMovement(Vec3.ZERO);return;}
        float yaw=(float)(Mth.atan2(v.z,v.x)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        setXRot((float)Math.clamp(-Mth.atan2(v.y,v.horizontalDistance())*Mth.RAD_TO_DEG,-55,55));
        setDeltaMovement(v);
        move(MoverType.SELF,step.motion());
        // It came down on something that is not water: a deck, a shore, a block. Looked at only on a collision.
        if(verticalCollision||horizontalCollision) {
            // A bump against the side or adjacent pier is not a landing.
            if(verticalCollision&&step.motion().y<0) {
                for(var e:level().getEntities(this,getBoundingBox().inflate(.01),
                        e->e instanceof AbstractBoat&&onDeck(getBoundingBox(),e.getBoundingBox()))) {
                    carried=(AbstractBoat)e;
                    carryX=getX()-carried.getX();
                    carryZ=getZ()-carried.getZ();
                    break;
                }
            }
            land();
            return;
        }
        if(step.splash()!=null&&level() instanceof ServerLevel sea) {
            var tip=step.splash();
            scullShow=SCULL_SHOW;
            setSculling(true);
            sea.sendParticles(ParticleTypes.SPLASH,tip.x,tip.y+.01,tip.z,3,.04,.01,.04,.025);
        }
    }
    /** Back in the water, or down on whatever it hit. */
    private void land() {
        flight=null;
        lantern=null;
        setXRot(0);
        if(isInWater()) {
            setAction(Action.WATER);rest=REST+random.nextInt(60);
            carried=null;
            setDeltaMovement(getDeltaMovement().scale(.35));
            // A fish that has just been chased out of the water does not bob where it landed: it goes down.
            goDeep();
        } else setAction(Action.FLOP);
        setSculling(false);scullShow=0;
    }
    /** In the boat, which is where a player wanted it. It flops, it rides where the boat goes, and out of the water it dries
     *  out and dies as every fish of this game does, so what is left in the bilge is the catch. */
    private void flopping() {
        if(isInWater()) {land();return;}
        if(carried!=null&&!carried.isRemoved()&&carried.level()==level()&&distanceToSqr(carried)<4) {
            // The hull bottom plus .15 lies below the waterline of a floating boat.
            setPos(carried.getX()+carryX,carried.getBoundingBox().maxY,carried.getZ()+carryZ);
            setDeltaMovement(Vec3.ZERO);
        } else {
            // Nothing is moved here: travel() does the moving for every state but the flight, so a second move would give a
            // flopping fish twice the velocity it has.
            carried=null;
            var v=getDeltaMovement();
            setDeltaMovement(v.x*.7,(v.y-getGravity())*.98,v.z*.7);
        }
        if((onGround()||carried!=null)&&random.nextInt(14)==0) {
            setDeltaMovement(getDeltaMovement().add((random.nextDouble()-.5)*.14,.18,(random.nextDouble()-.5)*.14));
            setYRot(getYRot()+(random.nextFloat()-.5F)*60);
            playSound(AtmosphereContent.voice("flyingfish","flop"),.2F,1F+random.nextFloat()*.12F);
        }
    }

    private void faceHeading() {
        float yaw=(float)(Mth.atan2(headingZ,headingX)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    @Override public void travel(Vec3 input) {
        // A run-up and its glide each supply exactly one move in advanceFlight.
        if(flight==null&&action()!=Action.AIR) move(MoverType.SELF,getDeltaMovement());
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&flight==null&&isInWater()&&action()==Action.WATER) {
            var from=source.getEntity();
            double dx=from!=null?getX()-from.getX():random.nextDouble()-.5,dz=from!=null?getZ()-from.getZ():random.nextDouble()-.5;
            double d=Math.max(.01,Math.sqrt(dx*dx+dz*dz));
            headingX=dx/d;headingZ=dz/d;
            // Startled: it flies if it has the breath for it and dives if it has not. Either way it does not stay put.
            if(rest==0) launch(true); else goDeep();
        }
        return hurt;
    }
    @Override protected double getDefaultGravity() {return .08;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("flyingfish","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("flyingfish","death");}
    @Override protected float getSoundVolume() {return .3F;}
    @Override public float getVoicePitch() {return super.getVoicePitch();}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
}
