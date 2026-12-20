package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** SF look A for the minnow: FIVE PARTS, the vanilla-like reading. A dace or shiner, nine texels nose to tail fork.
 *
 *  <pre>
 *   body       2 wide x 2 deep x 4 long: two skin rows a side, the dark lateral stripe over the silver flank; the olive back
 *              is the top face and the white belly the bottom face
 *   head       1 wide x 2 deep x 2 long, the SNOUT, hung on the front of the body so the fish tapers from above; the stripe
 *              runs on over it to the nose and the eyes are painted flush on its sides
 *   tail       one plane, 3 long, the stalk one row and the fork two lobes cut out of its own alpha
 *   dorsal     one plane, tallest at its front
 *   pectoral   ONE plane 4 wide laid across the belly: it is both fins (2 texels show a side). It cannot beat in a
 *              sculling stroke, so it fans and furls
 *  </pre>
 *
 *  Nine texels long against vanilla's cod at fourteen and the small tropical fish at ten: a minnow is the smallest thing in
 *  the water that is meant to be seen. The school's flash is a SKIN swap (minnow_a_flash), not a model change. */
public final class MinnowModel extends EntityModel<MinnowRenderState> {
    private final ModelPart rootPart,body,head,tail,dorsal,pectoral;

    public MinnowModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        rootPart=root;
        body=root.getChild("body");
        head=body.getChild("head");
        tail=body.getChild("tail");
        dorsal=body.getChild("dorsal");
        pectoral=body.getChild("pectoral");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The body hangs at 22.5 so its belly is on the floor of the .2-high collision box (24).
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1,-1,2,2,4),PartPose.offset(0,22.5F,0));
        body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(12,0).addBox(-.5F,-1,-2,1,2,2),PartPose.offset(0,0,-1));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(20,0).addBox(0,-1.5F,0,0,3,3),PartPose.offset(0,0,3));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(26,0).addBox(0,-2,0,0,2,3),PartPose.offset(0,-1,0));
        body.addOrReplaceChild("pectoral",CubeListBuilder.create().texOffs(0,8).addBox(-2,0,0,4,0,2),PartPose.offset(0,.5F,-1));
        return LayerDefinition.create(mesh,32,16);
    }

    /** The C-start through one scatter (c, 0..1): [0] the bend of the C, [1] the counter-flick that snaps it straight, [2] how
     *  far into the coast it is. All three are zero at both ends, so the loop closes. */
    static float[] burst(float c) {
        if(c<=0) return new float[]{0,0,0};
        float up=Math.clamp(c/.28F,0,1),rel=Math.clamp((c-.28F)/.18F,0,1),after=Math.clamp((c-.46F)/.54F,0,1);
        return new float[]{smooth(up)*(1-smooth(rel)),Mth.sin(rel*Mth.PI)*(1-after),after};
    }
    static float smooth(float x) {return x*x*(3-2*x);}
    /** How much of the ordinary beat a scatter keeps: little while it winds into the C, the dash's beating in the coast. */
    static float beatGain(MinnowRenderState s,float[] burst) {
        return s.scatter>0?.3F+.7F*Mth.sin(Mth.PI*burst[2]):1F;
    }

    @Override public void setupAnim(MinnowRenderState s) {
        super.setupAnim(s);
        float b=s.beat,sw=s.swim,ind=s.individual*Mth.TWO_PI;
        var c=burst(s.scatter);
        float gain=beatGain(s,c);
        float wave=(.05F+.09F*sw)*gain*Mth.sin(b);
        // The school's turn yaws the whole fish at the ROOT, so the roll below is about the fish's own long axis (a roll applied after
        // a yaw at the same part would pitch it instead).
        rootPart.yRot=s.turn;
        body.yRot=wave+.55F*c[0]-.22F*c[1];
        body.zRot=s.roll+.04F*Mth.sin(b+ind);
        tail.yRot=(.18F+.50F*sw)*gain*Mth.sin(b-1.3F)+1.1F*c[0]-1.0F*c[1];
        // The head holds a little still against the body's wave, and breathes at the gills.
        head.yRot=-.45F*wave+.35F*c[0]+.15F*s.turn;
        head.xScale=head.zScale=1+.03F*Mth.sin(b*4+ind);
        dorsal.zRot=.12F*Mth.sin(b-.7F)*gain;
        dorsal.xRot=-.10F*sw;
        // One plane across the belly: hovering it fans wide and rocks, swimming it is furled flat to the flank.
        pectoral.xScale=Mth.lerp(sw,.95F,.55F)+.12F*Mth.sin(b+ind);
        pectoral.xRot=-.12F+.16F*Mth.sin(b+ind+1F)*(1-.6F*sw);
        pectoral.zRot=.05F*Mth.sin(b+ind+2F);
    }
}
