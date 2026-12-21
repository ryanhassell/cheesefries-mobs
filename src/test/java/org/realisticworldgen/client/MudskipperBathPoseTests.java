package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Mudskipper;
import static org.junit.jupiter.api.Assertions.*;

class MudskipperBathPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void timingAndInterruptedRelease() {
        assertEquals(0,Mudskipper.bathDip(0,0));
        assertEquals(1,Mudskipper.bathDip(11,0),.001);
        assertEquals(0,Mudskipper.bathDip(22,0));
        assertEquals(.5,Mudskipper.bathDip(11,2),.001);
        assertEquals(0,Mudskipper.bathDip(12,4));
    }

    @Test void entryEscapeAndSwimmingTakePriority() {
        var s=new MudskipperRenderState();
        s.bathDip=1;
        assertEquals(0,MudskipperModel.pose(s).bank);
        s.isInWater=true;
        s.slide=.4F;
        assertEquals(0,MudskipperModel.pose(s).bank);
        s.slide=-1;
        s.flee=1;
        assertEquals(0,MudskipperModel.pose(s).bank);
        s.flee=0;
        s.swim=.5F;
        assertEquals(0,Math.abs(MudskipperModel.pose(s).bank));
        s.swim=0;
        assertTrue(Math.abs(MudskipperModel.pose(s).bank)>.8);
    }

    @Test void bothFlanksClearTheBottomAndStayInsideThePool() {
        var root=MudskipperModel.createBodyLayer().bakeRoot();
        var model=new MudskipperModel(root);
        var s=new MudskipperRenderState();
        s.isInWater=true;
        for(int start:new int[]{0,27,53,83})for(float own:new float[]{.22F,.81F}) {
            s.individual=own;
            float prior=0,priorY=0;
            for(int step=0;step<=44;step++) {
                float age=step*.5F;
                s.ageInTicks=start+age;
                s.bathDip=Mudskipper.bathDip(age,0);
                model.setupAnim(s);
                if(step==22)assertEquals(own>.5F?.86F:-.86F,model.chest.zRot,.001);
                if(step!=0) {
                    assertEquals(prior,model.chest.xRot,.12);
                    assertEquals(priorY,model.chest.y,.6);
                }
                priorY=model.chest.y;
                prior=model.chest.xRot;
                float[] bottom={0};
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(Math.hypot(p.x,p.z)<.65,path);
                        assertTrue(p.y<=1.5011&&p.y>.65,()->path+" "+p.y+" at "+age);
                        bottom[0]=Math.max(bottom[0],p.y);
                    }
                });
                assertEquals(1.5,bottom[0],.002);
            }
        }
    }
}
