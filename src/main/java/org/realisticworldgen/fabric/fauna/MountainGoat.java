package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;

/** Adults pick a narrow route one foothold at a time. A kid follows the vacated footholds. */
public final class MountainGoat extends Animal implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Integer> SIDE=SynchedEntityData.defineId(MountainGoat.class,EntityDataSerializers.INT);
    private BlockPos lastStep;
    private int lastMove,nextContact;
    private static final int CONTACT_REST=900,MIN_REPLY_DELAY=6,TRAIL_AGE=64;
    public float lean,leanO,spring,springO;
    public MountainGoat(EntityType<? extends MountainGoat> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.244)
                .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.SAFE_FALL_DISTANCE,6);
    }
    @Override public float getAgeScale() {return isBaby()?.61F:1;}
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=MountainGoatContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(child!=null)LandStock.inherit(this,other,child);
        return child;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(world,difficulty,reason,data);
        if(reason==EntitySpawnReason.NATURAL&&out instanceof AgeableMobGroupData group)setBaby(group.getGroupSize()>1);
        return out;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SIDE,0);
    }
    public int edging() {return entityData.get(SIDE);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.25));
        goalSelector.addGoal(2,new BreedGoal(this,1));
        goalSelector.addGoal(3,new TemptGoal(this,1.08,this::isFood,false));
        goalSelector.addGoal(4,new Traverse());
        goalSelector.addGoal(5,new FollowParentGoal(this,1.11));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.79,110));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return isBaby()?.14F:.2F;}
    @Override public int getAmbientSoundInterval() {return 368;}
    @Override protected SoundEvent getAmbientSound() {
        return isBaby()?BigFaunaCall.MOUNTAIN_GOAT_MEW.event():BigFaunaCall.MOUNTAIN_GOAT_BLEAT.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return getAmbientSound();}
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide())return;
        leanO=lean;
        springO=spring;
        lean=Mth.approach(lean,edging(),.24F);
        spring=Mth.approach(spring,!onGround()&&!isInWater()&&getDeltaMovement().y>-.19?1:0,.28F);
    }

    private boolean drop(BlockPos pos) {
        return level().hasChunkAt(pos)&&Scree.clear(level(),pos)&&Scree.clear(level(),pos.below())
                &&Scree.clear(level(),pos.below(2));
    }

    static boolean followsUp(BlockPos from,BlockPos to,BlockPos vacated,int age) {
        return age>=0&&age<TRAIL_AGE&&to.equals(vacated)&&to.getY()==from.getY()+1;
    }
    private boolean calm() {
        return isAlive()&&!isNoAi()&&!isSilent()&&!isInvisible()&&!isPassenger()&&!isLeashed()
                &&!isInWater()&&!isInLava()&&!isOnFire()&&!isInLove()&&hurtTime==0&&getLastHurtByMob()==null;
    }

    private final class Traverse extends Goal {
        private MountainGoat lead;
        private BlockPos from,to,previous;
        private Direction heading,out;
        private int ready,deadline,count,expires,answerAfter;
        Traverse() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isInWater()||isLeashed()||isPassenger())return false;
            ready=tickCount+(isBaby()?5:18);
            lead=null;
            previous=null;
            if(isBaby()) {
                lead=level().getEntitiesOfClass(MountainGoat.class,getBoundingBox().inflate(8,5,8),
                        g->!g.isBaby()&&g.isAlive()&&g.lastStep!=null&&g.tickCount-g.lastMove<TRAIL_AGE)
                        .stream().min(Comparator.comparingDouble(g->distanceToSqr(g))).orElse(null);
                if(lead==null)return false;
            }
            count=0;
            return plan();
        }
        private boolean plan() {
            from=blockPosition();
            if(!Scree.step(level(),from))return false;
            int best=Integer.MIN_VALUE;
            to=null;
            for(Direction dir:Direction.Plane.HORIZONTAL) {
                BlockPos p=from.relative(dir);
                if(!Scree.step(level(),p)) {
                    if(!Scree.clear(level(),from.above(2))||!Scree.step(level(),p.above()))continue;
                    p=p.above();
                }
                if(p.equals(previous))continue;
                Direction side=dir.getClockWise();
                if(!drop(p.relative(side)))side=side.getOpposite();
                if(!drop(p.relative(side)))continue;
                int score=(p.getY()-from.getY())*10+(dir==heading?3:0);
                if(lead!=null) {
                    if(lead.lastStep==null||lead.lastStep.distSqr(p)>=lead.lastStep.distSqr(from))continue;
                    score-=30*(int)lead.lastStep.distSqr(p);
                } else if(p.equals(lastStep)&&tickCount-lastMove<140)continue;
                if(score<=best)continue;
                best=score;
                heading=dir;
                to=p;
                out=side;
            }
            if(to==null)return false;
            deadline=tickCount+27;
            return true;
        }
        @Override public void start() {
            navigation.stop();
            expires=tickCount+128;
            begin();
        }
        // Only the kid already following this adult can start an exchange. No new herd search.
        private boolean inContact() {
            if(lead==null||lead.level()!=level()||!isBaby()||lead.isBaby()||!calm()||!lead.calm()
                    ||!onGround()||distanceToSqr(lead)>36)return false;
            return level().hasChunksAt(Mth.floor(Math.min(getX(),lead.getX())-1e-5),Mth.floor(Math.min(getZ(),lead.getZ())-1e-5),
                    Mth.floor(Math.max(getX(),lead.getX())+1e-5),Mth.floor(Math.max(getZ(),lead.getZ())+1e-5))
                    &&hasLineOfSight(lead);
        }
        private void begin() {
            count++;
            answerAfter=0;
            entityData.set(SIDE,out==heading.getClockWise()?1:-1);
            if(to.getY()>from.getY()) {
                if(lead!=null&&tickCount>=nextContact&&lead.tickCount>=lead.nextContact
                        &&followsUp(from,to,lead.lastStep,lead.tickCount-lead.lastMove)
                        &&lead.onGround()&&lead.getY()>=to.getY()&&inContact()) {
                    lead.playSound(lead.getAmbientSound(),lead.getSoundVolume(),1);
                    nextContact=tickCount+CONTACT_REST;
                    lead.nextContact=lead.tickCount+CONTACT_REST;
                    answerAfter=tickCount+MIN_REPLY_DELAY;
                }
                setDeltaMovement(0,.46,0);
                playSound(BigFaunaCall.MOUNTAIN_GOAT_SCRAPE.event(),.16F,isBaby()?1.19F:1);
            }
        }
        @Override public boolean canContinueToUse() {
            return to!=null&&tickCount<deadline&&tickCount<expires&&!isLeashed()&&!isPassenger()&&!isInWater()
                    &&(lead==null||lead.isAlive())&&Scree.step(level(),to);
        }
        @Override public void tick() {
            if(to==null)return;
            Vec3 d=Vec3.atBottomCenterOf(to).subtract(position()).multiply(1,0,1);
            float yaw=out.toYRot();
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw-35*edging());
            if(d.horizontalDistanceSqr()<.012&&onGround()&&blockPosition().equals(to)) {
                if(answerAfter>0&&tickCount>=answerAfter&&canContinueToUse()&&inContact())
                    playSound(getAmbientSound(),getSoundVolume(),1.08F);
                answerAfter=0;
                lastStep=previous=from;
                lastMove=tickCount;
                setDeltaMovement(0,getDeltaMovement().y,0);
                if(count<9&&plan())begin();
                else to=null;
                return;
            }
            var step=d.normalize().scale(Math.min(d.length(),isBaby()?.118:.091));
            setDeltaMovement(step.x,getDeltaMovement().y,step.z);
        }
        @Override public void stop() {
            ready=tickCount+(isBaby()?4:88);
            entityData.set(SIDE,0);
            answerAfter=0;
            to=null;
            lead=null;
        }
    }
}
