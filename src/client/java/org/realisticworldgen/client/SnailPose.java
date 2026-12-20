package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** SMALL FAUNA 2.7 (SF2-51). What the snail's model uses besides its boxes: the variants' shell scale and tilt, the withdraw curve, and
 *  the flip. */
public final class SnailPose {
    private SnailPose() {}

    public static final String[] VARIANTS={"brown","pale","lymnaea","ramshorn"};
    /** Per variant: shell scale x, y, z, and the rest tilt (negative = the spire leaning back). The garden shell is the model; the
     *  lymnaea is the same tiers stretched up and narrowed and laid back; the ramshorn is the same tiers squeezed to a disc that stands
     *  on edge. One UV layout, one geometry. */
    static final float[][] SHELL={{1,1,1,-.12F},{1,1,1,-.17F},{.75F,1.05F,.8F,-.27F},{.5F,1F,1.1F,-.04F}};
    /** How high the surface film stands over the box floor so the inverted studio snail hangs from it, per variant. */
    public static final float[] SURFACE={6F,6F,6.5F,6F};

    static float smooth(float x) {x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    /** The body goes in after the stalks have gone, and comes out before they do. */
    static float bodyIn(float w) {return smooth((w-.12F)/.88F);}
    static float stalksIn(float w) {return smooth(w*2.5F);}
    /** The studio's withdraw loop: touched, stalks in, body in, held, body out, stalks out. */
    public static float withdrawLoop(float p) {
        return smooth((p-.08F)/.30F)-smooth((p-.66F)/.26F);
    }
    /** A brief flinch of one stalk, at its own times. */
    static float flinch(float t,float own,int s) {
        float v=Mth.sin(t*.043F+own*(s+1)+s*3.1F);
        return v<=0?0:.5F*(float)Math.pow(v,14);
    }
    /** Hangs a top-level part under the surface: a half turn about the length of the snail through the plane of the film. */
    static void flip(ModelPart part,float plane,float amount) {
        if(amount<=0) return;
        part.x=Mth.lerp(amount,part.x,-part.x);
        part.y=Mth.lerp(amount,part.y,2*plane-part.y);
        part.zRot+=Mth.PI*amount;
    }
}
