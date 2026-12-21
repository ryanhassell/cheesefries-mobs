package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Lyrebird;

import static org.junit.jupiter.api.Assertions.*;

class LyrebirdForageTests {
    private final LyrebirdRenderer.Model model=new LyrebirdRenderer.Model(LyrebirdRenderer.Model.layer().bakeRoot());
    private final LyrebirdRenderer.State state=new LyrebirdRenderer.State();

    private Vector3f lowest(ModelPart joint,ModelPart tip) {
        var stack=new PoseStack();
        model.body.translateAndRotate(stack);
        joint.translateAndRotate(stack);
        var result=new Vector3f(0,-100,0);
        tip.visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var vertex:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(vertex.worldX(),vertex.worldY(),vertex.worldZ())).mul(16);
                if(p.y>result.y)result.set(p);
            }
        });
        return result;
    }

    @Test void clawsRakeBackBeforeTheBillReachesTheSelectedGround() {
        state.yRot=42;
        state.xRot=-18;
        float front=0;
        for(int i=0;i<=4*Lyrebird.FORAGE_TICKS;i++) {
            state.forage=i*.25F;
            state.ageInTicks=150+state.forage;
            model.setupAnim(state);
            var foot=lowest(model.legs[0],model.feet[0]);
            assertTrue(foot.y<=24.01F);
            assertEquals(24,lowest(model.legs[1],model.feet[1]).y,.01);
            if(state.forage==3)assertTrue(foot.y<23.2F);
            if(state.forage>=7&&state.forage<=12)assertEquals(24,foot.y,.01);
            if(state.forage==7)front=foot.z;
            if(state.forage==12)assertTrue(foot.z-front>4);
            var bill=lowest(model.head,model.bill);
            assertTrue(bill.y<24);
            if(state.forage==22) {
                assertTrue(bill.y>23.88F);
                assertEquals(.29,-bill.z/16,.005);
                assertEquals(0,model.head.yRot,.001);
            }
        }
    }

    private void unchanged(float age) {
        state.forage=0;
        model.setupAnim(state);
        float head=model.head.xRot,tilt=model.head.zRot,leg=model.legs[0].xRot,body=model.body.y;
        state.forage=age;
        model.setupAnim(state);
        assertEquals(head,model.head.xRot,.0001);
        assertEquals(tilt,model.head.zRot,.0001);
        assertEquals(leg,model.legs[0].xRot,.0001);
        assertEquals(body,model.body.y,.0001);
    }

    @Test void walkingFlightAndMimicryOverrideBothPhases() {
        for(float age:new float[]{8,22}) {
            state.walkAnimationSpeed=.3F;
            unchanged(age);
            state.walkAnimationSpeed=0;
            state.fly=.3F;
            unchanged(age);
            state.fly=0;
            state.show=.05F;
            unchanged(age);
            state.show=0;
        }
        unchanged(Lyrebird.FORAGE_TICKS);
    }
}
