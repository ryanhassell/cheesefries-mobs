package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.WildPrey;

/** A surface filter feeder. The server sets the pitch and depth together to keep the open mouth at the waterline. */
public final class WhaleShark extends WaterAnimal implements SmallFauna {
    public static final int MEAL=600, REST=6000, RETREAT=140;
    private static final EntityDataAccessor<Boolean> PUP=SynchedEntityData.defineId(WhaleShark.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> FEED=SynchedEntityData.defineId(WhaleShark.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DIVING=SynchedEntityData.defineId(WhaleShark.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDimensions YOUNG=EntityDimensions.scalable(.82F,.68F).withEyeHeight(.37F);
    static final PatrolWaterGoal.Patrol PATROL=new PatrolWaterGoal.Patrol(
            LooseSpots.PATROL,1,48,12,26,250,480,20,1,3,.25,5,
            (byte)0,1,0,12,2,200,400,16,40,0,4,6,3,1,0,true,100,.12,16,24,1.8,1);
    public float bend,bendO,beat,beatO,dive,diveO;
    private boolean stocked;
    private int retreat;
    private long fullUntil;
    private PatrolWaterGoal.Column water;
    private int columnX,columnZ;
    private int avoidTurn;
    private int turnTicks;
    private PatrolWaterGoal patrol;
    private int nextShelter;
    private WhaleSharkShelter escort;

    public WhaleShark(EntityType<? extends WhaleShark> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,10,2,SwimControl.factor(.066,1),0);
        lookControl=new SwimControl.Look(this,6);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,60).add(Attributes.MOVEMENT_SPEED,1)
                .add(Attributes.FOLLOW_RANGE,32).add(Attributes.KNOCKBACK_RESISTANCE,.85);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new FilterFeed());
        patrol=new PatrolWaterGoal(this,PATROL,null);
        goalSelector.addGoal(2,patrol);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PUP,false);
        data.define(FEED,0);
        data.define(DIVING,false);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(PUP.equals(key))refreshDimensions();
    }
    public boolean pup() {return entityData.get(PUP);}
    public int feedingTicks() {return entityData.get(FEED);}
    public boolean diving() {return entityData.get(DIVING);}
    public boolean full() {return level().getGameTime()<fullUntil;}
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return pup()?YOUNG:super.getDefaultDimensions(pose);}
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason==EntitySpawnReason.NATURAL) {
            entityData.set(PUP,random.nextInt(5)==0);
            var pos=blockPosition();
            while(pos.getY()-getBlockY()<60&&WhaleSharkContent.open(level,pos.above()))pos=pos.above();
            setPos(getX(),pos.getY()+level.getFluidState(pos).getHeight(level,pos)-getBbHeight()-.12,getZ());
        }
        return result;
    }
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Pup",pup());
        out.putLong("FullUntil",fullUntil);
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(PUP,in.getBooleanOr("Pup",false));
        fullUntil=in.getLongOr("FullUntil",0);
    }

    static boolean feedingTime(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t<1000||t>=23000||t>=10800&&t<13000;
    }
    static boolean canFeed(long clock,boolean hungry,double depth,boolean juvenile,boolean scared) {
        return !scared&&hungry&&feedingTime(clock)&&depth>=(juvenile?4:9);
    }
    public static float pose(float tick) {
        float ramp=Math.clamp(Math.min(tick,MEAL-tick)/70F,0,1);
        return ramp*ramp*(3-2*ramp);
    }
    public static float pitch(float tick) {
        return pose(tick)*(54+2.4F*Mth.sin(tick*Mth.TWO_PI/80));
    }
    static double dip(float tick,boolean juvenile) {
        double a=Math.toRadians(pitch(tick));
        return (juvenile?1.48:3.5)*Math.sin(a)-(juvenile?.31:.72)*(1-Math.cos(a));
    }
    private PatrolWaterGoal.Column column() {
        if(water==null||columnX!=getBlockX()||columnZ!=getBlockZ()||tickCount%20==0) {
            columnX=getBlockX();
            columnZ=getBlockZ();
            water=PatrolWaterGoal.column(new PatrolWaterGoal.LevelSea(level()),columnX,getBlockY(),columnZ,3,2);
        }
        return water;
    }

    @Override public boolean hurtServer(ServerLevel level,net.minecraft.world.damagesource.DamageSource source,float amount) {
        if(!super.hurtServer(level,source,amount))return false;
        endShelter();
        retreat=RETREAT;
        entityData.set(DIVING,true);
        return true;
    }

    /** Look ahead at the nose before committing to a shallow turn. Stop propulsion during the turn. */
    private boolean deepAhead(double angle) {
        var dir=Vec3.directionFromRotation(0,(float)angle);
        var front=position().add(dir.scale(pup()?3.5:6));
        var col=PatrolWaterGoal.column(new PatrolWaterGoal.LevelSea(level()),Mth.floor(front.x),
                getBlockY(),Mth.floor(front.z),4,2);
        return col!=null&&col.depth()>=20&&WhaleSharkContent.open(level(),BlockPos.containing(front));
    }
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        if(level().isClientSide()||isNoAi()) {SwimControl.swim(this,input);return;}
        var col=column();
        if(col==null) {SwimControl.swim(this,input);return;}
        int meal=feedingTicks();
        if(meal==0&&turnTicks==0&&tickCount%8==0&&!deepAhead(getYRot())) {
            avoidTurn=deepAhead(getYRot()+62)?1:deepAhead(getYRot()-62)?-1:random.nextBoolean()?1:-1;
            turnTicks=24;
        }
        Vec3 velocity=getDeltaMovement();
        if(meal>0||turnTicks>0) {
            if(meal==0) {
                turnTicks--;
                setYRot(getYRot()+4*avoidTurn);
                yBodyRot=yHeadRot=getYRot();
            }
            input=Vec3.ZERO;
            velocity=velocity.scale(.72);
        }
        double drop=retreat>0?Math.min(4,retreat*.11):dip(meal,pup());
        double target=Math.max(col.bed()+1.2,col.surface()-getBbHeight()-.12-drop);
        double vy=Math.clamp((target-getY())*.24,-.13,.12);
        setDeltaMovement(velocity.x,vy,velocity.z);
        SwimControl.swim(this,new Vec3(input.x,0,input.z));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            diveO=dive;
            dive+=((diving()?1:0)-dive)*.12F;
            bendO=bend;
            bend+=(Math.clamp(Mth.wrapDegrees(getYRot()-yRotO)/3,-1F,1F)-bend)*.22F;
            beatO=beat;
            beat+=(pup()?.15F:.089F)*(1+dive*.8F-.5F*pose(feedingTicks()));
        }
        if(!(level() instanceof ServerLevel server))return;
        if(escort!=null) {
            if(!escort.valid()) endShelter();
        } else if(tickCount>=nextShelter) {
            nextShelter=tickCount+40;
            if(cruising()) {
                escort=WhaleSharkShelter.invite(this);
                if(escort!=null) nextShelter=tickCount+MantaCleaningStation.COOLDOWN;
            }
        }
        if(isNoAi())return;
        if(retreat>0&&--retreat==0)entityData.set(DIVING,false);
        if(!isInWater()) {water=null;return;}
        if(tickCount%20==0&&retreat==0&&feedingTicks()==0) {
            for(Player player:server.getEntitiesOfClass(Player.class,getBoundingBox().inflate(3),
                    p->!p.isSpectator()&&p.isInWater())) {
                if(getBoundingBox().distanceToSqr(player.position())<=9&&hasLineOfSight(player))
                    player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE,40,0,true,false));
            }
            if(!isSilent()&&tickCount%200==0&&getDeltaMovement().horizontalDistanceSqr()>.0004) {
                var col=column();
                if(col!=null&&Math.abs(col.surface()-getY()-getBbHeight())<.85)
                    server.playSound(null,blockPosition(),BigFaunaCall.WHALE_SHARK_SURFACE.event(),SoundSource.NEUTRAL,.12F,1F);
            }
        }
    }

    // A visitor never gets a vote in the shark's patrol, feeding or avoidance.
    boolean cruising() {
        if(isNoAi()||!isAlive()||pup()||!isInWater()||isPassenger()||isVehicle()||getScale()!=1
                ||feedingTicks()!=0||diving()||retreat>0||turnTicks>0||hurtTime>0||horizontalCollision
                ||patrol.run()==null||patrol.run().phase()!=PatrolWaterGoal.Phase.MOVE) return false;
        // Travel already sampled this column. A visitor must never cause a second depth scan.
        var col=water;
        double speed=getDeltaMovement().horizontalDistanceSqr();
        return speed>=.025*.025&&speed<=.08*.08&&col!=null&&col.depth()>=20
                &&Math.abs(col.surface()-getY()-getBbHeight())<.45;
    }

    private void endShelter() {
        if(escort==null) return;
        escort.detach();
        escort=null;
    }

    @Override public void onRemoval(RemovalReason reason) {
        endShelter();
        super.onRemoval(reason);
    }

    private final class FilterFeed extends Goal {
        FilterFeed() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(!isInWater()||isPassenger()||full()||retreat>0||!feedingTime(level().getDefaultClockTime()))return false;
            var col=column();
            return col!=null&&canFeed(level().getDefaultClockTime(),true,col.depth(),pup(),false)
                    &&Math.abs(col.surface()-getY()-getBbHeight())<.85;
        }
        @Override public boolean canContinueToUse() {
            var col=column();
            return isInWater()&&!isPassenger()&&retreat==0&&col!=null&&col.depth()>=(pup()?4:9)&&feedingTicks()<MEAL;
        }
        @Override public void start() {
            getNavigation().stop();
            turnTicks=0;
            entityData.set(FEED,1);
        }
        @Override public void stop() {entityData.set(FEED,0);}

        @Override public void tick() {
            int t=feedingTicks()+1;
            entityData.set(FEED,t);
            if(t==MEAL)fullUntil=level().getGameTime()+REST;
            if(t<70||t>MEAL-70||t%80!=20)return;
            ServerLevel server=(ServerLevel)level();
            var mouth=position().add(0,getBbHeight()/2,0)
                    .add(Vec3.directionFromRotation(-pitch(t),getYRot()).scale(pup()?1.48:3.5));
            server.sendParticles(ParticleTypes.BUBBLE,mouth.x,mouth.y-.24,mouth.z,9,.34,.09,.34,.014);
            if(!isSilent())server.playSound(null,BlockPos.containing(mouth),BigFaunaCall.WHALE_SHARK_GULP.event(),
                    SoundSource.NEUTRAL,.16F,pup()?1.08F:1F);
            for(KrillSwarm swarm:server.getEntitiesOfClass(KrillSwarm.class,getBoundingBox().inflate(16,8,16))) {
                if(swarm.distanceToSqr(mouth)>9||!WildPrey.ok(swarm)||!swarm.isInWater()
                        ||!swarm.takeableBy(WhaleShark.this)||!FoodWeb.allows(WhaleShark.this,swarm)
                        ||!hasLineOfSight(swarm))continue;
                FoodWeb.ate(WhaleShark.this,swarm);
                swarm.taken(WhaleShark.this,2+random.nextInt(3));
                break;
            }
        }
    }
}
