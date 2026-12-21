package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Stands back from the trunk so its forefeet brace against bark below a low acacia branch. */
public final class Gerenuk extends SavannaGrazer {
    private static final EntityDataAccessor<Boolean> STRETCH=SynchedEntityData.defineId(Gerenuk.class,EntityDataSerializers.BOOLEAN);
    // Looking from the trunk towards the animal, +1 is the clockwise neighbour.
    public static final int CROWN=2;
    private static final EntityDataAccessor<Integer> AIM=SynchedEntityData.defineId(Gerenuk.class,EntityDataSerializers.INT);
    public float reach,reachO;
    public int feeding;

    public Gerenuk(EntityType<? extends Gerenuk> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.3);
    }
    @Override public float getAgeScale() {return isBaby()?.57F:1F;}
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.ACACIA_LEAVES);}
    public boolean horned() {return !isBaby()&&(getUUID().getMostSignificantBits()&1L)==0;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STRETCH,false);
        data.define(AIM,0);
    }
    public boolean browsing() {return entityData.get(STRETCH);}
    public int aim() {return entityData.get(AIM);}
    public float barkDistance() {
        var forward=getDirection();
        double along=(getX()-getBlockX()-.5)*forward.getStepX()+(getZ()-getBlockZ()-.5)*forward.getStepZ();
        return 24-16*Math.clamp((float)along,-.07F,.07F);
    }
    @Override protected SoundEvent getAmbientSound() {return browsing()?null:BigFaunaCall.GERENUK_WHISTLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.GERENUK_BLEAT.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(6,new Browse());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            reachO=reach;
            reach=Mth.approach(reach,browsing()?1:0,.067F);
            feeding=browsing()?feeding+1:0;
        }
    }
    private final class Browse extends Goal {
        private BlockPos brace,leaves,stand,gapCell;
        private int next,stop,bites,angle;
        Browse() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean bark(BlockPos pos) {
            var block=level().getBlockState(pos);
            return block.is(Blocks.ACACIA_LOG)||block.is(Blocks.ACACIA_WOOD);
        }
        private boolean clear(BlockPos pos) {
            var block=level().getBlockState(pos);
            return block.getFluidState().isEmpty()&&block.getCollisionShape(level(),pos).isEmpty();
        }
        private boolean freeToBrowse() {
            return isAlive()&&!isNoAi()&&hurtTime<=0&&!isBaby()&&!isPassenger()&&!isVehicle()
                    &&!isInWater()&&!isInLava()&&!isOnFire()&&Math.abs(getScale()-1)<.01;
        }
        private boolean foliage(BlockPos p,boolean side) {
            if(!level().hasChunkAt(p)||!level().getWorldBorder().isWithinBounds(p))return false;
            var state=level().getBlockState(p);
            return (side?state.is(Blocks.ACACIA_LEAVES):state.is(BlockTags.LEAVES))&&state.getFluidState().isEmpty();
        }
        private boolean sideBranch(BlockPos leaf) {
            return foliage(leaf,true)&&clear(leaf.below());
        }
        @Override public boolean canUse() {
            if(tickCount<next||!freeToBrowse()||!onGround())return false;
            next=tickCount+93+random.nextInt(80);
            if(danger(5)!=null)return false;
            double best=65;
            stand=null;
            var here=blockPosition();
            if(!level().isInWorldBounds(here.below())||!level().isInWorldBounds(here.above(2)))return false;
            for(var trunk:BlockPos.betweenClosed(here.offset(-6,0,-6),here.offset(6,0,6))) {
                if(!level().hasChunkAt(trunk)||!level().getWorldBorder().isWithinBounds(trunk)||!bark(trunk))continue;
                for(var side:Direction.Plane.HORIZONTAL) {
                    var near=trunk.relative(side);
                    var feet=near.relative(side);
                    if(!level().hasChunkAt(feet)||!level().getWorldBorder().isWithinBounds(feet))continue;
                    double distance=distanceToSqr(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
                    if(distance>=best||!clear(feet)||!clear(feet.above())||!clear(feet.above(2))
                            ||!clear(near)||!clear(near.above())
                            ||!level().getBlockState(feet.below()).isFaceSturdy(level(),feet.below(),Direction.UP))continue;
                    var leaf=near.above(2);
                    int aim=0;
                    if(!foliage(leaf,false)) {
                        if(!clear(leaf))continue;
                        if(foliage(trunk.above(2),false)) {
                            leaf=trunk.above(2);
                            aim=CROWN;
                        } else {
                            var right=leaf.relative(side.getClockWise());
                            var left=leaf.relative(side.getCounterClockWise());
                            if(sideBranch(right)) {leaf=right;aim=1;}
                            else if(sideBranch(left)) {leaf=left;aim=-1;}
                            else continue;
                        }
                    }
                    angle=aim;
                    best=distance;
                    stand=feet;
                    gapCell=near;
                    brace=trunk.immutable();
                    leaves=leaf.immutable();
                }
            }
            return stand!=null;
        }
        @Override public void start() {
            stop=tickCount+122;
            bites=0;
            if(!canContinueToUse()) {stop();return;}
            if(gap()>.004)getNavigation().moveTo(stand.getX()+.5,stand.getY(),stand.getZ()+.5,.9);
        }
        private double gap() {return distanceToSqr(stand.getX()+.5,stand.getY(),stand.getZ()+.5);}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return stop!=0&&tickCount<stop&&freeToBrowse()&&gap()<100&&level().hasChunkAt(brace)&&level().hasChunkAt(stand)
                    &&level().getWorldBorder().isWithinBounds(brace)&&level().getWorldBorder().isWithinBounds(stand)
                    &&bark(brace)&&(Math.abs(angle)==1?clear(gapCell.above(2))&&sideBranch(leaves)
                            :foliage(leaves,false)&&(angle!=CROWN||clear(gapCell.above(2))))
                    &&level().getBlockState(stand.below()).isFaceSturdy(level(),stand.below(),Direction.UP)
                    &&clear(stand)&&clear(stand.above())&&clear(stand.above(2))
                    &&clear(gapCell)&&clear(gapCell.above())
                    &&(!browsing()||onGround()&&gap()<.005);
        }
        @Override public void tick() {
            if(stop==0)return;
            if(!canContinueToUse()||tickCount%10==0&&danger(5)!=null) {stop();return;}
            double distance=gap();
            if(distance>3.24||!onGround())return;
            getNavigation().stop();
            if(distance>.004&&!browsing()) {
                getMoveControl().setWantedPosition(stand.getX()+.5,stand.getY(),stand.getZ()+.5,distance>.15?.78:.52);
                return;
            }
            setZza(0);
            float yaw=(float)(Mth.atan2(brace.getZ()+.5-getZ(),brace.getX()+.5-getX())*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            if(!browsing()) {
                setDeltaMovement(0,getDeltaMovement().y,0);
                entityData.set(AIM,angle);
                entityData.set(STRETCH,true);
                stop=tickCount+79;
            }
            if(++bites==22||bites==42||bites==62) {
                playSound(BigFaunaCall.GERENUK_NIP.event(),.23F,.95F+random.nextFloat()*.13F);
                if(bites==42)heal(1);
            }
        }
        @Override public void stop() {
            if(stop==0)return;
            stop=0;
            stand=brace=leaves=gapCell=null;
            if(browsing())next=tickCount+300+random.nextInt(225);
            getNavigation().stop();
            entityData.set(STRETCH,false);
        }
    }
}
