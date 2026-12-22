package org.realisticworldgen.mixin;

import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Used only when a shoebill releases its own lure. Vanilla stop() leaves delayed replans armed. */
@Mixin(PathNavigation.class)
public interface ShoebillNavigationAccess {
    @Accessor("hasDelayedRecomputation") void cheesefries$setLureRetry(boolean pending);
}
