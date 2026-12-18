package org.realisticworldgen.client;

import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Wolverine;
import static org.junit.jupiter.api.Assertions.*;

class WoodlandRigTests {
    @Test void opossumSettlesOnItsSideAndTucksItsPawsToRide() {
        var model=new OpossumRenderer.Model(OpossumRenderer.Model.layer().bakeRoot());
        var state=new OpossumRenderer.State();
        model.setupAnim(state);
        assertEquals(17.5,model.body.y,.001);
        for(int i=0;i<4;i++)assertEquals(24,model.body.y+model.legs[i].y+(i<2?3.6:3.7),.001);
        for(int i=0;i<=20;i++) {
            state.roll=i/20F;
            model.setupAnim(state);
            float angle=model.body.zRot;
            assertTrue(model.body.y+4*(Mth.sin(angle)+Mth.cos(angle))<=24.001F);
        }
        assertEquals(Mth.HALF_PI,model.body.zRot,.001);
        assertEquals(20,model.body.y,.001);
        state.roll=0;
        state.isBaby=state.riding=true;
        model.setupAnim(state);
        for(var foot:model.legs)assertTrue(Math.abs(foot.xRot)>.65F);
        assertTrue(model.head.xScale>1&&model.base.zScale<1);
        state.isBaby=state.riding=false;
        model.setupAnim(state);
        assertEquals(1,model.base.zScale,.001);
        assertEquals(1,model.head.xScale,.001);
    }

    @Test void wolverineLiftsItsChinWithTheMealAndPullsBackToTear() {
        var model=new WolverineRenderer.Model(WolverineRenderer.Model.layer().bakeRoot());
        var state=new WolverineRenderer.State();
        state.activity=Wolverine.Activity.LIFT;
        model.setupAnim(state);
        float reach=model.head.xRot+model.chest.xRot;
        state.activity=Wolverine.Activity.CARRY;
        model.setupAnim(state);
        assertTrue(reach-model.head.xRot-model.chest.xRot>.45F);
        state.activity=Wolverine.Activity.TEAR;
        model.setupAnim(state);
        float tug=model.head.z;
        state.ageInTicks=5;
        model.setupAnim(state);
        assertTrue(tug-model.head.z>.5F);
        assertArrayEquals(new Object[]{model.body,model.chest,model.head,model.muzzle},model.mouth());
    }
}
