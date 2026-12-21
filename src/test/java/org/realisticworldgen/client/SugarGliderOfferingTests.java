package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SugarGliderOfferingTests {
    @Test void threeBitesKeepTheMuzzleClearAndHindFeetPlanted() {
        var root=SugarGliderModel.createBodyLayer().bakeRoot();
        var model=new SugarGliderModel(root);
        var state=new SugarGliderRenderState();
        var muzzle=root.getChild("body").getChild("neck").getChild("head").getChild("muzzle");
        for(int sample=0;sample<8;sample++) {
            int bites=0;
            boolean closed=false;
            state.individual=sample/8F;
            for(int tick=0;tick<=30;tick++) {
                state.ageInTicks=sample*41+tick;
                state.phase=(int)((1-(30-tick)/30F)*100)/100F;
                state.doing=MobBehaviour.Doing.IDLE;
                model.setupAnim(state);
                float normal=muzzle.xRot;
                state.doing=MobBehaviour.Doing.GNAW;
                model.setupAnim(state);
                boolean down=muzzle.xRot-normal>.055F;
                if(down&&!closed) bites++;
                closed=down;
                float[] low={-999,-999,-999,-999};
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        float y=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).y*16-24;
                        low[0]=Math.max(low[0],y);
                        if(path.endsWith("/pad2")||path.endsWith("/pad3")) low[1]=Math.max(low[1],y);
                        if(path.endsWith("/grip0")||path.endsWith("/grip1")) low[2]=Math.max(low[2],y);
                        if(path.endsWith("/muzzle")) low[3]=Math.max(low[3],y);
                    }
                });
                assertTrue(low[0]<.3F&&Math.abs(low[1])<.3F,"footing "+low[0]+" / "+low[1]);
                assertTrue(low[3]<-.3F,"nose clearance "+low[3]);
                if(tick>=6&&tick<=24) assertTrue(low[2]<-1.5F,"both hands raised "+low[2]);
            }
            assertEquals(3,bites);
        }
    }
}
