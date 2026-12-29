package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Heights;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** Southern oryx search for shade from the canopy, tracking the sun across the savanna. */
public final class Gemsbok extends SavannaGrazer implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Boolean> SHADE=SynchedEntityData.defineId(Gemsbok.class,EntityDataSerializers.BOOLEAN);
    private BlockPos restSpot;
    public float settle,settleO;

    public Gemsbok(EntityType<? extends Gemsbok> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,28).add(Attributes.MOVEMENT_SPEED,.28);
    }
    @Override public float getAgeScale() {return isBaby()?.56F:1F;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SHADE,false);
    }
    public boolean shaded() {return entityData.get(SHADE);}
    @Override protected SoundEvent getAmbientSound() {return shaded()?null:BigFaunaCall.GEMSBOK_GRUNT.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.GEMSBOK_SNORT.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(6,new Shade());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            settleO=settle;
            settle=Mth.approach(settle,shaded()?1:0,.05F);
        }
    }
    private final class Shade extends Goal {
        private int next,until,recheck;
        private BlockPos target;
        Shade() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        // Clock zero is dawn. Trace back from shoulder height to the tree, inside loaded chunks only.
        private boolean sheltered(BlockPos foot,double slope) {
            for(int y=3;y<=8;y++) {
                int dx=(int)Math.round(slope*(y-1));
                var leaf=foot.offset(dx,y,0);
                if(!level().hasChunkAt(leaf))return false;
                if(level().getBlockState(leaf).is(BlockTags.LEAVES))return true;
            }
            return false;
        }
        private boolean open(BlockPos cell) {
            var state=level().getBlockState(cell);
            return state.getFluidState().isEmpty()&&state.getCollisionShape(level(),cell).isEmpty();
        }
        @Override public boolean canUse() {
            if(tickCount<next||isInWater()||!onGround())return false;
            next=tickCount+65+random.nextInt(28);
            double slope=CanopySun.slope(level().getDefaultClockTime());
            if(!Double.isFinite(slope)||level().isRaining()||danger(6)!=null)return false;
            var neighbours=level().getEntitiesOfClass(Gemsbok.class,getBoundingBox().inflate(14,4,14));
            double best=82;
            target=null;
            var home=blockPosition();
            for(int dx=-9;dx<=9;dx++)for(int dz=-6;dz<=6;dz++) {
                if(dx*dx+dz*dz>81)continue;
                int x=home.getX()+dx,z=home.getZ()+dz;
                if(!level().hasChunkAt(home.offset(dx,0,dz)))continue;
                int y=Heights.free(level(),Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                if(Math.abs(y-home.getY())>1)continue;
                double score=distanceToSqr(x+.5,y,z+.5);
                if(score>=best)continue;
                var spot=new BlockPos(x,y,z);
                if(!open(spot)||!open(spot.above())||!sheltered(spot,slope)
                        ||!level().getBlockState(spot.below()).isFaceSturdy(level(),spot.below(),Direction.UP))continue;
                boolean taken=false;
                for(var mate:neighbours) {
                    if(mate!=Gemsbok.this&&mate.restSpot!=null&&mate.restSpot.distSqr(spot)<4) {
                        taken=true;
                        break;
                    }
                }
                if(taken)continue;
                target=spot;
                best=score;
            }
            return target!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            until=tickCount+145;
            restSpot=target;
            recheck=tickCount+11;
            getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,.93);
        }
        private double gap() {return distanceToSqr(target.getX()+.5,target.getY(),target.getZ()+.5);}
        @Override public boolean canContinueToUse() {
            if(tickCount>=until||isInWater()||shaded()&&gap()>.45)return false;
            if(tickCount<recheck)return true;
            recheck=tickCount+13;
            double slope=CanopySun.slope(level().getDefaultClockTime());
            return Double.isFinite(slope)&&!level().isRaining()&&danger(6)==null&&sheltered(target,slope);
        }
        @Override public void tick() {
            if(shaded()||!onGround())return;
            double gap=gap();
            if(gap>2.25)return;
            getNavigation().stop();
            if(gap>.12) {
                getMoveControl().setWantedPosition(target.getX()+.5,target.getY(),target.getZ()+.5,.74);
                return;
            }
            entityData.set(SHADE,true);
            until=tickCount+450+random.nextInt(230);
        }
        @Override public void stop() {
            getNavigation().stop();
            restSpot=null;
            if(shaded())next=tickCount+8+random.nextInt(11);
            entityData.set(SHADE,false);
        }
    }
}
