package org.realisticworldgen.fabric.fauna;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.SturgeonModel;
import org.realisticworldgen.client.SturgeonRenderState;

import static org.junit.jupiter.api.Assertions.*;

class SturgeonSiftPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sedimentSourceIsUnderTheMovingWhiskersAtEverySize() {
        var root=SturgeonModel.createBodyLayer().bakeRoot();
        var model=new SturgeonModel(root);
        var state=new SturgeonRenderState();
        state.state=Sturgeon.State.FORAGE;
        state.walkAnimationSpeed=.5F;
        for(float size:new float[]{.75F,1,1.15F,1.6F,2}) for(int t=0;t<50;t++) {
            state.ageInTicks=t;
            state.individual=t/49F;
            state.scale=size;
            model.setupAnim(state);
            var pose=new PoseStack();
            var part=root;
            for(String name:new String[]{"body_front","head","snout","barbels"}) {
                part=part.getChild(name);
                part.translateAndRotate(pose);
            }
            var base=pose.last().pose().transformPosition(new Vector3f());
            var tip=SturgeonSift.sip(Vec3.ZERO,new Vec3(0,0,1),size);
            assertEquals(-base.z*size,tip.z,.012*size);
            assertEquals(base.x*size,tip.x,.02*size);
            assertTrue(tip.y<(1.5-base.y)*size&&tip.y>(1.5-base.y-.03)*size);
        }
    }

    @Test void theStandingWaterCheckCoversTheBakedFinsAndRaisedTail() {
        var root=SturgeonModel.createBodyLayer().bakeRoot();
        var model=new SturgeonModel(root);
        var state=new SturgeonRenderState();
        state.state=Sturgeon.State.FORAGE;
        for(int t=0;t<50;t++) {
            float scale=t%2==0?SturgeonRules.OLD_MAX:SturgeonRules.NORMAL_MIN;
            double r=scale*SturgeonRules.WIDTH*.5;
            var body=new AABB(-r,0,-r,r,scale*SturgeonRules.HEIGHT,r);
            var dir=Vec3.directionFromRotation(0,t*7.2F);
            var right=new Vec3(dir.z,0,-dir.x);
            var clear=SturgeonSift.sweep(body,dir,Vec3.ZERO,scale);
            state.ageInTicks=t;
            state.individual=t/49F;
            model.setupAnim(state);
            root.visit(new PoseStack(),(pose,path,i,cube)->{
                for(var face:cube.polygons)for(var vertex:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(vertex.worldX(),vertex.worldY(),vertex.worldZ()));
                    // The feelers themselves can dip into the sediment. Check all horizontal
                    // extents, the raised tail and the water above the bed at the rendered yaw.
                    Vec3 at=dir.scale(-p.z*scale).add(right.scale(p.x*scale)).add(0,Math.max(0,1.5-p.y)*scale,0);
                    assertTrue(clear.contains(at),path);
                }
            });
        }
    }
}
