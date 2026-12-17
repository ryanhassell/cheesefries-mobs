package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/** SMALL FAUNA 2 (SF2-3, design 2.0.4 item 1). Looks at swarms round a swarm. */
public final class Swarms {
    private Swarms() {}

    /** The swarms of the same entity type within {@code radius} blocks of {@code swarm}, not itself, alive, nearest first. ONE box query
     *  round the swarm, never a radius over the level (a whale asks this once per lunge, not per tick). */
    public static List<SwarmEntity> patch(Level level,SwarmEntity swarm,double radius) {
        double r2=radius*radius;
        var found=level.getEntitiesOfClass(SwarmEntity.class,swarm.getBoundingBox().inflate(radius),
                e->e!=swarm&&e.isAlive()&&e.getType()==swarm.getType()&&e.distanceToSqr(swarm)<=r2);
        return found.stream().sorted(Comparator.comparingDouble(e->e.distanceToSqr(swarm))).toList();
    }
}
