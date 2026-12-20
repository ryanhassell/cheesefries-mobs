package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

public final class BluegillModel extends EntityModel<BluegillRenderState> {
    public static final int W=32,H=20;
    /** Ticks in one cycle of the swim beat and of the hover (the studio's loop lengths). */
    public static final float SWIM_TICKS=14F,IDLE_TICKS=80F;

    private final ModelPart body,head,dorsal,tail,pecL,pecR,earL,earR;

    public BluegillModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        dorsal=body.getChild("dorsal");
        tail=body.getChild("tail");
        pecL=body.getChild("pectoral_left");
        pecR=body.getChild("pectoral_right");
        earL=head.getChild("ear_left");
        earR=head.getChild("ear_right");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1,-3,0,2,5,3)
                .texOffs(0,8).addBox(-1.5F,0,0,3,2,2)
                .texOffs(10,8).addBox(0,2,0,0,1,4),
                PartPose.offset(0,21,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(10,0).addBox(-1,-3,-2,2,5,2)
                .texOffs(28,0).addBox(-.5F,-1,-3,1,2,1),
                PartPose.ZERO);
        // THE EAR FLAP: a one-long two-tall plane a side, hinged at the gill cover's front edge, flush on the cheek.
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(26,8).addBox(0,0,0,0,2,1),PartPose.offset(1.06F,-1,-1));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(28,8).addBox(0,0,0,0,2,1),PartPose.offset(-1.06F,-1,-1));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(18,0).addBox(0,-2,0,0,2,5),PartPose.offset(0,-2,-1));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(22,8).addBox(-.5F,-2,0,1,3,1)
                .texOffs(18,8).addBox(0,-3,1,0,5,2),
                PartPose.offset(0,0,3));
        // The pectoral is long and pointed (cut in alpha), clear of the breast slab.
        body.addOrReplaceChild("pectoral_left",CubeListBuilder.create().texOffs(0,15).addBox(0,0,0,0,2,3),PartPose.offset(1.56F,0,1));
        body.addOrReplaceChild("pectoral_right",CubeListBuilder.create().texOffs(6,15).addBox(0,0,0,0,2,3),PartPose.offset(-1.56F,0,1));
        return LayerDefinition.create(mesh,W,H);
    }

    @Override public void setupAnim(BluegillRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float fanning=Math.clamp(s.fanning,0,1),guard=Math.clamp(s.guard,0,1),flare=guard;
        // Cruising or hovering: the flee burst lifts the swim, the nest and the guard take the free poses over.
        float swim=Math.clamp(s.swim+.6F*Math.clamp(s.flee,0,1),0,1),idle=1-swim;
        float calm=(1-fanning)*(1-guard);
        float cs=t*Mth.TWO_PI/SWIM_TICKS,ci=t*Mth.TWO_PI/IDLE_TICKS;
        // The nest sweep: one big stroke each way, continuous at both ends (0 between sweeps).
        float c=Math.clamp(s.fan,0,1)*Mth.TWO_PI;
        float stroke=Mth.sin(c)+.28F*(Mth.sin(2*c+.3F)-Mth.sin(.3F));
        float fanT=t*Mth.TWO_PI/40F,gt=t*Mth.TWO_PI;

        // SWIM: a wave from the shoulder to the tail, the tail late and wide, the head answering the other way.
        // HOVER: the pectorals scull to hold it, the tail only trims, the gills pump.
        float bodyYaw=calm*(swim*.07F*Mth.sin(cs)+idle*.03F*Mth.sin(ci+.6F));
        float headYaw=calm*(-swim*.13F*Mth.sin(cs-.4F)+idle*.05F*Mth.sin(ci+2.2F));
        float tailSwing=calm*(swim*.46F*Mth.sin(cs-1.3F)+idle*(.14F*Mth.sin(ci+own)+.05F*Mth.sin(3*ci)));
        float scullL=calm*(swim*.10F*Mth.sin(2*cs+own)+idle*.34F*Mth.sin(2*ci+own));
        float scullR=calm*(swim*.10F*Mth.sin(2*cs+own+1.9F)+idle*.34F*Mth.sin(2*ci+own+2.3F));
        float gill=.5F+.5F*(swim*Mth.sin(cs)+idle*Mth.sin(3*ci));
        float pitch=calm*(swim*.03F*Mth.sin(cs+.8F)+idle*.04F*Mth.sin(ci+.2F));
        float lift=calm*idle*.35F*Mth.sin(ci+.5F);
        float dorsalUp=calm*(swim*.04F*Mth.sin(2*cs)+idle*.05F*Mth.sin(3*ci+own));
        float dorsalYaw=calm*swim*.06F*Mth.sin(cs-.8F);

        // NEST FAN: over the nest, head down, the tail sweeps the bed, the body swinging after it a beat late, the pectorals
        // working fast to hold station; the whole fish rides up as the nose goes down, so it stays on its box.
        pitch+=fanning*(.62F+.03F*Mth.sin(fanT));
        tailSwing+=fanning*.95F*stroke;
        bodyYaw+=fanning*.20F*(Mth.sin(c-.45F)-Mth.sin(-.45F));
        headYaw+=-fanning*.16F*(Mth.sin(c-.2F)-Mth.sin(-.2F));
        scullL+=fanning*.45F*Mth.sin(4*fanT+own);scullR+=fanning*.45F*Mth.sin(4*fanT+own+1.6F);
        gill=Mth.lerp(fanning,gill,.5F+.5F*Mth.sin(2*fanT));
        lift+=-3.7F*fanning;
        dorsalUp+=fanning*.06F*Mth.sin(2*fanT);

        // GUARD: a straight rod beating fast, every fin up, the spines up and forward, the ear flaps flared.
        tailSwing+=guard*.5F*Mth.sin(gt/3F);
        pitch+=-.06F*guard;
        scullL+=guard*.12F*Mth.sin(gt/10F);scullR+=guard*.12F*Mth.sin(gt/10F+1.4F);
        gill=Mth.lerp(guard,gill,.5F+.5F*Mth.sin(gt/5F));

        body.y+=lift*.3F;
        body.xRot+=pitch;
        body.yRot+=bodyYaw;
        head.yRot+=headYaw;
        head.xRot+=fanning*.14F;
        tail.yRot+=tailSwing;
        tail.zRot+=.05F*tailSwing;
        dorsal.yRot+=dorsalYaw;
        dorsal.xRot+=-.55F*flare;                       // the spines go up and FORWARD
        dorsal.yScale=1F+.55F*flare+dorsalUp*2F;
        dorsal.zScale=1F+.08F*flare;
        // The left and right differ by a hair, so no frame is mirror-symmetric.
        float rest=.06F;
        pecL.yRot+=rest+scullL+1.0F*flare;
        pecR.yRot-=rest+scullR+.94F*flare;
        pecL.zRot+=.10F*flare;pecR.zRot-=.10F*flare;
        float open=.10F+.26F*gill+.9F*flare;
        earL.yRot+=open;earR.yRot-=open*.94F;
    }
}
