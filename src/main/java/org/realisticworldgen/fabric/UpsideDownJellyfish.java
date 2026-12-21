package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/** R212. The upside-down jellyfish, Cassiopea, of the mangrove lagoons: it lies bell-down on the soft bed of warm, shallow, sheltered
 *  water with its frilled oral arms held up to the light, where the algae living in them feed it, and pulses its bell slowly
 *  to stir the water over them. Disturbed (a swimmer or a boat coming close, or a blow), it lifts off, drifts a few blocks with
 *  faster pulses, and settles again.
 *
 *  So it has no goals: it is either resting, sinking gently to the bed and holding still there, or drifting for a while, pushed
 *  by a pulse at a time away from what disturbed it and never out of the water. It stings nothing (a swimmer's itch is not
 *  worth the harm), drops nothing, and like every water animal it dries out and dies out of water. Only the drifting is sent
 *  to the client, which times each individual's pulse itself from its UUID, slow at rest and quick in flight. */
public final class UpsideDownJellyfish extends WaterAnimal {
    private static final EntityDataAccessor<Boolean> DRIFTING=SynchedEntityData.defineId(UpsideDownJellyfish.class,EntityDataSerializers.BOOLEAN);
    /** Blocks within which a player or a boat disturbs a resting jellyfish. */
    static final double SHY=2.2,BOAT_SHY=3.2;
    /** Ticks a disturbed jellyfish drifts, least and most, and after settling before a newcomer can lift it again. */
    static final int DRIFT_MIN=50,DRIFT_MAX=90,CALM=40;
    /** Push of one pulse in flight, along its heading and up; sinking per tick; the water's drag per tick in flight and at rest. */
    static final double THRUST=.05,LIFT=.022,SINK=.004,DRAG=.9,REST_DRAG=.8;

    private int drift,calm;
    private boolean crowded;
    private JellyfishLanding landing;
    private double headingX,headingZ;
    /** Client only: where the pulse is in its cycle, 0 to 1, now and last tick. */
    public float pulse,pulseO;
    /** Client only: how far it is into drifting, 0 lying to 1 in flight, now and last tick. The model reads this rather than
     *  the flag itself so that lifting off swells the pulse and the arms' wave over about a second instead of switching them. */
    public float flight,flightO;
    private final JellyfishRest rest;

    public float rest(float partialTicks) {return rest==null?0:rest.pose(partialTicks);}

    public UpsideDownJellyfish(EntityType<? extends UpsideDownJellyfish> type,Level level) {
        super(type,level);
        pulse=pulseO=random.nextFloat();
        rest=level.isClientSide()?new JellyfishRest():null;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4.0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DRIFTING,false);
    }
    public boolean drifting() {return entityData.get(DRIFTING);}

    /** Ticks of one pulse, this individual's own: from 26 to 42 at rest, 10 to 14 in flight. A resting Cassiopea does not lie
     *  still -- it pulses all day to drive water over its arms -- so the rest cycle is a second and a half or two, not three. */
    public int period(boolean drifting) {
        long bits=getUUID().getLeastSignificantBits();
        return drifting?10+(int)Math.floorMod(bits>>>7,5):26+(int)Math.floorMod(bits,17);
    }

    /** Spawned in a bay's water, low enough to lie on its bed, as a surface water animal is. */
    public static boolean checkSpawnRules(EntityType<UpsideDownJellyfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        int sea=level.getSeaLevel();
        return pos.getY()>=sea-13&&pos.getY()<sea&&level.getFluidState(pos).is(FluidTags.WATER);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            boolean moving=drifting();
            rest.tick(level(),position(),tickCount+getId(),!moving&&flight==0&&isInWater()&&canSettle());
            pulseO=pulse;
            pulse+=rest.rate(moving)/period(moving);
            if(pulse>=1) {pulse-=1;pulseO-=1;}
            flightO=flight;
            flight=Math.clamp(flight+Math.clamp((moving?1:0)-flight,-.06F,.06F),0,1);
            return;
        }
        if(!isLocalInstanceAuthoritative()) return;
        var v=getDeltaMovement();
        if(!isInWater()) {
            // Out of the water it is a wet lump: it falls and lies where it lands.
            drift=0;landing=null;setDrifting(false);
            setDeltaMovement(v.x*.5,(v.y-getGravity())*.98,v.z*.5);
            return;
        }
        if(drift>0) {
            drift--;
            double vy=v.y-SINK*.5;double vx=v.x,vz=v.z;
            // Once near the end of a drift, look for a soft landing in
            // the direction of travel. Never steer the resting animal.
            int beat=period(true);
            boolean pulseNow=tickCount%beat==0;
            if(JellyfishLanding.due(drift,beat)&&canSettle()) {
                var others=level().getEntitiesOfClass(UpsideDownJellyfish.class,getBoundingBox().inflate(2.5),
                        other->other!=this&&other.isAlive());
                landing=JellyfishLanding.choose(level(),position(),v,new Vec3(headingX,0,headingZ),
                        end->others.stream().anyMatch(other->other.occupies(end)));
            }
            if(landing!=null&&(!canSettle()||!landing.clear(level(),position(),v)))landing=null;
            if(pulseNow) {
                if(landing!=null) {
                    // A fresh disturbance can lift it again. Keep that impulse.
                    disturbance();
                    if(landing==null)return;
                    var push=landing.push(position(),v,drift,beat);
                    vx+=push.x;vz+=push.z;vy+=push.y;
                } else {
                    if(!waterAhead(headingX,headingZ))turnToWater();
                    vx+=headingX*THRUST;vz+=headingZ*THRUST;vy+=LIFT;
                }
            }
            if(vy>0&&!waterAbove()) vy=0;
            setDeltaMovement(vx*DRAG,vy*DRAG,vz*DRAG);
            if(drift==0) {landing=null;setDrifting(false);calm=CALM;}
        } else {
            setDeltaMovement(v.x*REST_DRAG,Math.max(-.08,v.y-SINK)*REST_DRAG,v.z*REST_DRAG);
            if(calm>0) calm--;
            if(tickCount%4==0) disturbance();
        }
    }
    @Override public void travel(Vec3 input) {move(MoverType.SELF,getDeltaMovement());}

    /** A player or a boat that has just come close, or that is moving fast close by, lifts a resting jellyfish off. */
    private void disturbance() {
        Entity near=null;double best=Double.MAX_VALUE;boolean fast=false;
        for(var e:level().getEntities(this,getBoundingBox().inflate(BOAT_SHY),e->e instanceof Player p&&!p.isSpectator()||e instanceof AbstractBoat)) {
            double reach=e instanceof AbstractBoat?BOAT_SHY:SHY;
            double d=e.distanceToSqr(this);
            if(d>reach*reach||d>=best) continue;
            best=d;near=e;fast=e.getKnownMovement().lengthSqr()>.01;
        }
        boolean arrived=near!=null&&!crowded;
        crowded=near!=null;
        if(near!=null&&(arrived&&calm==0||fast)) lift(near,DRIFT_MIN+random.nextInt(DRIFT_MAX-DRIFT_MIN));
    }
    private boolean canSettle() {
        return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&hurtTime==0
                &&!horizontalCollision&&getScale()==1;
    }
    private boolean occupies(Vec3 end) {
        return position().distanceToSqr(end)<1||landing!=null&&landing.centre().equals(end);
    }
    private void lift(Entity from,int ticks) {
        landing=null;
        double dx=getX()-from.getX(),dz=getZ()-from.getZ(),d=Math.sqrt(dx*dx+dz*dz);
        double angle=d<.01?random.nextDouble()*Math.PI*2:Math.atan2(dz,dx)+(random.nextDouble()-.5)*1.2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        if(!waterAhead(headingX,headingZ)) turnToWater();
        drift=Math.max(drift,ticks);setDrifting(true);
        var v=getDeltaMovement();
        setDeltaMovement(v.x+headingX*THRUST,v.y+(waterAbove()?.09:0),v.z+headingZ*THRUST);
    }
    private void turnToWater() {
        for(int k=0;k<8;k++) {
            double angle=random.nextDouble()*Math.PI*2;
            if(waterAhead(Math.cos(angle),Math.sin(angle))) {headingX=Math.cos(angle);headingZ=Math.sin(angle);return;}
        }
        headingX=headingZ=0;
    }
    private boolean waterAhead(double hx,double hz) {
        return JellyfishLanding.ahead(level(),getBoundingBox(),hx,hz);
    }
    private boolean waterAbove() {
        var at=BlockPos.containing(getX(),getY()+getBbHeight()+.35,getZ());
        return level().hasChunkAt(at)&&level().getFluidState(at).is(FluidTags.WATER);
    }
    private void setDrifting(boolean drifting) {if(drifting()!=drifting) entityData.set(DRIFTING,drifting);}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&isInWater()) {
            var from=source.getEntity()!=null?source.getEntity():level.getNearestPlayer(this,6);
            if(from!=null) lift(from,DRIFT_MAX+random.nextInt(30));
        }
        return hurt;
    }
    @Override protected double getDefaultGravity() {return .08;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.UPSIDE_DOWN_JELLYFISH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.UPSIDE_DOWN_JELLYFISH_DEATH;}
    @Override protected float getSoundVolume() {return .4F;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.3F;}
    /** Lies a little turned from its neighbours: a random heading when it first appears. */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
}
