package org.realisticworldgen.fabric.sled;

import java.util.UUID;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.Reindeer;

/** A live hand-held lead authorizes hitching. The team can then outlive that lead. */
final class HitchRules {
    private HitchRules() {}

    static boolean eligible(Mob animal,Player owner,boolean sleigh) {
        if(animal==null||owner==null||!owner.isAlive()||owner.isSpectator()||animal.level()!=owner.level())return false;
        // Only a resolved holder counts. getLeashHolder() can resolve a pending client link.
        var lead=animal.getLeashData();
        return lead!=null&&lead.leashHolder==owner&&animal.distanceToSqr(owner)<=10*10
                &&valid(animal,owner.getUUID(),sleigh);
    }

    static boolean valid(Mob animal,UUID owner,boolean sleigh) {
        if(owner==null||animal==null||!animal.isAlive()||animal.isBaby()||animal.isPassenger()||animal.isVehicle())return false;
        if(sleigh)return animal instanceof Reindeer;
        if(!(animal instanceof Wolf wolf)||wolf.getType()!=EntityTypes.WOLF||!wolf.isTame()
                ||wolf.isOrderedToSit()||wolf.isInSittingPose())return false;
        // The driver may be unloaded during restoration. Never look up an entity to compare ownership.
        var keeper=wolf.getOwnerReference();
        return keeper!=null&&owner.equals(keeper.getUUID());
    }
}
