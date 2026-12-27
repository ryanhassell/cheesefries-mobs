package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Tiger.Motion;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Tiger.Motion.*;

class TigerReleaseTests {
    private final TigerRenderer.Model model=new TigerRenderer.Model(TigerRenderer.a().bakeRoot(),false);
    private final TigerRenderer.State state=new TigerRenderer.State();

    private List<Vector3f> draw(Motion action,float phase,float look,boolean ground) {
        state.action=action.key;
        state.phase=phase;
        state.yRot=look;
        state.grounded=ground;
        model.setupAnim(state);
        var points=new ArrayList<Vector3f>();
        model.root().visit(new PoseStack(),(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices())
                points.add(pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16));
        });
        return points;
    }

    private void checkRelease(Motion action) {
        boolean supported=action==SWIPE;
        for(float yaw:new float[]{-54,0,54}) {
            var tell=draw(CROUCH_TELL,0,yaw,true); // its twenty-tick loop has finished
            draw(SLEEP,.2F,0,true); // another animal using the same renderer
            var start=draw(action,0,yaw,supported);
            assertEquals(tell.size(),start.size());
            for(int i=0;i<start.size();i++)assertEquals(0,tell.get(i).distance(start.get(i)),.0001);
            var previous=start;
            for(int n=1;n<=36;n++) {
                var current=draw(action,n/(6F*action.period),yaw,supported);
                float low=0;
                for(int i=0;i<current.size();i++) {
                    low=Math.max(low,current.get(i).y);
                    assertTrue(current.get(i).distance(previous.get(i))<1.5F);
                }
                assertTrue(low<=24.016F); // The living renderer lifts the model by .001 block.
                if(supported)assertEquals(24,low,.001);
                previous=current;
            }
        }
    }

    @Test void pounceUncoilsFromTheWarning() {checkRelease(POUNCE);}
    @Test void defensiveSwipeKeepsItsSupportThroughRelease() {checkRelease(SWIPE);}

    @Test void originalReachesAndLaterFramesStillMatchTheAuthoredPoses() {
        ModelPart root=TigerRenderer.a().bakeRoot();
        var authored=TigerRenderer.poser(root,false);
        var contact=new CanopyRenderer();
        for(Motion action:new Motion[]{POUNCE,SWIPE}) {
            for(float phase:new float[]{2F/action.period,action==POUNCE?.5F:.35F,.6F,.9F,1F}) {
                var actual=draw(action,phase,0,action==SWIPE);
                authored.set(action.key,phase,0);
                if(action==SWIPE)contact.settle(root.getChild("chest"));
                int[] n={0};
                root.visit(new PoseStack(),(pose,path,i,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var point=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16);
                        assertEquals(point,actual.get(n[0]++));
                    }
                });
                assertEquals(actual.size(),n[0]);
            }
        }
    }
}
