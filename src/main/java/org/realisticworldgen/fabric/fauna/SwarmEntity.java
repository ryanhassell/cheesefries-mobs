package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.List;

/** SMALL FAUNA 2 (SF2-3, design 2.0.4 item 1). The base of every swarm: ONE server entity with ONE small hitbox standing for a
 *  group, which the client draws as up to {@link SmallFaunaBudget#SWARM_MEMBERS} members cut from the entity's {@link #swarmSeed},
 *  its age and its {@link #flee} alone (nothing per member lives on the server). P1's shrimp swarm is the first subclass
 *  ({@code ShrimpSwarm}, behaviour bit for bit); krill is the next, a moving cloud.
 *
 *  <p>What the base holds, so a subclass writes only its movement, its stock rule and its look: the synced {@link #count} and
 *  {@link #flee}, the seed, the scatter clocks and the one threat look, the food web's say ({@link #takeableBy}, {@link #taken(PathfinderMob,int)}),
 *  the stocked / persistent / saved rules and the saved count, home and bucket flag. A subclass that is bucketable implements
 *  {@code Bucketable} itself and uses {@link #fromBucket}, {@link #bucketCountTag} and {@link #clampCount}.
 *
 *  <p>The {@link Shape} says how the client lays the members out and the server steers the body: {@link Shape.Bed} (the shrimp on
 *  the bed), {@link Shape.Volume} (a cloud on a seeded ellipsoid with a depth band for the day and one for the night) or
 *  {@link Shape.Wall} (SF2-30, the yeti-crab cluster: members fixed on a vertical face, facing it, spaced out on a ring). */
public abstract class SwarmEntity extends WaterAnimal implements MobBehaviour.Prey,Swarm,SmallFauna {
    /** How close a person or a hunter must come to send it off (blocks) and the ticks between looks. */
    public static final double ALARM_REACH=3;
    public static final int THINK_EVERY=20;
    /** A scatter: ticks the drawing takes to spread and regather (flee 1 to 0), how far the swarm runs (blocks) and for how long. */
    public static final int SCATTER_TICKS=40,RUN_TICKS=24;
    public static final double RUN_MIN=2,RUN_MAX=3;
    /** Swarms of the same kind that count as one patch (blocks): a whale lunges through a patch, not one swarm. */
    public static final double PATCH_RADIUS=8;

    private static final EntityDataAccessor<Byte> COUNT=SynchedEntityData.defineId(SwarmEntity.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FLEE=SynchedEntityData.defineId(SwarmEntity.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the shape

    /** How the members of a swarm are laid out round its body: the client's {@code SwarmDraw} and the server's steering read this. */
    public sealed interface Shape permits Shape.Bed,Shape.Volume,Shape.Wall {
        /** Members walk the bed round the body (P1's shrimp): the layout is the look's own. */
        record Bed() implements Shape {}
        /** A moving cloud: members sit on a seeded ellipsoid of half-width {@code width} and half-height {@code height} (blocks) round
         *  the body, and the body keeps to a depth band, one by day and one by night. */
        record Volume(double width,double height,Band day,Band night) implements Shape {
            public Volume {
                if(!(width>0)||!(height>0)) throw new IllegalArgumentException("a volume has a size: "+width+" x "+height);
            }
            public Band band(boolean night) {return night?this.night:day;}
        }
        /** Members fixed on a vertical face (SF2-30, the yeti-crab cluster): they sit on a ring of {@code radius} blocks round the
         *  cluster's centre in the face's plane, each facing the face, and the body must have {@code band} blocks of wall behind it
         *  above and below its centre. The body itself never moves. */
        record Wall(double radius,double band) implements Shape {
            public Wall {
                if(!(radius>0)||!(band>0)) throw new IllegalArgumentException("a wall cluster has a size: "+radius+" x "+band);
            }
        }
        Bed BED=new Bed();
    }
    /** Depths below the water surface (blocks, {@code top <= bottom}) a cloud keeps to. */
    public record Band(double top,double bottom) {
        public Band {
            if(top<0||bottom<top) throw new IllegalArgumentException("a band runs from a depth down to a deeper one: "+top+".."+bottom);
        }
        public boolean contains(double depth) {return depth>=top&&depth<=bottom;}
        /** The depth in the band nearest {@code depth}: where a body at {@code depth} should be heading (itself, when it is inside). */
        public double nearest(double depth) {return Math.clamp(depth,top,bottom);}
        public double centre() {return (top+bottom)/2;}
    }

    // ---------------------------------------------------------------- state

    protected boolean stocked,fromBucket;
    /** Where it was put (its leash centre), or null before its first server step. */
    protected BlockPos home;
    /** Ticks of scatter left (the drawing's regather) and of the run itself, and the bolt's destination. */
    protected int scatter,run;
    protected Vec3 runTo;

    protected SwarmEntity(EntityType<? extends SwarmEntity> type,Level level) {
        super(type,level);
    }

    /** How the members are laid out and the body steered. */
    public abstract Shape shape();
    /** The most members it ever stands for (never more than {@link SmallFaunaBudget#SWARM_MEMBERS} are drawn). */
    public abstract int maxCount();
    /** The food web's id of this swarm as prey ({@code FoodWeb.SHRIMP}); the eats tags decide who may take it. */
    public abstract String foodId();

    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public int getMaxSpawnClusterSize() {return 1;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COUNT,(byte)8);
        data.define(FLEE,(byte)0);
    }

    // ---------------------------------------------------------------- the render contract (2.3)

    /** How many members the swarm stands for. */
    public int count() {return entityData.get(COUNT);}
    public void setCount(int count) {entityData.set(COUNT,(byte)Math.clamp(count,0,maxCount()));}
    @Override public int swarmCount() {return count();}
    /** 0 at rest to 1 in a scatter, easing back to 0 over {@link #SCATTER_TICKS}. */
    @Override public float swarmFlee() {return flee();}
    public float flee() {return entityData.get(FLEE)/100F;}
    /** A number the members' paths are cut from: stable for the animal on server and client alike. */
    @Override public int swarmSeed() {return getUUID().hashCode();}
    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving (the drawing's swim cycle). */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.06F,0F,1F);}

    // ---------------------------------------------------------------- the step

    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) serverStep();else clientStep();
    }
    /** Client only: ticks since the scatter began, or -1 at rest. The synchronised flee comes in tenths (every fourth tick), too coarse
     *  for a flick that lasts a few ticks, so the client counts the ticks itself and re-times only when the sync has drifted from it. */
    private float scatterAge=-1,scatterAgeO=-1;
    private void clientStep() {
        scatterAgeO=scatterAge;
        float flee=flee();
        if(flee<=0F) {scatterAge=-1F;scatterAgeO=-1F;return;}
        float fromFlee=(1F-flee)*SCATTER_TICKS;
        scatterAge=scatterAge<0F||Math.abs(scatterAge+1F-fromFlee)>5F?fromFlee:scatterAge+1F;
    }
    /** The scatter's age in ticks at a partial tick, or -1 when the swarm is at rest. */
    public float scatterAge(float partial) {
        return scatterAge<0F?-1F:scatterAgeO<0F?scatterAge:Mth.lerp(partial,scatterAgeO,scatterAge);
    }
    /** One server tick of its own: the clocks, and one look for something to flee every {@link #THINK_EVERY} ticks (staggered
     *  by the UUID, so a hundred swarms do not all look on one tick). Public so a test drives it without a server. */
    public void serverStep() {
        if(home==null) home=blockPosition();
        if(run>0&&--run==0) runTo=null;
        if(scatter>0) {
            scatter--;
            syncFlee();
            return;
        }
        if(((tickCount+stagger())%THINK_EVERY)!=0) return;
        var threat=nearestThreat();
        if(threat!=null) startScatter(threat.getX(),threat.getZ());
    }
    public BlockPos home() {return home;}
    /** Ticks of scatter left (the drawing's regather) and the bolt's destination, for a test. */
    public int scatterLeft() {return scatter;}
    public Vec3 runTo() {return runTo;}
    private int stagger() {return (getUUID().hashCode()&0x7fffffff)%THINK_EVERY;}

    /** The one box query: a box {@link #ALARM_REACH} round the swarm, alive things that scare it, the nearest first found. */
    private LivingEntity nearestThreat() {
        var box=getBoundingBox().inflate(ALARM_REACH);
        LivingEntity best=null;
        double bestDistance=ALARM_REACH*ALARM_REACH;
        for(var e:level().getEntitiesOfClass(LivingEntity.class,box,this::scares)) {
            double d=e.distanceToSqr(this);
            if(d<=bestDistance) {best=e;bestDistance=d;}
        }
        return best;
    }
    /** A person who is not a spectator, or anything the food web lets eat this swarm. */
    protected boolean scares(LivingEntity e) {
        if(e==this||!e.isAlive()) return false;
        if(e instanceof Player player) return !player.isSpectator();
        return FaunaTags.eats(foodId(),e);
    }

    /** The swarm bolts from a point: it runs two to three blocks the other way and the drawing spreads (flee 1) then regathers. The run
     *  goes to the first of this level, one below, one above that is water. */
    public void startScatter(double fromX,double fromZ) {
        scatter=SCATTER_TICKS;
        run=RUN_TICKS;
        var away=scatterTarget(getX(),getZ(),fromX,fromZ,random.nextFloat()*60F-30F,RUN_MIN+random.nextDouble()*(RUN_MAX-RUN_MIN));
        runTo=null;
        for(int dy:new int[]{0,-1,1}) {
            var cell=BlockPos.containing(away[0],getY()+dy,away[1]);
            if(level().getFluidState(cell).is(FluidTags.WATER)) {runTo=new Vec3(away[0],cell.getY(),away[1]);break;}
        }
        syncFlee();
    }
    /** Pure: where a swarm at (x,z) runs from a threat at (tx,tz): {@code distance} blocks along the line away from it, turned
     *  {@code jitter} degrees; straight east when it is exactly on the threat. */
    public static double[] scatterTarget(double x,double z,double tx,double tz,float jitter,double distance) {
        double dx=x-tx,dz=z-tz;
        double length=Math.hypot(dx,dz);
        double angle=length<1e-6?0:Math.atan2(dz,dx);
        angle+=Math.toRadians(jitter);
        return new double[]{x+Math.cos(angle)*distance,z+Math.sin(angle)*distance};
    }
    private void syncFlee() {
        int tenths=Math.round(10F*scatter/SCATTER_TICKS);
        byte value=(byte)(tenths*10);
        if(entityData.get(FLEE)!=value) entityData.set(FLEE,value);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt&&isAlive()) {
            var from=source.getEntity();
            if(from!=null) startScatter(from.getX(),from.getZ());else startScatter(getX()+1,getZ());
        }
        return hurt;
    }

    // ---------------------------------------------------------------- the steering of a cloud (VOLUME)

    /** Pure: the height a body in a volume should head for. {@code surfaceY} is the water surface over it, {@code y} where it is. The
     *  depth it should be at is the day band's or the night band's nearest depth to its own; a body already inside its band is left
     *  where it is. */
    public static double bandedY(Shape.Volume volume,boolean night,double surfaceY,double y) {
        return surfaceY-volume.band(night).nearest(surfaceY-y);
    }

    // ---------------------------------------------------------------- eaten a few at a time (Prey)

    @Override public boolean takeableBy(PathfinderMob hunter) {
        return takeable(foodId(),FoodWeb.id(hunter),isAlive(),isPassenger(),count());
    }
    /** The take rule, pure: alive, not carried off, some left, and a hunter the food web lets eat {@code foodId}. */
    public static boolean takeable(String foodId,String hunterId,boolean alive,boolean passenger,int count) {
        return alive&&!passenger&&count>0&&FaunaTags.eats(foodId,hunterId);
    }
    /** A meal removes the food web's share of the count (a duck one to two, anything else one to three); the swarm is discarded
     *  when none are left, else it bolts. */
    @Override public void taken(PathfinderMob hunter) {
        taken(hunter,FoodWeb.swarmLoss(FoodWeb.id(hunter),count(),random.nextFloat()));
    }
    /** A meal of exactly {@code n} members. */
    public void taken(PathfinderMob hunter,int n) {remove(n,hunter.getX(),hunter.getZ());}
    /** Takes {@code loss} off the count; at none the swarm is gone, else it bolts from the point. */
    public void remove(int loss,double fromX,double fromZ) {
        int left=Math.max(0,count()-loss);
        if(level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+.1,getZ(),3,.25,.05,.25,0);
        if(left<=0) {setCount(0);discard();return;}
        setCount(left);
        startScatter(fromX,fromZ);
    }

    // ---------------------------------------------------------------- patches (a whale lunges through one)

    /** The swarms of the same entity type within {@code radius} blocks of {@code swarm} (not itself), alive, nearest first. One box
     *  query, never a radius over the level. */
    public static List<SwarmEntity> patch(Level level,SwarmEntity swarm,double radius) {return Swarms.patch(level,swarm,radius);}

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked swarm is never written to a chunk unless something asked it to stay (a bucket, a name tag). */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    public boolean fromBucket() {return fromBucket;}
    public void setFromBucket(boolean value) {fromBucket=value;}
    /** A bucketed swarm is the player's and stays where it is poured: the rule a fish in a bucket follows. */
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}
    /** Writes the count into a bucket item's entity data (the pattern of P1's shrimp bucket). */
    protected void bucketCountTag(net.minecraft.world.item.ItemStack stack) {
        int count=count();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA,stack,
                tag->tag.putInt("Count",count));
    }
    /** A bucket's count made sane for a swarm of at most {@code max}: one to {@code max}. */
    public static int clampCount(int count,int max) {return Math.clamp(count,1,max);}

    // ---------------------------------------------------------------- sounds (silent; a hurt and a death are a fish's)

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return SoundEvents.COD_HURT;}
    @Override protected SoundEvent getDeathSound() {return SoundEvents.COD_DEATH;}

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Count",count());
        output.putBoolean("FromBucket",fromBucket);
        if(home!=null) {output.putInt("HomeX",home.getX());output.putInt("HomeY",home.getY());output.putInt("HomeZ",home.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setCount(clampCount(input.getIntOr("Count",8),maxCount()));
        fromBucket=input.getBooleanOr("FromBucket",false);
        if(input.getIntOr("HomeY",Integer.MIN_VALUE)!=Integer.MIN_VALUE)
            home=new BlockPos(input.getIntOr("HomeX",0),input.getIntOr("HomeY",0),input.getIntOr("HomeZ",0));
    }
}
