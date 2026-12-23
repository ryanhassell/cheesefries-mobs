package org.realisticworldgen.client;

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

    GlacierCritterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        fr=body.getChild("leg_fr");
        fl=body.getChild("leg_fl");
        br=body.getChild("leg_br");
        bl=body.getChild("leg_bl");
        tail=body.getChild("tail");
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
    static float key(float frame,float[] clip) {
        int whole=Mth.floor(frame),i=Math.floorMod(whole,clip.length);
        return Mth.lerp(frame-whole,clip[i],clip[(i+1)%clip.length]);
    }
}
