package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Height is earned on bark, one alternating grip at a time. The wings can only brake the descent. */
public final class Kakapo extends CanopyMob {
    private BlockPos foot;
    private Direction wall;
    private int rise,age,rest=13;
    private Vec3 drift;
    public float climb,climbO;
    public Kakapo(EntityType<? extends Kakapo> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return canopyAttributes(10,.20);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.KAKAPO_CHINK.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.KAKAPO_SQUAWK.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.8,112) {
            @Override public boolean canUse() {return foot==null&&posture()==FREE&&super.canUse();}
        });
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            climbO=climb;
            climb=Mth.approach(climb,posture()==CLING?1:0,.17F);
        }
    }
    @Override void releaseTree() {foot=null;drift=null;rest=158;age=0;}
    private Vec3 grip() {return Vec3.atBottomCenterOf(foot).add(wall.getStepX()*.19,0,wall.getStepZ()*.19);}
    private void choose() {
        rest=53;
        for(var log:BlockPos.withinManhattan(blockPosition(),7)) {
            if(log.getY()!=getBlockY()||!wood(level(),log)||!wood(level(),log.above(3)))continue;
            for(var side:Direction.Plane.HORIZONTAL) {
                var air=log.relative(side);
                if(!room(air)||!level().getBlockState(air.below()).isSolid())continue;
                int high=0;
                while(high<7&&wood(level(),log.above(high+1))&&room(air.above(high+1)))high++;
                if(high<3||!room(air.above(high).relative(side)))continue;
                var point=Vec3.atBottomCenterOf(air);
                if(!corridor(position(),point))continue;
                rise=high;
                foot=air.immutable();
                wall=side.getOpposite();
                age=0;
                navigation.stop();
                return;
            }
        }
    }
    @Override void moveThroughTrees(ServerLevel level) {
        if(drift!=null) {
            if(onGround()||++age>130) {
                releaseTree();
                pose(FREE,Vec3.ZERO);
                return;
            }
            if(horizontalCollision)drift=drift.scale(.2);
            face(drift);
            pose(FLY,drift.add(0,-.132-.025*Math.sin(age*.77),0));
            return;
        }
        if(foot==null) {
            if(posture()!=FREE)pose(FREE,Vec3.ZERO);
            if(onGround()&&--rest<=0)choose();
            return;
        }
        Vec3 delta=grip().subtract(position());
        if(++age>194||!room(foot)||!wood(level,foot.relative(wall))||delta.horizontalDistanceSqr()>64) {
            releaseTree();
            pose(FREE,Vec3.ZERO);
            return;
        }
        if(posture()!=CLING&&delta.horizontalDistanceSqr()>.01) {
            if(!onGround())return;
            face(delta);
            setDeltaMovement(delta.multiply(1,0,1).normalize().scale(Math.min(.145,delta.horizontalDistance())));
            return;
        }
        if(posture()!=CLING) {
            age=0;
            playSound(BigFaunaCall.KAKAPO_SCRAPE.event(),.23F,1.05F);
        }
        face(new Vec3(wall.getStepX(),0,wall.getStepZ()));
        int up=Math.clamp((int)Math.ceil(-delta.y),0,rise);
        if(-delta.y>=rise-.08||!wood(level,foot.above(up).relative(wall))||!room(foot.above(up))||verticalCollision&&age>4) {
            drift=new Vec3(-wall.getStepX()*.129,0,-wall.getStepZ()*.129);
            age=0;
            face(drift);
            pose(FLY,drift.add(0,-.07,0));
        } else {
            if(age>0&&age%22==0)playSound(BigFaunaCall.KAKAPO_SCRAPE.event(),.18F,.93F);
            pose(CLING,new Vec3(delta.x,.088+.061*Math.cos(age*.57),delta.z));
        }
    }
}
