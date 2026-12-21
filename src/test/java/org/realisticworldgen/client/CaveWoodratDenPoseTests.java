package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WoodratDenTap;
import static org.junit.jupiter.api.Assertions.*;

class CaveWoodratDenPoseTests {
    @Test void bothPlateCornersLandTogetherOnTheSoundTicks() {
        var root=CaveWoodratModel.createBodyLayer().bakeRoot();
        var model=new CaveWoodratModel(root);
        var s=new CaveWoodratRenderState();
        s.carry=1;
        var stack=new PoseStack();
        var low=new float[7];
        for(float own:new float[]{0,.31F,.73F,1}) {
            s.individual=own;
            float prior=0;
            int touches=0;
            for(int i=0;i<=WoodratDenTap.DURATION*4;i++) {
                s.denTap=i*.25F;
                s.ageInTicks=154*own+s.denTap;
                model.setupAnim(s);
                Arrays.fill(low,0);
                root.visit(stack,(pose,path,index,cube)->{
                    boolean plate=path.endsWith("/trinket");
                    int leg=path.contains("/leg")?path.charAt(path.length()-1)-'0':-1;
                    if(!plate&&leg<0&&!path.endsWith("/snout"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        int k=plate?(v.worldX()<0?0:1):leg>=0?2+leg:6;
                        low[k]=Math.max(low[k],p.y);
                        if(plate&&p.y>23.98F) {
                            var point=WoodratDenTap.contact(Vec3.ZERO,0,1);
                            assertEquals(point.z,-p.z/16,.001);
                            assertTrue(Math.abs(p.x/16)<.064);
                        }
                    }
                });
                float edge=Math.max(low[0],low[1]);
                if(i>0)assertTrue(Math.abs(edge-prior)<.43F,"plate jump "+(edge-prior));
                prior=edge;
                assertTrue(edge<=24&&low[6]<23.5F,"nose or plate clips");
                if(edge>23.98F) {
                    assertTrue(s.denTap==WoodratDenTap.FIRST||s.denTap==WoodratDenTap.SECOND);
                    assertEquals(low[0],low[1],.001);
                    touches++;
                }
                if(s.denTap>=5&&s.denTap<=24)for(int k=2;k<=5;k++)assertEquals(24,low[k],.001);
                if(s.denTap==14)assertTrue(edge<22,"must lift between taps");
            }
            assertEquals(2,touches);
        }
    }

    @Test void staleArrivalCannotMaskDrummingWalkingOrAnEmptyMouth() {
        ModelPart root=CaveWoodratModel.createBodyLayer().bakeRoot();
        var model=new CaveWoodratModel(root);
        var s=new CaveWoodratRenderState();
        var head=root.getChild("body").getChild("head");
        for(int mode=0;mode<3;mode++) {
            s.alert=mode==0?1:0;
            s.walkAnimationSpeed=mode==1?.55F:0;
            s.carry=mode==2?0:1;
            s.denTap=-1;
            model.setupAnim(s);
            float normal=head.xRot;
            s.denTap=WoodratDenTap.FIRST;
            model.setupAnim(s);
            assertEquals(normal,head.xRot,.0001);
            assertEquals(mode!=2,head.getChild("trinket").visible);
        }
    }
}
