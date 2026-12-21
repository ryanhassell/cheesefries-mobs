package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Lion;

import static org.junit.jupiter.api.Assertions.*;

class LionDrinkTests {
    @Test void lapNearTheBankWithAllFourPawsPlanted() {
        for(int form=0;form<3;form++) {
            var s=new LionRenderState();
            s.isBaby=form==2;
            s.male=form==1;
            s.pose=LionRenderState.Pose.valueOf(Lion.Work.DRINK.name());
            var root=(s.isBaby?LionModel.cub():s.male?LionModel.male():LionModel.lioness()).bakeRoot();
            var model=new LionModel(root,s.isBaby);
            var stack=new PoseStack();
            var point=new Vector3f();
            assertEquals(60,s.pose.ticks);
            float lowest=0,highest=24,previous=0;
            int dips=0;
            for(int i=0;i<=240;i++) {
                s.phase=i/240F;
                model.setupAnim(s);
                float[] edge=new float[7];
                root.visit(stack,(pose,path,index,cube)->{
                    int part=switch(path.substring(path.lastIndexOf('/')+1)) {
                        case "leg_fl" -> 0;
                        case "leg_fr" -> 1;
                        case "leg_hl" -> 2;
                        case "leg_hr" -> 3;
                        case "jaw" -> 4;
                        case "muzzle" -> 5;
                        default -> 6;
                    };
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        edge[part]=Math.max(edge[part],point.y*16);
                    }
                });
                for(int j=0;j<4;j++)assertEquals(24,edge[j],.001,"paw "+j+" at "+i);
                for(int j=4;j<7;j++)assertTrue(edge[j]<24,"body, jaw or muzzle below bank");
                float chin=edge[s.isBaby?5:4];
                if(i==0||i==240)assertTrue(chin<(s.isBaby?20:16));
                if(i>=30&&i<=210) {
                    lowest=Math.max(lowest,chin);
                    highest=Math.min(highest,chin);
                    float threshold=s.isBaby?23.78F:s.male?23.76F:23.56F;
                    if(previous<threshold&&chin>=threshold)dips++;
                    previous=chin;
                }
            }
            assertTrue(highest>23&&lowest-highest>.14F,"lower the muzzle and move it while drinking");
            assertTrue(dips>=4,"several distinct laps during a single drink");
        }
    }

    @Test void releasesTheCrouchAndJawBeforeTheNextPose() {
        for(int form=0;form<3;form++) {
            var s=new LionRenderState();
            s.isBaby=form==2;
            s.male=form==1;
            var layer=s.isBaby?LionModel.cub():s.male?LionModel.male():LionModel.lioness();
            var model=new LionModel(layer.bakeRoot(),s.isBaby);
            var clean=new LionModel(layer.bakeRoot(),s.isBaby);
            for(var next:LionRenderState.Pose.values()) {
                if(next==LionRenderState.Pose.DRINK)continue;
                s.phase=.25F;
                s.pose=LionRenderState.Pose.DRINK;
                model.setupAnim(s);
                s.pose=next;
                model.setupAnim(s);
                clean.setupAnim(s);
                var a=model.root().getChild(s.isBaby?"body":"chest");
                var b=clean.root().getChild(s.isBaby?"body":"chest");
                assertEquals(b.y,a.y);
                assertEquals(b.getChild("leg_fr").xRot,a.getChild("leg_fr").xRot);
                assertEquals(b.getChild("neck").xRot,a.getChild("neck").xRot);
                if(!s.isBaby)assertEquals(b.getChild("neck").getChild("head").getChild("jaw").xRot,
                        a.getChild("neck").getChild("head").getChild("jaw").xRot);
            }
        }
    }
}
