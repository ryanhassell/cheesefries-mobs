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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.animal.fish.AbstractFish;

/** A riverbed ambush. The lure gets attention, but the bite only reaches the space at the snout. */
public final class Snapper extends PoolLife implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // Turtles saved before head markings were introduced retain their original skin.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    public static final int REST=0,LURE=1,STRIKE=2,PADDLE=3;
    private static final EntityDataAccessor<Integer> POSTURE=SynchedEntityData.defineId(Snapper.class,EntityDataSerializers.INT);
    public float open,openO,swim,swimO;
    private int ready,elapsed;
    private AbstractFish visitor;
    private Vec3 aim=new Vec3(0,0,1);
    public Snapper(EntityType<? extends Snapper> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return poolAttributes(26);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSTURE,REST);
    }
    public int posture() {return entityData.get(POSTURE);}
    private void begin(int state) {
        elapsed=0;
        entityData.set(POSTURE,state);
        if(state!=LURE)visitor=null;
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.ALLIGATOR_SNAPPING_TURTLE_HISS.event();}
    @Override protected SoundEvent getDeathSound() {return BigFaunaCall.ALLIGATOR_SNAPPING_TURTLE_RATTLE.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            openO=open;
            swimO=swim;
            open=Mth.approach(open,posture()==LURE?1:0,posture()==STRIKE?.65F:.086F);
            swim=Mth.approach(swim,posture()==PADDLE?1:0,.14F);
            return;
        }
        if(!swimming()) {
            if(posture()!=REST)begin(REST);
            return;
        }
        elapsed++;
        if(!onGround()||posture()==PADDLE) {
            if(posture()!=PADDLE)begin(PADDLE);
            if(onGround()&&elapsed>16)begin(REST);
            else {
                setDeltaMovement(aim.scale(horizontalCollision?0:.032).add(0,-.052,0));
                return;
            }
        }
        setDeltaMovement(0,-.018,0);
        if(posture()==STRIKE) {
            if(elapsed>16)begin(REST);
            return;
        }
        if(posture()==REST) {
            if(tickCount<ready||elapsed<24)return;
            visitor=RiverHunt.nearest(this,4.5);
            if(visitor==null&&elapsed<100) {ready=tickCount+25;return;}
            begin(LURE);
        }
        if(elapsed>=196) {
            ready=tickCount+86;
            begin(REST);
            double angle=random.nextDouble()*2*Math.PI;
            aim=new Vec3(Math.cos(angle),0,Math.sin(angle));
            turn(aim);
            if(water(level(),blockPosition().above())) {
                begin(PADDLE);
                setDeltaMovement(aim.scale(.04).add(0,.15,0));
            }
            return;
        }
        if(!RiverHunt.wild(this,visitor)||distanceToSqr(visitor)>25||!hasLineOfSight(visitor)) {
            visitor=elapsed%18==0?RiverHunt.nearest(this,4.5):null;
            if(visitor==null)return;
        }
        var delta=visitor.position().subtract(position());
        if(delta.horizontalDistanceSqr()>.05) {
            aim=delta.multiply(1,0,1).normalize();
            turn(aim);
        }
        if(elapsed<22)return;
        var mouth=position().add(aim.scale(.64)).add(0,.27,0);
        if(visitor.distanceToSqr(mouth)<.265) {
            playSound(BigFaunaCall.ALLIGATOR_SNAPPING_TURTLE_CLACK.event(),.22F,1);
            RiverHunt.bite(this,visitor);
            begin(STRIKE);
            ready=tickCount+386;
        } else if(elapsed%4==0&&visitor.distanceToSqr(mouth)<14) {
            var draw=mouth.subtract(visitor.position()).normalize().scale(.076);
            visitor.setDeltaMovement(visitor.getDeltaMovement().scale(.59).add(draw));
        }
    }
}
