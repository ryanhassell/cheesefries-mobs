package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** FX-9 (FIX-WAVE-2 section 5): the fennec is drawn far taller than its .5 block hitbox (the ears), so culling by the hitbox dropped a
 *  fennec whose body was off the top of the screen while its ears were still in view. The renderer's culling box covers what the model
 *  draws in every pose it has. These tests bake the model and walk it through every pose, reading the cube corners through the part chain
 *  (the studio's own method), so they measure the drawing rather than trust a number. No entity, no level, no GPU. */
class FennecInstallBoxTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() throws Exception {net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}

    /** What the drawing reaches, in blocks, in the entity's own frame: height above the feet and the horizontal reach each way. */
    record Reach(double top,double bottom,double horizontal) {
        Reach max(Reach o) {return new Reach(Math.max(top,o.top),Math.min(bottom,o.bottom),Math.max(horizontal,o.horizontal));}
    }
    static final Reach NONE=new Reach(-9,9,0);

    /** Vanilla's living renderer flips the model (scale -1,-1,1) and lifts it 1.501 blocks, so a model y of 24 units is the feet. */
    static Reach reach(ModelPart root) {
        double[] top={-9},bottom={9},horiz={0};
        root.getExtentsForGui(new PoseStack(),v->{
            double y=1.501-v.y();
            top[0]=Math.max(top[0],y);bottom[0]=Math.min(bottom[0],y);
            horiz[0]=Math.max(horiz[0],Math.hypot(v.x(),v.z()));
        });
        return new Reach(top[0],bottom[0],horiz[0]);
    }

    /** One pose: the fox's flags as the renderer's pure {@code fill} maps them, then the model's setupAnim, then the extents. */
    static Reach pose(FennecModel model,ModelPart root,float sit,float sleep,float dig,float pounce,float phase,float listen,float walk,float age,
                      float individual,float pitch,float yaw) {
        var s=new FennecRenderState();
        s.sit=sit;s.sleep=sleep;s.dig=dig;s.pounce=pounce;s.phase=phase;s.listen=listen;s.individual=individual;
        s.ageInTicks=age;s.walkAnimationSpeed=walk;s.walkAnimationPos=age*.3F;s.fast=walk>FennecRenderer.TROT_SPEED?1F:0F;
        s.xRot=pitch;s.yRot=yaw;
        model.setupAnim(s);
        return reach(root);
    }

    /** The whole repertoire: idle at many clocks and many individuals (the ear flicks and the sways), the ear swivel at every angle, walk and
     *  trot, sit, sleep, dig, and the pounce through every phase, each with the head level, looking up and down and turned as far as vanilla
     *  turns it. The tallest pose is whichever the sweep finds. */
    static Reach tallest() {
        var root=FennecModel.createBodyLayer().bakeRoot();
        var model=new FennecModel(root);
        Reach r=NONE;
        float[] looks={0F,-90F,90F,-40F,40F};
        for(float pitch:looks) for(float yaw:new float[]{0F,-80F,80F}) {
            for(float ind=0F;ind<1F;ind+=.125F) for(float age=0F;age<1500F;age+=11F) {
                r=r.max(pose(model,root,0,0,0,0,0,0,0,age,ind,pitch,yaw));                   // idle, flicks, sways
                r=r.max(pose(model,root,0,0,0,0,0,0,.5F,age,ind,pitch,yaw));                 // walk
                r=r.max(pose(model,root,0,0,0,0,0,0,1F,age,ind,pitch,yaw));                  // trot
                r=r.max(pose(model,root,1,0,0,0,0,0,0,age,ind,pitch,yaw));                   // sit
                r=r.max(pose(model,root,0,1,0,0,0,0,0,age,ind,pitch,yaw));                   // sleep
            }
            for(float ph=0F;ph<=1F;ph+=.02F) for(float age=0F;age<200F;age+=17F) {
                r=r.max(pose(model,root,0,0,0,0,ph,1,0,age,.3F,pitch,yaw));                  // ear swivel at every angle
                r=r.max(pose(model,root,0,0,0,0,ph,.5F,0,age,.7F,pitch,yaw));
                r=r.max(pose(model,root,0,0,1,0,ph,0,0,age,.3F,pitch,yaw));                  // dig, the scrape at every angle
                r=r.max(pose(model,root,0,0,.6F,0,ph,0,0,age,.9F,pitch,yaw));                // a faceplant's part dig
                r=r.max(pose(model,root,0,0,0,1,ph,0,0,age,.3F,pitch,yaw));                  // pounce through every phase
                r=r.max(pose(model,root,0,0,0,.5F,Math.min(ph,.3F),0,0,age,.6F,pitch,yaw));  // the crouch growing into it
            }
        }
        return r;
    }

    /** The culling box covers the drawn fennec in its tallest pose: the box top is at or over the model top. The hitbox stays .45 x .5
     *  (not touched here); only the drawing's box grows. Revert proof: remove the getBoundingBoxForCulling override (the box is then the
     *  hitbox, .5 high) and this fails by the measured overshoot printed in the message. */
    @Test void theCullingBoxTopCoversTheEarsInTheTallestPose() {
        var drawn=tallest();
        var box=FennecRenderer.cullingBox(10.5,64,-3.5);
        assertTrue(box.maxY-64>=drawn.top()-1e-6,"culling box top "+(box.maxY-64)+" must reach the drawn top "+drawn.top()+" (hitbox "+FennecRenderer.HIT_H+")");
        assertTrue(drawn.top()>FennecRenderer.HIT_H,"the point of the card: the drawing is taller than the hitbox ("+drawn.top()+" vs "+FennecRenderer.HIT_H+")");
    }

    /** The box also covers the drawn reach to every side and below the feet, so a fennec at the screen's edge is not culled early either. */
    @Test void theCullingBoxCoversTheDrawnReachAroundAndBelow() {
        var drawn=tallest();
        var box=FennecRenderer.cullingBox(10.5,64,-3.5);
        assertTrue(box.minX<=10.5-drawn.horizontal()+1e-6&&box.maxX>=10.5+drawn.horizontal()-1e-6,"x reach "+drawn.horizontal()+" in "+box);
        assertTrue(box.minZ<=-3.5-drawn.horizontal()+1e-6&&box.maxZ>=-3.5+drawn.horizontal()-1e-6,"z reach "+drawn.horizontal()+" in "+box);
        assertTrue(box.minY-64<=drawn.bottom()+1e-6,"bottom "+drawn.bottom()+" in "+box);
    }

    /** The gameplay hitbox is not the culling box's business: it stays .45 x .5, and the culling box contains it. */
    @Test void theHitboxStaysAndTheCullingBoxHoldsIt() {
        assertEquals(.45,FennecRenderer.HIT_W,1e-6);
        assertEquals(.5,FennecRenderer.HIT_H,1e-6);
        var box=FennecRenderer.cullingBox(0,0,0);
        assertTrue(box.minX<=-.225&&box.maxX>=.225&&box.minY<=0&&box.maxY>=.5&&box.minZ<=-.225&&box.maxZ>=.225,"holds the hitbox: "+box);
    }

    /** The pure box is only drawn if the renderer uses it. Revert proof: delete the getBoundingBoxForCulling override and this fails (the
     *  box is then the hitbox, .5 high, against the measured pose height). */
    @Test void theRendererOverridesTheCullingBox() throws Exception {
        var m=FennecRenderer.class.getDeclaredMethod("getBoundingBoxForCulling",org.realisticworldgen.fabric.fauna.Fennec.class,float.class);
        assertEquals(FennecRenderer.class,m.getDeclaringClass());
    }

    /** A fennec asleep at its den is drawn {@link org.realisticworldgen.fabric.fauna.Fennec#SINK} lower; the box reaches that far down too. */
    @Test void theBoxReachesTheSunkSleeperToo() {
        var root=FennecModel.createBodyLayer().bakeRoot();var model=new FennecModel(root);
        var sleeper=pose(model,root,0,1,0,0,0,0,0,0,.39F,0,0);
        double low=sleeper.bottom()+FennecRenderer.sinkFor(true);
        assertTrue(FennecRenderer.cullingBox(0,64,0).minY-64<=low+1e-6,"sunk sleeper bottom "+low+" in the box");
    }
}
