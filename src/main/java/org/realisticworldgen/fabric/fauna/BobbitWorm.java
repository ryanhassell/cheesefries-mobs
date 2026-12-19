package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/** Leave the burrow intact and strike upwards only at unprotected fish within reach. */
public final class BobbitWorm extends ReefAnimal {
    private AbstractFish quarry;
    private int ready;
    public BobbitWorm(EntityType<? extends BobbitWorm> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(10);}
    @Override protected SoundEvent getAmbientSound() {return action()==0?null:BigFaunaCall.BOBBIT_WORM_SCRAPE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.BOBBIT_WORM_TWITCH.event();}
    @Override public boolean isPushable() {return false;}
    static boolean water(LevelAccessor level,BlockPos pos) {
        return GardenEelContent.onSand(level,pos)&&level.getEntitiesOfClass(BobbitWorm.class,
                new net.minecraft.world.phys.AABB(pos)).isEmpty();
    }
    public boolean buried() {return GardenEel.burrow(level(),blockPosition());}
    private boolean overhead(AbstractFish fish) {
        return RiverHunt.wild(this,fish)&&fish.getY()>=getY()&&fish.getY()<getY()+1.19
                &&fish.position().subtract(position()).horizontalDistanceSqr()<.41&&hasLineOfSight(fish);
    }
    @Override boolean encounter(ServerLevel level) {
        if(!buried()) {
            frame(0);
            quarry=null;
            return false;
        }
        setDeltaMovement(Vec3.ZERO);
        if(action()==0) {
            if(tickCount<ready||tickCount%3!=0)return true;
            var prey=level.getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(.75,1.3,.75),this::overhead);
            if(prey.isEmpty())return true;
            quarry=prey.getFirst();
            face(quarry.position());
            playSound(BigFaunaCall.BOBBIT_WORM_SNAP.event(),.17F,.96F);
        }
        frame(action()+1);
        if(action()==4&&overhead(quarry))RiverHunt.bite(this,quarry);
        if(action()>=23) {
            frame(0);
            quarry=null;
            ready=tickCount+130;
        }
        return true;
    }
}
