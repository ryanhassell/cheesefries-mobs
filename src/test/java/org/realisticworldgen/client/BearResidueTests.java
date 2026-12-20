package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.BrownBearRenderer.HoneyLayer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BearResidueTests {
    private static final List<Identifier> MASKS=List.of(
            HoneyLayer.TEXTURE,HoneyLayer.BERRIES,HoneyLayer.HONEY_PAWS,HoneyLayer.BERRY_PAWS);
    private record Draw(ModelPart part,Matrix4f pose,RenderType texture) {}
    private final List<Draw> draws=new ArrayList<>();
    private final SubmitNodeCollector nodes=(SubmitNodeCollector)Proxy.newProxyInstance(
            SubmitNodeCollector.class.getClassLoader(),new Class<?>[]{SubmitNodeCollector.class},(proxy,method,args)->{
                if(method.getName().equals("order")) {assertEquals(1,args[0]);return proxy;}
                assertEquals("submitModelPart",method.getName());
                draws.add(new Draw((ModelPart)args[0],new Matrix4f(((PoseStack)args[1]).last().pose()),(RenderType)args[2]));
                return null;
            });

    private final class Rig {
        final BrownBearRenderState s=new BrownBearRenderState();
        final PoseStack pose=new PoseStack();
        final Map<String,Matrix4f> anchors=new HashMap<>();
        final HoneyLayer layer;

        Rig(boolean black,boolean cub) {
            var root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            var model=new BrownBearModel(root,cub);
            layer=new HoneyLayer(()->model);
            s.isBaby=cub;
            s.onShoulder=cub;
            s.eatingComb=!cub;
            s.combProgress=.27F;
            s.fat=.85F;
            model.setupAnim(s);
            pose.translate(.01F,.9F,-.6F);
            root.visit(pose,(matrix,path,index,cube)->anchors.put(path,new Matrix4f(matrix.pose()).scale(.5F)));
        }

        List<Draw> submit(int flags) {
            s.honeyed=(flags&1)!=0;
            s.berryFace=(flags&2)!=0;
            s.honeyPaws=(flags&4)!=0;
            s.berryPaws=(flags&8)!=0;
            var start=new Matrix4f(pose.last().pose());
            draws.clear();
            layer.submit(pose,nodes,0,s,0,0);
            assertEquals(start,pose.last().pose());
            return List.copyOf(draws);
        }
    }

    @Test void eachFlagDrawsOnlyOnItsOwnPosedParts() {
        for(boolean cub:new boolean[]{false,true}) for(boolean black:new boolean[]{false,true}) {
            var rig=new Rig(black,cub);
            for(int flags=0;flags<16;flags++) {
                var actual=rig.submit(flags).iterator();
                for(int side=-1;side<2;side++) {
                    String path=side<0?"/body/head/snout":"/body/leg"+side;
                    for(int food=0;food<2;food++) {
                        int mask=side<0?food:food+2;
                        if((flags&(1<<mask))==0) continue;
                        assertTrue(actual.hasNext(),"Missing "+MASKS.get(mask)+" on "+path);
                        var draw=actual.next();
                        assertSame(RenderTypes.entityCutout(MASKS.get(mask)),draw.texture);
                        assertTrue(rig.anchors.get(path).equals(draw.pose,1e-5F),path);
                        checkShell(draw.part,cub,side);
                    }
                }
                assertFalse(actual.hasNext(),"Unexpected stain for flags "+flags);
            }
        }
    }

    private static void checkShell(ModelPart part,boolean cub,int side) {
        part.visit(new PoseStack(),(pose,name,index,box)->{
            int width=side<0?(cub?6:10):(cub?8:12);
            assertEquals(width,Math.round(box.maxX-box.minX),"Wrong age shell");
            // The adult forepaws occupy adjacent columns, the cub's adjacent rows.
            if(side>=0) for(var face:box.polygons) if(face.normal().z()<-.9F) {
                var a=face.vertices()[0];
                var b=face.vertices()[2];
                float u=(a.u()+b.u())*.5F,v=(a.v()+b.v())*.5F;
                assertEquals(side,cub?(int)(v*2):(int)(u*128/48),"Wrong paw on "+name);
            }
        });
    }

    @Test void bakedFacesUseEveryPaintedTexelExactlyOnce() throws IOException {
        var bothAges=new ArrayList<>(new Rig(false,false).submit(15));
        bothAges.addAll(new Rig(false,true).submit(15));
        for(var id:MASKS) {
            var image=ImageIO.read(getClass().getResource("/assets/realistic_worldgen/"+id.getPath()));
            var covered=new BitSet();
            for(var draw:bothAges) if(draw.texture==RenderTypes.entityCutout(id)) sample(draw.part,image,covered);
            for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++)
                if(image.getRGB(x,y)>>>24!=0) assertTrue(covered.get(y*image.getWidth()+x),id+" "+x+","+y);
        }
    }

    private static void sample(ModelPart part,BufferedImage image,BitSet covered) {
        int w=image.getWidth(),h=image.getHeight();
        part.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons) {
                int x0=w,y0=h,x1=0,y1=0,paint=0;
                for(var vertex:face.vertices()) {
                    int x=Math.round(vertex.u()*w),y=Math.round(vertex.v()*h);
                    x0=Math.min(x0,x);x1=Math.max(x1,x);
                    y0=Math.min(y0,y);y1=Math.max(y1,y);
                }
                for(int y=y0;y<y1;y++) for(int x=x0;x<x1;x++) if(image.getRGB(x,y)>>>24!=0) {
                    assertFalse(covered.get(y*w+x),"Reused stain at "+x+","+y);
                    covered.set(y*w+x);
                    paint++;
                }
                if(face.normal().z()<-.9F) assertTrue(paint>0,"Unpainted front of "+path);
            }
        });
    }
}
