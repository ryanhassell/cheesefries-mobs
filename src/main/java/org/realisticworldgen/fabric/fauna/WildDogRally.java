package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;

/** Shared by one chase. A dog arriving alone watches for the others and saves the call. */
final class WildDogRally {
    final Vec3 spot;
    final long end;
    private boolean called;

    WildDogRally(Vec3 spot,long now) {
        this.spot=spot;
        end=now+135;
    }

    boolean arrived(Vec3 p) {
        return p.distanceToSqr(spot)<=4;
    }

    // Prefer a dog already at the meeting over one passing close on the way back.
    // Watch returning dogs up to eight blocks away.
    double rank(Vec3 self,Vec3 other) {
        double gap=self.distanceToSqr(other);
        if(gap>64||Math.abs(self.y-other.y)>1)return Double.POSITIVE_INFINITY;
        return arrived(other)?gap:64+gap;
    }

    boolean call(long now) {
        if(called||now>=end)return false;
        called=true;
        return true;
    }
}
