package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One mid-flight diversion. The route planner has already verified shallow magnetite. */
final class DoveWatch {
    private static final int SAMPLE=5;
    private final Map<UUID,Focus> observers=new HashMap<>();
    private int age;

    /** Three sightings over half a second. Looking away breaks the sequence. */
    static final class Focus {
        private long last;
        private int count;
        boolean told() {return count==3;}
        boolean observe(long tick) {
            if(told()||count>0&&last==tick) return false;
            count=last+SAMPLE==tick?count+1:1;
            last=tick;
            return told();
        }
    }

    // The individual doves orbit several blocks outside the flock's small hitbox.
    static boolean aimed(Vec3 eye,Vec3 look,Vec3 centre) {
        Vec3 delta=centre.subtract(eye);
        double d2=delta.lengthSqr(),along=delta.dot(look);
        if(d2>RockDoveFlock.COMMUTE_RANGE*RockDoveFlock.COMMUTE_RANGE||along<=0||along*along<.96*d2) return false;
        Vec3 miss=delta.subtract(look.scale(along));
        return miss.horizontalDistanceSqr()<=4.75*4.75&&Math.abs(miss.y)<=1.5;
    }

    void tick(RockDoveFlock flock) {
        if(++age<RockDoveFlock.OPEN_TICKS||age%SAMPLE!=0||!flock.isAlive()) return;
        for(var player:flock.level().players()) {
            if(!player.isScoping()||!player.isAlive()||player.isSpectator()||flock.isInvisibleTo(player)) continue;
            var id=player.getUUID();
            var focus=observers.get(id);
            if(focus!=null&&focus.told()) continue;
            if(!aimed(player.getEyePosition(),player.getViewVector(1),flock.position().add(0,.5,0))) continue;
            var from=player.blockPosition();
            var to=flock.blockPosition();
            if(!flock.level().hasChunksAt(BlockPos.min(from,to),BlockPos.max(from,to))
                    ||!player.hasLineOfSight(flock)) continue;
            if(focus==null) {
                focus=new Focus();
                observers.put(id,focus);
            }
            if(focus.observe(flock.level().getGameTime())) player.sendOverlayMessage(Component.translatableWithFallback(
                    "message.realistic_worldgen.rock_dove.magnetite","Rock doves circle loosely. Magnetite may be nearby."));
        }
    }
}
