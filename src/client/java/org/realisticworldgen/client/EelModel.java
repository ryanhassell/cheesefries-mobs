package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;

/** SMALL FAUNA 2.12 (SF-26). The EEL, the picked look B: EIGHT parts, 22 model units long, a round 2 x 2 section. An upper head and a
 *  LOWER JAW (the mouth pumps all the time and gapes to bite), two pectoral planes, three 6-unit segments chained nose to tail and
 *  one dorsal-anal FIN plane riding the last, so the tail reads as a ribbon.
 *
 *  It faces -z with the neck hinge at z = -8. The head is the child of the first segment, so the whole body is one chain and the head
 *  leads the wave with a counter-yaw. Eyes are PAINTED, flush, on the head's side faces. The poses it answers (all from
 *  {@link EelRenderState}): the night swim and the flight ({@code swim}, {@code effort}), lying on the bed, BURIED (the first
 *  segment is a neck climbing out of the bed at about 45 degrees with the head levelled on it), the grass crossing ({@code land}:
 *  a bigger, shorter S, the head up, the fin laid flat, drawn in the wet skin) and the lunge ({@code snap}). */
public final class EelModel extends EntityModel<EelRenderState> {
    /** Body centre height: the 2 x 2 section lies on the floor line (24). */
    static final float BODY_Y=23F,NECK_Z=-8F;
    static final float[] AMP={.35F,.50F,.65F};

    private final ModelPart head,jaw,fin;
    private final ModelPart[] seg=new ModelPart[3],pect=new ModelPart[2];

    public EelModel(ModelPart root) {
        super(root);
        seg[0]=root.getChild("seg0");
        seg[1]=seg[0].getChild("seg1");
        seg[2]=seg[1].getChild("seg2");
        head=seg[0].getChild("head");
        jaw=head.getChild("jaw");
        fin=seg[2].getChild("fin");
        pect[0]=seg[0].getChild("pect_l");
        pect[1]=seg[0].getChild("pect_r");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var s0=root.addOrReplaceChild("seg0",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1,0,2,2,6),
                PartPose.offset(0,BODY_Y,NECK_Z));
        // The head is the upper half of a 2 x 2 x 3 skull; the jaw is its lower half, hinged at the back of it.
        var h=s0.addOrReplaceChild("head",CubeListBuilder.create().texOffs(16,8).addBox(-1,-1,-3,2,1,3),PartPose.ZERO);
        h.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(16,12).addBox(-1,0,-3,2,1,3),PartPose.ZERO);
        s0.addOrReplaceChild("pect_l",ModelShapes.plane(24,8,ModelShapes.Axis.Y,0,0,0,2,2),PartPose.offset(1F,.5F,1.5F));
        s0.addOrReplaceChild("pect_r",ModelShapes.plane(24,10,ModelShapes.Axis.Y,-2,0,0,2,2),PartPose.offset(-1F,.5F,1.5F));
        var s1=s0.addOrReplaceChild("seg1",CubeListBuilder.create().texOffs(16,0).addBox(-1,-1,0,2,2,6),PartPose.offset(0,0,6));
        var s2=s1.addOrReplaceChild("seg2",CubeListBuilder.create().texOffs(0,8).addBox(-1,-1,0,2,2,6),PartPose.offset(0,0,6));
        // A ribbon: a plane standing on edge through the segment's axis, 1 above and 1 below its section, a unit past its end.
        s2.addOrReplaceChild("fin",ModelShapes.plane(0,9,ModelShapes.Axis.X,0,-2,0,4,7),PartPose.ZERO);
        return LayerDefinition.create(mesh,32,32);
    }

    private static float wave(float phase,float own,int i,float lag) {return Mth.sin(Mth.TWO_PI*phase-i*lag+own);}

    @Override public void setupAnim(EelRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI,b=st.buried,land=st.land;
        float drive=Math.max(Math.clamp(st.effort,0,1)*(1-b),land);
        float lag=Mth.lerp(land,2.0F,2.3F);
        float sway=(.30F+.70F*drive)*(1+.4F*land)*(1-.8F*b);
        for(int i=0;i<3;i++) seg[i].yRot=AMP[i]*sway*wave(st.swim,own,i,lag);
        fin.yRot=.30F*seg[2].yRot;
        head.yRot=-.55F*seg[0].yRot+.06F*Mth.sin(t*.05F+own)*(1-drive);
        head.xRot=-.12F*land+.03F*Mth.sin(t*.11F+own)+.55F*b-.30F*st.snap;
        // The mouth pumps all the time (an eel breathes by it), gapes wide to bite.
        jaw.xRot=.06F+.05F*Mth.sin(t*.3F+own)+.75F*st.snap;
        // The ribbon stands on the floor: the body floats a unit up, and on land (belly on the grass) the fin lies flat.
        // BURIED: the first segment is the neck, climbing out of the bed at about 45 degrees, the head levelled on it.
        seg[0].y=BODY_Y-1F+1F*land+.1F*b;
        seg[0].xRot=-.80F*b;
        seg[1].xRot=.65F*b;
        seg[2].xRot=.15F*b;
        head.y=-1.3F*st.snap;
        fin.yScale=1-.75F*land;
        // Pectorals: small, paddling out and down, out of step with one another.
        float flap=Mth.sin(t*.35F+own);
        pect[0].zRot=.55F+.30F*flap*(.4F+drive);
        pect[1].zRot=-.55F-.30F*Mth.sin(t*.35F+own+1.1F)*(.4F+drive);
        pect[0].yRot=-.35F-.2F*drive;
        pect[1].yRot=.35F+.2F*drive;
    }
}
