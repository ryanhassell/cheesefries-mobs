package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;

public final class CombJellyModel extends EntityModel<CombJellyRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"comb_jelly"),"main");
    static final int TW=32,TH=16;
    /** Ticks in one slow drift of the lean and the bob; every term below is a whole multiple of it. */
    public static final float PERIOD=96F;
    static final float W=Mth.TWO_PI/PERIOD;
    /** Where the body's pivot sits: 6.8 units over the floor of the box. */
    public static final float BODY_Y=24F-6.8F;

    private final ModelPart body,lobeL,lobeR,tipL,tipR,tentL,tentR;

    public CombJellyModel(ModelPart root) {
        super(root,RenderTypes::entityTranslucent);
        body=root.getChild("body");
        lobeL=body.getChild("lobe_l");lobeR=body.getChild("lobe_r");
        tipL=lobeL.getChild("tip");tipR=lobeR.getChild("tip");
        tentL=body.getChild("tent_l");tentR=body.getChild("tent_r");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // Belly 4.3 to 7.3 over the floor (5 wide), shoulder 7.3 to 9.3 (3 wide).
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5F,-.5F,-2.5F,5,3,5)
                .texOffs(20,0).addBox(-1.5F,-2.5F,-1.5F,3,2,3),PartPose.offset(0,BODY_Y,0));
        // Two oral lobes, each a 5-wide upper hinged inside the belly's footprint and a 4-wide frilled tip hinged on its end; crossed at about
        // 50 degrees so neither is ever edge-on to every side. A plane is a box of no depth, drawn on both sides.
        var lobeL=body.addOrReplaceChild("lobe_l",CubeListBuilder.create().texOffs(0,9).addBox(-2.5F,0,0,5,2,0),
                PartPose.offsetAndRotation(0,1.5F,1.2F,.05F,.4F,0));
        var lobeR=body.addOrReplaceChild("lobe_r",CubeListBuilder.create().texOffs(10,9).addBox(-2.5F,0,0,5,2,0),
                PartPose.offsetAndRotation(0,1.5F,-1.2F,-.06F,-.45F,0));
        lobeL.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(20,9).addBox(-2,0,0,4,1,0),PartPose.offset(0,2,0));
        lobeR.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(20,10).addBox(-2,0,0,4,1,0),PartPose.offset(0,2,0));
        // Two short tentacles from the oral pole between the lobes, one unit wide and crossed so each shows from a side.
        body.addOrReplaceChild("tent_l",CubeListBuilder.create().texOffs(0,12).addBox(-.5F,0,0,1,2,0),
                PartPose.offsetAndRotation(.7F,2.5F,.2F,.05F,.9F,0));
        body.addOrReplaceChild("tent_r",CubeListBuilder.create().texOffs(4,12).addBox(-.5F,0,0,1,2,0),
                PartPose.offsetAndRotation(-.6F,2.5F,-.3F,-.04F,-.4F,0));
        return LayerDefinition.create(mesh,TW,TH);
    }

    /** A wave 0 to 1 at a multiple of the drift, a phase and the jelly's own offset. */
    private static float wave(float t,float o,int times,float phase,float ownScale) {
        return .5F+.5F*Mth.sin(t*times+phase+o*ownScale);
    }

    @Override public void setupAnim(CombJellyRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks*W,o=s.individual*Mth.TWO_PI;
        float beat=Mth.sin(s.beat*Mth.TWO_PI);
        // The body: a slow rise and fall, a lean that wanders, a yaw that follows the turn, the comb beat as a breath, and in a flash a snap
        // smaller and a shiver.
        body.y=BODY_Y-.45F*Mth.sin(t+o)-.5F*s.flash;
        body.xRot=.05F*Mth.sin(t*2+o*1.7F)+.03F*Mth.sin(t+1F)+.07F*s.flash*Mth.sin(t*16);
        body.zRot=.07F*Mth.sin(t+o*.6F+1.3F)+.05F*s.flash*Mth.sin(t*16+1.1F);
        body.yRot=s.turn*.55F+.12F*Mth.sin(t+o*1.3F);
        float squash=1F+.03F*beat-.10F*s.flash;
        body.yScale=squash;
        body.xScale=body.zScale=1F-.5F*(squash-1F);
        // The lobes row out of step (the drift's second and third harmonics) and trail a turn; the tips follow a beat behind.
        float spreadL=wave(t,o,2,0F,1F),spreadR=wave(t,o,3,1.9F,1.4F);
        lobeL.xRot=.04F+.07F*spreadL+.09F*s.flash;
        lobeR.xRot=-(.05F+.06F*spreadR+.09F*s.flash);
        lobeL.yRot=.4F+.12F*Mth.sin(t*3+o+2F)-.5F*s.turn;
        lobeR.yRot=-.45F+.10F*Mth.sin(t*2+o*1.4F+.5F)-.5F*s.turn;
        tipL.xRot=.30F*Mth.sin(t*2-1.1F)+.10F+.20F*s.flash;
        tipR.xRot=-(.28F*Mth.sin(t*3+o*1.4F+.8F)+.10F+.20F*s.flash);
        // The tentacles trail: they swing on the drift, lagging the body, and stream back in a turn.
        tentL.xRot=.05F+.28F*Mth.sin(t*2+o+2.2F)-.15F*s.flash;
        tentL.zRot=.22F*Mth.sin(t*3+o*.8F+.4F)-.25F*s.turn;
        tentR.xRot=-.04F+.30F*Mth.sin(t*3+o*1.2F+3.4F)+.15F*s.flash;
        tentR.zRot=.20F*Mth.sin(t*2+o+1.0F)-.25F*s.turn;
    }
}
