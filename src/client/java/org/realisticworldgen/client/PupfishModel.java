package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.27 (SF2-58). The desert pupfish, the picked look B (user, 2026-10-20: "Pupfish B", sf2/look-desert_pupfish r2,
 *  c49c706f9): SEVEN parts, a deep stubby barrel (2 x 3 x 4) with a one-row head, a free upturned SNOUT that nips at the bed on its own
 *  hinge, a one-row tail stalk with a four-row fan, a dorsal, an ANAL fin, and TWO pectorals (one part each, hinged at their own
 *  front-top corner so they beat out of step). Five long, hitbox .3 x .34 (the box covers the dorsal and the pectorals). The eye is
 *  painted on the head (flush), never a part.
 *
 *  <p>UV sheet 32 x 16, two skins on ONE layout: BLUE (breeding males in the warm season: iridescent blue, a black tail band) and DULL
 *  (olive-brown with hard dark bars: females, and males out of season). The poses: hold station, the tail beat, the territorial dart,
 *  the bed pick and the scatter burst.
 *
 *  <p>NOTE: the entity ({@code Pupfish}, SF2-33) is not on this branch yet, so no renderer is registered; its renderer takes the
 *  design's contract {@code skin, male, dart, pick} into a {@link PupfishRenderState} and picks one of the two textures here. */
public final class PupfishModel extends EntityModel<PupfishRenderState> {
    public static final Identifier TEXTURE_BLUE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/desert_pupfish/blue.png");
    public static final Identifier TEXTURE_DULL=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/desert_pupfish/dull.png");
    /** Body centre, model units: the belly (1.5 down) stands at 23.5, half a texel over the floor of the box (24). */
    static final float BODY_Y=22F;
    static final float HALF_DEPTH=2F;
    /** Distance from the body's pivot to the nose (2 + 1 + 1) and to the tail's end (2 + 3), for keeping a pitched fish off the floor. */
    static final float NOSE=4F,REAR=5F;

    private final ModelPart body,head,snout,tail,dorsal,pecR,pecL,anal;

    public PupfishModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        tail=body.getChild("tail");
        dorsal=body.getChild("dorsal");
        pecR=body.getChild("pecR");
        pecL=body.getChild("pecL");
        anal=body.getChild("anal");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1.5F,-2,2,3,4),
                PartPose.offset(0,BODY_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(12,0).addBox(-1,-.5F,-1,2,2,1),PartPose.offset(0,0,-2));
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(18,0).addBox(-.5F,-.5F,-1,1,1,1),PartPose.offset(0,0,-1));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(26,0).addBox(0,-2,0,0,4,3),PartPose.offset(0,0,2));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(12,1).addBox(0,-2,0,0,2,3),PartPose.offset(0,-1.5F,-1));
        body.addOrReplaceChild("anal",CubeListBuilder.create().texOffs(18,6).addBox(0,0,0,0,1,2),PartPose.offset(0,1.5F,0));
        // TWO pectorals, one part each, hinged at their own front-top corner on the flank so they can beat out of step.
        body.addOrReplaceChild("pecR",CubeListBuilder.create().texOffs(18,2).addBox(0,0,0,0,2,2),PartPose.offset(1.1F,-.5F,-1.5F));
        body.addOrReplaceChild("pecL",CubeListBuilder.create().texOffs(22,2).addBox(0,0,0,0,2,2),PartPose.offset(-1.1F,-.5F,-1.5F));
        return LayerDefinition.create(mesh,32,16);
    }

    // ---------------------------------------------------------------- the poses

    static float smooth(float x) {x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    public static float seg(float t,float a,float b) {return smooth((t-a)/(b-a));}

    /** The C-start through one scatter (c, 0..1): [0] the bend of the C, [1] the counter-flick that snaps it straight, [2] how
     *  far into the coast it is. All zero at both ends, so the loop closes. */
    public static float[] burst(float c) {
        if(c<=0) return new float[]{0,0,0};
        float up=Math.clamp(c/.26F,0,1),rel=Math.clamp((c-.26F)/.16F,0,1),after=Math.clamp((c-.42F)/.58F,0,1);
        return new float[]{smooth(up)*(1-smooth(rel)),Mth.sin(rel*Mth.PI)*(1-after),after};
    }

    /** The territorial dart through one go (d, 0..1): [0] the coil (fins up, body bent away from the rival), [1] the snap, [2] the
     *  chase (fast beat, shimmy), [3] the brake (pectorals flared). */
    public static float[] dart(float d) {
        if(d<=0) return new float[4];
        float coil=seg(d,0,.2F)*(1-seg(d,.2F,.3F));
        float snap=Mth.sin(Mth.PI*Math.clamp((d-.2F)/.12F,0,1));
        float chase=seg(d,.3F,.38F)*(1-seg(d,.72F,.80F));
        float brake=seg(d,.72F,.82F)*(1-seg(d,.92F,1F));
        return new float[]{coil,snap,chase,brake};
    }

    /** How far to lift the body so a pitched fish keeps its lowest corner on the floor of its box. */
    static float lift(float pitch) {
        float arm=pitch>=0?NOSE:REAR;
        return Math.max(0,arm*Mth.sin(Math.abs(pitch))+HALF_DEPTH*(Mth.cos(pitch)-1));
    }

    @Override public void setupAnim(PupfishRenderState s) {
        super.setupAnim(s);
        float b=s.beat,sw=s.swim,ind=s.individual*Mth.TWO_PI;
        var c=burst(s.scatter);var d=dart(s.dart);
        float gain=(s.scatter>0?.3F+.7F*Mth.sin(Mth.PI*c[2]):1F)*(s.dart>0?1F-.85F*d[0]:1F);
        float wave=(.05F+.09F*sw)*gain*Mth.sin(b);
        // A dart shimmies as well as beats: the male plays at his rival like a puppy.
        float shimmy=.16F*d[2]*Mth.sin(b*.5F+ind);
        body.yRot=wave+.55F*c[0]-.22F*c[1]+.50F*d[0]-.30F*d[1]+shimmy;
        body.zRot=.05F*Mth.sin(b*.5F+ind)+.10F*d[1]-.12F*d[0]+.35F*c[0]*(s.individual-.5F);
        float pitch=.95F*s.pick+.16F*s.peck-.14F*d[0]+.12F*d[1]+.06F*d[2]-.10F*c[1]+.04F*Mth.sin(b*.5F+ind)*(1-s.pick);
        body.xRot=pitch;
        body.y=BODY_Y-lift(pitch);
        // The head keeps still against the body's wave, dips harder than the body at a peck, and breathes at the gills.
        head.yRot=-.45F*wave+.35F*c[0]+.15F*shimmy;
        head.xRot=.30F*s.peck-.10F*d[1];
        head.xScale=head.yScale=1+.035F*Mth.sin(b*3+ind)*(1-sw);
        snout.xRot=.45F*s.peck-.12F*Mth.sin(b*2+ind)*(1-sw)+.10F*d[0];
        snout.yRot=.10F*Mth.sin(b+ind);
        tail.yRot=(.18F+.50F*sw)*gain*Mth.sin(b-1.3F)+1.1F*c[0]-1.0F*c[1]+.35F*d[0]-.80F*d[1];
        tail.zRot=.06F*Mth.sin(b*.5F+ind);
        // The dorsal furls flat when it swims hard, lifts to a banner in a coil and a brake, and rocks a beat behind the body.
        dorsal.zRot=.12F*Mth.sin(b-.7F)*gain+.05F*Mth.sin(ind);
        dorsal.yScale=1-.32F*sw+.65F*d[0]+.40F*d[3]+.25F*s.pick;
        // TWO pectorals, each its own part with its own phase and weight, so they never beat as one: each swings out from the flank
        // (zRot, right fin negative, left positive), sculls (xRot) and trails the other by about a third of a beat; a coil, a brake
        // and a tipped peck flare them, the near one a little more.
        float flare=.40F*(d[0]+d[3])+.28F*s.pick,calm=1-.55F*sw;
        float phR=b+ind+1F,phL=b+ind+3.3F;
        pecR.zRot=-(.10F+.11F*(1+Mth.sin(phR))*calm+flare);
        pecL.zRot=.13F+.08F*(1+Mth.sin(phL))*calm+.8F*flare+.03F*Mth.sin(ind*2);
        pecR.xRot=.02F+.20F*Mth.sin(phR+.8F)*calm+.20F*d[3];
        pecL.xRot=.06F+.15F*Mth.sin(phL+.5F)*calm+.14F*d[3];
        pecR.yRot=.07F*Mth.sin(phR+2F)*calm;
        pecL.yRot=-.05F*Mth.sin(phL+1.4F)*calm;
        anal.zRot=-.10F*Mth.sin(b-.5F)*gain-.04F*Mth.sin(ind);
        anal.yScale=1-.25F*sw+.30F*d[0];
    }
}
