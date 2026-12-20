package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Capybara;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraGreetingTests {
    private final CapybaraRenderer.Model model=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
    private final CapybaraRenderer.State s=new CapybaraRenderer.State();
    private final PoseStack pose=new PoseStack();
    private final Vector3f point=new Vector3f();

    private float muzzle(float time) {
        s.greeting=time;
        model.setupAnim(s);
        float[] top={24};
        model.root().visit(pose,(matrix,path,index,cube)->{
            if(!path.endsWith("/muzzle"))return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                top[0]=Math.min(top[0],16*point.y);
            }
        });
        return top[0];
    }

    @Test void eachBatherLiftsItsMuzzleOnItsOwnPurr() {
        s.wet=s.soak=1;
        s.ageInTicks=120;
        assertTrue(muzzle(Capybara.CALL)+1<muzzle(-Capybara.CALL));
        assertTrue(muzzle(-Capybara.ANSWER)+1<muzzle(Capybara.ANSWER));
        assertEquals(muzzle(0),muzzle(Capybara.GREET_TICKS),.0001);
        s.wet=s.soak=0;
        s.grounded=true;
        assertEquals(muzzle(0),muzzle(Capybara.CALL),.0001,"stale pose on land");
    }

    @Test void bothPartnersKeepBreathingThroughTheTurn() {
        s.wet=s.soak=1;
        for(int role:new int[]{-1,1})for(int look:new int[]{-26,26})for(int tilt:new int[]{-12,12}) {
            s.yRot=look;
            s.xRot=tilt;
            float last=0;
            for(int step=0;step<=Capybara.GREET_TICKS*4;step++) {
                s.ageInTicks=120+step*.25F;
                float top=muzzle(role*step*.25F);
                assertTrue(top<13,"muzzle under water");
                if(step>0)assertTrue(Math.abs(top-last)<.28F,"jumping muzzle");
                assertTrue(Math.abs(model.near.xRot-model.far.xRot)<.19F,"lost the soak paddle");
                last=top;
            }
        }
    }
}
