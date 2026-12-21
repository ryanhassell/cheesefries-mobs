package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxSaltPoseTests {
    @Test void muzzleTouchesBothSurfacesAndLiftsBetweenLaps() {
        var model=new MuskOxModel(MuskOxModel.createBodyLayer().bakeRoot());
        var matrices=new PoseStack();
        var point=new Vector3f();
        for(int layer=0;layer<2;layer++) {
            var s=new MuskOxRenderState();
            s.saltLayers=layer;
            float top=layer*.125F;
            float near=3,far=-1;
            for(int i=0;i<=200;i++) {
                s.ageInTicks=i*.5F;
                s.individual=i%7/7F;
                s.lick=Math.min(1,Math.min(i*.03F,(200-i)*.05F));
                model.setupAnim(s);
                float[] min={3};
                model.root().visit(matrices,(pose,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        float y=1.5F-point.y,z=-point.z;
                        // The thin pile starts .93 ahead of the ox, with .06 of approach tolerance.
                        if(path.endsWith("/hoof"))assertTrue(z<.87F);
                        if(z>.87F)assertTrue(y>=top,"part overlaps mineral");
                        if(path.endsWith("/muzzle")) {
                            min[0]=Math.min(min[0],y-top);
                            if(y-top<.01F) {
                                float center=top==0?1.15F:1.43F;
                                assertTrue(Math.abs(z-center)<.4F&&Math.abs(point.x)<.39F);
                            }
                        }
                    }
                });
                if(s.lick==1) {
                    near=Math.min(near,min[0]);
                    far=Math.max(far,min[0]);
                }
            }
            assertTrue(near>=0&&near<.006F,"contact "+near);
            assertTrue(far-near>.018F,"lift "+(far-near));
        }
    }

    @Test void aLateSaltPoseCannotOverrideAChargeRingGrazeOrCalf() {
        for(int mode=0;mode<4;mode++) {
            boolean calf=mode==3;
            var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            var model=new MuskOxModel(root,calf);
            var s=new MuskOxRenderState();
            s.isBaby=calf;
            s.charge=mode==0?1:0;
            s.ring=mode==1?.1F:0;
            s.graze=mode==2?1:0;
            model.setupAnim(s);
            var neck=root.getChild("body").getChild("neck");
            var muzzle=neck.getChild("head").getChild("muzzle");
            float pitch=neck.xRot,nose=muzzle.xRot;
            s.lick=1;
            s.saltLayers=1;
            model.setupAnim(s);
            assertEquals(pitch,neck.xRot,.0001F);
            assertEquals(nose,muzzle.xRot,.0001F);
        }
    }
}
