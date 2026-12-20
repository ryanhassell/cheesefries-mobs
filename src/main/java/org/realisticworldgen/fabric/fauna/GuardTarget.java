package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** A warning can outlive a player transfer. Check the actual target before looking, pursuing or striking. */
final class GuardTarget {
    private GuardTarget() {}

    // Allow a full rush and a retreat. The longest charge is the wild boar's 16 blocks.
    private static final double MAX_DISTANCE=32;

    static boolean present(LivingEntity defender,LivingEntity target) {
        return defender.isAlive()&&!defender.isBaby()&&target!=null&&target!=defender&&target.isAlive()
                &&target.level()==defender.level()&&(!(target instanceof Player p)||!p.isCreative()&&!p.isSpectator())
                &&defender.distanceToSqr(target)<=MAX_DISTANCE*MAX_DISTANCE;
    }
}
