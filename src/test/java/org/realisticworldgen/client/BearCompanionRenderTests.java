package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class BearCompanionRenderTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aRinsedBearShakesFromHeadToTailOnFourPlantedPaws() {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            var model=new BrownBearModel(root,cub);
            var s=new BrownBearRenderState();
            s.isBaby=cub;
            var body=root.getChild("body");
            var head=body.getChild("head");
            var tail=body.getChild("tail");
            float headPeak=0,tailPeak=0;
            for(int i=0;i<=112;i++) {
                s.ageInTicks=45+i*.25F;
                s.shoreShake=0;
                model.setupAnim(s);
                float yaw=head.yRot,swing=tail.yRot;
                s.shoreShake=i/112F;
                model.setupAnim(s);
                headPeak=Math.max(headPeak,Math.abs(head.yRot-yaw));
                tailPeak=Math.max(tailPeak,Math.abs(tail.yRot-swing));
                if(i==0||i==112) {
                    assertEquals(yaw,head.yRot,1e-5);
                    assertEquals(swing,tail.yRot,1e-5);
                }
                float[] bottom=new float[4];
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.startsWith("/body/leg")) return;
                    int foot=path.charAt(path.length()-1)-'0';
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        bottom[foot]=Math.max(bottom[foot],p.y*16);
                    }
                });
                for(float y:bottom) assertEquals(24,y,.15F,"paw height at "+i+" cub="+cub);
            }
            assertTrue(headPeak>.4F&&tailPeak>.4F);
        }
    }

    @Test void invitedCubsReachWithAlternatePawsWhileTheirHindFeetStayPlanted() {
        for(boolean black:new boolean[]{false,true}) {
            var root=BrownBearModel.createCubLayer(black).bakeRoot();
            var model=new BrownBearModel(root,true);
            var state=new BrownBearRenderState();
            state.isBaby=state.stickPlay=true;
            state.play=1;
            for(int i=0;i<=48;i++) {
                state.phase=i/48F;
                model.setupAnim(state);
                float[] bottom=new float[4];
                float[] toes=new float[4];
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.startsWith("/body/leg"))return;
                    int foot=path.charAt(path.length()-1)-'0';
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        bottom[foot]=Math.max(bottom[foot],p.y*16);
                        if(v.y()>=cube.maxY)toes[foot]=Math.max(toes[foot],p.y*16);
                    }
                });
                assertEquals(24,bottom[2],.05F);
                assertEquals(24,bottom[3],.05F);
                assertTrue(bottom[0]<=24.05F&&bottom[1]<=24.05F);
                if(i==20||i==32) {
                    int raised=i==20?0:1;
                    assertTrue(toes[raised]>0&&toes[raised]<14&&toes[raised]+4<toes[1-raised],"paw tips "+java.util.Arrays.toString(toes));
                }
                if(i==0||i==48)assertEquals(0,root.getChild("body").xRot,.001F);
            }
        }
    }

    @Test void onlyCubsDipTheNoseInsteadOfPullingTheCane() {
        var state=new BrownBearRenderState();
        for(boolean cub:new boolean[]{false,true}) {
            state.isBaby=cub;
            for(float depth:new float[]{0,.5F,1,.5F,0}) {
                state.phase=depth;
                BrownBearRenderer.forage(state,MobBehaviour.Doing.BROWSE,.8F);
                assertEquals(cub?.8F*depth:0,state.graze);
                assertEquals(cub?0:.8F,state.browse);
            }
            BrownBearRenderer.forage(state,MobBehaviour.Doing.GRAZE,.6F);
            assertEquals(.6F,state.graze);
            assertEquals(0,state.browse);
            BrownBearRenderer.forage(state,MobBehaviour.Doing.IDLE,1);
            assertEquals(0,state.graze);
            assertEquals(0,state.browse);
        }
    }

    @Test void decalCoversBothNosesWithGapsForTheOriginalCoat() throws IOException {
        var url=getClass().getResource("/assets/realistic_worldgen/"+BrownBearRenderer.HoneyLayer.TEXTURE.getPath());
        assertNotNull(url);
        var atlas=ImageIO.read(url);
        assertEquals(64,atlas.getWidth());
        assertEquals(16,atlas.getHeight());
        for(boolean cub:new boolean[]{false,true}) {
            int u=cub?42:8,v=cub?10:8,w=cub?6:10,h=cub?6:8;
            for(int y=v;y<v+h;y++) {
                int covered=0;
                for(int x=u;x<u+w;x++) if(atlas.getRGB(x,y)>>>24!=0) covered++;
                assertTrue(covered>0&&covered<w,"honey and bare fur at row "+y);
            }
            for(int i=0;i<w;i++) assertEquals(atlas.getRGB(u+i,v-1),atlas.getRGB(u+i,v),"nose seam");
            for(int i=0;i<h;i++) {
                assertEquals(atlas.getRGB(u-1,v+i),atlas.getRGB(u,v+i),"right edge");
                assertEquals(atlas.getRGB(u+w,v+i),atlas.getRGB(u+w-1,v+i),"left edge");
            }
        }
    }

    @Test void decalFollowsTheMuzzleWithoutClippingThroughItsTip() {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            var model=new BrownBearModel(root,cub);
            var decal=BrownBearRenderer.HoneyLayer.decal(cub);
            var state=new BrownBearRenderState();
            state.isBaby=cub;
            for(int i=0;i<=20;i++) {
                state.ageInTicks=i;
                state.sleep=i/20F;
                state.feed=1-state.sleep;
                model.setupAnim(state);
                var bare=frontCorner(root,new PoseStack(),"/body/head/snout");
                var pose=new PoseStack();
                for(var part:model.toMouth()) part.translateAndRotate(pose);
                pose.scale(.5F,.5F,.5F);
                var coated=frontCorner(decal,pose,"/honey");
                float separation=bare.distance(coated)*16;
                assertTrue(separation>.05F&&separation<.12F,"decal gap "+separation);
            }
        }
    }

    private static Vector3f frontCorner(ModelPart root,PoseStack pose,String path) {
        var corner=new Vector3f(Float.NaN);
        root.visit(pose,(matrix,name,index,cube)->{
            if(!name.equals(path)) return;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                if(v.x()<0&&v.y()<0&&v.z()<=cube.minZ) {
                    matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),corner);
                    return;
                }
            }
        });
        assertTrue(corner.isFinite());
        return corner;
    }

    @Test void cubSitsOnItsHindFeetWhileCarriedAndUnfoldsOnRelease() {
        for(boolean black:new boolean[]{false,true}) {
            var root=BrownBearModel.createCubLayer(black).bakeRoot();
            var model=new BrownBearModel(root,true);
            var body=root.getChild("body");
            var state=new BrownBearRenderState();
            state.isBaby=true;
            state.walkAnimationSpeed=1;
            state.onShoulder=true;
            for(int i=0;i<80;i++) {
                state.ageInTicks=state.walkAnimationPos=i;
                model.setupAnim(state);
                assertTrue(body.xRot<-.7F);
                float[] bottom={0,0};
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.equals("/body/leg2")&&!path.equals("/body/leg3")) return;
                    int foot=path.endsWith("2")?0:1;
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        bottom[foot]=Math.max(bottom[foot],16*p.y);
                    }
                });
                for(float sole:bottom) assertEquals(24,sole,.15F);
            }
            state.onShoulder=false;
            state.walkAnimationSpeed=0;
            model.setupAnim(state);
            assertEquals(0,body.xRot,.01F);
            assertEquals(-3.5F,body.getChild("leg0").z,.01F);
        }
    }
}
