package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;
import org.realisticworldgen.fabric.WhaleDisplay;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Whale.Work.*;

class WhaleBreachStrokeTests {
    private final WhaleModel model=new WhaleModel(WhaleModel.createBodyLayer().bakeRoot());
    private final WhaleRenderState state=new WhaleRenderState();
    private final PoseStack stack=new PoseStack();

    private Vector3f blade() {
        model.setupAnim(state);
        var left=new Vector3f();
        model.flukeEdges(stack,left,new Vector3f());
        assertTrue(stack.isEmpty());
        return left;
    }

    @Test void launchAndRecoveryMeetTheActualSwimmingStroke() {
        for(float size:new float[]{1,.5F}) for(float effort:new float[]{0,1}) for(int i=0;i<12;i++) {
            state.ageScale=size;
            state.effort=effort;
            state.individual=i/12F;
            state.work=CRUISE;
            var cruising=blade();
            state.work=BREACH;
            for(float phase:new float[]{0,1}) {
                state.phase=phase;
                assertEquals(0,cruising.distance(blade()),1e-5);
            }
        }
    }

    @Test void theStockReversesBeforeThePeduncleAndCoastsThroughTheTwist() {
        var stock=model.root().getChild("body").getChild("mid").getChild("stock");
        var tail=stock.getChild("peduncle");
        var fan=tail.getChild("flukes");
        state.work=BREACH;
        for(int i=0;i<16;i++) {
            state.individual=i/16F;
            state.effort=1;
            state.phase=.11F;
            model.setupAnim(state);
            assertTrue(stock.xRot>.19F&&tail.xRot>.18F&&fan.xRot<-.1F);
            state.phase=.17F;
            model.setupAnim(state);
            assertTrue(stock.xRot<0&&tail.xRot>.13F&&fan.xRot>.28F);
            state.phase=.42F;
            model.setupAnim(state);
            assertEquals(0,fan.xRot,1e-5);
        }
    }

    @Test void interruptionReleasesTheCurrentPushWithoutReplayingTheKick() {
        for(var next:new Whale.Work[]{CRUISE,RISE,LUNGE}) {
            for(float phase:new float[]{.04F,.11F,.17F,.26F,.45F,.75F}) {
                var clock=new WhaleDisplay();
                state.work=BREACH;
                state.phase=phase;
                state.stroke=2.7F;
                state.release=WhaleDisplay.Release.NONE;
                var previous=blade();
                clock.tick(BREACH,phase,0);
                state.work=next;
                state.phase=0;
                var end=blade();
                for(int tick=0;tick<=WhaleDisplay.SETTLE;tick++) {
                    clock.tick(next,0,0);
                    state.release=clock.release(next,0);
                    var point=blade();
                    if(tick==0) assertEquals(0,previous.distance(point),1e-5);
                    assertTrue(previous.distance(point)<.85F);
                    previous=point;
                }
                assertEquals(0,end.distance(previous),1e-5);
            }
        }
    }

    @Test void fullBreachFitsAdultAndCalfBoundsDuringTurns() {
        var point=new Vector3f();
        state.work=BREACH;
        for(float size:new float[]{1,.5F}) for(int sign:new int[]{-1,1}) {
            state.ageScale=size;
            state.isBaby=size<1;
            state.boundingBoxHeight=state.isBaby?1.8F:3.4F;
            var box=WhaleRenderer.visibleBounds(new AABB(-1.7*size,0,-1.7*size,
                    1.7*size,state.boundingBoxHeight,1.7*size),size);
            state.turn=sign;
            state.pitch=sign*.35F;
            state.effort=1;
            for(int tick=0;tick<=60;tick++) {
                state.phase=tick/60F;
                state.stroke=tick*.085F;
                model.setupAnim(state);
                model.root().visit(stack,(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var vertex:face.vertices()) {
                        pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point);
                        assertTrue(point.y<=1.501F,path);
                        assertTrue(box.contains(Math.hypot(point.x,point.z),1.501-point.y,0),path);
                    }
                });
            }
        }
    }
}
