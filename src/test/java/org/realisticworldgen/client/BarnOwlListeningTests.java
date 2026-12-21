package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PerchBird;

import static org.junit.jupiter.api.Assertions.*;

class BarnOwlListeningTests {
    private static List<Vector3f> vertices(HuntingOwlModel model,HuntingOwlModel.State s,boolean withHead) {
        model.setupAnim(s);
        var points=new ArrayList<Vector3f>();
        model.root().visit(new PoseStack(),(stack,path,index,cube)->{
            if(!withHead&&path.contains("/head"))return;
            for(var face:cube.polygons)for(var v:face.vertices())
                points.add(stack.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()));
        });
        return points;
    }

    @Test void aSoundTurnsTheDiscAndLeavesThePerchAndWingsAlone() {
        var model=new HuntingOwlModel(HuntingOwlModel.barn().bakeRoot(),false);
        var head=model.root().getChild("body").getChild("head");
        var s=new HuntingOwlModel.State();
        s.ageInTicks=63;
        var rest=vertices(model,s,false);
        for(int direction:new int[]{-1,1}) {
            s.heardYaw=90*direction;
            for(int step=0;step<=8;step++) {
                s.listening=step/8F;
                assertEquals(rest,vertices(model,s,false));
            }
            assertEquals(direction*Math.PI/2,head.yRot,.0001);
            assertEquals(direction*.4F,head.zRot,.0001);
        }
    }

    @Test void staleSoundLeavesBothFlightCyclesAndOtherActivitiesIntact() {
        for(boolean snowy:new boolean[]{false,true}) {
            var model=new HuntingOwlModel((snowy?HuntingOwlModel.snowy():HuntingOwlModel.barn()).bakeRoot(),snowy);
            for(int phase=0;phase<9;phase++) {
                var s=new HuntingOwlModel.State();
                switch(phase) {
                    case 0->s.launch=.17F;
                    case 1->{s.launch=.62F;s.fly=.9F;}
                    case 2->s.fly=1;
                    case 3->{s.land=.8F;s.fly=.7F;}
                    case 4->s.walkAnimationSpeed=.2F;
                    case 5->s.act=PerchBird.Act.PREEN;
                    case 6->s.act=PerchBird.Act.STRETCH;
                    case 7->s.act=PerchBird.Act.BOB;
                    case 8->{s.isBaby=!snowy;s.ageScale=s.isBaby?.5F:1;}
                }
                for(int i=0;i<20;i++) {
                    s.progress=i/20F;
                    s.ageInTicks=54+i;
                    s.listening=0;
                    var normal=vertices(model,s,true);
                    s.listening=1;
                    s.heardYaw=-70;
                    assertEquals(normal,vertices(model,s,true));
                }
            }
        }
    }
}
