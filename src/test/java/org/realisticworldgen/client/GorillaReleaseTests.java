package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GorillaReleaseTests {
    private final ModelPart root=GorillaRenderer.Model.layer().bakeRoot();
    private final GorillaRenderer.Model model=new GorillaRenderer.Model(root,false);
    private final GorillaRenderer.State s=new GorillaRenderer.State();

    private Vector3f[] hands(int tick,float from,float to,float partial) {
        s.drumPose(tick,from,to,partial);
        model.setupAnim(s);
        var points=new Vector3f[16];
        root.visit(new PoseStack(),(pose,path,id,c)->{
            if(!path.contains("/hand_"))return;
            int base=path.endsWith("_r")?0:8;
            for(int i=0;i<8;i++)points[base+i]=pose.pose().transformPosition(
                    ((i&1)==0?c.minX:c.maxX)/16,((i&2)==0?c.minY:c.maxY)/16,
                    ((i&4)==0?c.minZ:c.maxZ)/16,new Vector3f());
        });
        return points;
    }

    @Test void noHandJumpOnCompletionOrInterruption() {
        for(int last=1;last<=21;last++) {
            float up=Math.min(1,last*.16F);
            var previous=hands(last,Math.min(1,(last-1)*.16F),up,1);
            while(up>0) {
                float down=Math.max(0,up-.16F);
                var next=hands(last,up,down,0);
                for(int i=0;i<16;i++)assertEquals(0,previous[i].distance(next[i]),.00001F);
                previous=hands(last,up,down,1);
                up=down;
            }
            var idle=hands(0,0,0,0);
            for(int i=0;i<16;i++)assertEquals(0,previous[i].distance(idle[i]),.00001F);
        }
    }

    @Test void preserveActiveBeatTimingAndDoNotReplayDuringRecovery() {
        for(int tick=1;tick<=20;tick++)for(int i=0;i<=6;i++) {
            float p=i/6F;
            s.drumPose(tick,Math.min(1,(tick-1)*.16F),Math.min(1,tick*.16F),p);
            assertEquals(tick+p,s.beats);
            s.drumPose(tick,1,.84F,p);
            assertEquals(tick+1F,s.beats);
        }
    }

    private float ground() {
        model.setupAnim(s);
        float[] lowest={0};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(!path.contains("/leg_")&&!path.contains("/hand_"))return;
            var p=new Vector3f();
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                lowest[0]=Math.max(lowest[0],p.y*16);
            }
        });
        return lowest[0];
    }

    @Test void sitAndResumeWalkingWithoutBuryingTheHeelsOrLosingSupport() {
        for(int i=0;i<=64;i++) {
            s.rest=i/64F;
            assertEquals(24,ground(),.06F);
        }
        for(float distance:new float[]{.015F,.06F,.15F}) {
            var stride=new WalkAnimationState();
            for(int tick=0;tick<16;tick++) {
                stride.update(4*distance,.4F,1);
                for(int frame=0;frame<4;frame++) {
                    float partial=frame*.25F;
                    s.rest=1-(tick+partial)/16;
                    s.walkAnimationPos=stride.position(partial);
                    s.walkAnimationSpeed=stride.speed(partial);
                    assertEquals(24,ground(),.06F);
                }
            }
        }
    }
}
