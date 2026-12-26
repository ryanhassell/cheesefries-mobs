package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Stoat;

import static org.junit.jupiter.api.Assertions.*;

class SnowGaitTests {
    @Test void stoatWalk() {
        sweep(new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot()),new StoatRenderer.State(),8/.94F,4);
    }

    @Test void stoatStalk() {
        var state=new StoatRenderer.State();
        state.activity=Stoat.Activity.STALK;
        sweep(new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot()),state,8/.94F,4);
    }

    @Test void frostlingWaddle() {
        sweep(new FrostlingRenderer.Model(FrostlingRenderer.Model.layer().bakeRoot()),new FrostlingRenderer.State(),8/1.08F,4);
    }

    @Test void ptarmiganShuffle() {
        sweep(new PtarmiganModel(PtarmiganModel.createBodyLayer().bakeRoot()),new PtarmiganRenderState(),5F/4,2);
    }

    // Measure the rendered toes in model pixels, including the parent's roll and the asymmetric heels.
    private static <S extends LivingEntityRenderState> void sweep(EntityModel<S> model,S state,float stride,int feet) {
        var body=model.root().getChild("body");
        var stack=new PoseStack();
        var point=new Vector3f();
        float[] sole=new float[feet];
        for(float distance:new float[]{0,.055F,.135F,.23F}) {
            var walk=new WalkAnimationState();
            float[] lifts=new float[feet];
            int side=0,swings=0;
            for(int tick=-60;tick<128;tick++) {
                walk.update(distance*4,.4F,1);
                if(tick<0) continue;
                for(int sample=0;sample<4;sample++) {
                    float partial=sample*.25F;
                    state.ageInTicks=tick+partial;
                    state.walkAnimationPos=walk.position(partial);
                    state.walkAnimationSpeed=walk.speed(partial);
                    model.setupAnim(state);
                    Arrays.fill(sole,0);
                    body.visit(stack,(pose,path,index,cube)->{
                        int foot=switch(path) {
                            case "/leg_fr","/thigh_right/shank_right/foot_right" -> 0;
                            case "/leg_fl","/thigh_left/shank_left/foot_left" -> 1;
                            case "/leg_br" -> 2;
                            case "/leg_bl" -> 3;
                            default -> -1;
                        };
                        if(foot<0) return;
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            point.set(v.worldX(),v.worldY(),v.worldZ());
                            sole[foot]=Math.max(sole[foot],16*pose.pose().transformPosition(point).y);
                        }
                    });
                    float lowest=0;
                    for(int i=0;i<feet;i++) {
                        assertTrue(sole[i]>0,"missing foot");
                        lowest=Math.max(lowest,sole[i]);
                        lifts[i]=Math.max(lifts[i],24-sole[i]);
                    }
                    // The bird's articulated boots should keep support. The box paws also stop at the plane.
                    assertTrue(lowest>=23.99F,"all feet airborne");
                    if(feet==4) assertEquals(24,lowest,.001F,"paw through the floor");
                    float gap=sole[0]-sole[1];
                    if(Math.abs(gap)>.06F) {
                        int next=gap>0?1:-1;
                        if(side!=0&&side!=next) swings++;
                        side=next;
                    }
                }
            }
            for(float lift:lifts) {
                if(distance==0) assertEquals(0,lift,.01F);
                else assertTrue(lift>.08F,"foot never lifted clear");
            }
            // One exchange per half stride. Only the first and last swings may be incomplete.
            assertEquals(2*128*distance*4/stride,swings,2,"swing count at "+distance+" blocks/tick");
        }
    }
}
