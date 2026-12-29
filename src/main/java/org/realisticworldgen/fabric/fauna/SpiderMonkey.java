package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.mob.Trees;

/** Climbs a continuous trunk to hang beneath foliage or a branch. */
public final class SpiderMonkey extends PathfinderMob implements SmallFauna {
    public enum Action {WALK,CLIMB,HANG,DESCEND}
    private static final Action[] ACTIONS=Action.values();
    private static final EntityDataAccessor<Byte> POSTURE=SynchedEntityData.defineId(SpiderMonkey.class,EntityDataSerializers.BYTE);
    private boolean stocked;
    private boolean freshCoat=true;
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false; // Includes earlier saves with only a UUID.
        super.readAdditionalSaveData(input);
    }
    private int next;
    public float climb,climbO,hang,hangO,step,stepO;
    public SpiderMonkey(EntityType<? extends SpiderMonkey> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14).add(Attributes.MOVEMENT_SPEED,.29);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSTURE,(byte)0);
    }
    private void show(Action action) {entityData.set(POSTURE,(byte)action.ordinal());}
    public Action action() {return ACTIONS[entityData.get(POSTURE)];}
    @Override protected float getSoundVolume() {return .25F;}
    @Override public int getAmbientSoundInterval() {return 540;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.SPIDER_MONKEY_WHINNY.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SPIDER_MONKEY_YELP.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.37));
        goalSelector.addGoal(2,new Canopy());
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,1,90));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }
    @Override public boolean isNoGravity() {return action()!=Action.WALK||super.isNoGravity();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            hangO=hang;
            climbO=climb;
            stepO=step;
            hang=Mth.approach(hang,action()==Action.HANG?1:0,.08F);
            climb=Mth.approach(climb,action()==Action.WALK?0:1,.12F);
            if(action()==Action.CLIMB)step+=.48F;
            if(action()==Action.DESCEND)step-=.41F;
        }
    }

    private final class Canopy extends Goal {
        private BlockPos foot,support;
        private Direction facing;
        private int limit,rest;
        Canopy() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean lined(BlockPos p,Direction side) {
            return level().isLoaded(p)&&level().isLoaded(p.relative(side))
                    &&Trees.barkAt(level(),p.relative(side));
        }
        private boolean hold(BlockPos p) {
            var state=level().getBlockState(p);
            return Trees.bark(state)||state.is(BlockTags.LEAVES);
        }
        private BlockPos branch(BlockPos base,Direction side) {
            if(!level().isLoaded(base)||!level().getBlockState(base.below()).isFaceSturdy(level(),base.below(),Direction.UP))
                return null;
            for(int i=0;i<=10;i++) {
                var pos=base.above(i);
                if(i>=4&&hold(pos))return pos;
                if(!level().getBlockState(pos).isAir()||!lined(pos,side))return null;
            }
            return null;
        }
        @Override public boolean canUse() {
            if(tickCount<10||tickCount<next||!onGround()||!isAlive()||isPassenger()||hurtTime>0
                    ||isInWater()||!(level() instanceof ServerLevel))return false;
            next=tickCount+60+random.nextInt(60);
            var from=blockPosition();
            var log=Trees.trunkNear(level(),from,7,2);
            if(log==null)return false;
            double best=90;
            support=null;
            for(var side:Direction.Plane.HORIZONTAL)for(int h=-1;h<=1;h++) {
                var candidate=new BlockPos(log.getX(),from.getY()+h,log.getZ()).relative(side.getOpposite());
                double d=candidate.distSqr(from);
                if(d>=best)continue;
                var overhead=branch(candidate,side);
                if(overhead!=null) {
                    foot=candidate;
                    support=overhead;
                    facing=side;
                    best=d;
                }
            }
            return support!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            limit=tickCount+120;
            getNavigation().moveTo(foot.getX()+.5,foot.getY(),foot.getZ()+.5,1.04);
        }
        @Override public boolean canContinueToUse() {
            if(foot==null||tickCount>=limit||!isAlive()||hurtTime>0||isInWater()||isPassenger())return false;
            var at=blockPosition();
            if(action()==Action.WALK)return at.distSqr(foot)<=12*12&&level().isLoaded(foot)&&level().isLoaded(foot.relative(facing));
            return at.getX()==foot.getX()&&at.getZ()==foot.getZ()&&at.getY()>=foot.getY()
                    &&at.getY()<support.getY()&&lined(at,facing);
        }
        @Override public void tick() {
            // Running goals also tick between selector checks. Never pull back toward a distant tree.
            if(!canContinueToUse()) {stop();return;}
            double dx=foot.getX()+.5-getX(),dz=foot.getZ()+.5-getZ();
            if(action()==Action.WALK) {
                if(!onGround()||dx*dx+dz*dz>.245||Math.abs(foot.getY()-getY())>.35)return;
                if(!support.equals(branch(foot,facing))) {limit=0;return;}
                getNavigation().stop();
                show(Action.CLIMB);
                limit=tickCount+390;
            }
            float yaw=facing.toYRot();
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            fallDistance=0;
            double gap=support.getY()-1.38-getY();
            if(action()!=Action.DESCEND&&!hold(support))show(Action.DESCEND);
            if(action()==Action.CLIMB&&gap<=.015) {
                show(Action.HANG);
                rest=tickCount+82+random.nextInt(65);
                playSound(BigFaunaCall.SPIDER_MONKEY_WHINNY.event(),.22F,1.06F);
            }
            if(action()==Action.HANG&&tickCount>=rest)show(Action.DESCEND);
            if(action()==Action.DESCEND&&getY()-foot.getY()<=.04) {limit=0;return;}
            double dy=action()==Action.DESCEND?Math.max(-.125,foot.getY()-getY()):Math.clamp(gap,-.1,.133);
            setDeltaMovement(dx*.31,dy,dz*.31);
        }
        @Override public void stop() {
            if(foot==null)return;
            foot=support=null;
            getNavigation().stop();
            if(action()!=Action.WALK) {
                next=tickCount+290+random.nextInt(300);
                fallDistance=0;
            }
            show(Action.WALK);
        }
    }
}
