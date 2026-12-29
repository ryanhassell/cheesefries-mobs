package org.realisticworldgen.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.ReindeerModel;
import org.realisticworldgen.client.ReindeerRenderState;
import static org.junit.jupiter.api.Assertions.*;

class ReindeerSaltTests {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void contactFollowsBodyAtNegativeChunkEdges() {
        var p=new BlockPos(-16,69,-17);
        for(int yaw=-180;yaw<=180;yaw+=5) {
            double a=Math.toRadians(yaw);
            var feet=Vec3.atBottomCenterOf(p).add(ReindeerSaltGoal.REACH*Math.sin(a),0,-ReindeerSaltGoal.REACH*Math.cos(a));
            assertEquals(p,ReindeerSaltGoal.point(feet,yaw));
            assertNull(ReindeerSaltGoal.point(feet.add(.32,0,0),yaw));
            assertNull(ReindeerSaltGoal.point(feet.add(0,.5,0),yaw));
            assertNotEquals(p,ReindeerSaltGoal.point(feet,yaw+180));
        }
    }

    @Test void feedingStrokeStaysAboveOneLayerAndOnItsFace() {
        var model=new ReindeerModel(ReindeerModel.createBodyLayer().bakeRoot());
        var s=new ReindeerRenderState();
        s.lick=1;
        double min=9,max=-9,radius=0;
        for(int t=0;t<160;t++) {
            s.ageInTicks=t*.5F;
            s.antlered=t%2==0;
            s.individual=t%3*.36F;
            s.xRot=s.antlered?20:-20;
            s.yRot=s.antlered?-28:28;
            model.setupAnim(s);
            double[] edge={9,0};
            model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                if(!path.endsWith("muzzle"))return;
                var p=new Vector3f();
                for(var f:cube.polygons)for(var v:f.vertices()){
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                    double height=1.5-p.y;
                    edge[0]=Math.min(edge[0],height);
                    if(height<.17)edge[1]=Math.max(edge[1],Math.hypot(p.x,-p.z-ReindeerSaltGoal.REACH));
                }
            });
            min=Math.min(min,edge[0]);
            max=Math.max(max,edge[0]);
            radius=Math.max(radius,edge[1]);
        }
        assertTrue(min>=.125&&min<.13&&max<.155&&max-min>.012,"lick range "+min+" to "+max);
        assertTrue(radius>0&&radius+ReindeerSaltGoal.OFFSET<.5,"low edge radius "+radius);
    }
}
