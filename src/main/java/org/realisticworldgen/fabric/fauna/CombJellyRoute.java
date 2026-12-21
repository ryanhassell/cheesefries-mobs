package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Keep the destination on the goal that selected it. The selector asks
 * a replacement for its destination before stopping the outgoing goal. */
abstract class CombJellyRoute extends Goal {
    private final Supplier<Vec3> position;
    private final Supplier<MoveControl<?>> control;
    private final int limit;
    private int elapsed;
    private Vec3 target;

    CombJellyRoute(Supplier<Vec3> position,Supplier<MoveControl<?>> control,int limit) {
        this.position=position;
        this.control=control;
        this.limit=limit;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    abstract Vec3 choose();
    boolean keep(Vec3 to,int age) {return true;}
    double speed(Vec3 to) {return 1;}

    @Override public boolean canUse() {
        elapsed=0;
        target=choose();
        return target!=null;
    }

    @Override public boolean canContinueToUse() {
        return target!=null&&elapsed<limit&&position.get().distanceToSqr(target)>.25&&keep(target,elapsed);
    }

    @Override public void tick() {
        elapsed++;
        control.get().setWantedPosition(target.x,target.y,target.z,speed(target));
    }

    @Override public void stop() {
        target=null;
        control.get().setWait();
    }
}
