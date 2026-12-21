package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Transfer the weight only after the long arm has found another handhold. */
public final class Sloth extends CanopyMob {
    private static final EntityDataAccessor<Boolean> LEAD=SynchedEntityData.defineId(Sloth.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SPAN=SynchedEntityData.defineId(Sloth.class,EntityDataSerializers.BOOLEAN);
    private static final double SETTLE_SPEED=.035;
    private static final int BROWSE_START=26,BROWSE_END=10,BROWSE_COOLDOWN=320;
    private BlockPos anchor,goal,last,gap;
    private Vec3 expected;
    private int wait,step,deadline;
    public float stretch,stretchO;
    private BlockState browse;
    private int nextBrowse;
    public Sloth(EntityType<? extends Sloth> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return canopyAttributes(11,.11);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEAD,false);
        data.define(SPAN,false);
    }
    public boolean rightHand() {return entityData.get(LEAD);}
    public boolean spanning() {return entityData.get(SPAN);}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            stretchO=stretch;
            stretch=Mth.approach(stretch,spanning()&&posture()==REACH?1:0,.08F);
        }
    }
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.THREE_TOED_SLOTH_WHISTLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.THREE_TOED_SLOTH_SQUEAK.event();}
    @Override void releaseTree() {
        if(gap!=null)endSpan();
        anchor=goal=last=null;
        browse=null;
        step=wait=0;
    }
    private Vec3 under(BlockPos air) {return Vec3.atBottomCenterOf(air).add(0,.09,0);}
    // Use the existing pause under a handhold. Leave a beat to settle before the next crossing.
    private int hangPose(ServerLevel level,Vec3 rest) {
        if(browse==null&&(wait!=BROWSE_START||tickCount<nextBrowse))return HANG;
        if(hurtTime>0||distanceToSqr(rest)>SETTLE_SPEED*SETTLE_SPEED) {
            browse=null;
            return HANG;
        }
        var leaf=level.getBlockState(anchor.above());
        if(browse==null) {
            if(!(leaf.is(Blocks.OAK_LEAVES)||leaf.is(Blocks.JUNGLE_LEAVES))||!leaf.getFluidState().isEmpty())return HANG;
            browse=leaf;
            nextBrowse=tickCount+BROWSE_COOLDOWN;
        } else if(leaf!=browse) {
            browse=null;
            return HANG;
        }
        if(wait==BROWSE_END) {
            browse=null;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,leaf),
                    getX(),getY()+.78,getZ(),3,.09,.03,.09,.01);
        }
        return REACH;
    }
    private BlockPos next(BlockPos here) {
        BlockPos first=null,back=null;
        int seen=0;
        for(var d:Direction.Plane.HORIZONTAL) {
            var air=here.relative(d);
            if(!ceiling(level(),air)||!corridor(position(),under(air)))continue;
            if(air.equals(last))back=air;
            else if(random.nextInt(++seen)==0)first=air;
        }
        if(first!=null)return first;
        // Only a dead end needs a second look. Reach across one empty column, never two.
        if(canSpan())for(var d:Direction.Plane.HORIZONTAL) {
            var middle=here.relative(d);
            var far=middle.relative(d);
            if(!openSpan(middle,far)||!corridor(position(),under(far)))continue;
            gap=middle;
            expected=position();
            deadline=tickCount+132;
            return far;
        }
        return back;
    }
    private boolean canSpan() {
        return isAlive()&&!isNoAi()&&!isBaby()&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()
                &&!isInWater()&&!isInLava()&&!isOnFire()&&hurtTime==0&&!onGround()
                &&Math.abs(getScale()-1)<.01;
    }
    private boolean dryGrip(BlockPos air) {
        if(!room(air))return false;
        var limb=level().getBlockState(air.above());
        return limb.getFluidState().isEmpty()&&(limb.is(BlockTags.LOGS)||limb.is(BlockTags.LEAVES));
    }
    private boolean openSpan(BlockPos middle,BlockPos far) {
        var world=level();
        var border=world.getWorldBorder();
        return world.isInWorldBounds(middle.above())&&border.isWithinBounds(anchor)&&border.isWithinBounds(far)
                &&room(middle)&&room(middle.above())&&dryGrip(far)&&dryGrip(anchor);
    }
    private void endSpan() {
        gap=null;
        expected=null;
        entityData.set(SPAN,false);
    }
    private void crossGap() {
        if(!canSpan()||tickCount>deadline||distanceToSqr(expected)>.01||!openSpan(gap,goal)) {
            releaseTree();
            pose(FREE,Vec3.ZERO);
            return;
        }
        var far=under(goal);
        var middle=under(gap);
        // Slide out on the rear claws. Pause with a foreclaw on the far edge before drawing the hips across.
        if(step==0&&distanceToSqr(middle)>.0001) {
            if(!spanning()&&distanceToSqr(under(anchor))>.04)entityData.set(SPAN,true);
            approach(middle,.021,REACH);
        } else if(step<12) {
            face(far.subtract(position()));
            pose(REACH,Vec3.ZERO);
            if(++step==1)playSound(BigFaunaCall.THREE_TOED_SLOTH_GRIP.event(),.17F,1);
        } else {
            if(spanning()&&distanceToSqr(far)<.36*.36)entityData.set(SPAN,false);
            if(approach(far,.021,spanning()?REACH:HANG)) {
                endSpan();
                last=anchor;anchor=goal;goal=null;
                wait=18+random.nextInt(47);
                return;
            }
        }
        expected=position().add(getDeltaMovement());
    }
    @Override void moveThroughTrees(ServerLevel level) {
        if(gap!=null) {crossGap();return;}
        if(anchor!=null&&(!ceiling(level,anchor)||distanceToSqr(under(anchor))>1.46))releaseTree();
        if(anchor==null) {
            var air=blockPosition();
            if(!ceiling(level,air)) {
                var wall=trunk(air);
                if(wall!=null&&room(air.above())&&wood(level,air.above().relative(wall))) {
                    face(Vec3.atCenterOf(air.relative(wall)).subtract(position()));
                    pose(CLING,new Vec3(0,.046,0));
                } else {
                    pose(FREE,Vec3.ZERO);
                    if(onGround()&&tickCount%60==1)walkToTrunk(air,6,.92);
                }
                return;
            }
            anchor=air;
            wait=22+random.nextInt(26);
        }
        if(goal==null) {
            var rest=under(anchor);
            if(!approach(rest,SETTLE_SPEED,hangPose(level,rest))||--wait>0)return;
            goal=next(anchor);
            if(goal==null) {wait=80;return;}
            entityData.set(LEAD,!rightHand());
            step=0;
            if(gap!=null) {crossGap();return;}
        }
        if(!ceiling(level,goal)) {
            if(distanceToSqr(under(anchor))>.49)releaseTree();
            else {goal=null;wait=40;}
            return;
        }
        step++;
        Vec3 to=under(goal);
        face(to.subtract(position()));
        if(step<=19) {
            pose(REACH,Vec3.ZERO);
            if(step==18)playSound(BigFaunaCall.THREE_TOED_SLOTH_GRIP.event(),.17F,1);
        } else if(approach(to,.021,step<40?REACH:HANG)) {
            last=anchor;anchor=goal;goal=null;
            wait=18+random.nextInt(47);
        }
    }
}
