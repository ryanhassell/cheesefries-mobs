package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.UUID;

/** A calf or pup can follow a local adult without forgetting a temporarily untracked parent. */
public final class MotherLink<T extends Animal> {
    private final Class<T> species;
    private UUID mother;
    private T caregiver;
    private int nextSearch;

    public MotherLink(Class<T> species) {this.species=species;}

    public void remember(T parent) {
        mother=parent.getUUID();
        caregiver=null;
        nextSearch=0;
    }

    public void clear() {
        mother=null;
        caregiver=null;
        nextSearch=0;
    }

    public void save(ValueOutput output) {
        if(mother!=null) output.putString("Mother",mother.toString());
    }

    public void load(ValueInput input) {
        clear();
        try {mother=input.getString("Mother").map(UUID::fromString).orElse(null);}
        catch(IllegalArgumentException malformed) {mother=null;}
    }

    private boolean lost(Entity adult,ServerLevel level) {
        if(adult==null) return false;
        var reason=adult.getRemovalReason();
        if(reason!=null) return reason.shouldDestroy();
        return adult.level()==level&&(!species.isInstance(adult)||!adult.isAlive()||species.cast(adult).isBaby());
    }

    public T resolve(T young) {
        if(!young.isBaby()||!(young.level() instanceof ServerLevel level)) return null;
        if(mother!=null) {
            var known=level.getEntity(mother);
            boolean linked=caregiver!=null&&mother.equals(caregiver.getUUID());
            // A replacement may already be tracked under the same UUID when the old body is discarded.
            if(mother.equals(young.getUUID())||lost(known,level)||known==null&&linked&&lost(caregiver,level)) {
                clear();
            } else if(known!=null&&known.isAlive()&&known.level()==level&&young.distanceToSqr(known)<48*48) {
                return caregiver=species.cast(known);
            } else if(linked||nextSearch==0) {
                // Wait one search interval for a chunk load or dimension transfer.
                caregiver=null;
                nextSearch=young.tickCount+20;
            }
        }
        if(caregiver!=null&&caregiver.isAlive()&&!caregiver.isBaby()&&caregiver.level()==level
                &&young.distanceToSqr(caregiver)<48*48&&level.getEntity(caregiver.getUUID())==caregiver) return caregiver;
        caregiver=null;
        if(young.tickCount<nextSearch) return null;
        nextSearch=young.tickCount+20;
        double best=24*24;
        for(var adult:level.getEntitiesOfClass(species,young.getBoundingBox().inflate(24),a->a.isAlive()&&!a.isBaby())) {
            double distance=young.distanceToSqr(adult);
            if(distance<best) {best=distance;caregiver=adult;}
        }
        if(mother==null&&caregiver!=null) mother=caregiver.getUUID();
        return caregiver;
    }
}
