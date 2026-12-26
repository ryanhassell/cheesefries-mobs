package org.realisticworldgen.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.ReindeerModel;
import org.realisticworldgen.client.ReindeerRenderer;
import org.realisticworldgen.client.ReindeerRenderState;

import static org.junit.jupiter.api.Assertions.*;

class ReindeerRecoveryTests {
    @Test void liftDoesNotRetardANewScrapeOrChangePowderTiming() {
        for(int phase=-ReindeerSnowPaw.DURATION;phase<=100;phase++) {
            float live=ReindeerSnowPaw.strength(phase);
            if(live>0)assertEquals(live,ReindeerSnowPaw.recover(.75F,live));
            float d=live;
            for(int t=0;t<ReindeerSnowPaw.LOWER;t++){
                float next=ReindeerSnowPaw.recover(d,0);
                assertTrue(next>=0&&next<=d&&d-next<=1F/ReindeerSnowPaw.LOWER);
                d=next;
            }
            assertEquals(0,d);
        }
    }

    @Test void lastCraterFrameLeadsIntoABoundedHeadLiftOnBothRigs() {
        for(boolean calf:new boolean[]{false,true}){
            var root=(calf?ReindeerModel.createCalfLayer():ReindeerModel.createBodyLayer()).bakeRoot();
            var model=new ReindeerModel(root,calf);
            var s=new ReindeerRenderState();
            s.isBaby=calf;s.antlered=!calf;s.individual=.375F;
            s.ageInTicks=240;s.dig=1;
            model.setupAnim(s);
            var last=muzzle(root,calf);
            for(int t=0;t<ReindeerSnowPaw.LOWER;t++){
                float start=s.dig,end=ReindeerSnowPaw.recover(start,0);
                for(int frame=0;frame<=3;frame++){
                    float p=frame/3F;
                    s.ageInTicks=240+t+p;
                    s.dig=Mth.lerp(p,start,end);
                    model.setupAnim(s);
                    var now=muzzle(root,calf);
                    assertTrue(last.distance(now)<.2F);
                    last=now;
                }
            }
            assertEquals(0,s.dig);
        }
    }

    private static Vector3f muzzle(ModelPart root,boolean calf) {
        var v=new Vector3f();
        root.visit(new PoseStack(),(pose,path,i,c)->{
            if(path.endsWith("/muzzle"))pose.pose().transformPosition((c.minX+c.maxX)/32,(c.minY+c.maxY)/32,(c.minZ+c.maxZ)/32,v);
        });
        return v.mul(calf?ReindeerRenderer.CALF:1);
    }
}
