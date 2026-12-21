package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Take a small side clipping from a stand, a single sprig or a growing tip. Never uproot the column. */
public final class DecoratorCrab extends ReefForager {
    private static final EntityDataAccessor<Integer> COVER=SynchedEntityData.defineId(DecoratorCrab.class,EntityDataSerializers.INT);
    public static final int BARE=0,GRASS=1,KELP=2;
    private final DecoratorFrond frond=new DecoratorFrond();
    private final DecoratorSway sway=new DecoratorSway();
    private int swayAt=-1,stopAt=-1;
    public DecoratorCrab(EntityType<? extends DecoratorCrab> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(8);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.DECORATOR_CRAB_RUSTLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.DECORATOR_CRAB_CLACK.event();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COVER,BARE);
    }
    public int cover() {return entityData.get(COVER);}
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("Cover",cover());
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(COVER,Math.clamp(in.getIntOr("Cover",BARE),BARE,KELP));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(!(level() instanceof ServerLevel server)||cover()==BARE&&!sway.active())return;
        boolean idle=action()==0&&isAlive()&&!isNoAi()&&isInWater()&&onGround()&&hurtTime==0
                &&!isPassenger()&&!isVehicle()&&getTarget()==null&&getScale()==1
                &&getDeltaMovement().horizontalDistanceSqr()<.01*.01;
        byte event=sway.step(server,server.getGameTime(),position(),cover(),idle);
        if(event!=0)server.broadcastEntityEvent(this,event);
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==DecoratorSway.START) {
            swayAt=tickCount;
            stopAt=-1;
        } else if(event==DecoratorSway.STOP)stopAt=tickCount;
        else super.handleEntityEvent(event);
    }

    public float lean(float partial) {
        if(swayAt<0||action()!=0||!isInWater()||hurtTime>0)return 0;
        return lean(cover(),tickCount-swayAt+partial,stopAt<0?0:tickCount-stopAt+partial);
    }

    /** Two light sweeps for a grass sprig and a slower one for kelp.
     * On interruption ease directly back from the current bank. */
    public static float lean(int cover,float age,float release) {
        if(cover==BARE||age<=0||age-release>=DecoratorSway.DURATION||release>=5)return 0;
        float t=(age-release)/DecoratorSway.DURATION;
        float edge=Math.clamp(Math.min(t,1-t)*6,0,1);
        float wave=net.minecraft.util.Mth.sin(t*net.minecraft.util.Mth.TWO_PI*(cover==GRASS?2:1));
        return wave*edge*edge*(3-2*edge)*(1-release/5);
    }

    @Override int contact() {return 22;}
    @Override int duration() {return 74;}
    @Override boolean canGather(ServerLevel level) {
        // A rooted stand can supply a side clipping even with mob griefing disabled.
        return isAlive()&&!isNoAi()&&isInWater()&&!isPassenger()&&!isVehicle()&&hurtTime==0&&getTarget()==null;
    }
    @Override boolean accepts(BlockState state) {
        int type=DecoratorFrond.cover(state);
        return type!=BARE&&type!=cover();
    }
    @Override boolean ready(ServerLevel level,BlockPos pos,BlockState state,boolean choosing) {
        return frond.ready(level,pos,state,cover(),ArcherfishTargets.griefing(level),choosing,tickCount);
    }
    @Override boolean harvest(ServerLevel level,BlockPos pos,BlockState state) {
        int type=frond.take(level,pos,state,ArcherfishTargets.griefing(level),tickCount);
        if(type==BARE)return false;
        entityData.set(COVER,type);
        playSound(BigFaunaCall.DECORATOR_CRAB_SNIP.event(),.14F,1);
        return true;
    }
}
