package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.Heron;
import java.util.ArrayList;
import java.util.List;

/** R378, R314. The splash of a heron's strike.
 *
 *  A heron hunting and a heron standing are the same grey post in the shallows for minutes at a time, and that is the
 *  point of the bird -- until the neck goes. What a player across a river sees of the strike is not the neck, which is
 *  quick and thin, but the WATER where the bill went in: a small bright splash and a ring spreading from it. Hit or miss,
 *  because the bill goes into the water either way, and most strikes miss.
 *
 *  It hangs off the bird's own synchronised state: {@code STRIKE} with its phase climbing, and the bill reaching the
 *  water half way through it, which is where {@code Heron} decides whether the fish is taken. The splash goes up on the
 *  tick the phase passes half way -- or, if the client was not told that tick, on the tick the strike ends -- once a
 *  strike and never twice. It is drawn at the water's own surface in front of the head, asked of the block (R399): a
 *  heron that struck at a frog on the mud throws nothing. */
final class HeronThrows extends AnimalThrows {
    /** How far in front of the bird the bill reaches at the bottom of a strike, in blocks. */
    static final double REACH=1.1;
    /** Half way through the strike, in hundredths: where the bill meets the water. */
    static final int BOTTOM=50;

    private record Throw(double x,double surface,double z) {}
    private static final class Watch {byte work,phase;boolean struck;}

    private final Int2ObjectOpenHashMap<Watch> watched=new Int2ObjectOpenHashMap<>();
    private final List<Throw> throwing=new ArrayList<>();

    @Override public String name() {return "heron throws";}
    @Override public double cap() {return AirThrows.HERON_CAP;}

    @Override void forget() {
        watched.clear();throwing.clear();
    }

    @Override double survey(Air.State s) {
        throwing.clear();
        byte strike=(byte)Heron.Work.STRIKE.ordinal();
        for(var entity:s.entities) {
            if(!(entity instanceof Heron heron)) continue;
            var was=watched.get(heron.getId());
            byte work=(byte)heron.working().ordinal(),phase=(byte)Math.round(heron.phase()*100);
            if(was==null) {
                was=new Watch();was.work=work;was.phase=phase;was.struck=true;
                watched.put(heron.getId(),was);
                continue;
            }
            if(work==strike&&was.work!=strike) was.struck=false;
            boolean bottom=work==strike&&phase>=BOTTOM||work!=strike&&was.work==strike;
            if(bottom&&!was.struck) {
                was.struck=true;
                double yaw=Math.toRadians(heron.getYHeadRot());
                double x=heron.getX()-Math.sin(yaw)*REACH,z=heron.getZ()+Math.cos(yaw)*REACH;
                double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
                if(surface>Air.DRY&&s.distance(x,surface,z)<=AirThrows.NEAR_FAR) throwing.add(new Throw(x,surface,z));
            }
            was.work=work;was.phase=phase;
        }
        if(watched.size()>32&&throwing.isEmpty()) watched.clear();
        return throwing.size()*AirThrows.HERON_STRIKE;
    }

    @Override public void emit(Air.State s,double share) {
        if(throwing.isEmpty()||share<=0) return;
        var random=s.random;
        double each=share/throwing.size();
        for(var thrown:throwing) {
            int count=Air.count(s,each);
            if(!Air.inSight(s,thrown.x(),thrown.surface(),thrown.z())) continue;
            for(int i=0;i<count;i++) {
                if(i==0) Air.draw(s,AtmosphereContent.RIPPLE,thrown.x(),thrown.surface()+.01,thrown.z(),0,.5,0);
                else Air.draw(s,ParticleTypes.SPLASH,thrown.x()+(random.nextDouble()-.5)*.3,thrown.surface(),
                        thrown.z()+(random.nextDouble()-.5)*.3,(random.nextDouble()-.5)*.10,.14+random.nextDouble()*.12,
                        (random.nextDouble()-.5)*.10);
            }
        }
    }
}
