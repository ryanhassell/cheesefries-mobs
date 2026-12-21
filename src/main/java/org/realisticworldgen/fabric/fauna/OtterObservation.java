package org.realisticworldgen.fabric.fauna;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.OtterReach;
import org.realisticworldgen.fabric.RiverObservation;
import org.realisticworldgen.fabric.RiverOtter;

/** Reuse the journal's first visible hit, once per ten ticks. No independent search for otters or players. */
final class OtterObservation {
    private static final Identifier EVENT=RiverObservation.id("otter_current");
    private static final Map<ServerPlayer,Sample> LAST=new WeakHashMap<>();
    private OtterObservation() {}

    record Sample(UUID otter,int tick,int age,Vec3 point,Vec3 down) {}

    static void watch(ServerLevel level,ServerPlayer player,RiverOtter otter) {
        var before=LAST.remove(player);
        if(player.getCamera()!=player||player.distanceToSqr(otter)>RiverObservation.RANGE*RiverObservation.RANGE
                ||!otter.isInWater()||otter.isPassenger()||otter.mayBeLeashed()||otter.hunting()
                ||otter.hurtTime>0||otter.getTarget()!=null||!otter.getMainHandItem().isEmpty()) return;
        var flow=OtterReach.current(level,otter.blockPosition());
        if(flow==null) return;
        var down=new Vec3(flow.x,0,flow.z).normalize();
        if(otter.getDeltaMovement().dot(down)<=0) return;
        var sample=new Sample(otter.getUUID(),player.tickCount,otter.tickCount,otter.position(),down);
        if(withCurrent(before,sample)) RiverObservation.award(player,EVENT);
        LAST.put(player,sample);
    }

    static boolean withCurrent(Sample a,Sample b) {
        if(a==null||!a.otter.equals(b.otter)||b.tick-a.tick!=10||b.age-a.age!=10) return false;
        var delta=b.point.subtract(a.point);
        double d=delta.horizontalDistance();
        return d>=.30&&d<=1.65&&Math.abs(delta.y)<.8&&delta.dot(a.down)>=.8*d&&delta.dot(b.down)>=.8*d;
    }
}
