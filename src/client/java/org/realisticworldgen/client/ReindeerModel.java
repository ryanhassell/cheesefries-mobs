package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.ArrayList;
import java.util.Map;

/** The studio poses set the carriage of the body, head, ears and tail. Each rigid leg follows
 *  a distance-driven hoof path, including when the shoulders tip into a loaded harness. */
public final class ReindeerModel extends EntityModel<ReindeerRenderState> {
    private static final StudioRig.Rig ADULT=StudioRig.read("reindeer"), CALF=StudioRig.read("reindeer_calf");
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,11),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,16),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,22);
    public static final float STRIDE=16/Gait.UNITS_PER_POS;

    private final ModelPart body,neck,head,tail,rightEar,leftEar;
    private final Leg[] legs=new Leg[4];
    private final Target[] feed,alert,trot,pull;
    private final Matrix3f bodyAxes=new Matrix3f(),hoofAxes=new Matrix3f();
    private final Vector3f pivot=new Vector3f();
    private final boolean calf;

    public static LayerDefinition createBodyLayer() {return StudioRig.bake(ADULT);}
    public static LayerDefinition createCalfLayer() {return StudioRig.bake(CALF);}

    public ReindeerModel(ModelPart root) {this(root,false);}
    public ReindeerModel(ModelPart root,boolean calf) {
        super(root);
        this.calf=calf;
        body=root.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        tail=body.getChild("tail");
        rightEar=head.getChild("ear_right");
        leftEar=head.getChild("ear_left");
        var rig=calf?CALF:ADULT;
        for(var part:rig.parts()) {
            if(!part.name().startsWith("leg")) continue;
            var box=part.boxes()[0];
            int index=Integer.parseInt(part.name().substring(3));
            legs[index]=new Leg(body.getChild(part.name()),part.pivot()[1]-box.from()[1],
                    box.size()[0]*.5F,box.size()[2]*.5F,new Gait.Foot());
        }
        feed=targets(root,rig,calf?"feeding":"feed");
        alert=targets(root,rig,"alert");
        trot=targets(root,rig,"trot");
        pull=targets(root,rig,"pull");
    }

    private record Leg(ModelPart part,float length,float halfWidth,float halfDepth,Gait.Foot foot) {}
    private record Target(ModelPart part,float pitch,float yaw,float roll) {}

    private static Target[] targets(ModelPart root,StudioRig.Rig rig,String name) {
        var find=root.createPartLookup();
        var targets=new ArrayList<Target>();
        for(var entry:rig.poses().getOrDefault(name,Map.of()).entrySet()) {
            if(entry.getKey().startsWith("leg")) continue;
            var r=entry.getValue().rotation();
            if(r!=null) targets.add(new Target(find.apply(entry.getKey()),-r[0]*Mth.DEG_TO_RAD,
                    -r[1]*Mth.DEG_TO_RAD,r[2]*Mth.DEG_TO_RAD));
        }
        return targets.toArray(Target[]::new);
    }

    private static void blend(Target[] targets,float weight) {
        for(var target:targets) {
            var p=target.part;
            p.xRot=Mth.lerp(weight,p.xRot,target.pitch);
            p.yRot=Mth.lerp(weight,p.yRot,target.yaw);
            p.zRot=Mth.lerp(weight,p.zRot,target.roll);
        }
    }

    static float trot(float speed) {return MobAnimations.ease((speed-.34F)/.34F);}
    static float ground(float trot,float run) {
        return Mth.lerp(run,Mth.lerp(trot,WALK.ground(),TROT.ground()),GALLOP.ground());
    }
    static float reach(float trot,float run) {
        return Mth.lerp(run,Mth.lerp(trot,WALK.reach(),TROT.reach()),GALLOP.reach());
    }
    static float footPhase(int i,float phase,float pace,float run) {
        // The first forefoot crosses the 1/0 seam when walk becomes trot.
        float diagonal=TROT.pattern().foot(i)+(i==0?1:0);
        float offset=Mth.lerp(run,Mth.lerp(pace,WALK.pattern().foot(i),diagonal),GALLOP.pattern().foot(i));
        float p=phase+offset;
        return p-Mth.floor(p);
    }

    @Override public void setupAnim(ReindeerRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float dig=Math.clamp(s.dig,0,1),run=Math.clamp(s.run,0,1),watch=Math.clamp(s.alert,0,1)*(1-run);
        float lick=calf?0:Math.clamp(s.lick,0,1)*(1-run)*(1-watch)*(1-s.pull)*(1-dig);
        float lowered=Math.max(dig,lick);
        float speed=Math.clamp(s.walkAnimationSpeed,0,1);
        float drive=Gait.settle(speed)*(1-lowered);
        float pace=s.stridePhase<0?trot(speed):s.trot;
        float stride=ground(pace,run);
        float phase=s.stridePhase;
        if(phase<0) phase=BabyWalk.pos(s.walkAnimationPos,calf)*Gait.UNITS_PER_POS/(stride*(calf?ReindeerRenderer.CALF:1));
        float beat=phase*Mth.TWO_PI;
        float effort=calf?0:s.pull*(1-dig);
        float breath=MobAnimations.breathe(t,.058F,own)*(1-watch*.6F)*(1-lowered);
        float idle=(1-speed)*(1-watch)*(1-lowered)*(1-effort);

        blend(trot,drive*Mth.lerp(run,.28F+.72F*pace,1));
        blend(pull,effort);
        blend(alert,watch);
        // The salt surface is one eighth above ground. Leave the scraping hoof at rest.
        blend(feed,Math.max(dig,lick*(.770F+.012F*Mth.sin(t*.4F+own))));
        if(!calf) {
            head.getChild("antler_right").visible=s.antlered;
            head.getChild("antler_left").visible=s.antlered;
        }

        // Keep the look controller's target, including a handler offering salt. Split the turn
        // across the poll and neck and let the muzzle sweep independently while feeding.
        float look=(1-lowered)*(1-.65F*effort);
        float yaw=look*Math.clamp(s.yRot,-28,28)*Mth.DEG_TO_RAD;
        float pitch=look*Math.clamp(s.xRot,-20,20)*Mth.DEG_TO_RAD;
        neck.yRot+=.46F*yaw+.065F*idle*Mth.sin(t*.021F+own);
        head.yRot+=.54F*yaw+.09F*idle*Mth.sin(t*.017F+own*1.7F)+dig*.085F*Mth.sin(t*.21F)+lick*.04F*Mth.sin(t*.21F+own);
        neck.xRot+=.34F*pitch+.025F*breath*(1-watch);
        head.xRot+=.66F*pitch-.012F*breath*(1-watch);
        rightEar.yRot+=idle*.21F*Mth.sin(t*.094F+own);
        leftEar.yRot-=idle*.18F*Mth.sin(t*.119F+own*1.3F);
        tail.xRot+=idle*.055F*Mth.sin(t*.13F+own)+drive*.07F*Mth.sin(beat-.85F);
        tail.zRot+=idle*.09F*Mth.sin(t*.072F+own)+drive*.06F*Mth.sin(beat-.42F);

        float reach=reach(pace,run);
        float duty=reach/stride;
        float lift=Mth.lerp(run,Mth.lerp(pace,1.35F,1.85F),2.4F);
        float load=0,side=0,end=0;
        for(int i=0;i<4;i++) {
            float p=footPhase(i,phase,pace,run);
            var foot=legs[i].foot;
            Gait.path(foot,p,duty,reach*drive,0,lift*drive);
            foot.back+=drive*s.stanceShift[i];
            if(p<duty) {
                float weight=Mth.sin(Mth.PI*p/duty);
                weight*=weight;
                load+=weight;
                side+=(i%2==0?-1:1)*weight;
                end+=(i<2?1:-1)*weight;
            } else {
                // Match ground speed at lift-off and touch-down. The airborne hoof then
                // swings through under the body and eases back to zero vertical speed.
                float u=(p-duty)/(1-duty);
                foot.back+=drive*stride*(1-duty)*u*(1-u)*(1-2*u);
                float arc=Mth.sin(u*Mth.PI);
                foot.clearance*=arc*(1.5F-.5F*arc*arc);
            }
        }
        // The powder cue fires at pi on the positive-X forefoot (leg1 after the studio flip).
        float paw=t*.42F;
        float scrape=.5F+.5F*Mth.sin(paw);
        legs[1].foot.back-=dig*(calf?1.55F:2.15F)*scrape;
        float pickup=Math.max(0,Mth.cos(paw));
        legs[1].foot.clearance+=dig*1.15F*pickup*pickup;
        // Reach past the pawing hoof and leave room for the low muzzle corner on a sweep.
        neck.z-=dig*(calf?.55F:.95F)*scrape;
        body.y-=dig*.13F;

        // Transfer weight smoothly between feet. The head absorbs most of the step pitch.
        float rock=drive*.036F*end;
        body.y+=.13F*breath+drive*(load-2*duty)*(.18F+.06F*pace);
        body.xRot+=rock+.009F*breath;
        body.zRot+=drive*.028F*side+.009F*idle*Mth.sin(t*.026F+own);
        neck.xRot+=Gait.level(rock,.7F)+drive*(.034F+.025F*run)*Mth.sin(beat-.8F);
        head.xRot-=drive*.022F*Mth.sin(beat-1.18F);

        bodyAxes.rotationZYX(body.zRot,body.yRot,body.xRot);
        for(var leg:legs) plant(leg);
    }

    /** The leg and hoof are a single box. Set the sole centre's horizontal position and put
     *  its lowest corner on the ground. The small compensating slide stays inside the barrel. */
    private void plant(Leg leg) {
        var part=leg.part;
        float carried=part.y*bodyAxes.m12()+part.z*(bodyAxes.m22()-1);
        part.xRot=(float)Math.asin((leg.foot.back-carried)/leg.length)-body.xRot;
        part.zRot=-body.zRot;
        hoofAxes.set(bodyAxes).rotateZYX(part.zRot,0,part.xRot);
        float edge=leg.halfWidth*Math.abs(hoofAxes.m01())+leg.halfDepth*Math.abs(hoofAxes.m21());
        pivot.set(part.x,Gait.GROUND-body.y-leg.foot.clearance-edge,part.z+leg.foot.back);
        pivot.sub(leg.length*hoofAxes.m10(),leg.length*hoofAxes.m11(),leg.length*hoofAxes.m12());
        bodyAxes.transformTranspose(pivot);
        part.setPos(pivot.x,pivot.y,pivot.z);
    }
}
