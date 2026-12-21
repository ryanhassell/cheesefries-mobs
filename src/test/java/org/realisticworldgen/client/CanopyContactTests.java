package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CanopyContactTests {
    @Test void settlesAgainstTheSameVertices() {
        var contact=new CanopyRenderer();
        for(boolean mirror:new boolean[]{false,true}) for(var faces:List.of(
                EnumSet.allOf(Direction.class),EnumSet.of(Direction.UP),EnumSet.of(Direction.NORTH,Direction.EAST))) {
            var cube=new ModelPart.Cube(0,0,-3,-1,2,5,4,7,.5F,.125F,.25F,mirror,32,32,faces);
            var foot=new ModelPart(List.of(cube),Map.of());
            var body=new ModelPart(List.of(),Map.of("foot",foot));
            for(int i=0;i<40;i++) {
                body.y=13.5F;
                body.xRot=.3F*i;
                body.zRot=-.4F*i;
                foot.y=2.5F;
                foot.xScale=i%2==0?1.2F:-.7F;
                foot.yRot=-.8F*i;
                foot.zRot=.2F*i;
                assertGrounded(contact,body);
            }
        }
    }

    @Test void followsMovingJointsAndRebuiltRoots() {
        var contact=new CanopyRenderer();
        var box=new ModelPart.Cube(0,0,-2,0,-1,4,2,2,0,0,0,false,32,32,EnumSet.allOf(Direction.class));
        var pad=new ModelPart.Cube(0,0,-1,2,-1,2,1,2,0,0,0,false,32,32,EnumSet.allOf(Direction.class));
        for(var name:List.of("other","leg/foot","other/foot","other")) {
            var foot=new ModelPart(List.of(box,pad),Map.of());
            var joint=new ModelPart(List.of(),Map.of("foot",foot));
            var other=new ModelPart(List.of(box),Map.of());
            var body=new ModelPart(List.of(),Map.of("leg",joint,name,other));
            for(int i=0;i<12;i++) {
                body.y=16;
                joint.zRot=.2F*i;
                foot.y=6;
                foot.xRot=.4F*i;
                other.y=2+i;
                other.visible=i%2==0;
                other.skipDraw=i%3==0;
                assertGrounded(contact,body);
            }
        }
    }

    private static void assertGrounded(CanopyRenderer contact,ModelPart body) {
        float[] low={Float.NEGATIVE_INFINITY};
        body.visit(new PoseStack(),(pose,path,index,box)->{
            var p=pose.pose();
            for(var side:box.polygons) for(var v:side.vertices())
                low[0]=Math.max(low[0],p.m01()*v.worldX()+p.m11()*v.worldY()+p.m21()*v.worldZ()+p.m31());
        });
        float expected=body.y+(24-16*low[0]);
        contact.settle(body);
        assertEquals(expected,body.y);
    }
}
