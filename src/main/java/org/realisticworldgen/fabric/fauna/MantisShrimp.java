package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.SeaOtterContent;
import org.realisticworldgen.fabric.SeaShellsBlock;

/** Each strike takes one empty shell and leaves the water in its place. */
public final class MantisShrimp extends ReefForager implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Even a shrimp with no saved coat has already had its first admission.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    public MantisShrimp(EntityType<? extends MantisShrimp> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(7);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.PEACOCK_MANTIS_SHRIMP_CLICK.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.PEACOCK_MANTIS_SHRIMP_RATTLE.event();}
    public float right,rightO,left,leftO;
    private float first,second;
    private final MantisWarning warning=new MantisWarning();
    private int spreadAt=-1,foldAt=-1;

    private boolean watching(Player p) {
        return p!=null&&p.isAlive()&&!p.isSpectator()&&!p.isInvisible()&&p.isInWater()
                &&MantisWarning.facing(position(),yBodyRot,p.getEyePosition(),p.getLookAngle());
    }

    private void warn(ServerLevel sea) {
        long now=sea.getGameTime();
        if(!warning.due(now,getId()))return;
        boolean idle=action()==0&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&getScale()==1&&getTarget()==null&&hurtTime==0&&isInWater()&&onGround()
                &&getDeltaMovement().horizontalDistanceSqr()<.01*.01;
        Player diver=null;
        if(idle) {
            if(warning.viewer()==null) {
                diver=sea.getNearestPlayer(getX(),getY(),getZ(),4.5,e->e instanceof Player p&&watching(p));
            } else {
                var current=sea.getPlayerByUUID(warning.viewer());
                if(watching(current))diver=current;
            }
        }
        byte event=warning.step(sea,now,position(),diver==null?null:diver.getUUID(),diver==null?null:diver.getEyePosition());
        if(event!=0)sea.broadcastEntityEvent(this,event);
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==MantisWarning.START) {
            spreadAt=tickCount;
            foldAt=-1;
        } else if(event==MantisWarning.STOP)foldAt=tickCount;
        else super.handleEntityEvent(event);
    }

    public float spread(float partial) {
        if(spreadAt<0||action()!=0||!isInWater()||hurtTime>0)return 0;
        return spread(tickCount-spreadAt+partial,foldAt<0?0:tickCount-foldAt+partial);
    }

    public static float spread(float age,float release) {
        // Fold from the angle at interruption, even halfway through raising the arms.
        float x=Math.clamp(Math.min((age-release)/6,(MantisWarning.DURATION-age)/9),0,1);
        return x*x*(3-2*x)*Math.clamp(1-release/4,0,1);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) {
            if(level() instanceof ServerLevel sea)warn(sea);
            return;
        }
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
        return eyeOffset(yaw,getYRot());
    }
    static float eyeOffset(float bearing,float facing) {
        float delta=net.minecraft.util.Mth.wrapDegrees(bearing-facing);
        // A full turn can wrap to -0. Both eye targets must settle at the same positive zero.
        return delta==0F?0F:Math.clamp(delta,-45,45);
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
