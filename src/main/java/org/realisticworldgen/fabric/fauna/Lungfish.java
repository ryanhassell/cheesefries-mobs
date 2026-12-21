package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Gill breathing continues in moving water. A still, open column invites one audible gulp. */
public final class Lungfish extends PoolLife {
    public static final int CRUISE=0,RISE=1,GULP=2,DIVE=3,SLIP=4;
    /** Feet above the top cell floor when only the lips clear the gap beside a pad. */
    public static final double PAD_BREATH_HEIGHT=.39;
    private static final EntityDataAccessor<Integer> PHASE=SynchedEntityData.defineId(Lungfish.class,EntityDataSerializers.INT);
    public float pitch,pitchO,gape,gapeO;
    private int next=86,age;
    private BlockPos top;
    private LungfishOpening opening;
    private Vec3 course=Vec3.ZERO;
    public Lungfish(EntityType<? extends Lungfish> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return poolAttributes(14);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PHASE,CRUISE);
    }
    public int phase() {return entityData.get(PHASE);}
    private void begin(int state) {
        entityData.set(PHASE,state);
        age=0;
        if(state==CRUISE||state==DIVE)opening=null;
        if(state==CRUISE)next=tickCount+480+random.nextInt(370);
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.AUSTRALIAN_LUNGFISH_KICK.event();}
    @Override protected SoundEvent getDeathSound() {return BigFaunaCall.AUSTRALIAN_LUNGFISH_SIGH.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            pitchO=pitch;
            gapeO=gape;
            pitch=Mth.approach(pitch,phase()==RISE||phase()==GULP?1:phase()==DIVE?-.63F:0,.11F);
            gape=Mth.approach(gape,phase()==GULP?1:0,.28F);
            return;
        }
        if(!swimming()||opening!=null&&!calm()) {
            if(phase()!=CRUISE)begin(CRUISE);
            return;
        }
        age++;
        if(phase()==CRUISE&&tickCount>=next) {
            next=tickCount+46;
            findAir();
        }
        if(opening!=null&&(!opening.contains(position())||!opening.open(level()))) {
            begin(CRUISE);
            return;
        }
        if(phase()==SLIP) {
            slip();
            return;
        }
        if(phase()==RISE||phase()==GULP) {
            if(age>165||!LungfishOpening.loaded(level(),top)||!still(level(),top)||!level().getBlockState(top.above()).isAir()
                    ||!water(level(),blockPosition())||position().distanceToSqr(Vec3.atCenterOf(top))>121) {
                begin(CRUISE);
                return;
            }
            var delta=Vec3.atBottomCenterOf(top).add(0,opening==null?.547:PAD_BREATH_HEIGHT,0).subtract(position());
            setDeltaMovement(cap(delta.multiply(.13,.23,.13),.073));
            if(phase()==RISE&&delta.lengthSqr()<(opening==null?.012:.0009)&&age>=9) {
                begin(GULP);
                playSound(BigFaunaCall.AUSTRALIAN_LUNGFISH_BREATH.event(),.29F,1);
            } else if(phase()==GULP&&age>=12)begin(DIVE);
        } else if(phase()==DIVE) {
            setDeltaMovement(0,-.062,0);
            if(age>=33||onGround())begin(CRUISE);
        } else {
            if(age%53==1||horizontalCollision||course==Vec3.ZERO) {
                double angle=random.nextDouble()*2*Math.PI;
                course=new Vec3(Math.cos(angle),0,Math.sin(angle));
                turn(course);
            }
            double lift=onGround()?.036:!water(level(),blockPosition().above())?-.028:.006;
            setDeltaMovement(course.scale(.033).add(0,lift,0));
        }
    }

    private boolean calm() {
        return isAlive()&&hurtTime==0&&!isVehicle()&&getTarget()==null&&!horizontalCollision;
    }

    private void findAir() {
        var p=blockPosition();
        if(!LungfishOpening.loaded(level(),p))return;
        for(int i=0;i<10&&water(level(),p)&&still(level(),p);i++,p=p.above()) {
            var above=level().getBlockState(p.above());
            if(above.isAir()&&water(level(),p.below())) {
                top=p;
                begin(RISE);
                return;
            }
            if(i<=1&&above.is(Blocks.LILY_PAD)&&calm()) {
                opening=LungfishOpening.find(level(),p,position(),getYRot(),cell->still(level(),cell));
                if(opening!=null) {
                    top=opening.gap();
                    begin(SLIP);
                }
                return;
            }
        }
    }

    /** Face the opening, stay below the pad and only pitch up after the whole box is clear. */
    private void slip() {
        if(age>=LungfishOpening.LIMIT||!still(level(),top)) {
            begin(CRUISE);
            return;
        }
        float aim=opening.heading().toYRot();
        setYRot(Mth.approachDegrees(getYRot(),aim,10));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        boolean linedUp=Math.abs(Mth.wrapDegrees(aim-getYRot()))<1;
        var delta=opening.alignment(position());
        if(!linedUp)delta=delta.multiply(0,1,0);
        setDeltaMovement(cap(delta.scale(.26),.055));
        if(linedUp&&delta.lengthSqr()<.0025) {
            course=Vec3.directionFromRotation(0,aim);
            begin(RISE);
        }
    }
}
