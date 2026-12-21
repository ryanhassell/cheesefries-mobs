package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Beluga;

import static org.junit.jupiter.api.Assertions.*;

class BelugaRubPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void rolledAdultAndBullKeepTheFlankAtBedHeight() {
        var root=BelugaModel.createBodyLayer().bakeRoot();
        var model=new BelugaModel(root);
        var state=new BelugaRenderState();
        for(double scale:new double[]{1,Beluga.BULL_SCALE})for(int tick=1;tick<=80;tick++) {
            float phase=Math.round(tick*100F/80)/100F;
            BelugaRenderer.fill(state,Beluga.Work.RUB,phase,tick==80,scale>1,false,.37F);
            state.ageInTicks=tick;
            model.setupAnim(state);
            if(tick>=16&&tick<=64)assertEquals(Math.PI/2,root.getChild("chest").zRot,.002);
            if(tick==80)assertEquals(0,root.getChild("chest").zRot,.002);
            float[] lowest={0};
            var point=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(int i=0;i<8;i++) {
                    float x=(i&1)==0?cube.minX:cube.maxX,y=(i&2)==0?cube.minY:cube.maxY,z=(i&4)==0?cube.minZ:cube.maxZ;
                    lowest[0]=Math.max(lowest[0],pose.pose().transformPosition(x/16F,y/16F,z/16F,point).y);
                }
            });
            double height=.035+(1.5-lowest[0])*scale;
            assertTrue(height>=-1e-5&&height<=.063,"floor clearance "+height+" tick "+tick);
        }
        assertEquals("beluga_yellowed",BelugaRenderer.skinName(false,false));
        assertEquals("beluga",BelugaRenderer.skinName(false,true));
        assertEquals("beluga_calf",BelugaRenderer.skinName(true,true));
    }
}
