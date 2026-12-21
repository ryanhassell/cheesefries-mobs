package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;

/** SMALL FAUNA SF-4 look A, installed by SF-29: the flounder as a slab, two rippling fringes and a narrow tail.
 *
 *  <pre>
 *   body     one 5 x 2 x 10 slab, the front corners rounded by the skin's alpha (the walls go with them)
 *   dorsal   THREE planes 2 x (4, 3, 3) hinged in a row along the body's +x edge: the dorsal fringe, which on a flounder
 *            lying on its left side is the edge toward the dorsal side. Each flaps about the same inner edge a lag after
 *            the one in front, so the fin ripples instead of tilting as one plank
 *   anal     the same on the -x edge
 *   tail     a plane 3 x 4 hinged at the rear (a third of the fish's width, not the slab's whole five)
 *  </pre>
 *  Seen from above the slab and the two half-oval fringes make the 9 x 14 oval; seen from the side it is a 2-unit plank.
 *  BOTH EYES ARE PAINTED on the top face, one ahead of the other, on the dorsal side; there is no part for them.
 *
 *  The motion is a handful of hinges because a flatfish has no limbs: the body lifts, pitches and sinks into the bed
 *  ({@code buried}), each fringe is three planes a fixed lag apart so a wave runs down the fin, and the tail sweeps.
 *  {@link #pose} is the pure half (the numbers); {@link #setupAnim} puts them on the parts. */
public final class FlounderModel extends EntityModel<FlounderRenderState> {
    static final float BODY_Y=23F;
    static final int[] SEG_Z={-5,-1,2},SEG_LEN={4,3,3},SEG_U={0,12,22};
    /** Fringe segments per side, front to rear. */
    public static final int SEGS=3;
    private final ModelPart body,tail;
    private final ModelPart[] dorsal=new ModelPart[SEGS],anal=new ModelPart[SEGS];

    /** Everything the model applies to its parts. Lifts are model units above the bed; angles are radians. */
    public record Pose(float lift,float sink,float pitch,float roll,float yaw,float surge,
                       float[] dorsal,float[] anal,float tailYaw,float tailPitch) {}

    public FlounderModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<SEGS;i++) {dorsal[i]=body.getChild("dorsal"+i);anal[i]=body.getChild("anal"+i);}
        tail=body.getChild("tail");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-1,-5,5,2,10),
                PartPose.offset(0,BODY_Y,0));
        for(int i=0;i<SEGS;i++) {
            body.addOrReplaceChild("dorsal"+i,ModelShapes.plane(SEG_U[i],12,ModelShapes.Axis.Y,0,0,0,2,SEG_LEN[i]),
                    PartPose.offset(2.5F,0,SEG_Z[i]));
            body.addOrReplaceChild("anal"+i,ModelShapes.plane(32+SEG_U[i],12,ModelShapes.Axis.Y,-2,0,0,2,SEG_LEN[i]),
                    PartPose.offset(-2.5F,0,SEG_Z[i]));
        }
        body.addOrReplaceChild("tail",ModelShapes.plane(0,16,ModelShapes.Axis.Y,-1.5F,0,0,3,4),PartPose.offset(0,0,5));
        return LayerDefinition.create(mesh,64,32);
    }

    static float smooth(float x) {x=Math.clamp(x,0,1);return x*x*(3-2*x);}

    /** The pose of one frame. Pure over the render state (the tests read it). */
    public static Pose pose(FlounderRenderState st) {
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float s=Math.clamp(st.settled,0,1),k=Math.clamp(st.strike,0,1),r=st.ripple;
        float flee=Math.clamp(st.flee,0,1);
        float g=Math.clamp(Math.max(st.glide,flee),0,1);
        // Out of water it lies where it fell: no hover, a limp fringe.
        float wet=st.inWater?1F:0F,limp=st.inWater?1F:.35F;
        // The strike's two beats: the head and shoulders cock up and back (wind), then the body slams forward (lunge).
        float wind=smooth(k/.3F)*(1-smooth((k-.3F)/.1F));
        float lunge=smooth((k-.3F)/.12F)*(1-smooth((k-.5F)/.35F));
        float up=Math.max(wind,lunge);
        float free=1-s;
        float breath=Mth.sin(t*.11F+own);
        float buried=Math.clamp(st.buried,0,.4F)*(1-up);

        float lift=wet*free*(1.4F+.9F*g)+2.2F*wind+1.0F*lunge;
        float sink=buried*2F;
        float pitch=-.04F*g*free-.30F*wind+.24F*lunge-.20F*Mth.sin(Mth.PI*s)+.012F*breath*s;
        float roll=.05F*g*Mth.sin(r*.5F+1.2F+own)+.03F*free*Mth.sin(t*.07F+own);
        // On the way down, lead with the nose and bank gently with the
        // fin wave. Keep the strike, escape and burial poses independent.
        if(st.dive>0&&st.inWater&&s==0&&flee==0&&k==0) {
            pitch+=st.dive*.18F;
            roll+=st.dive*.13F*Mth.sin(r*.25F+own);
        }
        float yaw=.07F*g*Mth.sin(r*.5F+own);
        float surge=1.0F*wind-3.0F*lunge;

        // The fringe is three planes a fixed lag apart: the wave starts at the head and runs back, growing as it goes.
        float flapAmp=(.12F+.45F*g+.10F*free+.30F*up+.15F*flee)*limp;
        float droop=.14F*s*(1-up);
        float[] dorsal=new float[SEGS],anal=new float[SEGS];
        for(int i=0;i<SEGS;i++) {
            float lag=i*1.25F,grow=.75F+.25F*i;
            dorsal[i]=droop-flapAmp*grow*Mth.sin(r-lag);
            anal[i]=-droop+flapAmp*grow*Mth.sin(r+.7F-lag);
        }

        float tailYaw=((.08F+.30F*g)*Mth.sin(r*.5F+own*.3F+1F)+.5F*up*Mth.sin(k*Mth.PI*4)+.10F*Mth.sin(t*.05F+own)*s)*limp;
        float tailPitch=.06F*Mth.sin(r*.5F+.5F)-.10F*lunge;
        return new Pose(lift,sink,pitch,roll,yaw,surge,dorsal,anal,tailYaw,tailPitch);
    }

    @Override public void setupAnim(FlounderRenderState st) {
        super.setupAnim(st);
        var p=pose(st);
        body.y=BODY_Y-p.lift()+p.sink();
        body.z=p.surge();
        body.xRot=p.pitch();body.zRot=p.roll();body.yRot=p.yaw();
        for(int i=0;i<SEGS;i++) {dorsal[i].zRot=p.dorsal()[i];anal[i].zRot=p.anal()[i];}
        tail.yRot=p.tailYaw();tail.xRot=p.tailPitch();
    }
}
