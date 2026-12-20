package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.SeaOtter;

/** R378. What a sea otter throws while it works, so a player at a distance can tell what it is doing.
 *
 *  R378's whole point is that this is not decoration on top of a behaviour: it is how the behaviour is READ. An otter on
 *  its back at fifty blocks is a dot. An otter on its back at fifty blocks throwing a spray of shell every second or so
 *  is an otter cracking something open, and a player who sees that knows there is a shell bed under it.
 *
 *  So nothing here runs on a timer of its own. {@link SeaOtter} already counts its blows into synchronised data --
 *  deliberately, and its own comment says why: so that a client can watch the count change rather than guess when a blow
 *  lands. That counter is what this watches. When it ticks over, a blow has just landed, and the shell fragments and the
 *  splash go out at that instant, off the otter's chest where the stone is. A blow the server never sent throws nothing;
 *  a blow it did send always throws something, and the two can never drift apart.
 *
 *  A dive throws its own splash at the surface the otter has just gone through, which is the other thing a player reads
 *  an otter by: the ring of water where one was a moment ago. */
final class OtterThrows extends AnimalThrows {
    static final double FAR=48;
    /** Fragments and splash droplets one blow throws, and what a dive throws. */
    static final double FRAGMENTS=5,DROPS=4,DIVE=7;

    /** The blow count and the work each otter was last seen at. */
    private final Int2ByteOpenHashMap blows=new Int2ByteOpenHashMap();
    private final Int2ByteOpenHashMap work=new Int2ByteOpenHashMap();
    /** What each otter has done THIS tick, resolved in want and spent in emit. */
    private final Int2ByteOpenHashMap did=new Int2ByteOpenHashMap();
    static final byte HAMMERED=1,DIVED=2;
    private double total;

    @Override public String name() {return "otter throws";}
    @Override public double cap() {return 24;}

    @Override void forget() {
        blows.clear();work.clear();did.clear();total=0;
    }

    @Override double survey(Air.State s) {
        did.clear();total=0;
        for(var entity:s.entities) {
            if(!(entity instanceof SeaOtter otter)) continue;
            int id=otter.getId();
            byte now=otter.blows(),state=(byte)otter.act().ordinal();
            boolean knew=blows.containsKey(id);
            byte wasBlows=blows.put(id,now),wasWork=work.put(id,state);
            if(!knew) continue;                                   // the first sighting is not a blow
            if(s.distance(otter.getX(),otter.getY(),otter.getZ())>FAR) continue;
            byte done=0;
            // A blow has landed when the count the server keeps has changed. Nothing here times anything.
            if(now!=wasBlows) {done|=HAMMERED;total+=FRAGMENTS+DROPS;}
            if(state!=wasWork&&otter.act()==SeaOtter.Act.DIVE) {done|=DIVED;total+=DIVE;}
            if(done!=0) did.put(id,done);
        }
        // Otters that have gone are forgotten, or the maps grow for as long as the world is open.
        if(did.isEmpty()&&blows.size()>64) {blows.clear();work.clear();}
        return total;
    }

    @Override public void emit(Air.State s,double share) {
        if(did.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var entity:s.entities) {
            if(!(entity instanceof SeaOtter otter)) continue;
            byte done=did.get(otter.getId());
            if(done==0) continue;
            // The chest: an otter hammers on its back, so the stone and the shell are on top of it at the surface.
            double x=otter.getX(),y=otter.getY()+otter.getBbHeight()*.62,z=otter.getZ();
            if(!Air.inSight(s,x,y,z)) continue;
            if((done&HAMMERED)!=0) {
                int fragments=Air.count(s,share*FRAGMENTS/total);
                for(int i=0;i<fragments;i++)
                    Air.draw(s,AtmosphereContent.FRAGMENT,x,y,z,
                            (random.nextDouble()-.5)*.22,.10+.14*random.nextDouble(),(random.nextDouble()-.5)*.22);
                int drops=Air.count(s,share*DROPS/total);
                for(int i=0;i<drops;i++)
                    Air.draw(s,ParticleTypes.SPLASH,x+(random.nextDouble()-.5)*.6,y,z+(random.nextDouble()-.5)*.6,
                            (random.nextDouble()-.5)*.18,.12+.14*random.nextDouble(),(random.nextDouble()-.5)*.18);
            }
            if((done&DIVED)!=0) {
                // R399: at the water's own top face, asked of the block. This was drawn half a block over the animal's
                // feet, which is wherever the otter happened to be and not where the water is.
                double surface=s.waterSurface(otter.getBlockX(),otter.getBlockZ());
                int drops=surface>Air.DRY?Air.count(s,share*DIVE/total):0;
                for(int i=0;i<drops;i++)
                    Air.draw(s,ParticleTypes.SPLASH,x+(random.nextDouble()-.5)*.9,surface,
                            z+(random.nextDouble()-.5)*.9,
                            (random.nextDouble()-.5)*.25,.18+.2*random.nextDouble(),(random.nextDouble()-.5)*.25);
            }
        }
    }
}
