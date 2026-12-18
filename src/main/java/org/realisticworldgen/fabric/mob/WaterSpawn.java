package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelReader;

/** Water-dwelling animals outside the WaterAnimal hierarchy also need to fit in water.
 * Keep the entity and terrain checks even for a group placed directly by LandStock. */
public final class WaterSpawn {
    private WaterSpawn() {}

    public static boolean fits(Mob mob,LevelReader level) {
        var box=mob.getBoundingBox();
        if(!level.isUnobstructed(mob)||!level.noCollision(mob,box)) return false;
        for(var cell:BlockPos.betweenClosed(box.deflate(1.0E-7))) {
            var fluid=level.getFluidState(cell);
            if(!fluid.isEmpty()&&!fluid.is(FluidTags.WATER)) return false;
        }
        return true;
    }
}
