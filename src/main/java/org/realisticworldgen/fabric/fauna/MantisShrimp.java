package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.SeaOtterContent;
import org.realisticworldgen.fabric.SeaShellsBlock;

/** Each strike takes one empty shell and leaves the water in its place. */
public final class MantisShrimp extends ReefForager {
    public MantisShrimp(EntityType<? extends MantisShrimp> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(7);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.PEACOCK_MANTIS_SHRIMP_CLICK.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.PEACOCK_MANTIS_SHRIMP_RATTLE.event();}
    public float right,rightO,left,leftO;
    private float first,second;
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide())return;
        if(tickCount%6==0) {
            var objects=level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    getBoundingBox().inflate(4),e->e!=this&&e.isAlive()&&!e.isInvisible()&&!e.isSpectator());
            objects.sort(java.util.Comparator.comparingDouble(e->distanceToSqr(e)));
            first=objects.isEmpty()?-12:look(objects.getFirst());
            second=objects.size()<2?16:look(objects.get(1));
        }
        rightO=right;
        leftO=left;
        right=net.minecraft.util.Mth.approach(right,first,5);
        left=net.minecraft.util.Mth.approach(left,second,4);
    }
    private float look(net.minecraft.world.entity.LivingEntity target) {
        float yaw=bearing(target.position().subtract(position()));
        return net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(yaw-getYRot()),-45,45);
    }
    @Override int contact() {return 28;}
    @Override int duration() {return 46;}
    @Override boolean accepts(BlockState state) {return state.is(SeaOtterContent.SEA_SHELLS);}
    @Override boolean harvest(ServerLevel level,BlockPos pos,BlockState state) {
        int count=state.getValue(SeaShellsBlock.SHELLS);
        if(!level.setBlock(pos,count>1?state.setValue(SeaShellsBlock.SHELLS,count-1):Blocks.WATER.defaultBlockState(),3))
            return false;
        playSound(BigFaunaCall.PEACOCK_MANTIS_SHRIMP_POP.event(),.16F,1.05F);
        return true;
    }
}
