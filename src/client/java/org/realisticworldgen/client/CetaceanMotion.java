package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.SwimWave;

/** Shared playback for the hand-keyed whale and orca rigs. */
final class CetaceanMotion {
    private CetaceanMotion() {}

    /** Periodic cubic interpolation with the same centred tangents as the authored loop. */
    static float sample(float[] keys,float cycle) {
        float frame=cycle*keys.length;
        int i=Mth.floor(frame),n=keys.length;
        float t=frame-i;
        float a=keys[(i+n-1)%n],b=keys[i%n],c=keys[(i+1)%n],d=keys[(i+2)%n];
        return b+.5F*t*((c-a)+t*((2*a-5*b+4*c-d)+t*(3*(b-c)+d-a)));
    }

    static float pulse(float t,float start,float peak,float end) {
        return SwimWave.ramp(t,start,peak)-SwimWave.ramp(t,peak,end);
    }

    /** Project each baked box onto world down, including all parent rotations.
     * The lowest corner can belong to a banked fin or an open jaw. */
    static final class Clearance {
        private final PoseStack bounds=new PoseStack();
        private float bottom;
        private final ModelPart.Visitor measure=(pose,path,index,box)->{
            var m=pose.pose();
            float x=m.m01()>=0?box.maxX:box.minX;
            float y=m.m11()>=0?box.maxY:box.minY;
            float z=m.m21()>=0?box.maxZ:box.minZ;
            bottom=Math.max(bottom,m.m31()*16+m.m01()*x+m.m11()*y+m.m21()*z);
        };

        void apply(ModelPart body,float distanceBelowBox) {
            bottom=0;
            body.visit(bounds,measure);
            // Model y=24 is the collision box floor. Leave a small margin above the bed.
            body.y-=Math.max(0,bottom-(24+16*distanceBelowBox-.9F));
        }
    }
}
