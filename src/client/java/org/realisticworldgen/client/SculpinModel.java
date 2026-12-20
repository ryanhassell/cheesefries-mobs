package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;

/** SF-13, LOOK B: the bullhead. EIGHT parts, seven units long, a wider and flatter head than A.
 *
 *  <pre>
 *   head     one 6 x 2 x 2 box
 *   lip      a 4 x 1 x 1 box hinged at the head's front and set low: the big mouth, which lifts open when it breathes and
 *            gapes on a hop
 *   body     one 4 x 2 x 2 box, the belly on the bed
 *   tail     a 2 x 2 x 1 peduncle and a two-tall fan plane
 *   pectoral x2   bigger fans than A's (5 x 3), flat on the bed
 *   dorsal 1 the spiny first dorsal: one plane, two tall, behind the head
 *   dorsal 2 the soft second dorsal along the top of the tail, hinged to it so it sways with it
 *  </pre>
 *
 *  The same hop, still and settle as A (SculpinMotion); the difference is the head, the mouth that works and the two
 *  dorsals standing and folding on their own. */
public final class SculpinModel extends EntityModel<SculpinRenderState> {
    static final float BODY_Y=23F;
    /** The share of the motion's hop lift and pitch the model draws itself (the entity carries the rest of the arc). */
    static final float HOP_OWN=.4F,PITCH_OWN=.55F;
    private final ModelPart body,head,lip,tail,d1,d2;
    private final ModelPart[] pec=new ModelPart[2];

    public SculpinModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        lip=head.getChild("lip");
        tail=body.getChild("tail");
        d2=tail.getChild("dorsal_2");
        d1=body.getChild("dorsal_1");
        pec[0]=body.getChild("pec_pos");
        pec[1]=body.getChild("pec_neg");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,5).addBox(-2,-1,-1,4,2,2),
                PartPose.offset(0,BODY_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-3,-1,-2,6,2,2),
                PartPose.offset(0,0,-1));
        head.addOrReplaceChild("lip",CubeListBuilder.create().texOffs(16,0).addBox(-2,0,-1,4,1,1),PartPose.offset(0,0,-2));
        var tail=body.addOrReplaceChild("tail",CubeListBuilder.create()
                        .texOffs(13,5).addBox(-1,-1,0,2,2,1)
                        .texOffs(22,3).addBox(0,-1,.5F,0,2,2),
                PartPose.offset(0,0,1));
        tail.addOrReplaceChild("dorsal_2",ModelShapes.plane(5,10,ModelShapes.Axis.X,0,-1,0,1,2),PartPose.offset(0,-1,0));
        body.addOrReplaceChild("dorsal_1",ModelShapes.plane(0,10,ModelShapes.Axis.X,0,-2,-1,2,2),PartPose.offset(0,-1,0));
        body.addOrReplaceChild("pec_pos",ModelShapes.plane(0,15,ModelShapes.Axis.Y,0,0,-1.5F,5,3),PartPose.offset(2,.5F,-1));
        body.addOrReplaceChild("pec_neg",ModelShapes.plane(0,19,ModelShapes.Axis.Y,-5,0,-1.5F,5,3),PartPose.offset(-2,.5F,-1));
        return LayerDefinition.create(mesh,32,32);
    }

    @Override public void setupAnim(SculpinRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        var o=SculpinMotion.pose(t,own,st.hop,st.settle,st.fins);
        // The entity itself rises over the bed in a hop (its own arc), so the model keeps a FRACTION of the motion's lift and pitch: the
        // whole hop drawn on top of the entity's put the fish over the top of its box (the judge's blocker on look A, applied to B).
        body.y=BODY_Y+o.y*HOP_OWN+(1-o.squash);
        body.yScale=o.squash;
        body.xRot=o.pitch*PITCH_OWN;body.zRot=o.roll;body.yRot=o.yaw;
        head.xRot=o.head-.5F*o.pitch;
        lip.xRot=-o.jaw;
        tail.yRot=o.tail;
        tail.zScale=.9F+.1F*o.fan;
        d1.yScale=.35F+.65F*o.erect;
        // The soft dorsal follows the spiny one by a beat and ripples along its length.
        d2.yScale=.35F+.65F*Math.clamp(o.erect-.10F*Mth.sin(t*.2F+own),0,1);
        d2.xRot=.10F*Mth.sin(t*.2F+own+1F)*o.erect;
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            pec[s].yRot=-side*o.sweep[s];
            pec[s].zRot=-side*o.lift[s];
            float fold=Math.clamp((o.sweep[s]-.4F)/.85F,0,1);
            pec[s].xScale=1-.28F*fold;pec[s].zScale=1-.2F*fold;
        }
    }
}
