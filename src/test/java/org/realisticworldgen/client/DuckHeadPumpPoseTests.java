package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DuckHeadPumpPoseTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void twoClosedBillDipsAndADelayedAnswerOnTheBankAndAfloat() {
        var model=new DuckModel(DuckModel.createBodyLayer().bakeRoot());
        var head=model.root().getChild("body").getChild("neck0").getChild("neck1").getChild("head");
        for(int actor=0;actor<8;actor++) {
            var state=new DuckRenderState();
            boolean answer=(actor&1)!=0;
            state.drake=(actor&2)!=0;
            state.floating=actor>>2;
            state.individual=actor/8F;
            state.pump=1;
            float[] bill=new float[80];
            for(int i=0;i<80;i++) {
                state.ageInTicks=actor*75+i*.5F;
                state.pumpTime=DuckRenderer.pumpTime(4000000000L+i/2,i%2*.5F,answer);
                assertEquals(Math.floorMod(i-(answer?10:0),80)*.5F,state.pumpTime);
                model.setupAnim(state);
                assertEquals(0,head.getChild("bill_upper").xRot,1e-6);
                assertEquals(0,head.getChild("bill_lower").xRot,1e-6);
                float[] low={100,100,100};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    int slot=path.contains("/foot_left")?0:path.contains("/foot_right")?1:path.contains("/bill_")?2:-1;
                    if(slot<0)return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        low[slot]=Math.min(low[slot],24-16*p.y);
                    }
                });
                if(state.floating==0) {
                    assertEquals(0,low[0],.05F);
                    assertEquals(0,low[1],.05F);
                }
                assertTrue(low[2]>5,"display clear of the ground");
                bill[i]=low[2];
            }
            int offset=answer?10:0;
            assertTrue(bill[offset]-bill[offset+12]>3.5F,"first dip");
            assertTrue(bill[offset+24]-bill[offset+36]>3.5F,"second dip");
            assertTrue(bill[offset+60]-bill[offset+36]>3.5F,"pause");
        }
    }

    @Test void aStaleDisplayCannotChangeDucklingsFlightBroodingOrFeeding() {
        var model=new DuckModel(DuckModel.createBodyLayer().bakeRoot());
        var body=model.root().getChild("body");
        var neck=body.getChild("neck0");
        var head=neck.getChild("neck1").getChild("head");
        for(int i=0;i<6;i++) {
            var state=new DuckRenderState();
            switch(i) {
                case 0->{state.isBaby=true;state.ageScale=.5F;}
                case 1->state.fly=.4F;
                case 2->state.launch=.15F;
                case 3->state.brood=.6F;
                case 4->state.tip=.4F;
                case 5->state.peck=.75F;
            }
            for(int t=0;t<40;t++) {
                state.ageInTicks=t;
                state.pumpTime=t;
                state.pump=0;
                model.setupAnim(state);
                float hull=body.xRot,reach=neck.xRot,pitch=head.xRot,bill=head.getChild("bill_lower").xRot;
                state.pump=1;
                model.setupAnim(state);
                assertEquals(hull,body.xRot);
                assertEquals(reach,neck.xRot);
                assertEquals(pitch,head.xRot);
                assertEquals(bill,head.getChild("bill_lower").xRot);
            }
        }
    }
}
