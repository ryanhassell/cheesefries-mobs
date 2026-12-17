package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.HashMap;

/** PROSPECTING FAUNA 2 (PF-D2c, the install of PF-D2a): the pocket gopher, the judge-passed LOOK A "umber", THREE boxes (vanilla economy): a 4 x 3 x 5 body hinged at
 *  its rear, a 3 x 3 x 3 head flush on the body's front (no neck; teeth, paws and the eye are painted), a 1 x 1 x 3 tail drooping 15 degrees. Every box is a whole unit; the
 *  rows below are the picked source's (art/prospecting-fauna PocketGopherCandidates, look A), as heights above the ground. The skin is
 *  {@code textures/entity/pocket_gopher/pocket_gopher.png} (32 x 32), installed byte for byte. No young above ground.
 *
 *  The gopher is mostly UNDER the mound: at {@code surface} 0 the whole animal is sunk 6 units into the plug, and as it rises the body lifts about its rear hinge
 *  (the studio's "peek": the sink eases to 3.2 and the front rises .75 rad). The push (the body shoves forward, the head lags) and the scoot back are the studio's. */
public final class PocketGopherModel extends EntityModel<PocketGopherRenderState> {
    public static final int TEX=32;
    /** A box's row: name, parent, texture offset, x0 x1, h0 h1 (heights), z0 z1, pivot x h z, x rotation in degrees, inflate. */
    public record P(String name,String parent,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,float px,float ph,float pz,float rx,float def) {}
    public static final P[] ROWS={
        new P("body","",0,0,-2,2,0,3,-2.5F,2.5F,0,1.5F,2,0,0),
        new P("head","body",20,0,-1.5F,1.5F,0,3,-5.5F,-2.5F,0,1.5F,-2,0,.02F),
        new P("tail","body",0,10,-.5F,.5F,1,2,2.5F,5.5F,0,1.5F,2.5F,-15,0)};
    /** How deep the whole animal is sunk when it is hidden, and at its peek (units). */
    static final float HIDDEN_SINK=6F,PEEK_SINK=3.2F;

    private final ModelPart r,body,head,tail;
    private final float ry0,bz0,hz0;

    public PocketGopherModel(ModelPart root) {
        super(root);
        r=root.getChild("r");body=r.getChild("body");head=body.getChild("head");tail=body.getChild("tail");
        ry0=r.y;bz0=body.z;hz0=head.z;
    }

    public static LayerDefinition createBodyLayer() {return layer(ROWS);}
    public static LayerDefinition layer(P[] rows) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        defs.put("",mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0)));
        for(P r:rows) {
            P par=r.parent().isEmpty()?null:abs.get(r.parent());
            float ox=par==null?0:par.px(),oh=par==null?0:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x0()-r.px(),-(r.h1()-r.ph()),r.z0()-r.pz(),
                    r.x1()-r.x0(),r.h1()-r.h0(),r.z1()-r.z0(),new CubeDeformation(r.def()));
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px()-ox,-(r.ph()-oh),r.pz()-oz,(float)Math.toRadians(r.rx()),0,0)));
            abs.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,TEX,TEX);
    }

    private static float smooth(float x,float a,float b) {
        float t=Mth.clamp((x-a)/(b-a),0F,1F);
        return t*t*(3F-2F*t);
    }

    @Override public void setupAnim(PocketGopherRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float s=Mth.clamp(state.surface,0F,1F),back=Mth.clamp(state.retreat,0F,1F);
        float ph=state.push*Mth.TWO_PI,sin=Mth.sin(ph);
        float out=smooth(s,.75F,1F)*(1F-back);   // pushing only once it is out and not going back
        // the rise: the whole animal sinks from 6 to 3.2 units as the front lifts about the rear hinge (the studio's peek)
        r.y=ry0+HIDDEN_SINK+(PEEK_SINK-HIDDEN_SINK)*s;
        body.xRot=-.75F*s;
        body.z=bz0;head.z=hz0;
        head.xRot=.45F*s+Mth.sin(t*.5F+own)*.10F*s*(1F-out);
        head.yRot=Mth.sin(t*.1F+own)*.35F*s*(1F-out);
        tail.xRot=ROWS[2].rx()*Mth.DEG_TO_RAD-.2F*s;
        tail.yRot=Mth.sin(t*.2F+own)*.25F*s;
        // the push: the body shoves forward on the beat, the head lags a quarter beat behind
        body.z+=-1.5F*(.5F+.5F*sin)*out;
        head.z+=.6F*(.5F-.5F*Mth.sin(ph-.9F))*out;
        body.xRot+=-.05F*(.5F+.5F*sin)*out;
        head.xRot+=-.10F*(.5F+.5F*Mth.sin(ph-.9F))*out;
        tail.xRot+=.2F*Mth.cos(ph)*out;
        // the scoot back: the body slides back and humps, the head last
        float slide=Mth.sin(back*Mth.PI);
        body.z+=2F*back;
        head.xRot+=.2F*slide;
    }
}
