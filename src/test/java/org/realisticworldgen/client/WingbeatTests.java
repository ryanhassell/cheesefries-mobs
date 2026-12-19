package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdMotion;

import static org.junit.jupiter.api.Assertions.*;

class WingbeatTests {
    @FunctionalInterface interface Frame {void pose(float t);}

    // Measure the actual wing in the shoulder frame. Body bob and banking cannot pass this test.
    private static float height(ModelPart wing) {
        float[] samples=new float[2];
        var v=new Vector3f();
        wing.visit(new PoseStack(),(pose,path,index,box)->{
            for(var face:box.polygons)for(var vertex:face.vertices()) {
                pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                samples[0]+=16*v.y-wing.y;
                samples[1]++;
            }
        });
        return samples[0]/samples[1];
    }

    private static void check(ModelPart parent,Frame frame) {
        var body=parent.getChild("body");
        var left=body.getChild("wing_left");
        var right=body.getChild("wing_right");
        float min=100,max=-100;
        int up=0,down=0;
        for(int i=0;i<160;i++) {
            frame.pose(i*.25F);
            float a=height(left),b=height(right);
            assertTrue(Float.isFinite(a)&&Float.isFinite(b));
            min=Math.min(min,Math.max(a,b));
            max=Math.max(max,Math.min(a,b));
            if(Math.max(a,b)<-.08F)up++;
            if(Math.min(a,b)>.08F)down++;
        }
        assertTrue(up>=4&&down>=4&&max-min>.75F,"shared range "+min+" to "+max+", raised "+up+", lowered "+down);
    }

    @Test void straightApproachesOnlyBrakeAtTheEnd() {
        var motion=new BirdMotion();
        for(int i=30;i>4;i--)
            motion.tick(true,false,BirdMotion.visualPhase(BirdFlight.Phase.DESCEND,i*i));
        assertEquals(0,motion.land);
        for(int i=0;i<12;i++)
            motion.tick(true,false,BirdMotion.visualPhase(BirdFlight.Phase.DESCEND,9));
        assertEquals(1,motion.land);
        for(var phase:BirdFlight.Phase.values())
            if(phase!=BirdFlight.Phase.DESCEND)assertEquals(phase,BirdMotion.visualPhase(phase,900));
    }

    @Test void phaseWrapsWithoutFreezing() {
        assertEquals(.96F,BirdAnimations.phase(.92F,.08F,.25F),.00001F);
        assertEquals(.04F,BirdAnimations.phase(.92F,.08F,.75F),.00001F);
        for(float p:new float[]{.62F,.72F,.8F}) {
            var end=BirdAnimations.flapGlide(.9999F,p,3,1,.4F,0,0);
            var start=BirdAnimations.flapGlide(0,p,3,1,.4F,0,0);
            assertEquals(end.elevation(),start.elevation(),.001F);
        }
    }

    @Test void burrowingOwl() {
        var root=BurrowingOwlModel.createBodyLayer().bakeRoot();
        var model=new BurrowingOwlModel(root);
        var s=new BurrowingOwlRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void canary() {
        var root=CanaryModel.createBodyLayer().bakeRoot();
        var model=new CanaryModel(root,false);
        var s=new CanaryRenderState();
        check(root.getChild("r"),t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void canyonWren() {
        var root=CanyonWrenModel.createBodyLayer().bakeRoot();
        var model=new CanyonWrenModel(root);
        var s=new CanyonWrenRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.25F)%1;model.setupAnim(s);});
    }

    @Test void condor() {
        var root=CondorModel.createBodyLayer().bakeRoot();
        var model=new CondorModel(root);
        var s=new CondorRenderState();
        check(root,t->{s.ageInTicks=t;s.pose=CondorRenderState.Pose.FLAP;s.aloft=true;s.ground=0;model.setupAnim(s);});
    }

    @Test void dipper() {
        var root=DipperModel.createBodyLayer().bakeRoot();
        var model=new DipperModel(root,false);
        var s=new DipperRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.25F)%1;model.setupAnim(s);});
    }

    @Test void duck() {
        var root=DuckModel.createBodyLayer().bakeRoot();
        var model=new DuckModel(root);
        var s=new DuckRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.16F)%1;model.setupAnim(s);});
    }

    @Test void flamingo() {
        var root=FlamingoModel.createBodyLayer().bakeRoot();
        var model=new FlamingoModel(root);
        var s=new FlamingoRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.09F)%1;model.setupAnim(s);});
    }

    @Test void heron() {
        var root=HeronModel.createBodyLayer().bakeRoot();
        var model=new HeronModel(root);
        var s=new HeronRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.042F)%1;model.setupAnim(s);});
    }

    @Test void hummingbird() {
        var root=HummingbirdModel.createBodyLayer().bakeRoot();
        var model=new HummingbirdModel(root);
        var s=new HummingbirdRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void kingfisher() {
        var root=KingfisherModel.createBodyLayer().bakeRoot();
        var model=new KingfisherModel(root);
        var s=new KingfisherRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void ptarmigan() {
        var root=PtarmiganModel.createBodyLayer().bakeRoot();
        var model=new PtarmiganModel(root);
        var s=new PtarmiganRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void robin() {
        var root=RobinModel.createBodyLayer().bakeRoot();
        var model=new RobinModel(root);
        var s=new RobinRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;model.setupAnim(s);});
    }

    @Test void woodpecker() {
        var root=WoodpeckerModel.createBodyLayer().bakeRoot();
        var model=new WoodpeckerModel(root);
        var s=new WoodpeckerRenderState();
        check(root,t->{s.ageInTicks=t;s.fly=1;s.beat=(t*.075F)%1;model.setupAnim(s);});
    }

    @Test void buntingFlock() {
        var root=BuntingFlockModel.createBodyLayer().bakeRoot();
        var model=new BuntingFlockModel(root);
        var s=new FlockRenderState();
        check(root.getChild("m0"),t->{s.ageInTicks=t;s.mode=BirdFlock.Mode.STREAM;s.count=1;s.speed=.2F;model.setupAnim(s);});
    }

    @Test void buntingFlockWheeling() {
        var root=BuntingFlockModel.createBodyLayer().bakeRoot();
        var model=new BuntingFlockModel(root);
        var s=new FlockRenderState();
        check(root.getChild("m0"),t->{s.ageInTicks=t;s.mode=BirdFlock.Mode.WHEEL;s.count=1;s.speed=.2F;model.setupAnim(s);});
    }

    @Test void swiftletFlock() {
        var root=SwiftletFlockModel.createBodyLayer().bakeRoot();
        var model=new SwiftletFlockModel(root);
        var s=new FlockRenderState();
        check(root.getChild("m0"),t->{s.ageInTicks=t;s.mode=BirdFlock.Mode.STREAM;s.count=1;s.speed=.2F;model.setupAnim(s);});
    }

    @Test void swiftletFlockWheeling() {
        var root=SwiftletFlockModel.createBodyLayer().bakeRoot();
        var model=new SwiftletFlockModel(root);
        var s=new FlockRenderState();
        check(root.getChild("m0"),t->{s.ageInTicks=t;s.mode=BirdFlock.Mode.WHEEL;s.count=1;s.speed=.2F;model.setupAnim(s);});
    }

    @Test void barnOwl() {checkOwl(false);}
    @Test void snowyOwl() {checkOwl(true);}

    @Test void evenAShortOwlFlightStartsWithAPowerStroke() {
        for(boolean snowy:new boolean[]{false,true}) {
            var root=(snowy?HuntingOwlModel.snowy():HuntingOwlModel.barn()).bakeRoot();
            var model=new HuntingOwlModel(root,snowy);
            var s=new HuntingOwlModel.State();
            for(int phase=0;phase<24;phase++) {
                s.individual=phase/24F;
                for(float launch:new float[]{.51F,.76F}) {
                    s.ageInTicks=launch*14;
                    s.launch=launch;
                    s.fly=BurrowingOwlRenderer.flyBlend(true,launch,0);
                    model.setupAnim(s);
                    for(String side:new String[]{"left","right"}) {
                        float h=height(root.getChild("body").getChild("wing_"+side));
                        assertTrue(launch<.6F?h<-.6F:h>.6F,"launch "+launch+" wing height "+h);
                    }
                }
            }
        }
    }

    private static void checkOwl(boolean snowy) {
        var root=(snowy?HuntingOwlModel.snowy():HuntingOwlModel.barn()).bakeRoot();
        var model=new HuntingOwlModel(root,snowy);
        var s=new HuntingOwlModel.State();
        s.fly=1;
        check(root,t->{s.ageInTicks=t;model.setupAnim(s);});
    }
}
