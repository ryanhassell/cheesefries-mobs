package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Meat;

import java.util.EnumSet;

/** A solitary scavenger. Follow the scent, take one mouthful and carry it away to eat.
 *  The actual item travels in the main hand so interruption and saving cannot clone the meal. */
public final class Wolverine extends PathfinderMob implements SmallFauna {
    public enum Activity {WANDER, TRACK, LIFT, CARRY, TEAR}
    private static final Activity[] STATES=Activity.values();
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Wolverine.class,EntityDataSerializers.BYTE);
    private boolean stocked;
    private int sated;
    public Wolverine(EntityType<? extends Wolverine> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.MOVEMENT_SPEED,.29)
                .add(Attributes.ATTACK_DAMAGE,5).add(Attributes.FOLLOW_RANGE,20);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)0);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    public Activity activity() {return STATES[entityData.get(STATE)];}
    private void act(Activity phase) {entityData.set(STATE,(byte)phase.ordinal());}

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.32,true));
        goalSelector.addGoal(2,new TakeAway());
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.88,85));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
        targetSelector.addGoal(0,new HurtByTargetGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(sated>0&&!level().isClientSide())sated--;
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("WolverineSated",sated);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        sated=in.getIntOr("WolverineSated",0);
    }
    private BlockPos shelter(ServerLevel level) {
        BlockPos best=null;
        int high=-1;
        for(int i=0;i<28;i++) {
            int dx=random.nextInt(17)-8,dz=random.nextInt(17)-8;
            if(dx*dx+dz*dz<25||dx*dx+dz*dz>81)continue;
            BlockPos at=blockPosition().offset(dx,0,dz);
            if(!level.hasChunkAt(at))continue;
            for(int dy=2;dy>=-3;dy--) {
                var p=at.above(dy);
                var base=p.below();
                var floor=level.getBlockState(base);
                if(!floor.isFaceSturdy(level,base,Direction.UP)||!level.getFluidState(p).isEmpty()
                        ||!level.getBlockState(p).getCollisionShape(level,p).isEmpty())continue;
                int score=random.nextInt(5);
                if(floor.is(Blocks.SNOW_BLOCK)||level.getBlockState(p).is(Blocks.SNOW))score+=6;
                for(var dir:Direction.Plane.HORIZONTAL) {
                    var beside=p.relative(dir);
                    if(level.hasChunkAt(beside)&&level.getBlockState(beside).is(BlockTags.LOGS))score+=8;
                }
                if(score>high) {best=p;high=score;}
                break;
            }
        }
        return best;
    }

    private final class TakeAway extends Goal {
        private static final int SEARCH_RADIUS=18;
        private ItemEntity food;
        private ItemStack carried;
        private int next,remaining,lifting;
        private boolean finished;
        private BlockPos cover;
        TakeAway() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(!isAlive()||getTarget()!=null||isInWater()||sated>0||!(level() instanceof ServerLevel server))return false;
            if(!getMainHandItem().isEmpty())return Meat.edible(getMainHandItem());
            if(tickCount<next)return false;
            next=tickCount+35;
            food=Meat.nearest(server,blockPosition(),SEARCH_RADIUS,item->Meat.takeable(item)&&Meat.onLand(item));
            return food!=null;
        }
        @Override public boolean canContinueToUse() {
            if(finished||!isAlive()||getTarget()!=null||isInWater())return false;
            if(carried!=null)return getMainHandItem()==carried&&Meat.edible(carried);
            return remaining>0&&getMainHandItem().isEmpty()&&food!=null&&food.level()==level()
                    &&food.position().distanceToSqr(Vec3.atBottomCenterOf(blockPosition()))<=SEARCH_RADIUS*SEARCH_RADIUS
                    &&Meat.takeable(food)&&Meat.onLand(food);
        }
        @Override public void start() {
            finished=false;
            lifting=0;
            remaining=200;
            if(Meat.edible(getMainHandItem()))beginCarry();
            else act(Activity.TRACK);
        }
        private void beginCarry() {
            carried=getMainHandItem();
            food=null;
            act(Activity.CARRY);
            cover=shelter((ServerLevel)level());
            remaining=92;
            if(cover!=null)getNavigation().moveTo(cover.getX()+.5,cover.getY(),cover.getZ()+.5,1.12);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {finished=true;return;}
            var server=(ServerLevel)level();
            if(activity()==Activity.TEAR) {
                var piece=carried;
                if(remaining%20==0)Meat.chew(server,Wolverine.this,piece);
                if(--remaining==0) {
                    var rest=piece.copy();
                    rest.shrink(1);
                    setItemSlot(EquipmentSlot.MAINHAND,rest);
                    Meat.swallowed(Wolverine.this,piece.copyWithCount(1));
                    heal(4);
                    sated=1800;
                    finished=true;
                }
                return;
            }
            if(activity()==Activity.CARRY) {
                if(--remaining<80&&(remaining==0||cover==null||getNavigation().isDone()
                        ||position().distanceToSqr(Vec3.atBottomCenterOf(cover))<1.3)) {
                    act(Activity.TEAR);
                    getNavigation().stop();
                    remaining=Meat.EAT_TICKS;
                }
                return;
            }
            if(!Meat.takeable(food)||!getMainHandItem().isEmpty()) {finished=true;return;}
            getLookControl().setLookAt(food,32,26);
            if(--remaining<=0) {finished=true;return;}
            if(distanceToSqr(food)>2.25||!hasLineOfSight(food)) {
                if(remaining%10==9)getNavigation().moveTo(food,1.18);
                lifting=0;
                act(Activity.TRACK);
                return;
            }
            getNavigation().stop();
            act(Activity.LIFT);
            if(++lifting<12)return;
            if(Meat.outranked(server,food.blockPosition(),Wolverine.this)) {finished=true;return;}
            ItemStack taken=Meat.take(food,Wolverine.this);
            if(taken.isEmpty()) {finished=true;return;}
            setItemSlot(EquipmentSlot.MAINHAND,taken);
            setDropChance(EquipmentSlot.MAINHAND,1);
            beginCarry();
        }
        @Override public void stop() {
            getNavigation().stop();
            act(Activity.WANDER);
            next=tickCount+45;
            food=null;
            carried=null;
            cover=null;
        }
    }
}
