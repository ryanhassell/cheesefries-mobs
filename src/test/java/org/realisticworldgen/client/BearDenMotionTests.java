package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BearDenMotionTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Rig {
        final ModelPart root,body,head;
        final BrownBearModel model;
        final BrownBearRenderState s=new BrownBearRenderState();
        Rig(boolean cub) {
            root=(cub?BrownBearModel.createCubLayer():BrownBearModel.createBodyLayer()).bakeRoot();
            body=root.getChild("body");
            head=body.getChild("head");
            model=new BrownBearModel(root,cub);
            s.isBaby=cub;s.fat=.35F;
        }
        void pose(float tick) {s.ageInTicks=tick;model.setupAnim(s);}
        float floorDepth() {
            float[] down={-100};
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                if(path.endsWith("/salmon"))return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new org.joml.Vector3f());
                    assertTrue(p.isFinite(),path);
                    down[0]=Math.max(down[0],16*p.y-24);
                }
            });
            return down[0];
        }
    }

    @Test void cubAndAdultCloseTheirEyesAtTheSamePoint() {
        for(boolean cub:new boolean[]{true,false}) {
            String path="textures/entity/brown_bear"+(cub?"_cub":"");
            for(float sleep:new float[]{0,.82F,.83F,1,.4F}) {
                var coat=BrownBearRenderer.coat(cub,sleep);
                assertEquals(path+(sleep>.82F?"_sleep":"")+".png",coat.getPath());
                assertNotNull(getClass().getResource("/assets/realistic_worldgen/"+coat.getPath()));
            }
        }
    }

    @Test void cubMuzzleStaysOnTheHeadAndClearOfTheFloor() {
        var r=new Rig(true);
        for(float fat:new float[]{0,.35F,1})for(int i=0;i<192;i++) {
            r.s.sleep=1;
            r.s.fat=fat;
            r.pose(i*.5F);
            var snout=r.head.getChild("snout");
            assertSame(snout,r.model.toMouth()[2]);
            assertEquals(-5F,snout.z);
            assertTrue(Math.abs(r.floorDepth())<.3F);
        }
    }

    @Test void denWalkRetainsFootfallsAndAddsNoseAndEarMotion() {
        for(boolean cub:new boolean[]{false,true}){
            var r=new Rig(cub);
            r.s.walkAnimationSpeed=BrownBearModel.WALK_SPEED;
            var gait=BrownBearModel.gait(cub,r.s.walkAnimationSpeed);
            float max=0,min=1;
            for(int tick=0;tick<42;tick++){
                r.s.walkAnimationPos=tick*gait.stride()*(cub?3:1)/21;
                r.s.denWalk=0;r.pose(tick);
                var paw=r.body.getChild("leg0");
                float step=paw.xRot;
                r.s.denWalk=1;r.pose(tick);
                assertEquals(step,paw.xRot,.0001F);
                min=Math.min(min,r.head.yRot);max=Math.max(max,r.head.yRot);
            }
            assertTrue(max-min>.54F);
        }
    }

    @Test void sleepingMuzzleClearsTheChestAndForelegsAcrossTheBreath() {
        for(boolean cub:new boolean[]{false,true}){
            var r=new Rig(cub);
            for(int i=0;i<=144;i++){
                r.s.sleep=1;
                r.s.fat=i/144F;
                r.pose(i);
                float[] back={-100},front={100};
                r.root.visit(new PoseStack(),(pose,path,index,cube)->{
                    boolean nose=path.endsWith("/snout");
                    if(!nose&&!path.equals("/body")&&!path.matches(".*/leg[01]"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()){
                        float z=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new org.joml.Vector3f()).z*16;
                        if(nose)back[0]=Math.max(back[0],z);
                        else front[0]=Math.min(front[0],z);
                    }
                });
                assertTrue(back[0]>-99&&front[0]<99);
                assertTrue(back[0]<front[0],"snout behind paws or chest "+back[0]+" vs "+front[0]+" cub="+cub);
            }
        }
    }

    @Test void sleepingFamilyStaysGroundedAndIgnoresLookTargets() {
        for(boolean cub:new boolean[]{false,true}){
            var r=new Rig(cub);
            r.s.sleep=1;
            float lo=100,hi=-100;
            for(int i=0;i<=144;i++){
                r.s.fat=i/144F;
                r.pose(i);
                float yaw=r.head.yRot;
                r.s.yRot+=60;r.s.xRot-=15;
                r.pose(i);
                assertEquals(yaw,r.head.yRot);
                assertTrue(Math.abs(yaw)<.15F,"nose between forepaws");
                assertTrue(Math.abs(r.floorDepth())<.30F,"floor at "+i+" cub="+cub);
                lo=Math.min(lo,r.head.x);hi=Math.max(hi,r.head.x);
            }
            if(cub)assertTrue(hi-lo>.30F,"cub nestles");
            else assertEquals(hi,lo,.001F,"adult only breathes");
        }
    }

    @Test void wakeTransitionsKeepPawsAboveGroundAndDontLeakIntoIdle() {
        for(boolean charge:new boolean[]{false,true}){
            var r=new Rig(false);
            r.pose(0);
            float rest=r.body.getChild("leg0").xRot;
            float rise=0,shake=0;
            int duration=charge?32:100;
            for(int i=0;i<duration;i++){
                r.s.sleep=Math.max(0,1-i*(charge?.13F:.04F));
                r.s.denCharge=charge?(float)i/duration:0;
                r.s.groggy=charge?0:(float)i/duration;
                r.pose(i);
                if(r.s.sleep>.14F)for(int j=0;j<4;j++)
                    assertTrue(r.body.getChild("leg"+j).y>-.30F,"joint above shoulder at "+i);
                rise=Math.max(rise,-r.body.xRot);
                shake=Math.max(shake,Math.abs(r.head.yRot));
                assertTrue(r.floorDepth()<.26F,"floor at "+i+" charge="+charge);
            }
            if(charge)assertTrue(rise>.9F);
            else {assertTrue(shake>.45F);assertTrue(rise<.10F);}
            r.s.sleep=r.s.denCharge=r.s.groggy=0;
            r.pose(0);
            assertEquals(rest,r.body.getChild("leg0").xRot,.0001F);
            assertEquals(0,r.body.getChild("leg1").yRot,.0001F);
            assertEquals(-9,r.head.z,.0001F);
        }
    }

    @Test void cameraIncludesBothSizesThroughoutTheCurlAndRise() {
        for(boolean cub:new boolean[]{false,true}){
            var rig=new Rig(cub);
            var box=BrownBearRenderer.visibleBounds(cub,0,0,0);
            for(int mode=0;mode<6;mode++)for(int i=0;i<60;i++){
                float t=i/60F;
                var s=rig.s;
                s.sleep=mode==0?1:0;s.rear=mode==1?1:0;
                s.mark=mode==2?1:0;s.phase=t;s.denCharge=mode==3?t:0;
                s.groggy=mode==4?t:0;s.denWalk=mode==5?1:0;
                s.fat=t;s.yRot=160*t-80;s.xRot=160*t-80;
                rig.pose(t*144);
                rig.root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    if(path.endsWith("/salmon"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new org.joml.Vector3f());
                        double radius=Math.hypot(p.x,p.z);
                        double height=1.501-p.y;
                        assertTrue(box.contains(radius,height,0),()->path+" outside "+box+" r="+radius+" h="+height);
                    }
                });
            }
        }
    }
}
