package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.Hover;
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

    @Test void burrowingOwlHoverKeepsTheWingClocksIndependentOfAge() {
        var root=BurrowingOwlModel.createBodyLayer().bakeRoot();
        var model=new BurrowingOwlModel(root);
        var wing=root.getChild("body").getChild("wing_right");
        var s=new BurrowingOwlRenderState();
        s.individual=.125F;
        s.fly=1;
        float level=0;
        for(int tick=0;tick<Hover.EASE_TICKS;tick++) {
            float next=Hover.ease(level,true);
            for(int frame=0;frame<6;frame++) {
                float partial=frame/6F;
                s.hover=level+(next-level)*partial;
                s.ageInTicks=200+tick+partial;
                model.setupAnim(s);
                float before=height(wing);
                // 50 ticks is exactly 18 travel beats and 39 hover beats.
                s.ageInTicks+=50;
                model.setupAnim(s);
                assertEquals(before,height(wing),.002F,"frame "+frame+" of tick "+tick);
            }
            level=next;
        }
    }

    @Test void burrowingOwlLeavesTheLaunchOnItsOwnFlightStroke() {
        var root=BurrowingOwlModel.createBodyLayer().bakeRoot();
        var model=new BurrowingOwlModel(root);
        var body=root.getChild("body");
        var left=body.getChild("wing_left");
        var right=body.getChild("wing_right");
        var s=new BurrowingOwlRenderState();
        var motion=new BirdMotion();
        motion.tick(false,true,BirdFlight.Phase.GROUNDED);
        for(int i=0;i<=BirdMotion.LAUNCH_TICKS;i++)motion.tick(true,false,BirdFlight.Phase.CRUISE);
        float last=motion.launch(.999F);
        motion.tick(true,false,BirdFlight.Phase.CRUISE);
        assertTrue(last<1 && last>.99F);
        assertEquals(1F,motion.launch(0));
        for(int tick:new int[]{100,107,123}) {
            s.launch=last;
            s.fly=BurrowingOwlRenderer.flyBlend(true,s.launch,0);
            s.wingClock(tick-1,.999F);
            s.ageInTicks=tick-.001F;
            model.setupAnim(s);
            float y=body.y,l=height(left),r=height(right);
            s.launch=motion.launch(0);
            s.fly=BurrowingOwlRenderer.flyBlend(true,s.launch,0);
            s.wingClock(tick,0);
            s.ageInTicks=tick;
            model.setupAnim(s);
            assertEquals(l,height(left),.025F,"left wing at "+tick);
            assertEquals(r,height(right),.025F,"right wing at "+tick);
            assertEquals(y,body.y,.001F,"spring lift at "+tick);
        }
    }

    @Test void oldBurrowingOwlKeepsSubtickWingMotion() {
        var root=BurrowingOwlModel.createBodyLayer().bakeRoot();
        var model=new BurrowingOwlModel(root);
        var wing=root.getChild("body").getChild("wing_right");
        var s=new BurrowingOwlRenderState();
        s.individual=.125F;
        s.fly=1;
        // Cross the common clock wrap in travel, transition and hover.
        for(float hover:new float[]{0,.5F,1}) {
            s.hover=hover;
            for(int i=0;i<24;i++) {
                int tick=48+i/6;
                float partial=(i%6)/6F;
                s.ageInTicks=tick+partial;
                s.wingClock(tick,partial);
                model.setupAnim(s);
                float reference=height(wing);
                int old=16_777_250+tick;
                s.ageInTicks=old+partial;
                s.wingClock(old,partial);
                model.setupAnim(s);
                assertEquals(reference,height(wing),.001F,"frame "+i+" at hover "+hover);
            }
        }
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

    // The solid trunk spans x +/-2.5, y -3..2, z -4..5 in body space.
    // Check the arm itself, not the wrist or the tips crossing over the rump.
    private static void checkFlamingoShoulders(ModelPart root,FlamingoRenderState s) {
        for(String side:new String[]{"right","left"}) {
            var wing=root.getChild("body").getChild("wing_"+side);
            if(s.fly==0&&s.run==0) {
                assertEquals(3.05F,Math.abs(wing.x),.0001F,"original folded offset");
                continue;
            }
            var point=new Vector3f();
            boolean[] inside={false};
            wing.visit(new PoseStack(),(pose,path,index,box)->{
                if(!path.equals("/arm_"+side))return;
                for(var face:box.polygons)for(var vertex:face.vertices()) {
                    pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point).mul(16);
                    if(Math.abs(point.x)<2.499F&&point.y>-3&&point.y<2&&point.z>-4&&point.z<5)inside[0]=true;
                }
            });
            assertTrue(inside[0],side+" arm detached at age "+s.ageInTicks+" beat "+s.beat);
        }
    }

    @Test void flamingoWingsMeetTheTrunkAcrossTheGlideAndReturnToRest() {
        var root=FlamingoModel.createBodyLayer().bakeRoot();
        var model=new FlamingoModel(root);
        var s=new FlamingoRenderState();
        for(int i=0;i<96;i++) {
            s.ageInTicks=80+i*.125F; // Includes the tick 88 glide at beat .92.
            FlamingoRenderer.fill(s,true,0,0,0,0,0,false,false,false,false,s.ageInTicks,.25F);
            model.setupAnim(s);
            checkFlamingoShoulders(root,s);
        }
        // A direct nest flight opens from folded wings without a running stroke.
        for(int i=0;i<=32;i++) {
            s.ageInTicks=92+i*.125F;
            FlamingoRenderer.fill(s,true,.25F+i/80F,0,0,0,0,false,false,false,false,s.ageInTicks,.25F);
            model.setupAnim(s);
            checkFlamingoShoulders(root,s);
        }
        for(boolean chick:new boolean[]{false,true}) {
            FlamingoRenderer.fill(s,false,0,0,0,0,0,false,false,false,chick,s.ageInTicks,.25F);
            model.setupAnim(s);
            checkFlamingoShoulders(root,s);
        }
    }

    @Test void flamingoKeepsItsRunningStrokeUntilTheFlyingStrokeTakesOver() {
        var root=FlamingoModel.createBodyLayer().bakeRoot();
        var model=new FlamingoModel(root);
        var s=new FlamingoRenderState();
        var motion=new BirdMotion();
        motion.tick(false,true,BirdFlight.Phase.GROUNDED);
        var body=root.getChild("body");
        var left=body.getChild("wing_left");
        var right=body.getChild("wing_right");
        s.ageInTicks=80;
        FlamingoRenderer.fill(s,false,0,0,0,0,0,false,false,true,false,80,.25F);
        model.setupAnim(s);
        checkFlamingoShoulders(root,s);
        float start=height(left),min=100,max=-100;
        for(int tick=0;tick<4;tick++) {
            motion.tick(true,false,BirdFlight.Phase.CLIMB);
            for(int i=0;i<8;i++) {
                float partial=i/8F;
                s.ageInTicks=80+tick+partial;
                FlamingoRenderer.fill(s,true,motion.launch(partial),0,0,0,0,false,false,true,false,s.ageInTicks,.25F);
                model.setupAnim(s);
                checkFlamingoShoulders(root,s);
                float a=height(left),b=height(right);
                assertEquals(a,b,.001F);
                if(tick==0&&i==0)assertEquals(start,a,.001F,"stroke at liftoff");
                else {min=Math.min(min,a);max=Math.max(max,a);}
            }
        }
        assertTrue(max-min>1,"both wings must beat before the legs trail");
        FlamingoRenderer.fill(s,true,0,0,0,0,0,false,false,false,false,86,.25F);
        assertEquals(1F,s.fly,"a bird first seen in the air is already flying");
        assertEquals(0F,s.run);
    }

    @Test void flamingoDoesNotResetItsBeatOnTouchdown() {
        var root=FlamingoModel.createBodyLayer().bakeRoot();
        var model=new FlamingoModel(root);
        var wing=root.getChild("body").getChild("wing_left");
        var motion=new BirdMotion();
        var s=new FlamingoRenderState();
        for(int i=0;i<14;i++)motion.tick(true,false,BirdFlight.Phase.DESCEND);
        s.ageInTicks=112;
        FlamingoRenderer.fill(s,true,0,motion.land(1),0,0,0,false,false,false,false,112,.25F);
        model.setupAnim(s);
        checkFlamingoShoulders(root,s);
        float last=height(wing);
        for(int i=0;i<=12;i++) {
            motion.tick(false,true,BirdFlight.Phase.GROUNDED);
            s.ageInTicks=112+i;
            FlamingoRenderer.fill(s,false,0,motion.land(0),0,0,0,false,false,false,false,s.ageInTicks,.25F);
            model.setupAnim(s);
            checkFlamingoShoulders(root,s);
            if(i==0)assertEquals(last,height(wing),.001F,"same instant either side of touchdown");
            if(i<12)assertEquals(s.ageInTicks*.09F%1,s.beat,.0001F);
        }
        assertEquals(0F,s.fly);
        assertEquals(0F,s.beat);
    }

    @Test void heronChickRestsOnItsShortLegs() {
        var root=HeronModel.createBodyLayer().bakeRoot();
        var model=new HeronModel(root);
        var s=new HeronRenderState();
        s.isBaby=true;
        s.chick=1;
        var pos=new Vector3f();
        for(int i=0;i<80;i++) {
            s.ageInTicks=200+i;
            s.roost=i%2;
            s.fly=.15F*s.roost;
            model.setupAnim(s);
            float[] lowest={0};
            root.visit(new PoseStack(),(pose,path,index,box)->{
                if(!path.contains("/foot_"))return;
                for(var face:box.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),pos);
                    lowest[0]=Math.max(lowest[0],16*pos.y);
                }
            });
            assertEquals(24F,lowest[0],.25F,"foot at roost="+s.roost);
        }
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
