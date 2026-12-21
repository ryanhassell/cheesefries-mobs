package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/** SMALL FAUNA 2.17 (SF2-23). The BRINE SHRIMP SWARM: Artemia, the "sea monkeys" of salt lakes, tiny orange-red shrimp coloured by the
 *  carotenoid-rich algae they eat (the pigment that turns flamingos pink), swimming belly up with beating legs in brine too salty for
 *  fish. ONE server entity with ONE hitbox of {@link #WIDTH} x {@link #HEIGHT} stands for {@link #COUNT_MIN} to {@link #COUNT_MAX} shrimp,
 *  all of them drawn ({@link #DRAW_CAP}; the client's {@code SwarmDraw.volume}) from the entity's seed, its age, flee and filtering pose. A
 *  {@link SwarmEntity} of shape {@link SwarmEntity.Shape.Volume}.
 *
 *  <ul>
 *  <li><b>Near the surface.</b> The middle of the cloud rides {@link #MIN_CENTRE_DEPTH} to {@link #MAX_CENTRE_DEPTH} under the surface (cut
 *      to stay clear of the bed in the one-block brine of a salar), moving up or down at {@link #RISE} a tick ({@link #targetCentreY}).</li>
 *  <li><b>Slow wandering</b> within {@link #HOME_RADIUS} blocks of the place it was put: a new spot every {@link #WANDER_MIN} to
 *      {@link #WANDER_MAX} ticks, chosen at random (never the same spot twice running, so a hundred swarms spread out), reached at
 *      {@link #WANDER_SPEED} a tick. No pathfinder: one velocity a tick.</li>
 *  <li><b>Filter.</b> In sunlit shallows the swarm pauses to fan algae from the water. No resources are consumed.</li>
 *  <li><b>Scatter</b> (the base's). A person or a flamingo within {@link #ALARM_REACH} blocks sends the cloud two to three blocks away and
 *      the drawing spreads and regathers over {@link #SCATTER_TICKS} ticks.</li>
 *  <li><b>Taken.</b> A flamingo's filter-feed takes {@link #FEED_MIN} to {@link #FEED_MAX} shrimp ({@link #feedLoss}); the swarm is gone at none.</li>
 *  <li><b>Soda hardy.</b> It is in {@code #realistic_worldgen:soda_hardy}: natron and soda water never poison it.</li>
 *  <li><b>Bucketable.</b> A water bucket takes the whole swarm, the count kept.</li>
 *  <li><b>Bounded.</b> Stocked, not persistent, never saved unless a bucket or a name tag asked it to stay.</li>
 *  </ul>
 *  Render contract (2.3 and 2.17): {@link #count}, {@link #flee}, {@link #swarmSeed}, {@link #filtering}. The renderer flips every member belly up. */
public final class BrineShrimpSwarm extends SwarmEntity implements Bucketable {
    /** 2.17: six to sixteen shrimp, all drawn. */
    public static final int COUNT_MIN=6,COUNT_MAX=16,DRAW_CAP=16;
    /** The hitbox, the 2.1 size: a cloud .8 wide and .3 high. */
    public static final float WIDTH=.8F,HEIGHT=.3F;
    /** Near the surface: the depths of the cloud's middle the swarm keeps to (the same band by day and by night). */
    public static final double MIN_CENTRE_DEPTH=HEIGHT/2.0+.05,MAX_CENTRE_DEPTH=.7;
    /** The cloud's shape ({@link BrineShrimpShape}, which the client model and the studio read without starting this entity). */
    public static final Shape.Volume SHAPE=BrineShrimpShape.VOLUME;
    /** Blocks a tick it rises or sinks to its depth. */
    public static final double RISE=.02;
    /** The farthest (blocks) it wanders from where it was put (2.17: "within 6 of its point"). */
    public static final double HOME_RADIUS=6;
    /** A wander is a spot at most this far from here, reached at this many blocks a tick, thought of every {@code WANDER_MIN..WANDER_MAX} ticks. */
    public static final double WANDER_REACH=2.5,WANDER_SPEED=.025;
    public static final int WANDER_MIN=60,WANDER_MAX=160,WANDER_TRIES=4;
    /** The bolt of a scatter (blocks a tick). */
    public static final double SCATTER_SPEED=.1;
    /** A flamingo's filter-feed takes this many shrimp (2.17: "2-4 per feed"). */
    public static final int FEED_MIN=2,FEED_MAX=4;
    public static final double MAX_HEALTH=2,MOVEMENT_SPEED=.1;
    /** How far the column is looked at (blocks up and down). */
    public static final int PROBE_RANGE=8;

    /** The surface and the bed of the column it is in, last looked at; NaN before the first look. */
    private double surfaceY=Double.NaN,bedY=Double.NaN;
    /** TEST ONLY: {@link #setColumn} fixes the column, and the server's own look leaves it alone. */
    private boolean locked;
    private Vec3 wanderTo;
    private int wanderIn;
    private static final EntityDataAccessor<Boolean> FILTERING=
            SynchedEntityData.defineId(BrineShrimpSwarm.class,EntityDataSerializers.BOOLEAN);
    private final BrineShrimpFilter filter=new BrineShrimpFilter();
    private float fanO,fan;

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FILTERING,false);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            fanO=fan;
            fan=Mth.approach(fan,entityData.get(FILTERING)?1F:0F,.125F);
        }
    }
    public float filtering(float partial) {return flee()>0?0:Mth.lerp(partial,fanO,fan);}

    public BrineShrimpSwarm(EntityType<? extends BrineShrimpSwarm> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public Shape shape() {return SHAPE;}
    @Override public int maxCount() {return COUNT_MAX;}
    @Override public String foodId() {return FoodWeb.BRINE_SHRIMP;}
    /** A swarm of brine shrimp is a snack: the food web's .08. */
    @Override public float worth() {return .08F;}
    @Override public boolean isPushable() {return false;}

    // ---------------------------------------------------------------- the render contract

    /** How many members the client draws: all of them (never more than {@link #DRAW_CAP}). */
    public int drawn() {return drawnOf(count());}
    public static int drawnOf(int count) {return Math.clamp(count,0,DRAW_CAP);}

    // ---------------------------------------------------------------- the depth (pure)

    /** Pure: the depth range the middle of the cloud may sit at in a column {@code columnDepth} deep (surface minus bed): the swarm's own
     *  band, with its deepest depth cut so the cloud never rests in the bed (half its height clear), and never above the top of the band. */
    public static Band effectiveBand(double columnDepth) {
        double bottom=Math.max(MIN_CENTRE_DEPTH,Math.min(MAX_CENTRE_DEPTH,columnDepth-HEIGHT/2.0));
        return new Band(MIN_CENTRE_DEPTH,bottom);
    }
    /** Pure: the height the middle of the cloud heads for: where it is when inside the band, else the nearest edge of it. */
    public static double targetCentreY(double surfaceY,double bedY,double centreY) {
        return surfaceY-effectiveBand(surfaceY-bedY).nearest(surfaceY-centreY);
    }

    // ---------------------------------------------------------------- the wandering (pure)

    /** Pure: inside the leash. */
    public static boolean withinHome(double homeX,double homeZ,double x,double z) {
        return Math.hypot(x-homeX,z-homeZ)<=HOME_RADIUS;
    }
    /** Pure: farther from home than the leash plus the longest scatter run, where a wander can no longer reach a spot inside the leash. */
    public static boolean adrift(double homeX,double homeZ,double x,double z) {
        return Math.hypot(x-homeX,z-homeZ)>HOME_RADIUS+RUN_MAX;
    }
    /** Pure: the velocity of a cloud at (x, centreY, z) heading for the wander spot ({@code toX},{@code toZ}) at {@code speed} and for
     *  {@code targetCentreY} at most {@link #RISE} a tick; it stops short of the spot rather than overshooting it. */
    public static Vec3 velocity(double x,double centreY,double z,double toX,double toZ,double speed,double targetCentreY) {
        double dx=toX-x,dz=toZ-z,len=Math.hypot(dx,dz);
        double pull=Math.min(len,speed);
        double vx=len<1e-9?0:dx/len*pull,vz=len<1e-9?0:dz/len*pull;
        return new Vec3(vx,Math.clamp(targetCentreY-centreY,-RISE,RISE),vz);
    }
    /** A spot within {@link #WANDER_REACH} of here and inside the leash that is water at the cloud's height, from {@link #WANDER_TRIES}
     *  random candidates; null after the tries find none (the swarm then lets the next look pick again). Public for the tests. */
    public Vec3 pickWander(RandomSource random) {
        if(home==null) home=blockPosition();
        if(adrift(home.getX()+.5,home.getZ()+.5,getX(),getZ())) home=blockPosition();
        double cx=home.getX()+.5,cz=home.getZ()+.5;
        for(int i=0;i<WANDER_TRIES;i++) {
            double angle=random.nextDouble()*Mth.TWO_PI,radius=Math.sqrt(random.nextDouble())*WANDER_REACH;
            double x=getX()+Math.cos(angle)*radius,z=getZ()+Math.sin(angle)*radius;
            if(!withinHome(cx,cz,x,z)) continue;
            var cell=BlockPos.containing(x,centreY(),z);
            if(!level().hasChunkAt(cell)||!level().getFluidState(cell).is(FluidTags.WATER)) continue;
            return new Vec3(x,centreY(),z);
        }
        return null;
    }
    public Vec3 wanderTo() {return wanderTo;}

    // ---------------------------------------------------------------- the steering

    /** Test seam and the server's own look: tell it where the column is (surface and bed heights). */
    public void setColumn(double surfaceY,double bedY) {
        this.surfaceY=surfaceY;this.bedY=bedY;
        locked=true;
    }
    public double surfaceY() {return surfaceY;}
    public double bedY() {return bedY;}
    /** The height of the middle of the cloud. */
    public double centreY() {return getY()+HEIGHT/2.0;}

    /** One server tick: the base's clocks and (scatter) look, then a look at the column every {@link #THINK_EVERY} ticks (staggered by the UUID)
     *  and the velocity for this tick. Public so a test drives it without a server. */
    @Override public void serverStep() {
        super.serverStep();
        boolean sample=!locked&&((tickCount+Math.floorMod(swarmSeed(),THINK_EVERY))%THINK_EVERY==0||Double.isNaN(surfaceY));
        boolean wet=sample&&look();
        boolean check=sample&&filter.needsLook();
        boolean safe=(filter.active()||check)&&scatterLeft()==0&&run==0&&hurtTime==0&&isAlive()&&isInWater()
                &&!isNoAi()&&!isVehicle()&&!isPassenger()&&!isLeashed()&&!horizontalCollision&&!verticalCollision
                &&getDeltaMovement().lengthSqr()<.05*.05&&withinHome(home.getX()+.5,home.getZ()+.5,getX(),getZ());
        double depth=surfaceY-centreY();
        boolean pool=check&&wet&&safe&&depth>=MIN_CENTRE_DEPTH-1e-6&&depth<=MAX_CENTRE_DEPTH+1e-6
                &&BrineShrimpFilter.pool(level(),getBoundingBox(),Mth.floor(surfaceY),surfaceY-bedY,level().isBrightOutside());
        boolean feeding=filter.step(safe,check,pool,depth,swarmSeed());
        if(feeding!=entityData.get(FILTERING)) entityData.set(FILTERING,feeding);
        steer();
    }
    private boolean look() {
        var l=level();
        var cell=BlockPos.containing(getX(),centreY(),getZ());
        if(!l.hasChunkAt(cell)||!l.getFluidState(cell).is(FluidTags.WATER)) return false;   // out of the water: keep the last column
        var top=cell;
        for(int i=0;i<PROBE_RANGE&&l.getFluidState(top.above()).is(FluidTags.WATER);i++) top=top.above();
        var bottom=cell;
        for(int i=0;i<PROBE_RANGE&&l.getFluidState(bottom.below()).is(FluidTags.WATER);i++) bottom=bottom.below();
        surfaceY=top.getY()+l.getFluidState(top).getHeight(l,top);
        bedY=bottom.getY();
        return true;
    }
    /** Sets this tick's velocity: the scatter's bolt, else the slow wander and the rise or sink to its depth. */
    public void steer() {
        if(home==null) home=blockPosition();
        if(Double.isNaN(surfaceY)) return;
        double target=targetCentreY(surfaceY,bedY,centreY());
        if(run>0&&runTo!=null) {
            var to=runTo.subtract(getX(),centreY(),getZ());
            double len=Math.hypot(to.x,to.z);
            var v=velocity(getX(),centreY(),getZ(),runTo.x,runTo.z,SCATTER_SPEED,target);
            setDeltaMovement(len<.05?new Vec3(0,v.y,0):v);
            return;
        }
        if(filter.active()&&scatterLeft()==0) {
            setDeltaMovement(velocity(getX(),centreY(),getZ(),getX(),getZ(),0,surfaceY-filter.depth()));
            return;
        }
        if(horizontalCollision) wanderTo=null;
        if(--wanderIn<=0||wanderTo==null) {
            wanderIn=WANDER_MIN+random.nextInt(WANDER_MAX-WANDER_MIN+1);
            wanderTo=pickWander(random);
        }
        if(wanderTo==null) {
            setDeltaMovement(velocity(getX(),centreY(),getZ(),getX(),getZ(),0,target));
            return;
        }
        setDeltaMovement(velocity(getX(),centreY(),getZ(),wanderTo.x,wanderTo.z,WANDER_SPEED,target));
        if(Math.hypot(wanderTo.x-getX(),wanderTo.z-getZ())<.05) wanderTo=null;
    }
    /** The cloud swims on its own velocity, no drag and no gravity (the steering set it). */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        var v=getDeltaMovement();
        move(MoverType.SELF,v);
        setDeltaMovement(v);
    }

    // ---------------------------------------------------------------- taken

    /** Pure: how many shrimp a flamingo's feed takes: {@link #FEED_MIN} to {@link #FEED_MAX} (roll in [0,1)), never more than are there. */
    public static int feedLoss(int count,float roll) {
        int loss=FEED_MIN+(int)(Math.clamp(roll,0F,.999999F)*(FEED_MAX-FEED_MIN+1));
        return Math.max(0,Math.min(loss,count));
    }
    /** Pure: how many shrimp a meal by {@code hunterId} removes: a flamingo's filter-feed 2 to 4 ({@link #feedLoss}), anything else the food web's
     *  share ({@link FoodWeb#swarmLoss}). */
    public static int lossFor(String hunterId,int count,float roll) {
        return FoodWeb.FLAMINGO.equals(hunterId)?feedLoss(count,roll):FoodWeb.swarmLoss(hunterId,count,roll);
    }
    /** A meal: a flamingo takes 2 to 4, anything else the food web's share ({@link #lossFor}). */
    @Override public void taken(PathfinderMob hunter) {
        taken(hunter,lossFor(FoodWeb.id(hunter),count(),random.nextFloat()));
    }

    // ---------------------------------------------------------------- where it comes from

    /** Six to sixteen, evenly. */
    public static int rollCount(RandomSource random) {return COUNT_MIN+random.nextInt(COUNT_MAX-COUNT_MIN+1);}

    /** A swarm of six to sixteen is rolled once, unless it came out of a bucket (the bucket carries its own count). */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) setCount(rollCount(random));
        home=blockPosition();
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    /** The stock places it; a spawn egg, a command and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<BrineShrimpSwarm> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- bucketed

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        bucketCountTag(stack);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setCount(clampCount(tag.getIntOr("Count",8)));
    }
    /** A bucket's count made sane: one to sixteen (a tag with none pours out eight). */
    public static int clampCount(int count) {return clampCount(count,COUNT_MAX);}
    @Override public ItemStack getBucketItemStack() {return new ItemStack(BrineShrimpContent.BUCKET_OF_BRINE_SHRIMP);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.BRINE_SHRIMP_SWARM_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.BRINE_SHRIMP_SWARM_DEATH;}
}
