package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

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
        final float[] toes=new float[4];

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
            java.util.Arrays.fill(toes,-100);
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                if(path.endsWith("/salmon")) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16);
                    assertTrue(p.isFinite(),path);
                    a[0]=Math.max(a[0],p.y);
                    int slot=path.startsWith("/body/leg")?1+path.charAt(path.length()-1)-'0':5;
                    a[slot]=Math.min(a[slot],p.z);
                    if(slot<=4) toes[slot-1]=Math.max(toes[slot-1],p.y);
                }
            });
            return a;
        }
    }

    @Test void bankStanceAndSwipeKeepTheSupportingFeetPlanted() {
        for(boolean cub:new boolean[]{false,true})for(boolean black:new boolean[]{false,true}) {
            var rig=new Rig(black,cub);
            for(float fat:new float[]{0,.35F,1}) {
                float lift=0;
                for(int tick=1;tick<=94;tick++) {
                    rig.s.ageInTicks=tick;
                    rig.s.fat=fat;
                    rig.s.xRot=35;
                    rig.s.fish=tick<=80?Math.min(1,tick*.1F):0;
                    rig.s.swipe=tick>80?(int)((tick-80)/14F*100)/100F:0;
                    rig.model.setupAnim(rig.s);
                    assertEquals(24,rig.limits()[0],.05F,"floor at tick "+tick+" cub="+cub);
                    for(int leg=0;leg<4;leg++) {
                        if(tick>80&&leg==1)lift=Math.max(lift,24-rig.toes[leg]);
                        else assertEquals(24,rig.toes[leg],.02F);
                    }
                }
                assertTrue(lift>(cub?5:10),"right forepaw still rises");
            }
        }
    }

    // Project the other leg onto this leg's local axes. In a side view the
    // vertical spans can overlap even when the toes pass at different depths.
    private record Leg(Matrix4f pose,ModelPart.Cube box) {
        boolean clearOf(Leg other) {
            var local=new Matrix4f(pose).invert().mul(other.pose);
            var b=other.box;
            var lo=new Vector3f();
            var hi=new Vector3f();
            local.transformAab(b.minX/16,b.minY/16,b.minZ/16,b.maxX/16,b.maxY/16,b.maxZ/16,lo,hi);
            return hi.z*16<box.minZ||lo.z*16>box.maxZ||hi.y*16<box.minY||lo.y*16>box.maxY;
        }
    }

    private static void checkStride(Rig r) {
        var legs=new Leg[4];
        r.root.visit(new PoseStack(),(matrix,path,index,cube)->{
            if(path.startsWith("/body/leg"))
                legs[path.charAt(path.length()-1)-'0']=new Leg(new Matrix4f(matrix.pose()),cube);
        });
        for(int side=0;side<2;side++) {
            var fore=legs[side];
            var hind=legs[side+2];
            assertTrue(fore.clearOf(hind)||hind.clearOf(fore),"paws crossed on side "+side);
        }
    }

    @Test void feetClearOneAnotherFromTheWalkThroughTheGallop() {
        for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(false,cub);
            for(int speed=0;speed<=16;speed++) {
                r.s.walkAnimationSpeed=.30F+.025F*speed;
                float stride=BrownBearModel.gait(cub,r.s.walkAnimationSpeed).stride()*(cub?3:1);
                for(int frame=0;frame<80;frame++) {
                    r.s.walkAnimationPos=stride*frame/80;
                    r.model.setupAnim(r.s);
                    checkStride(r);
                    assertTrue(r.limits()[0]<24.01F,"toe below ground");
                }
            }
        }
    }

    @Test void berryPullReachesIntoTheBushAndLeavesTheOtherFeetPlanted() {
        for(boolean black:new boolean[]{false,true}) for(int side=0;side<2;side++) {
            var r=new Rig(black,false);
            var s=r.s;
            s.browse=1;
            s.individual=side==0?.27F:.73F;
            for(float fat:new float[]{0,.35F,1}) for(float yaw:new float[]{-60,0,60}) {
                s.fat=fat;s.yRot=yaw;s.xRot=28;
                Vector3f last=null;
                for(int tick=0;tick<50;tick++) {
                    s.phase=(int)(tick/50F*100)/100F; // BrownBear's synced percent
                    s.ageInTicks=tick;
                    r.model.setupAnim(s);
                    checkStride(r);
                    assertTrue(r.limits()[0]<=24.05F,"below ground");
                    var paw=r.wrist(side);
                    if(last!=null) assertTrue(paw.distance(last)<1.8F,"paw jump at "+tick);
                    last=paw;
                    if(tick>=10&&tick<=39) {
                        float height=24-r.nose().y;
                        assertTrue(height>3&&height<12,"muzzle misses the bush");
                        for(int i=0;i<4;i++) if(i!=side) assertEquals(24,r.toes[i],.05F);
                    }
                    if(tick==10) assertTrue(r.toes[side]<23,"toes slide along the ground");
                    if(tick==20) {
                        assertTrue(paw.z<-17&&paw.y<19,"paw must hook the stem");
                        assertTrue(Math.abs(paw.x-r.nose().x)>6,"paw through muzzle");
                    }
                    if(tick==39) assertTrue(paw.z>-8&&paw.y>23,"plant before the last bite");
                }
            }
        }
    }

    @Test void noBerryPullOnApproachBetweenBushesOrAfterInterruption() {
        for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(true,cub);
            var s=r.s;
            for(float phase:new float[]{0,.40F,.98F}) for(float speed:new float[]{0,.3F}) {
                s.phase=phase;s.walkAnimationSpeed=speed;s.walkAnimationPos=3;
                s.browse=0;
                r.model.setupAnim(s);
                var wrist=r.wrist(0);
                var nose=r.nose();
                s.browse=1;
                r.model.setupAnim(s);
                if(cub||speed>0||phase!=.40F) {
                    assertEquals(0,wrist.distance(r.wrist(0)),.001F);
                    assertEquals(0,nose.distance(r.nose()),.001F);
                }
                s.browse=0;
                r.model.setupAnim(s);
                assertEquals(0,wrist.distance(r.wrist(0)),.001F);
                assertEquals(0,nose.distance(r.nose()),.001F);
            }
        }
    }

    @Test void headingDoesNotTurnAnAlreadyRelativeGazeAgain() {
        for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(true,cub);
            r.s.walkAnimationSpeed=.62F;
            r.s.walkAnimationPos=1.7F;
            r.s.yRot=23;
            r.model.setupAnim(r.s);
            var looking=r.nose();
            for(int heading:new int[]{-90,90,180}) {
                r.s.bodyRot=heading;
                r.model.setupAnim(r.s);
                assertEquals(0,looking.distance(r.nose()),.001F);
            }
            r.s.yRot=-23;
            r.model.setupAnim(r.s);
            assertTrue(looking.distance(r.nose())>1);
        }
    }

    @Test void plantedClawsStayAtTheSameHeightOnTheBark() {
        for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(false,cub);
            r.s.climbing=true;
            r.model.setupAnim(r.s);
            float start=r.wrist(0).y;
            for(int i=1;i<=58;i++) {
                r.s.y=(cub?.65:1.24)*i/100;
                r.model.setupAnim(r.s);
                assertEquals(start,r.wrist(0).y-16*r.s.y,.25);
            }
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
                checkStride(r);
                assertTrue(a[0]<=24,"toe below the tree base");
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

    @Test void visibleCombTouchesEachPawAndStaysOutsideTheCheeks() {
        for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(false,cub);
            r.s.eatingComb=true;
            for(int i=0;i<=400;i++) {
                float t=r.s.combProgress=i/400F;
                if(BrownBearModel.combSize(t)==0) continue;
                r.model.setupAnim(r.s);
                var comb=new PoseStack();
                r.model.toComb(comb,t);
                var head=new PoseStack();
                r.body.translateAndRotate(head);
                r.body.getChild("head").translateAndRotate(head);
                var centre=new Matrix4f(head.last().pose()).invert().mul(comb.last().pose())
                        .getTranslation(new Vector3f()).mul(16);
                assertTrue(centre.z<-(cub?6.5F:8)||centre.y>(cub?3.5F:4),"comb in cheeks at "+t);
                for(int side=0;side<2;side++) {
                    var paw=new PoseStack();
                    r.model.toForepaw(paw,side);
                    // Row 6 of the vanilla item has opaque pixels 5.5 texels either side of centre.
                    var local=new Matrix4f(paw.last().pose()).invert().mul(comb.last().pose());
                    var p=local.transformPosition((side==0?-5.5F:5.5F)/16,1.5F/16,0,new Vector3f()).mul(16);
                    float half=cub?2:3;
                    assertTrue(Math.abs(p.x)<=half+.001F&&Math.abs(p.z)<=half&&p.y<=(cub?7:13)+.001F
                            &&p.y>=(cub?3:8),"comb out of paw "+side+" at "+t);
                }
            }
        }
    }

    @Test void mixedResidueSubmitsBothFoodsOnTheMuzzleAndBothPaws() {
        var type=SubmitNodeCollector.class;
        var draws=new ArrayList<Object>();
        var nodes=(SubmitNodeCollector)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->{
            if(method.getName().equals("order")) return proxy;
            assertEquals("submitModelPart",method.getName());
            draws.add(args[2]);
            return null;
        });
        var honey=RenderTypes.entityCutout(BrownBearRenderer.HoneyLayer.TEXTURE);
        var fruit=RenderTypes.entityCutout(BrownBearRenderer.HoneyLayer.BERRIES);
        var gold=RenderTypes.entityCutout(BrownBearRenderer.HoneyLayer.HONEY_PAWS);
        var purple=RenderTypes.entityCutout(BrownBearRenderer.HoneyLayer.BERRY_PAWS);
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var r=new Rig(black,cub);
            var layer=new BrownBearRenderer.HoneyLayer(()->r.model);
            r.s.honeyed=r.s.berryFace=r.s.honeyPaws=r.s.berryPaws=true;
            for(int mode=0;mode<3;mode++) {
                r.s.climbing=mode==1;
                r.s.eatingComb=mode==2;
                r.s.combProgress=.25F;
                r.s.walkAnimationSpeed=.62F;
                r.model.setupAnim(r.s);
                draws.clear();
                layer.submit(new PoseStack(),nodes,0,r.s,0,0);
                assertEquals(List.of(honey,fruit,gold,purple,gold,purple),draws);
            }
            r.s.isInvisible=true;
            draws.clear();
            layer.submit(new PoseStack(),nodes,0,r.s,0,0);
            assertTrue(draws.isEmpty());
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
            assertSame(BrownBearRenderer.coat(black,cub,0,0),BrownBearRenderer.coat(black,cub,0,4));
            BufferedImage previous=null;
            for(int variant=0;variant<4;variant++) {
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
        assertEquals(32,paths.size());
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
