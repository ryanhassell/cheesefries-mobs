package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Ibex;

import static org.junit.jupiter.api.Assertions.*;

class IbexSipPoseTests {
    @Test void twoDrinksWithAVisibleSwallowAndPlantedHooves() {
        var root=IbexModel.createBodyLayer().bakeRoot();
        var model=new IbexModel(root);
        var muzzle=root.getChild("body").getChild("neck").getChild("head").getChild("muzzle");
        var stack=new PoseStack();
        var point=new Vector3f();
        var state=new IbexRenderState();
        for(int form=0;form<3;form++) {
            state.male=form==0;
            state.kid=form==2;
            state.individual=form*.38F;
            for(int i=0;i<=Ibex.SIP_TICKS*2;i++) {
                state.sipTicks=i*.5F;
                state.ageInTicks=120+state.sipTicks;
                model.setupAnim(state);
                assertFalse(muzzle.getChild("tongue").visible);
                float[] low=new float[7];
                root.visit(stack,(p,path,index,cube)->{
                    boolean foot=path.contains("/hoof");
                    boolean nose=path.endsWith("/muzzle");
                    boolean horn=path.contains("horn_")&&(!state.kid||path.endsWith("0"));
                    if(!nose&&!foot&&!horn&&!(state.male&&path.endsWith("/beard")))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        assertTrue(point.isFinite());
                        if(!foot&&!nose){low[6]=Math.max(low[6],16*point.y);continue;}
                        int slot=nose?4:path.charAt(path.length()-1)-'0';
                        if(point.y*16>low[slot]) {
                            low[slot]=point.y*16;
                            if(nose)low[5]=-point.z*16;
                        }
                    }
                });
                for(int h=0;h<4;h++)assertEquals(24,low[h],.5);
                assertTrue(low[6]<24,"horn or beard below the bank");
                if((i>=24&&i<=44)||(i>=72&&i<=94)) {
                    // A source surface is 1/9 of a block below the bank.
                    assertEquals(24+16/9F,low[4],.4F);
                    assertTrue(low[5]>=(state.kid?4:8.4));
                }
                if(i==55)assertTrue(low[4]<24);
                if(i==0||i==120)assertTrue(low[4]<14);
            }
        }
    }
    @Test void rutClimbWalkAndSaltOverrideEvenAStaleSip() {
        var root=IbexModel.createBodyLayer().bakeRoot();
        var model=new IbexModel(root);
        var state=new IbexRenderState();
        var body=root.getChild("body");
        var neck=body.getChild("neck");
        var tongue=neck.getChild("head").getChild("muzzle").getChild("tongue");
        for(var work:Ibex.Work.values()) {
            state.work=work;
            state.lick=work==Ibex.Work.LICK?1:0;
            state.rear=work==Ibex.Work.REAR?1:0;
            state.struck=work==Ibex.Work.STRUCK?1:0;
            state.sipTicks=-1;
            model.setupAnim(state);
            float pitch=body.xRot,tilt=neck.xRot;
            state.sipTicks=work==Ibex.Work.STAND?Ibex.SIP_TICKS:14;
            model.setupAnim(state);
            assertEquals(pitch,body.xRot);
            assertEquals(tilt,neck.xRot);
            assertEquals(work==Ibex.Work.LICK,tongue.visible);
        }
    }
}
