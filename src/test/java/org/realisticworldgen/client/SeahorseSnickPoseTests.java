package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Seahorse;
import org.realisticworldgen.fabric.fauna.SeahorseRules;
import static org.junit.jupiter.api.Assertions.*;

class SeahorseSnickPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final SeahorseModel model=new SeahorseModel(SeahorseModel.createBodyLayer().bakeRoot());
    private final SeahorseRenderState state=new SeahorseRenderState();

    private Vector3f point(float turn,boolean nose) {
        state.snickTurn=turn;
        model.setupAnim(state);
        var stack=new PoseStack();
        var body=model.root().getChild("body");
        body.translateAndRotate(stack);
        var part=body;
        for(var name:nose?new String[]{"neck","head"}:new String[]{"tail_1","tail_2","tail_3","tail_4"}) {
            part=part.getChild(name);
            part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(0,nose?.5F/16:2F/16,nose?-4F/16:0,new Vector3f());
    }

    @Test void theClickReachesToEitherSideWhileTheTailStaysOnTheBlade() {
        state.hold=1;
        state.isInWater=true;
        for(int i=0;i<80;i++) {
            state.ageInTicks=i;
            state.sway=SeahorseRules.sway(.3F,i);
            state.individual=i*.013F;
            state.snick=1;
            var centre=point(0,true);
            var curl=point(0,false);
            for(int side:new int[]{-1,1}) {
                var shift=point(side*.51F,true).sub(centre);
                assertTrue(side*shift.x>.045F);
                assertEquals(curl,point(side*.51F,false));
            }
        }
    }

    @Test void pulseReturnsToNormalAndCannotLeakIntoTheNextAnimal() {
        state.hold=1;
        state.isInWater=true;
        var start=point(0,true);
        for(int tick=0;tick<=Seahorse.SNICK_LEN;tick++) {
            state.snick=Mth.sin(tick*Mth.PI/Seahorse.SNICK_LEN);
            float distance=point(.51F,true).distance(start);
            if(tick==0||tick==Seahorse.SNICK_LEN)assertEquals(0,distance,.0001);
            if(tick==3)assertTrue(distance>.08F);
        }
        state.snick=1;
        state.bright=true;
        assertEquals(point(0,true),point(.51F,true));
        state.bright=false;
        state.greet=.1F;
        assertEquals(point(0,true),point(.51F,true));
        state.greet=0;
        state.isInWater=false;
        assertEquals(point(0,true),point(.51F,true));
        SeahorseRenderer.fill(state,1,0,0,1,0,0,0,0,false);
        assertEquals(0,state.snickTurn);
    }
}
