package org.realisticworldgen.fabric.fauna;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.EelModel;
import org.realisticworldgen.client.EelRenderState;
import static org.junit.jupiter.api.Assertions.*;

class EelSettleRigTests {
    @Test void evenTheHalfTurnFitsAndTheHeadStaysVisible() {
        var model=new EelModel(EelModel.createBodyLayer().bakeRoot());
        var s=new EelRenderState();
        for(int phase=0;phase<8;phase++) {
            var turn=new EelSettle(BlockPos.ZERO,null,0,179,phase%2==0?180:-180);
            s.individual=phase/8F;
            float last=turn.from();
            for(int t=1;t<=EelRules.BURY_TICKS;t++) {
                float yaw=turn.yaw(t);
                assertTrue(Math.abs(yaw-last)<=13.5);
                if(t>EelSettle.TURN)assertEquals(last,yaw);
                last=yaw;
                s.buried=t/(float)EelRules.BURY_TICKS;
                s.effort=Math.max(0,1-t*.1F);
                s.ageInTicks=50+t;
                s.swim+=Eel.waveRate(Eel.Mode.REST,s.buried)/Mth.TWO_PI;
                model.setupAnim(s);
                var pose=new PoseStack();
                pose.rotateDegrees(Axis.YP,180-yaw);
                double[] bounds={0,-1};
                model.root().visit(pose,(stack,name,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=stack.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        bounds[0]=Math.max(bounds[0],Math.hypot(p.x,p.z));
                        if(name.endsWith("/head"))bounds[1]=Math.max(bounds[1],1.5-p.y);
                    }
                });
                assertTrue(bounds[0]<EelSettle.CLEARANCE,"radius "+bounds[0]);
                assertTrue(bounds[1]>.1,"hidden head "+bounds[1]);
            }
        }
    }
}
