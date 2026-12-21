package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import org.realisticworldgen.fabric.WhaleCalfGoal.Swimmer;

/** A migrating adult coasts briefly to let its own calf regain the shoulder.
 * The calf's existing clear-water check supplies a fresh observation every tick.
 * The parent keeps its bearing and never stops to wait. */
final class WhaleCalfPace {
    static final int LIMIT=96,REST=200;
    static final double SLOW=.62;
    private UUID calf;
    private long seen,until,ready;

    // The adult can tick before or after the calf. No reference to either entity survives a tick.
    void observe(long now,UUID id,Swimmer young,Swimmer guide) {
        if(calf!=null&&(now>seen+1||now>=until)) release(now,calf);
        if(now<ready||calf!=null&&!calf.equals(id)) return;
        double gap=lag(young,guide);
        if(gap<=1) {release(now,id);return;}
        if(calf==null) {
            if(gap<4) return;
            calf=id;
            until=now+LIMIT;
        }
        seen=now;
    }

    void release(long now,UUID id) {
        if(calf==null||!calf.equals(id)) return;
        calf=null;
        ready=now+REST;
    }

    double speed(Whale adult) {
        if(calf==null||!(adult.level() instanceof ServerLevel sea)) return 1;
        long now=sea.getGameTime();
        if(now>seen+1||!(sea.getEntity(calf) instanceof Whale young)||!adult.getUUID().equals(young.parent())) {
            release(now,calf);
            return 1;
        }
        return speed(now,WhaleCalfGoal.read(young),WhaleCalfGoal.read(adult));
    }

    double speed(long now,Swimmer young,Swimmer guide) {
        if(calf==null) return 1;
        double gap=lag(young,guide);
        if(now<seen||now>seen+1||now>=until||gap<=1) {
            release(now,calf);
            return 1;
        }
        // Glide back to cruising speed as the calf closes in. The swim control and water
        // drag still determine actual acceleration; the route keeps its original bearing.
        return Math.max(SLOW,1-(gap-1)*.065);
    }

    private static double lag(Swimmer young,Swimmer guide) {
        if(!young.young()||guide.young()||!young.cruising()||!guide.cruising()) return 0;
        var axis=guide.forward();
        var delta=guide.feet().subtract(young.feet());
        double off=Math.abs(delta.x*axis.z-delta.z*axis.x);
        // Never slow in front of a calf swimming up the tail, across the fins or into a turn.
        // A tenth of a block allows the normal lateral correction around the shoulder.
        if(off<WhaleCalfGoal.FLANK-.1||off>WhaleCalfGoal.FLANK+4||delta.lengthSqr()>18*18
                ||Math.abs(delta.y)>3||Math.abs(guide.turn())>.02||young.forward().dot(axis)<.8
                ||young.drift().dot(axis)<.04||guide.drift().dot(axis)<.07) return 0;
        return delta.dot(axis)-WhaleCalfGoal.TRAIL;
    }
}
