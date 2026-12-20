package org.realisticworldgen.client;

import net.minecraft.core.particles.ParticleTypes;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.BaitballPackets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** R349, R399. THE CHURN OVER A BAITBALL, seen from across the water.
 *
 *  A ball near the surface throws the water about: fish breaking it, spray off the things diving into it, white water
 *  where it spins. R349 asks that this be visible "from far across the water, so a player can see it and sail to it", and
 *  that distance is past anything the client knows about fish -- so the server tells it where each ball is
 *  ({@link BaitballPackets.Ball}), and this draws the churn there, in the atmosphere lane's own budget.
 *
 *  <h2>R399, all four rules, because this is exactly the kind of effect they were written about</h2>
 *  <ul>
 *  <li>AT THE WATER'S OWN SURFACE. Nothing about the surface is sent. Every particle is placed at
 *      {@link Air.State#waterSurface} of ITS OWN column -- the fluid's top face, read from the block, including a partly
 *      filled one -- and never at the ball's height plus a guess, a block over it, or a heightmap's answer.</li>
 *  <li>ONLY ON WATER. A column whose top is not water answers {@link Air#DRY} and draws nothing: a ball against a rock
 *      or under a floe throws no spray onto the rock or the ice.</li>
 *  <li>WHATEVER THE BIOME. Nothing here asks one.</li>
 *  <li>NOTHING THAT WORKED IS MADE WORSE. This adds nothing near a ball that the fish and the birds do not already do --
 *      the gannet's plunge and the whale's lunge throw their own splash on the server, and they are left alone -- and it
 *      is thinnest close in, where the animals themselves are the picture, and does its work at the distance nothing else
 *      reaches.</li>
 *  </ul>
 *  Far off it draws through {@link Air#draw}, which is the one way past the game's silent thirty-two block particle cull,
 *  and it throws harder there so each puff swells bigger: at a hundred and fifty blocks a puff that did not would be under
 *  a pixel. */
final class BaitballChurn implements AirEffect {
    /** Distances the churn is drawn over: thin inside {@link #CLOSE}, full from {@link #NEAR}, gone past {@link #FAR}. */
    static final double CLOSE=10,NEAR=40,FAR=230;
    /** Particles a tick at full churn, and the share of them that is spray rather than splash or rings. */
    static final double RATE=5.5;
    /** Ticks a ball is remembered after the server last spoke of it. It speaks twice a second. */
    static final int KEEP=30;

    /** A ball the server has told this client of. Written on the client thread by the receiver, read by the tick. */
    static final class Seen {
        int id;double x,y,z,radius;int fish;float packed;long received;
    }
    private static final Map<Integer,Seen> BALLS=new HashMap<>();

    /** The server says there is a ball. */
    static void receive(BaitballPackets.Ball packet,long now) {
        var seen=BALLS.computeIfAbsent(packet.id(),k->new Seen());
        seen.id=packet.id();seen.x=packet.x();seen.y=packet.y();seen.z=packet.z();
        seen.radius=packet.radius();seen.fish=packet.fish();seen.packed=packet.packed();seen.received=now;
    }
    /** A ball in one world must not be drawn in the next. */
    static void forget() {BALLS.clear();}

    static boolean expired(long now,long received) {
        return now<received||now-received>KEEP;
    }

    private record Bid(Seen ball,double weight,double distance) {}
    private final List<Bid> bids=new ArrayList<>();
    private double total;

    @Override public String name() {return "baitball churn";}
    @Override public double cap() {return 30;}

    @Override public double want(Air.State s) {
        bids.clear();total=0;
        if(BALLS.isEmpty()) return 0;
        BALLS.values().removeIf(ball->expired(s.time,ball.received));
        for(var ball:BALLS.values()) {
            double d=Math.sqrt((ball.x-s.x)*(ball.x-s.x)+(ball.z-s.z)*(ball.z-s.z));
            double far=Air.fade(d,NEAR,FAR);
            if(far<=0) continue;
            // Thin close in, where the animals are the picture; full across the water, where nothing else is.
            double close=.35+.65*Math.min(1,Math.max(0,(d-CLOSE)/(NEAR-CLOSE)));
            double full=ball.packed*Math.min(1,ball.fish/36.0)+.15;
            double weight=far*close*full;
            if(weight<=0) continue;
            bids.add(new Bid(ball,weight,d));
            total+=weight;
        }
        return total*RATE;
    }

    @Override public void emit(Air.State s,double share) {
        if(bids.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var bid:bids) {
            int count=Air.count(s,share*bid.weight()/total);
            var ball=bid.ball();
            boolean far=bid.distance()>Air.CULL;
            // Harder throws far off: a puff's size comes from how hard it was thrown (AirPuffParticle).
            double throwUp=far?.30+.18*Math.min(1,bid.distance()/FAR):.13;
            double reach=ball.radius+.9;
            for(int i=0;i<count;i++) {
                double a=random.nextDouble()*Math.PI*2,r=reach*Math.sqrt(random.nextDouble());
                double x=ball.x+Math.cos(a)*r,z=ball.z+Math.sin(a)*r;
                // R399: this column's own water surface, from the fluid. Not water, not drawn.
                double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
                if(surface<=Air.DRY) continue;
                // A ball deep under the water throws nothing up: the churn is a ball AT the surface.
                if(ball.y+ball.radius<surface-4.5) continue;
                if(!Air.inSight(s,x,surface,z)) continue;
                double kind=random.nextDouble();
                if(far||kind<.62) {
                    Air.draw(s,AtmosphereContent.SEA_FOAM,x,surface+.05,z,
                            Math.cos(a)*.05+(random.nextDouble()-.5)*.05,throwUp*(.6+.6*random.nextDouble()),
                            Math.sin(a)*.05+(random.nextDouble()-.5)*.05);
                } else if(kind<.92) {
                    Air.draw(s,ParticleTypes.SPLASH,x,surface,z,(random.nextDouble()-.5)*.2,.12+random.nextDouble()*.16,(random.nextDouble()-.5)*.2);
                } else {
                    Air.draw(s,AtmosphereContent.RIPPLE,x,surface+.01,z,0,0,0);
                }
            }
        }
    }
}
