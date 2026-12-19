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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Clip a single sprig or the growing tip of kelp. Never uproot the column. */
public final class DecoratorCrab extends ReefForager {
    private static final EntityDataAccessor<Integer> COVER=SynchedEntityData.defineId(DecoratorCrab.class,EntityDataSerializers.INT);
    public static final int BARE=0,GRASS=1,KELP=2;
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
    @Override int contact() {return 22;}
    @Override int duration() {return 74;}
    @Override boolean accepts(BlockState state) {
        return state.is(Blocks.SEAGRASS)&&cover()!=GRASS||state.is(Blocks.KELP)&&cover()!=KELP;
    }
    @Override boolean harvest(ServerLevel level,BlockPos pos,BlockState state) {
        if(!level.setBlock(pos,Blocks.WATER.defaultBlockState(),3))return false;
        entityData.set(COVER,state.is(Blocks.KELP)?KELP:GRASS);
        playSound(BigFaunaCall.DECORATOR_CRAB_SNIP.event(),.14F,1);
        return true;
    }
}
