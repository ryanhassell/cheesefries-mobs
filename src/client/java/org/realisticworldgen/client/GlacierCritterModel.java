package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** Seven articulated parts. The skin's right side belongs on +X and the feet rest at Y 24. */
abstract class GlacierCritterModel<S extends LivingEntityRenderState> extends EntityModel<S> {
    static final float DEG=Mth.DEG_TO_RAD;
    final ModelPart body,head,fr,fl,br,bl,tail;

    private final ModelPart[] paws;
    private final ModelPart.Cube[] soles=new ModelPart.Cube[4];

    GlacierCritterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        fr=body.getChild("leg_fr");
        fl=body.getChild("leg_fl");
        br=body.getChild("leg_br");
        bl=body.getChild("leg_bl");
        tail=body.getChild("tail");

        // Each leg is a single box. Read its asymmetric toe and heel bounds once at bake time.
        paws=new ModelPart[]{fr,fl,br,bl};
        var stack=new PoseStack();
        for(int i=0;i<paws.length;i++) {
            int foot=i;
            paws[i].visit(stack,(pose,path,index,cube)->soles[foot]=cube);
        }
    }
    static CubeListBuilder box(int u,int v,float x,float y,float z,int w,int h,int d) {
        return CubeListBuilder.create().mirror().texOffs(u,v).addBox(x,y,z,w,h,d);
    }
    static void limb(PartDefinition body,String name,int u,int v,float px,float py,float pz,
                     float x,float y,float z,int w,int h,int d) {
        body.addOrReplaceChild(name,box(u,v,x,y,z,w,h,d),PartPose.offset(px,py,pz));
    }

    // Authored foot contacts and swing poses in model pixels and degrees.
    record Step(float right,float left,float backRight,float backLeft,float liftRight,float liftLeft,
                float liftBackRight,float liftBackLeft,float rise,float roll,float tailYaw) {}
    void walk(Step[] clip,float key,float weight) {
        int frame=Mth.floor(key),i=Math.floorMod(frame,clip.length);
        float t=key-frame;
        Step a=clip[i],b=clip[(i+1)%clip.length];
        fr.xRot+=weight*DEG*Mth.lerp(t,a.right,b.right);
        fl.xRot+=weight*DEG*Mth.lerp(t,a.left,b.left);
        br.xRot+=weight*DEG*Mth.lerp(t,a.backRight,b.backRight);
        bl.xRot+=weight*DEG*Mth.lerp(t,a.backLeft,b.backLeft);
        fr.y-=weight*Mth.lerp(t,a.liftRight,b.liftRight);
        fl.y-=weight*Mth.lerp(t,a.liftLeft,b.liftLeft);
        br.y-=weight*Mth.lerp(t,a.liftBackRight,b.liftBackRight);
        bl.y-=weight*Mth.lerp(t,a.liftBackLeft,b.liftBackLeft);
        body.y-=weight*Mth.lerp(t,a.rise,b.rise);
        body.zRot+=weight*DEG*Mth.lerp(t,a.roll,b.roll);
        tail.yRot+=weight*DEG*Mth.lerp(t,a.tailYaw,b.tailYaw);
    }
    // Ground gait only, before any rearing or burrowing. Roll puts one outer edge lower;
    // leg pitch does the same for the toe or heel. Lift only the penetrating corner's excess.
    void plantPaws() {
        float roll=Mth.sin(body.zRot),up=Mth.cos(body.zRot);
        for(int i=0;i<paws.length;i++) {
            ModelPart leg=paws[i];
            ModelPart.Cube box=soles[i];
            float edge=leg.x+(roll>0?box.maxX:box.minX);
            float pitch=Mth.sin(leg.xRot);
            float depth=Mth.cos(leg.xRot)*box.maxY-pitch*(pitch>0?box.minZ:box.maxZ);
            leg.y=Math.min(leg.y,(24-body.y-roll*edge)/up-depth);
        }
    }
    static float key(float frame,float[] clip) {
        int whole=Mth.floor(frame),i=Math.floorMod(whole,clip.length);
        return Mth.lerp(frame-whole,clip[i],clip[(i+1)%clip.length]);
    }
}
