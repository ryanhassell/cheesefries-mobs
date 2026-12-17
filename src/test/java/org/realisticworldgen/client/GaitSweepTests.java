package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.WalkAnimationState;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** Trace the actual rendered limb. A matching pose name alone cannot detect
 * a frozen limb, a doubled cycle or vanilla's baby position multiplier. */
class GaitSweepTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final MobBehaviour.Doing IDLE=MobBehaviour.Doing.IDLE;

    // A steady straight path on ordinary ground, default drag modifiers.
    // Server work uses the horizontal velocity left after friction. Client
    // walk animation uses distance travelled before that damping.
    private static final double DRAG=.6F*.91F;

    private record Rig(LivingEntityRenderState state, DoubleFunction<String> pose,
                       Runnable draw, DoubleSupplier limb) {}

    private static ModelPart part(ModelPart root,String name) {
        return root.getAllParts().stream().filter(p->p.hasChild(name)).findFirst().orElseThrow().getChild(name);
    }

    private static Rig rig(String animal,boolean young) {
        return switch(animal) {
            case "Bison" -> {
                var root=(young?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot();
                var model=new BisonModel(root,young);
                var s=new BisonRenderState();
                var leg=part(root,young?"leg_fl":"foreleg_l");
                yield new Rig(s,v->(s.work=Bison.workFor(false,false,false,IDLE,v)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Moose" -> {
                var root=(young?MooseModel.createCalfLayer():MooseModel.createBodyLayer()).bakeRoot();
                var model=new MooseModel(root);
                var s=new MooseRenderState();
                var leg=part(root,"leg0");
                yield new Rig(s,v->(s.pose=MooseRenderState.poseOf(Moose.Work.IDLE,s.walkAnimationSpeed)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "GreySeal" -> {
                var root=(young?GreySealModel.createPupLayer():GreySealModel.createBodyLayer()).bakeRoot();
                var model=new GreySealModel(root);
                var s=new GreySealRenderState();
                var leg=part(root,"ff_l");
                yield new Rig(s,v->(s.pose=GreySealRenderState.poseOf(GreySeal.Work.IDLE,s.walkAnimationSpeed>GreySealRenderer.MOVING_AT,false)).name(),
                        ()->model.setupAnim(s),()->leg.zRot);
            }
            case "SnowLeopard" -> {
                var root=(young?SnowLeopardModel.createCubLayer():SnowLeopardModel.createBodyLayer()).bakeRoot();
                var model=new SnowLeopardModel(root,young);
                var s=new SnowLeopardRenderState();
                var leg=part(root,"fore_l");
                yield new Rig(s,v->(s.pose=SnowLeopardRenderState.poseOf(SnowLeopard.Work.IDLE,s.walkAnimationSpeed)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Saiga" -> {
                var root=(young?SaigaModel.createLambLayer():SaigaModel.createBodyLayer()).bakeRoot();
                var model=new SaigaModel(root);
                var s=new SaigaRenderState();
                var leg=part(root,"leg_fl");
                yield new Rig(s,v->(s.pose=SaigaRenderState.Pose.valueOf(Saiga.workFor(false,false,IDLE,v).name())).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Elephant" -> {
                var root=(young?ElephantModel.createCalfLayer():ElephantModel.createBodyLayer()).bakeRoot();
                var model=new ElephantModel(root);
                var s=new ElephantRenderState();
                var leg=part(root,young?"leg_fl":"fore_l");
                yield new Rig(s,v->(s.pose=ElephantRenderState.Pose.values()[Elephant.workFor(false,false,false,false,IDLE,v).ordinal()]).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Hippo" -> {
                var root=(young?HippoModel.createCalfLayer():HippoModel.createBodyLayer()).bakeRoot();
                var model=new HippoModel(root);
                var s=new HippoRenderState();
                var leg=part(root,"leg_fl");
                yield new Rig(s,v->(s.pose=HippoRenderState.poseOf(Hippo.Work.IDLE,s.walkAnimationSpeed)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Crocodile" -> {
                var root=(young?CrocodileModel.createHatchlingLayer():CrocodileModel.createBodyLayer()).bakeRoot();
                var model=new CrocodileModel(root);
                var s=new CrocodileRenderState();
                var leg=part(root,"fl");
                yield new Rig(s,v->(s.pose=CrocodileRenderState.poseOf(Crocodile.Work.IDLE,s.walkAnimationSpeed)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "Condor" -> {
                var root=CondorModel.createBodyLayer().bakeRoot();
                var model=new CondorModel(root);
                var s=new CondorRenderState();
                s.ground=1;
                var leg=part(root,"thigh_right");
                yield new Rig(s,v->(s.pose=CondorRenderer.pose(Condor.Work.IDLE,BirdFlight.Phase.GROUNDED,0,0,false,PerchBird.Act.NONE,s.walkAnimationSpeed,0)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            case "MarineIguana" -> {
                var root=(young?MarineIguanaModel.createHatchlingLayer():MarineIguanaModel.createBodyLayer()).bakeRoot();
                var model=new MarineIguanaModel(root);
                var s=new MarineIguanaRenderState();
                var leg=part(root,"leg_fl");
                yield new Rig(s,v->(s.pose=MarineIguanaRenderState.poseOf(MarineIguana.Work.IDLE,s.walkAnimationSpeed)).name(),
                        ()->model.setupAnim(s),()->leg.xRot);
            }
            default -> throw new IllegalArgumentException(animal);
        };
    }

    private record Trial(String pose,double period,double span) {}

    private static Trial measure(Rig rig,double distance,boolean young) {
        var state=rig.state;
        state.isBaby=young;
        var walk=new WalkAnimationState();
        double[] values=new double[960];
        double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
        String pose=null;
        for(int tick=-60;tick<values.length;tick++) {
            walk.update(Math.min((float)distance*4,1F),.4F,young?3F:1F);
            if(tick<0)continue;
            state.ageInTicks=tick+60;
            state.walkAnimationSpeed=walk.speed();
            state.walkAnimationPos=walk.position();
            String current=rig.pose.apply(distance*DRAG);
            if(pose==null)pose=current;
            assertEquals(pose,current);
            rig.draw.run();
            double value=rig.limb.getAsDouble();
            assertTrue(Double.isFinite(value));
            values[tick]=value;
            low=Math.min(low,value);
            high=Math.max(high,value);
        }
        if(pose.equals("IDLE"))return new Trial(pose,0,high-low);
        double mid=(low+high)*.5;
        var crossings=new ArrayList<Double>();
        for(int i=1;i<values.length;i++) {
            double a=values[i-1],b=values[i];
            if(a<=mid&&mid<b)crossings.add(i-1+(mid-a)/(b-a));
        }
        assertTrue(high-low>.001&&crossings.size()>=3,
                "No repeatable motion in "+pose+" at "+distance+" span="+(high-low));
        double period=(crossings.getLast()-crossings.getFirst())/(crossings.size()-1);
        return new Trial(pose,period,high-low);
    }

    // Reference lengths from the Big Fauna picks. The studio specifies ticks,
    // not ground speed. A target must be attainable while that gait is active.
    private record Pick(String animal,String pose,int adult,int young,List<String> bands) {}
    private static Pick walk(String animal,int adult,int young,String... faster) {
        var bands=new ArrayList<>(List.of("IDLE","WALK"));
        bands.addAll(List.of(faster));
        return new Pick(animal,"WALK",adult,young,bands);
    }
    private static final List<Pick> PICKS=List.of(
        walk("Bison",22,22,"TROT","GALLOP"),
        walk("Moose",20,14,"TROT","GALLOP"),
        new Pick("GreySeal","GALUMPH",36,36,List.of("IDLE","GALUMPH")),
        walk("SnowLeopard",26,26,"GALLOP"),
        walk("Saiga",22,22,"AMBLE","GALLOP"),
        walk("Elephant",34,14,"AMBLE"),
        walk("Hippo",24,14,"TROT"),
        new Pick("Crocodile","HIGH_WALK",24,24,List.of("IDLE","CRAWL","HIGH_WALK")),
        walk("Condor",24,0),
        walk("MarineIguana",30,30,"TROT")
    );

    @Test void everyWalkingLoopOccursInsideItsGaitBand() {
        var strides=new HashMap<String,Double>();
        for(var pick:PICKS)for(boolean young:new boolean[]{false,true}) {
            int target=young?pick.young:pick.adult;
            if(target==0)continue; // Condors have no chick rig.
            String id=pick.animal+(young?"-young":"-adult");
            var rig=rig(pick.animal,young);
            var bands=new ArrayList<String>();
            double best=Double.POSITIVE_INFINITY,closest=0;
            for(int i=0;i<=120;i++) {
                double distance=i/400.;
                var trial=measure(rig,distance,young);
                if(bands.isEmpty()||!bands.getLast().equals(trial.pose))bands.add(trial.pose);
                if(trial.period>0) {
                    double stride=trial.period*Math.min(4*distance,1);
                    String key=pick.animal+" "+trial.pose;
                    // Calves with shorter authored strides. Other young cancel
                    // the vanilla baby multiplier and match the adult cadence.
                    double scale=!young?1:switch(pick.animal) {
                        case "Moose" -> .5;
                        case "Elephant" -> 2.72/4.8;
                        default -> 1;
                    };
                    strides.putIfAbsent(key,stride);
                    assertEquals(strides.get(key)*scale,stride,.01,key+" at "+distance);
                }
                System.out.printf(Locale.ROOT,"GAIT,%s,%.4f,%s,%.5f,%.5f%n",id,distance,trial.pose,trial.period,trial.span);
                if(trial.pose.equals(pick.pose)&&Math.abs(trial.period-target)<Math.abs(best-target)) {
                    best=trial.period;
                    closest=distance;
                }
            }
            assertEquals(pick.bands,bands,id);
            assertEquals(target,best,1,id);
            // Refine once between grid points and replay the actual selector.
            double speed=closest*best/target;
            var replay=measure(rig,speed,young);
            assertEquals(pick.pose,replay.pose,id);
            assertEquals(target,replay.period,.1,id);
            System.out.printf(Locale.ROOT,"LOOP,%s,%s,%d,%.5f,%.8f%n",id,pick.pose,target,replay.period,speed);
        }
    }
}
