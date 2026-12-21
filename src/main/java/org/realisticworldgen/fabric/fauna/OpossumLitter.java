package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two quiet rakes through woodland litter already within reach. Never path to, harvest or place anything. */
public final class OpossumLitter extends Goal {
    public static final int DURATION=48;
    public static final int FIRST=17,SECOND=32;
    private final Opossum animal;
    private BlockPos litter;
    private int retry,contacts;
    private int checkedTick=-1;

    OpossumLitter(Opossum animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private boolean calm() {
        return animal.isAlive()&&!animal.isNoAi()&&!animal.isBaby()&&!animal.isPassenger()&&!animal.isVehicle()
                &&!animal.isLeashed()&&animal.onGround()&&!animal.isInWater()&&!animal.isOnFire()
                &&!animal.playingDead()&&!animal.recovering()&&animal.hurtTime==0&&animal.getTarget()==null
                &&!animal.isInLove()&&animal.getAge()==0&&animal.getNavigation().isDone()
                &&animal.getDeltaMovement().horizontalDistanceSqr()<.0025
                &&Math.abs(Mth.wrapDegrees(animal.yBodyRot-animal.getYRot()))<12
                &&FaunaTwoRows.Gate.twilightOrNight(animal.level().getDefaultClockTime());
    }

    // The lower tip reaches 11.7 pixels in front of the adult's centre at each dip.
    static BlockPos nose(Vec3 feet,float yaw,float scale) {
        return BlockPos.containing(feet.add(Vec3.directionFromRotation(0,yaw).scale(.73*scale)));
    }

    static float elapsed(long start,long now,float partial) {
        if(start<0||now<start||now-start>=DURATION)return -1;
        return now-start+partial;
    }

    private boolean reachable() {
        Level level=animal.level();
        Vec3 feet=animal.position();
        float yaw=animal.yBodyRot,scale=animal.getScale();
        if(scale<.8F||scale>1.2F||Math.abs(feet.y()-litter.getY())>.02
                ||!nose(feet,yaw,scale).equals(litter)||!level.isLoaded(litter)
                ||!level.getBlockState(litter).is(Blocks.LEAF_LITTER))return false;
        var soil=level.getBlockState(litter.below());
        if(!(soil.is(Blocks.GRASS_BLOCK)||soil.is(Blocks.DIRT)||soil.is(Blocks.COARSE_DIRT)
                ||soil.is(Blocks.PODZOL)||soil.is(Blocks.ROOTED_DIRT)||soil.is(Blocks.MOSS_BLOCK)))return false;

        // Include the sides of the snout. A diagonal reach must not pass through a wall corner.
        Vec3 tip=feet.add(Vec3.directionFromRotation(0,yaw).scale(.94*scale));
        double margin=.20*scale;
        int y=litter.getY();
        for(int x=Mth.floor(Math.min(feet.x(),tip.x())-margin);x<=Mth.floor(Math.max(feet.x(),tip.x())+margin);x++)
            for(int z=Mth.floor(Math.min(feet.z(),tip.z())-margin);z<=Mth.floor(Math.max(feet.z(),tip.z())+margin);z++) {
                var p=new BlockPos(x,y,z);
                if(p.equals(litter))continue;
                if(!level.isLoaded(p))return false;
                var state=level.getBlockState(p);
                if(!state.isAir()&&!state.is(Blocks.LEAF_LITTER))return false;
            }
        return true;
    }

    @Override public boolean canUse() {
        if(animal.level().isClientSide()||animal.tickCount<retry||animal.tickCount<60)return false;
        retry=animal.tickCount+32;
        if(!calm())return false;
        litter=nose(animal.position(),animal.yBodyRot,animal.getScale());
        return reachable();
    }

    @Override public void start() {
        contacts=0;
        animal.searchingSince(animal.level().getGameTime());
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        boolean valid=animal.litterTicks(0)>=0&&calm()&&reachable();
        checkedTick=valid?animal.tickCount:-1;
        return valid;
    }

    @Override public void tick() {
        // The selector skips the continuation check on alternate ticks. Recheck before either sound too.
        float age=animal.litterTicks(0);
        boolean rake=(contacts==0&&age==FIRST)||(contacts==1&&age==SECOND);
        if(age<0||((rake||checkedTick!=animal.tickCount)&&!canContinueToUse())) {
            animal.searchingSince(-1);
            return;
        }
        var look=animal.position().add(Vec3.directionFromRotation(0,animal.yBodyRot));
        animal.getLookControl().setLookAt(look.x(),animal.getEyeY(),look.z(),15,15);
        if(rake) {
            contacts++;
            SoundEvents.LEAF_LITTER.stepSound().ifPresent(sound->animal.playSound(sound,.24F,contacts==1?1.06F:.93F));
        }
    }

    @Override public void stop() {
        animal.searchingSince(-1);
        retry=animal.tickCount+420+animal.getRandom().nextInt(181);
    }
}
