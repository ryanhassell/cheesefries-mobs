package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WhaleSharkShelterTests;

import static org.junit.jupiter.api.Assertions.*;

class WhaleSharkShelterRigTests {
    @Test void movingVisitorClearsTheBakedShouldersAndBothPectoralFins() {
        var root=WhaleSharkModel.layer(false).bakeRoot();
        var model=new WhaleSharkModel(root);
        var state=new WhaleSharkRenderer.State();
        for(int side:new int[]{1,-1}) for(boolean first:new boolean[]{false,true}) {
            List<Vec3> track=WhaleSharkShelterTests.route(side,.066,first);
            for(int bend=-1;bend<=1;bend++) for(int t=0;t<track.size();t++) {
                state.bend=bend;
                state.beat=t*.089F+bend*1.8F;
                model.setupAnim(state);
                var center=track.get(t);
                var fish=new AABB(center,center).inflate(.275,.23,.275);
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    var min=new Vector3f(Float.POSITIVE_INFINITY);
                    var max=new Vector3f(Float.NEGATIVE_INFINITY);
                    var p=new Vector3f();
                    for(var face:cube.polygons) for(var vertex:face.vertices()) {
                        pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),p);
                        p.set(p.x,1.5F-p.y,-p.z);
                        min.min(p);
                        max.max(p);
                    }
                    var bounds=new AABB(min.x,min.y,min.z,max.x,max.y,max.z);
                    assertFalse(bounds.inflate(.03).intersects(fish),()->path+" "+bounds+" visitor "+fish);
                });
            }
        }
    }
}
