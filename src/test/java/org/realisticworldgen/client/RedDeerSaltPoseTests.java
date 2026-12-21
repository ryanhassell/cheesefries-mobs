package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.AntlerYear;
import org.realisticworldgen.fabric.fauna.RedDeer;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.RedDeerRenderState.State.*;

class RedDeerSaltPoseTests {
    @Test void rockAndDryLayersMeetTheMuzzleButNeverTheForefeet() {
        var model=new RedDeerModel(RedDeerModel.createBodyLayer().bakeRoot());
        var matrices=new PoseStack();
        var p=new Vector3f();
        for(boolean stag:new boolean[]{true,false})for(int layer=0;layer<=3;layer++) {
            var s=new RedDeerRenderState();
            s.scale=stag?1:RedDeer.HIND_SCALE;
            RedDeerRenderer.fill(s,stag,true,AntlerYear.Stage.HARD,false,RedDeer.Work.LICK,null,layer*.25F,.27F,0);
            assertEquals(LICK,s.state);
            assertEquals(layer*.125F,s.saltHeight);
            s.weight=new float[values().length];
            float near=2,far=-1;
            for(int i=0;i<=160;i++) {
                s.ageInTicks=i*.5F;
                float w=Math.min(1,Math.min(i,160-i)/40F);
                s.weight[LICK.ordinal()]=w;
                s.weight[IDLE.ordinal()]=1-w;
                model.setupAnim(s);
                float[] low={2};
                model.root().visit(matrices,(pose,path,index,cube)->{
                    boolean leg=path.startsWith("/leg_");
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        float height=(1.5F-p.y)*s.scale,reach=-p.z*s.scale;
                        // Pile starts at .66 ahead of the deer, with .07 of steering tolerance.
                        if(leg)assertTrue(reach<.59F);
                        if(reach>.59F)assertTrue(height>=s.saltHeight,"muzzle or rack intersects pile");
                        if(path.equals("/body/neck/head")) {
                            low[0]=Math.min(low[0],height-s.saltHeight);
                            if(height-s.saltHeight<.01F)assertTrue(reach>.73F&&reach<1.59F&&Math.abs(p.x)<.38F);
                        }
                    }
                });
                if(w==1) {
                    near=Math.min(near,low[0]);
                    far=Math.max(far,low[0]);
                }
            }
            assertTrue(near>=0&&near<.006F,"closest "+near);
            assertTrue(far-near>.02F,"lift "+(far-near));
        }
    }

    @Test void calvesAndOrdinaryGrazingKeepTheirPoses() {
        var s=new RedDeerRenderState();
        s.isBaby=true;
        RedDeerRenderer.fill(s,false,false,null,false,RedDeer.Work.LICK,null,.75F,.4F,0);
        assertEquals(IDLE,s.state);
        s.isBaby=false;
        RedDeerRenderer.fill(s,false,false,null,false,RedDeer.Work.GRAZE,null,.75F,.4F,0);
        assertEquals(GRAZE,s.state);
        assertEquals(.75F,s.phase);
        assertEquals(0,s.saltHeight);
    }
}
