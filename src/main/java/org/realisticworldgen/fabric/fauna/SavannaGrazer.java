package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.realisticworldgen.fabric.mob.LandStock;

/** Common care of young and response to visitors across the open grasslands. */
public abstract class SavannaGrazer extends Animal {
    protected SavannaGrazer(EntityType<? extends SavannaGrazer> type,Level level) {super(type,level);}

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.47));
        goalSelector.addGoal(3,new BreedGoal(this,1));
        goalSelector.addGoal(4,new TemptGoal(this,1.13,this::isFood,false));
        goalSelector.addGoal(5,new FollowParentGoal(this,1.12));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.95,120));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=(SavannaGrazer)getType().create(level,EntitySpawnReason.BREEDING);
        if(child!=null)LandStock.inherit(this,other,child);
        return child;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        // LandStock passes the group along. The first two adults can guard the third member.
        if(reason==EntitySpawnReason.NATURAL&&out instanceof AgeableMobGroupData herd)
            setBaby(herd.getGroupSize()==3);
        return out;
    }
    @Override protected float getSoundVolume() {return .29F;}
    @Override public int getAmbientSoundInterval() {return 510;}

    protected LivingEntity danger(double range) {
        LivingEntity nearest=null;
        double best=range*range;
        for(var visitor:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(range,4,range))) {
            if(!visitor.isAlive())continue;
            if(visitor instanceof Player p) {
                if(p.isSpectator()||p.isCreative()||p.isShiftKeyDown()
                        ||isFood(p.getMainHandItem())||isFood(p.getOffhandItem()))continue;
            } else if(!(visitor instanceof Lion)&&!(visitor instanceof WildDog)&&!(visitor instanceof Wolf wolf&&!wolf.isTame()))continue;
            double distance=distanceToSqr(visitor);
            if(distance<best&&hasLineOfSight(visitor)) {
                nearest=visitor;
                best=distance;
            }
        }
        return nearest;
    }
}
