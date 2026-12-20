package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.UvPack;

public final class YellowPerchModel extends EntityModel<YellowPerchRenderState> {
    public static final int W=48,H=24;
    /** Ticks in one cycle of the swim beat, the rest's breath and the dorsal's raise (the studio's loop lengths). */
    public static final float SWIM_TICKS=14F,REST_TICKS=40F,DORSAL_TICKS=40F;
    /** The pivot's height: the back is 2 above it, the belly 1 below, so the belly rides 1.5 over the box floor in the swim. */
    private static final float Y0=21.5F;

    private final ModelPart body,head,rear,caudal,dorsal,anal;
    private final ModelPart[] pectorals=new ModelPart[2],pelvics=new ModelPart[2];

    public YellowPerchModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        rear=body.getChild("rear");
        caudal=rear.getChild("caudal");
        anal=rear.getChild("anal");
        dorsal=body.getChild("dorsal");
        pectorals[0]=body.getChild("pectoral_right");
        pectorals[1]=body.getChild("pectoral_left");
        pelvics[0]=body.getChild("pelvic_right");
        pelvics[1]=body.getChild("pelvic_left");
    }

    public static LayerDefinition createBodyLayer() {
        var uv=new UvPack(W,H);
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // Head toward -z. The back is y -2, the belly y +1: the core is 3 deep and 3 wide.
        var shape=CubeListBuilder.create();
        uv.box(shape,-1.5F,-2,-3,3,3,6);     // the core, z -3..3
        uv.box(shape,-1,-3,-3,2,1,6);        // the low hump on its back, two wide, under the dorsal
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,Y0,0));
        var skull=CubeListBuilder.create();
        uv.box(skull,-1.5F,-2,-2,3,3,2);    // body-space z -5..-3: the skull, as deep as the core
        uv.box(skull,-1,-1,-4,2,2,2);       // z -7..-5: the snout, lower and narrower, so the mouth sits below the brow
        body.addOrReplaceChild("head",skull,PartPose.offset(0,0,-3));
        var rear=body.addOrReplaceChild("rear",uv.box(-1,-1,0,2,2,3),PartPose.offset(0,0,3));   // z 3..6
        body.addOrReplaceChild("dorsal",uv.box(0,-3,-3,0,3,6),PartPose.offset(0,-3,0));          // spines up front, soft behind
        rear.addOrReplaceChild("anal",uv.box(0,0,0,0,2,2),PartPose.offset(0,1,0));
        rear.addOrReplaceChild("caudal",uv.box(0,-2,0,0,4,3),PartPose.offset(0,0,3));            // z 6..9
        body.addOrReplaceChild("pectoral_right",uv.box(0,0,0,3,2,0),PartPose.offsetAndRotation(1.5F,0,-2,0,-.26F,0));
        body.addOrReplaceChild("pectoral_left",uv.box(-3,0,0,3,2,0),PartPose.offsetAndRotation(-1.5F,0,-2,0,.26F,0));
        body.addOrReplaceChild("pelvic_right",uv.box(0,0,0,0,2,2),PartPose.offsetAndRotation(1,1,-1,0,0,-.38F));
        body.addOrReplaceChild("pelvic_left",uv.box(0,0,0,0,2,2),PartPose.offsetAndRotation(-1,1,-1,0,0,.38F));
        return LayerDefinition.create(mesh,W,H);
    }

    @Override public void setupAnim(YellowPerchRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float rest=Math.clamp(st.rest,0,1),alarm=Math.clamp(st.dorsal,0,1),flee=Math.clamp(st.flee,0,1);
        // A fleeing perch beats hard even with its spines up: the flee burst lifts the swim and cancels the alarm's damping.
        float swim=Math.clamp(st.speed+.6F*flee,0,1)*(1-rest)*(1-.7F*alarm*(1-flee));
        float loose=1-rest-alarm*.5F;

        // THE WAVE: three hinges, each beating further than the last and a little later than the one before it. The head
        // answers the other way, so the eyes stay steady on a swimming fish.
        float beat=t*Mth.TWO_PI/SWIM_TICKS;
        body.yRot=.10F*swim*Mth.sin(beat)+.02F*Mth.sin(t*.05F+own)*(1-swim);
        rear.yRot=.42F*swim*Mth.sin(beat-.95F)+.03F*Mth.sin(t*.06F+own+1)*(1-swim)*(1-rest);
        caudal.yRot=(.62F*swim+.08F*(1-swim)*(1-rest))*Mth.sin(beat-1.9F)
                +.05F*rest*Mth.sin(t*Mth.TWO_PI/REST_TICKS+own);
        caudal.yScale=1-.4F*rest;
        head.yRot=-.22F*swim*Mth.sin(beat-.25F)+.04F*Mth.sin(t*.07F+own)*loose;

        // THE GILLS: always. The skull swells a little, slower at rest, never off.
        float gill=Mth.sin(t*Mth.TWO_PI/(rest>.5F?REST_TICKS/2:REST_TICKS/4)+own);
        head.xScale=1+.05F*gill;head.zScale=1+.04F*gill;
        head.xRot=.02F*gill-.10F*rest;

        // THE BED. Night rest drops the fish onto the sand with the nose a shade up, bobbing slowly as it breathes.
        body.y=Y0+.8F*rest+.18F*MobAnimations.breathe(t,.05F,own)*(1-swim);
        body.xRot=-.03F*rest+.03F*Mth.sin(t*.06F+own)*(1-swim)-.05F*alarm;
        body.zRot=.04F*Mth.sin(t*.045F+own*1.7F)*(1-swim)+.04F*swim*Mth.sin(beat+.8F);

        // THE LOWER FINS. Pectorals scull out of step; at rest they prop the fish on the bed; on alarm they flare. The
        // pelvics hang and splay a little, further when alarmed, and are tucked at rest.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float stroke=Mth.sin(t*Mth.TWO_PI/(rest>.5F?REST_TICKS/2:SWIM_TICKS)+own+s*1.9F);
            pectorals[s].yRot=side*(-.26F+.30F*stroke*(swim*.6F+.4F*loose)-.42F*rest-.55F*alarm);
            pectorals[s].zRot=side*(.10F*Mth.cos(t*.2F+own+s)*loose+.05F*rest);
            pectorals[s].yScale=1-.35F*rest;
            pectorals[s].xRot=-.10F*swim*stroke+.15F*alarm;
            pelvics[s].yScale=.8F-.55F*rest;
            pelvics[s].zRot=side*(-.38F-.30F*alarm-.35F*rest+.10F*Mth.sin(t*.13F+own+s*2.3F)*loose);
        }
        // THE SPINY DORSAL: laid low along the back, up when alarmed, a little behind the body in the wave.
        float raise=alarm;
        dorsal.yScale=.50F+.50F*raise-.10F*rest;
        dorsal.xRot=.10F*(1-raise)-.10F*raise;
        dorsal.yRot=.05F*swim*Mth.sin(beat-.4F)+.03F*Mth.sin(t*.09F+own)*loose;
        anal.yRot=.10F*swim*Mth.sin(beat-1.2F)+.04F*Mth.sin(t*.1F+own+1)*loose;
        anal.yScale=.85F-.65F*rest+.1F*alarm;
    }
}
