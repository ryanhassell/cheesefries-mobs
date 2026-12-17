package org.realisticworldgen.client.mob;

import net.minecraft.util.Mth;

/** R432. How an animal that swims by beating its tail UP AND DOWN bends: a whale, an orca, and anything after them.
 *
 *  Reported from play: "animations for whales and orcas suck." Both models moved each hinge on its own sine, tuned by
 *  eye, with the lag between them typed in as a number of ticks; the result was a body of rigid slabs nodding at each
 *  other. A swimming cetacean is not that. Filmed from the side, what it does is ONE WAVE, running from the head back
 *  and growing as it goes:
 *  <ul>
 *  <li>the snout heaves a little, the body a third of the way back barely moves at all -- the NODE -- and from there
 *      the amplitude grows steeply to the flukes, which sweep through about a fifth of the animal's length;</li>
 *  <li>the wave is a little LONGER than the animal, so the flukes are most of a cycle behind the head;</li>
 *  <li>and the flukes themselves pitch hardest as they cross the middle of their stroke, a quarter of a cycle after the
 *      peduncle carrying them -- which is what "the flukes lag the peduncle" means, and it falls straight out of the
 *      wave's slope rather than being typed.</li>
 *  </ul>
 *  So a model describes its SPINE -- where along it its hinges are -- and the SHAPE of its stroke, and every link's
 *  pitch is the chord of the wave between the two stations it spans. Anything else that bends the spine in time --
 *  the roll over the back between breaths, the arch of a dive, a breach -- is another {@link Heave}, added to the
 *  stroke and read the same way, so every state bends the same body the same way and a new state is a curve, not a
 *  set of angles.
 *
 *  TURNING is the spine bent into an arc about its middle: the head into the turn, the tail swept round behind, and the
 *  body BANKED into it, as a big animal leans into a turn at speed rather than skidding round flat.
 *
 *  Model units throughout, along the ROOT part's own z (nose negative), with heave measured UP. */
public final class SwimWave {
    private SwimWave() {}

    /** The spine: the z of the snout, of every hinge from the front, and of the fluke tip; and under each of those
     *  stations how far the belly hangs below the line the stations lie on, and how far the flank stands out to each
     *  side -- which is what {@link #lowest} needs to keep a pitched, rolled animal out of its own floor. The ROOT is the
     *  link whose part carries the others, and its pivot is at {@code stations[root+1]} or {@code stations[root]}. */
    public record Spine(float[] stations,float[] belly,float[] half,int root,float pivot) {
        public float nose() {return stations[0];}
        public float tip() {return stations[stations.length-1];}
        public float length() {return tip()-nose();}
        public int links() {return stations.length-1;}
        /** How far along the animal a station is, 0 at the snout and 1 at the fluke tip. */
        public float along(float z) {return (z-nose())/length();}
    }

    /** The stroke along the body: its amplitude at the snout, at the node and at the fluke tip, each a share of the
     *  length; where along the body the node is; and the body wave's own length as a share of the animal's. */
    public record Shape(float head,float node,float tail,float nodeAt,float wavelength) {}

    /** Anything that raises the spine at a station, in model units UP. */
    @FunctionalInterface public interface Heave {float up(float along);}

    /** The stroke's amplitude envelope, a parabola through the head's and the tail's with its lowest at the node, and
     *  never under the node's own amplitude. */
    public static float envelope(Shape shape,float along) {
        float c2=(shape.tail()-shape.head())/(1-2*shape.nodeAt()),c1=-2*c2*shape.nodeAt();
        return Math.max(shape.node(),shape.head()+c1*along+c2*along*along);
    }
    /** The stroke as a heave: the travelling wave at this phase, with the amplitude scaled (1 is the shape's own). */
    public static Heave stroke(Spine spine,Shape shape,float phase,float amplitude) {
        float length=spine.length();
        return along->amplitude*envelope(shape,along)*length*Mth.sin(phase-Mth.TWO_PI*along/shape.wavelength());
    }
    /** Two heaves together. */
    public static Heave plus(Heave a,Heave b) {return along->a.up(along)+b.up(along);}

    /** A hump that runs back along the body: each station rises and falls in turn, the snout first, peaking at the
     *  given time plus the station's own share of the travel. What an animal's back does as it rolls over the surface:
     *  from a boat, the head comes up, then the back, then the stock, because the whole animal is moving along an arc.
     *  {@code at} is where the cycle is, 0 to 1; the hump at a station lasts {@code width} of the cycle, and it stands
     *  as high as a curve through its height at the head, at the middle and at the tail says. */
    public static Heave roll(float at,float start,float travel,float width,float head,float middle,float tail) {
        return along->{
            float x=(at-start-along*travel)/width;
            if(x<=-1||x>=1) return 0;
            float c=Mth.cos(x*Mth.HALF_PI);
            float h=head*(1-along)*(1-2*along)+middle*4*along*(1-along)+tail*along*(2*along-1);
            return h*c*c;
        };
    }

    /** Every link's pitch, radians, positive with its rear end HIGHER -- which for a part is its xRot, nose down -- as
     *  the chord of the heave between the two stations the link spans. */
    public static void pitches(Spine spine,Heave heave,float[] out) {
        float[] z=spine.stations();
        for(int i=0;i<spine.links();i++) {
            float a=heave.up(spine.along(z[i])),b=heave.up(spine.along(z[i+1]));
            out[i]=(float)Math.atan2(b-a,z[i+1]-z[i]);
        }
    }
    /** MF-G0j. A fish beats its tail SIDE TO SIDE, where a whale beats it up and down: the same travelling wave, written to
     *  YAW instead of pitch. The {@link Heave} is read as a SWAY here -- how far a station stands to the animal's RIGHT, model
     *  units, negative to the left -- so {@link #stroke} and {@link #plus} build it exactly as they build a heave, and every
     *  link's yaw is the chord of the sway between the two stations it spans: positive where the link points to the right of
     *  dead ahead, which is {@link #bends}' sign too (a link whose FRONT stands further right than its rear points right).
     *  Nothing is written to pitch: the stroke of a fish never nods. */
    public static void lateral(Spine spine,Heave sway,float[] yawOut) {
        float[] z=spine.stations();
        for(int i=0;i<spine.links();i++) {
            float front=sway.up(spine.along(z[i])),rear=sway.up(spine.along(z[i+1]));
            yawOut[i]=(float)Math.atan2(front-rear,z[i+1]-z[i]);
        }
    }
    /** The same, also filling {@code pitchOut} with nought for every link, so a model can apply both arrays to its hinges
     *  without knowing which way its stroke runs. */
    public static void lateral(Spine spine,Heave sway,float[] yawOut,float[] pitchOut) {
        lateral(spine,sway,yawOut);
        java.util.Arrays.fill(pitchOut,0,spine.links(),0F);
    }

    /** Every link's yaw, radians, positive to the animal's right, for a turn of -1 to 1: the spine bent into an arc of
     *  {@code bend} radians about its middle, so the head points into the turn and the tail is swept round behind. */
    public static void bends(Spine spine,float turn,float bend,float[] out) {
        float[] z=spine.stations();
        float middle=(spine.nose()+spine.tip())/2,k=turn*bend/spine.length();
        for(int i=0;i<spine.links();i++) out[i]=k*(middle-(z[i]+z[i+1])/2);
    }

    /** The LOWEST the animal reaches under its root pivot, in model units UP (so negative is below it), with every link
     *  at the given pitch, the root's pivot raised by {@code heave}, the whole animal pitched by {@code pitch} on top of
     *  its links, bent sideways by {@code yaws} and rolled by {@code roll}. Walks the chain from the root's pivot both
     *  ways, and at each station takes the belly under it, or -- rolled -- the lower corner of its section, which is what
     *  hits the floor first; a station a bend has carried out to one side is that much further over when rolled. */
    public static float lowest(Spine spine,float[] pitches,float[] yaws,float heave,float pitch,float roll) {
        return lowest(spine,pitches,yaws,heave,pitch,roll,null);
    }
    /** The same, with something hanging lower than the belly at some stations this frame -- an open jaw -- by the
     *  given amount at each (null for none). */
    public static float lowest(Spine spine,float[] pitches,float[] yaws,float heave,float pitch,float roll,float[] extra) {
        float[] z=spine.stations();
        float c=Math.abs(Mth.cos(roll)),s=Math.abs(Mth.sin(roll));
        float low=Float.MAX_VALUE;
        // Forward from the pivot, then back from it: the pivot sits on a station.
        int at=nearest(z,spine.pivot());
        float y=heave,x=0;
        for(int i=at;i>=0;i--) {
            // A link pitched rear-up has its front LOWER than its rear.
            if(i<at) {y-=(z[i+1]-z[i])*Mth.sin(pitches[i]+pitch);x+=(z[i+1]-z[i])*Mth.sin(yaws[i]);}
            low=Math.min(low,y-((spine.belly()[i]+(extra==null?0:extra[i]))*c+(spine.half()[i]+Math.abs(x))*s));
        }
        y=heave;x=0;
        for(int i=at;i<z.length;i++) {
            if(i>at) {y+=(z[i]-z[i-1])*Mth.sin(pitches[i-1]+pitch);x+=(z[i]-z[i-1])*Mth.sin(yaws[i-1]);}
            low=Math.min(low,y-((spine.belly()[i]+(extra==null?0:extra[i]))*c+(spine.half()[i]+Math.abs(x))*s));
        }
        return low;
    }
    private static int nearest(float[] z,float pivot) {
        int best=0;
        for(int i=1;i<z.length;i++) if(Math.abs(z[i]-pivot)<Math.abs(z[best]-pivot)) best=i;
        return best;
    }

    /** A bump, 0 to 1 and back, over [from, to] of a cycle, smooth at both ends; nought outside it. */
    public static float bump(float at,float from,float to) {
        if(at<=from||at>=to) return 0;
        float x=Mth.sin((at-from)/(to-from)*Mth.PI);
        return x*x;
    }
    /** Smoothly from 0 to 1 over [from, to]. */
    public static float ramp(float at,float from,float to) {
        return MobAnimations.ease((at-from)/(to-from));
    }
}
