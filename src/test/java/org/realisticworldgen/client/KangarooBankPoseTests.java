package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KangarooBankPoseTests {
    private final KangarooRenderer.Model model=new KangarooRenderer.Model(KangarooRenderer.Model.layer().bakeRoot());
    private final KangarooRenderer.State state=new KangarooRenderer.State();

    /** Model units, y=24 at the bank. Keep the envelope used by Kangaroo.atBank honest. */
    private float frame(boolean wet) {
        model.setupAnim(state);
        float[] low={-100,-100,-100};
        model.root().visit(new PoseStack(),(pose,path,i,cube)->{
            var p=new Vector3f();
            for(var side:cube.polygons)for(var v:side.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                if(path.endsWith("/muzzle"))low[0]=Math.max(low[0],p.y);
                if(path.endsWith("/foot_l"))low[1]=Math.max(low[1],p.y);
                if(path.endsWith("/foot_r"))low[2]=Math.max(low[2],p.y);
                if(p.y<=24.001F)continue;
                assertTrue(wet&&(path.endsWith("/muzzle")||path.endsWith("/head")),path);
                assertTrue(Math.abs(p.x)<=.21F*16&&Math.abs(p.z+16)<=.25F*16,"beyond sampled water");
            }
        });
        float tolerance=state.bank==1?.02F:.16F;
        assertEquals(24,low[1],tolerance);
        assertEquals(24,low[2],tolerance);
        return low[0];
    }
    @Test void bothAdultsBraceBeforeDippingAndLiftToSwallow() {
        state.grounded=true;
        state.walkAnimationSpeed=1;
        for(boolean female:new boolean[]{false,true}) {
            state.blue=female;
            state.dip=0;
            for(int n=0;n<=80;n++) {
                state.walkAnimationPos=n;
                state.ageInTicks=n;
                state.yRot=n%2==0?45:-45;
                state.bank=n/80F;
                frame(false);
            }
            float min=100,max=-100,previous=0;
            for(int n=0;n<=240;n++) {
                state.ageInTicks=n*.25F;
                state.dip=Math.min(1,n/28F);
                float reach=(frame(true)-24)*(female?.7F:1);
                if(n>=28) {
                    min=Math.min(min,reach);
                    max=Math.max(max,reach);
                }
                if(n>0)assertTrue(Math.abs(reach-previous)<.35F,"jerk between quarter ticks");
                previous=reach;
            }
            // An exposed source surface is 1/9 block below the rim.
            assertTrue(max>=16F/9&&max<2.2F,"water contact "+max);
            assertTrue(max-min>.8F,"no lift");
        }
    }
    @Test void shallowStopNeverDipsAndAnAlarmReleasesThePose() {
        state.grounded=true;
        state.bank=1;
        for(int n=0;n<=60;n++) {
            state.ageInTicks=n;
            assertTrue(frame(false)<24);
        }
        state.dip=1;
        state.fast=true;
        model.setupAnim(state);
        assertEquals(0,model.body.xRot,.001F);
        state.fast=false;
        state.carry=true;
        model.setupAnim(state);
        assertEquals(0,model.body.xRot,.001F);
        state.carry=false;
        state.isBaby=true;
        model.setupAnim(state);
        assertEquals(0,model.body.xRot,.001F);
        state.pouched=true;
        model.setupAnim(state);
        assertTrue(model.body.skipDraw&&!model.thigh_l.visible&&!model.tail.visible);
        state.isBaby=state.pouched=state.grounded=false;
        state.hop=1;
        model.setupAnim(state);
        assertEquals(0,model.body.xRot+model.tail.xRot+model.tip.xRot,.001F);
    }
}
