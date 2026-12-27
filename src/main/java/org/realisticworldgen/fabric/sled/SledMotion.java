package org.realisticworldgen.fabric.sled;

import net.minecraft.world.entity.player.Input;

/** One server tick of rider input. Speed is signed blocks/tick, yaw is Minecraft degrees. */
final class SledMotion {
    enum Surface { SNOW, ICE, LAND, WATER }
    record Step(double speed, float yaw) {}

    private SledMotion() {}

    static Step drive(double speed, float yaw, Input input, Surface surface, int pullers,
                      boolean sleigh, boolean strained) {
        if (!Double.isFinite(speed)) speed = 0;
        if (!Float.isFinite(yaw)) yaw = 0;
        boolean ice = surface == Surface.ICE;
        boolean land = surface == Surface.LAND;
        double top = land ? .07 : ice ? .48 : .42;
        double back = land ? .025 : .09;
        if (strained || pullers < 1 || pullers > (sleigh ? 2 : 4)
                || surface == null || surface == Surface.WATER) {
            return new Step(brake(Math.clamp(speed, -back, top), .12), yaw);
        }

        // One reindeer pulls like a pair of dogs. A small team can still get moving promptly.
        int team = sleigh ? 2 * pullers : pullers;
        double power = (3 + team) / 7.0;
        double limit = power * top;
        double reverse = power * back;
        speed = Math.clamp(speed, -reverse, limit);
        if (input == null) input = Input.EMPTY;

        // Opposite throttle must pass through a stopped tick before changing direction.
        if (input.jump() || (input.forward() && input.backward())) {
            speed = brake(speed, .085);
        } else if (input.forward()) {
            speed = speed < 0 ? brake(speed, .036)
                    : Math.min(limit, speed + power * (land ? .0055 : ice ? .0085 : .011));
        } else if (input.backward()) {
            speed = speed > 0 ? brake(speed, ice ? .026 : .036)
                    : Math.max(-reverse, speed - power * .004);
        } else {
            speed = brake(speed, land ? .012 : ice ? .003 : .008);
        }

        // Let the rider line up before moving. Keep turns continuous across +/-180.
        if (input.left() != input.right()) {
            float turn = (float) (2.5 + Math.abs(speed) * (ice ? 2.5 : 5));
            yaw += input.left() ? -turn : turn;
        }
        return new Step(speed, yaw);
    }

    private static double brake(double speed, double drag) {
        if (Math.abs(speed) <= drag) return 0;
        return speed > 0 ? speed - drag : speed + drag;
    }
}
