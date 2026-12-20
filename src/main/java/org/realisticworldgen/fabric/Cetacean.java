package org.realisticworldgen.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;

/** The courtship system creates the calf. Vanilla owns growth, age locks and age synchronization. */
public abstract class Cetacean extends AgeableWaterCreature {
    private static final String OLD_GROWTH_TAG="cf_growing_";

    protected Cetacean(EntityType<? extends Cetacean> type,Level level) {
        super(type,level);
    }

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}
    @Override public boolean canBreed() {return false;}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                   EntitySpawnReason reason,SpawnGroupData data) {
        // Keep the existing natural group composition. AgeableMob otherwise rolls for extra young.
        return super.finalizeSpawn(level,difficulty,reason,data==null?new AgeableMobGroupData(false):data);
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        if(!(level() instanceof ServerLevel server)) return;
        // Old courtship saves keep an absolute deadline on the animal. Consume it
        // before ENTITY_LOAD can reapply the temporary 0.57 scale on top of age.
        for(String tag:entityTags()) {
            if(!tag.startsWith(OLD_GROWTH_TAG)) continue;
            long until;
            try {
                until=Long.parseLong(tag.substring(OLD_GROWTH_TAG.length()));
            } catch(NumberFormatException ignored) {
                continue;
            }
            removeTag(tag);
            long now=server.getGameTime();
            if(until>now) setAge(-(int)Math.min(until-now,-getBabyStartAge()));
            break;
        }
    }
}
