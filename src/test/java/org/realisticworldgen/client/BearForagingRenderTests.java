package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class BearForagingRenderTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Rig {
        final ModelPart root,body;
        final BrownBearModel model;
        final BrownBearRenderState s=new BrownBearRenderState();

        Rig(boolean black,boolean cub) {
            root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            body=root.getChild("body");
            model=new BrownBearModel(root,cub);
            s.isBaby=cub;
            s.fat=.35F;
        }

        Vector3f wrist(int side) {
            var pose=new PoseStack();
            model.toForepaw(pose,side);
            return pose.last().pose().transformPosition(0,(s.isBaby?7:13)/16F,0,new Vector3f()).mul(16);
        }

        Vector3f nose() {
            var pose=new PoseStack();
            for(var part:model.toMouth()) part.translateAndRotate(pose);
            return pose.last().pose().transformPosition(0,0,(s.isBaby?-3.75F:-6)/16F,new Vector3f()).mul(16);
        }

        float[] limits() {
            // Greatest downward extent, then nearest point to the trunk per leg.
            float[] a={-100,100,100,100,100,100};
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                if(path.endsWith("/salmon")) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16);
                    assertTrue(p.isFinite(),path);
                    a[0]=Math.max(a[0],p.y);
                    int slot=path.startsWith("/body/leg")?1+path.charAt(path.length()-1)-'0':5;
                    a[slot]=Math.min(a[slot],p.z);
                }
            });
            return a;
        }
    }

    @Test void climbingGripsTheNearFaceAlternatesAndHoldsWhileStationary() {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(black,cub);
            var s=r.s;
            s.climbing=true;
            s.salmon=true;
            float high=-100,low=100;
            for(int i=0;i<100;i++) {
                s.y=-42+i*.027;
                s.fat=i/100F;
                r.model.setupAnim(s);
                var a=r.limits();
                assertTrue(r.body.xRot<-1.35F);
                assertFalse(r.body.getChild("head").getChild("salmon").visible);
                for(int pair:new int[]{1,3}) assertEquals(-8.08F,Math.min(a[pair],a[pair+1]),.045F);
                assertTrue(a[5]>-8.35F,"face through bark "+a[5]);
                float difference=r.wrist(0).y-r.wrist(1).y;
                low=Math.min(low,difference);
                high=Math.max(high,difference);
                var fixed=r.wrist(0);
                s.ageInTicks+=20;
                r.model.setupAnim(s);
                assertEquals(0,fixed.distance(r.wrist(0)),.001);
            }
            assertTrue(high>(cub?3:6)&&low<(cub?-3:-6));
            s.climbing=false;
            r.model.setupAnim(s);
            assertEquals(0,r.body.xRot,.001);
        }
    }

    @Test void combIsCradledForFourBitesAndTheRumpReachesTheFloor() {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(black,cub);
            var s=r.s;
            s.eatingComb=s.salmon=true;
            s.feed=1;
            s.yRot=85;
            s.xRot=80;
            for(float fat:new float[]{0,.35F,1}) {
                s.fat=fat;
                int lifts=0;
                boolean up=false;
                float previous=0;
                for(int i=1;i<160;i++) {
                    float t=s.combProgress=i/160F;
                    s.ageInTicks=80*t;
                    r.model.setupAnim(s);
                    assertFalse(r.body.getChild("head").getChild("salmon").visible);
                    assertEquals(24,r.limits()[0],.18F,"floor at "+t);
                    if(BrownBearModel.combSize(t)==0) continue;
                    assertTrue(r.body.xRot<-1.1F);
                    var position=new PoseStack();
                    r.model.toComb(position,t);
                    var centre=position.last().pose().transformPosition(0,0,0,new Vector3f()).mul(16);
                    var midpoint=r.wrist(0).lerp(r.wrist(1),.5F);
                    assertEquals(0,midpoint.distance(centre),.02F);
                    var snout=r.nose();
                    assertTrue(snout.y<centre.y,"comb above nose");
                    assertTrue(Math.abs(snout.z-centre.z)<(cub?4.8F:5.5F),"comb away from jaws");
                    if(i>1&&centre.y<previous-.003F&&!up) {lifts++;up=true;}
                    if(centre.y>previous+.003F) up=false;
                    previous=centre.y;
                }
                assertEquals(4,lifts);
            }
            assertEquals(0,BrownBearModel.combSize(0));
            assertEquals(0,BrownBearModel.combSize(1));
            if(cub) {
                s.onShoulder=s.climbing=true;
                r.model.setupAnim(s);
                assertEquals(-.90F,r.body.xRot,.01F);
            }
        }
    }

    @Test void pawShellClearsEachMovingWristByOnlyItsPaintThickness() {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(black,cub);
            for(int side=0;side<2;side++) {
                var shell=BrownBearRenderer.HoneyLayer.paw(cub,side);
                for(int step=0;step<50;step++) {
                    r.s.fat=step/50F;
                    r.s.climbing=step<25;
                    r.s.eatingComb=!r.s.climbing;
                    r.s.combProgress=(step-25)/25F;
                    r.s.y=step*.08;
                    r.model.setupAnim(r.s);
                    var paw=new PoseStack();
                    r.model.toForepaw(paw,side);
                    paw.scale(.5F,.5F,.5F);
                    var bare=toe(r.root,new PoseStack(),"/body/leg"+side);
                    var coated=toe(shell,paw,"/paw");
                    float gap=bare.distance(coated);
                    assertTrue(gap>.08F&&gap<.13F,"corner clearance "+gap);
                }
            }
        }
    }

    private static Vector3f toe(ModelPart root,PoseStack pose,String target) {
        var corner=new Vector3f(Float.NaN);
        root.visit(pose,(matrix,path,index,cube)->{
            if(!path.equals(target)) return;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                if(v.x()>0&&v.y()>=cube.maxY&&v.z()<0) {
                    matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),corner).mul(16);
                    return;
                }
            }
        });
        assertTrue(corner.isFinite(),target);
        return corner;
    }

    private static BufferedImage read(String name) throws IOException {
        var url=BearForagingRenderTests.class.getResource("/assets/realistic_worldgen/"+name);
        assertNotNull(url,name);
        return ImageIO.read(url);
    }

    @Test void coatsAreDistinctWithOriginalUvsClosedEyesAndSalmon() throws IOException {
        var paths=new HashSet<String>();
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var original=read(BrownBearRenderer.coat(black,cub,0,0).getPath());
            assertSame(BrownBearRenderer.coat(black,cub,0,0),BrownBearRenderer.coat(black,cub,0,-1));
            assertSame(BrownBearRenderer.coat(black,cub,0,0),BrownBearRenderer.coat(black,cub,0,3));
            BufferedImage previous=null;
            for(int variant=0;variant<3;variant++) {
                var open=BrownBearRenderer.coat(black,cub,.82F,variant).getPath();
                var shut=BrownBearRenderer.coat(black,cub,.83F,variant).getPath();
                assertTrue(paths.add(open)&&paths.add(shut));
                var skin=read(open);
                var sleep=read(shut);
                int eye=0,different=0;
                for(var map:new BufferedImage[]{skin,sleep}) {
                    assertEquals(128,map.getWidth());
                    assertEquals(cub?64:128,map.getHeight());
                }
                for(int y=0;y<skin.getHeight();y++) for(int x=0;x<128;x++) {
                    int a=skin.getRGB(x,y),b=sleep.getRGB(x,y),o=original.getRGB(x,y);
                    assertEquals(o>>>24,a>>>24);
                    assertEquals(o>>>24,b>>>24);
                    if(y>=(cub?48:116)&&y<(cub?56:128)&&x<(cub?16:22)) {
                        assertEquals(o,a);
                        assertEquals(o,b);
                    }
                    if(a!=b) eye++;
                    if(previous!=null&&a!=previous.getRGB(x,y)&&a>>>24!=0) different++;
                }
                assertTrue(eye>=2&&eye<80,"closed eye change "+eye);
                if(previous!=null) assertTrue(different>400);
                previous=skin;
            }
        }
        assertEquals(24,paths.size());
    }

    @Test void bothFoodsShowOnEachMuzzleAndPaw() throws IOException {
        var honey=read(BrownBearRenderer.HoneyLayer.TEXTURE.getPath());
        var fruit=read(BrownBearRenderer.HoneyLayer.BERRIES.getPath());
        var pawHoney=read(BrownBearRenderer.HoneyLayer.HONEY_PAWS.getPath());
        var pawFruit=read(BrownBearRenderer.HoneyLayer.BERRY_PAWS.getPath());
        for(var map:new BufferedImage[]{honey,fruit,pawHoney,pawFruit}) {
            assertEquals(map==honey||map==fruit?64:128,map.getWidth());
            assertEquals(map.getWidth()/4,map.getHeight());
        }
        distinct(honey,fruit,8,8,10,8,true);
        distinct(honey,fruit,42,10,6,6,true);
        for(int side=0;side<2;side++) {
            distinct(pawHoney,pawFruit,48*side,0,48,22,false);
            distinct(pawHoney,pawFruit,96,16*side,32,16,false);
        }
    }

    private static void distinct(BufferedImage a,BufferedImage b,int u,int v,int w,int h,boolean face) {
        int gold=0,purple=0;
        for(int y=v;y<v+h;y++) for(int x=u;x<u+w;x++) {
            boolean honey=(a.getRGB(x,y)>>>24)!=0,berry=(b.getRGB(x,y)>>>24)!=0;
            if(!face) assertFalse(honey&&berry,"paw cutouts overlap");
            if(honey&&!berry) gold++;
            if(berry) purple++;
        }
        assertTrue(gold>=3&&purple>=3,"visible honey "+gold+" berry "+purple);
    }
}
