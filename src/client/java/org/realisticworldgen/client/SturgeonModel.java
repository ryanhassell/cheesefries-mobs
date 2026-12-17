package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.Sturgeon.State;

import java.util.HashMap;

public final class SturgeonModel extends EntityModel<SturgeonRenderState> {
    public static final int W=64,H=32;
    /** Walk position units per undulation (one full S): a cruising sturgeon moves two blocks for each. */
    public static final float STRIDE=8F;
    /** Model y of the bed under a foraging fish (the floor of the box: the picked look puts the belly line on 24). */
    public static final float BED_LINE=24F;
    /** Model y of the water surface over a rolling fish's back (the top of body_front at rest: 3 units above the belly line). */
    public static final float WATERLINE=21F;
    /** FORAGE: the body pitch, degrees nose-down (Must 9: 10 to 20). */
    public static final float FORAGE_PITCH=15F;
    /** The lag each link adds behind the one before, in cycles (three links put the tail joint .3 behind body_front). */
    public static final float LINK_LAG=.10F;

    private final ModelPart body,head,snout,barbels,rear,stalk,tail,dorsal,anal,pl,pr;

    public SturgeonModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body_front");
        head=body.getChild("head");
        snout=head.getChild("snout");
        barbels=snout.getChild("barbels");
        rear=body.getChild("body_rear");
        stalk=rear.getChild("tail_stalk");
        tail=stalk.getChild("tail");
        dorsal=rear.getChild("dorsal");
        anal=rear.getChild("anal_fin");
        pl=body.getChild("pectoral_l");
        pr=body.getChild("pectoral_r");
    }

    // ------------------------------------------------------------------------------------------------------ the picked geometry
    /** One box of the pick, in FISH units: x across, y above the belly line, z from the snout tip; the pivot is {x,y,z} in the same units. */
    private record P(String name,String parent,int u,int v,float x0,float x1,float y0,float y1,float z0,float z1,
                     float px,float py,float pz,float rx,float ry,float rz) {}
    private static final P[] ROWS={
        new P("body_front","",0,0, -2,2,0,3,6,13, 0,1.5F,9.5F, 0,0,0),
        new P("head","body_front",22,0, -2,2,0,3,3,6, 0,1.5F,6, 8,0,0),
        new P("snout","head",36,0, -1.5F,1.5F,1,2,0,4, 0,1.5F,4, -8,0,0),
        new P("barbels","snout",50,0, 0,0,-1,1,0,3, 0,1,1.5F, 0,0,0),
        new P("body_rear","body_front",0,10, -1.5F,1.5F,0,2,13,19, 0,1,13, 0,0,0),
        new P("tail_stalk","body_rear",18,10, -1,1,0,2,19,21, 0,1,19, 0,0,0),
        new P("tail","tail_stalk",26,10, 0,0,-1,5,20,25, 0,1,21, 0,0,0),
        new P("dorsal","body_rear",36,10, 0,0,2,4,16,19, 0,2,16, 0,0,0),
        new P("anal_fin","body_rear",42,10, 0,0,-2,0,16,18, 0,0,16, 0,0,0),
        new P("pectoral_l","body_front",46,10, 2,5,0,0,6,9, 2,0,7.5F, 0,0,15),
        new P("pectoral_r","body_front",52,10, -5,-2,0,0,6,9, -2,0,7.5F, 0,0,-15)};

    /** The pick's layer: the belly line on model y 24, the fish centred on z 12. The pectorals are zero-height boxes whose two faces are
     *  painted differently (countershading), so a .06 y grow gives them a .12 thickness and they stop z-fighting. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var at=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(P r:ROWS) {
            int w=Math.round(r.x1()-r.x0()),h=Math.round(r.y1()-r.y0()),d=Math.round(r.z1()-r.z0());
            var grow=r.name().startsWith("pectoral")?new CubeDeformation(0F,.06F,0F):CubeDeformation.NONE;
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v())
                    .addBox(r.x0()-r.px(),r.py()-r.y1(),r.z0()-r.pz(),w,h,d,grow);
            P par=at.get(r.parent());
            float ox=par==null?r.px():r.px()-par.px(),oy=par==null?24-r.py():par.py()-r.py(),oz=par==null?r.pz()-12:r.pz()-par.pz();
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,PartPose.offsetAndRotation(ox,oy,oz,
                    (float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
            at.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,W,H);
    }

    // ------------------------------------------------------------------------------------------------------ the pure curves
    private static final float DEG=(float)(Math.PI/180);
    /** The yaw amplitudes of the chain, degrees, at wave strength 1: body_front, head (against it), body_rear, tail_stalk, tail. */
    static final float[] YAW={3F,2F,8F,12F,18F};

    /** BREACH: the body pitch in degrees, nose UP positive, from the eased breach phase (DIVE .105 nose down, RISE .32, AIRBORNE .63 held at
     *  75, SPLASH 1.0 falling back nose-down). */
    public static float breachPitch(float b) {
        b=Mth.clamp(b,0F,1F);
        if(b<=.105F) return -22F*(b/.105F);
        if(b<=.316F) return Mth.lerp((b-.105F)/(.316F-.105F),-22F,40F);
        if(b<=.63F) return Mth.lerp((b-.316F)/(.63F-.316F),40F,75F);
        if(b<=.75F) return 75F;
        float u=(b-.75F)/.25F;
        return Mth.lerp(u*u*(3F-2F*u),75F,-15F);
    }
    /** BREACH: the roll of the side smack, degrees (0 until the splash, then onto its side). */
    public static float breachRoll(float b) {
        float u=Mth.clamp((b-.82F)/.18F,0F,1F);
        return 85F*u*u*(3F-2F*u);
    }
    /** FORAGE: how far the body is lifted (model units) so the snout's lowest point is .5 above the bed at the given nose-down pitch (degrees);
     *  the snout's front lower corner sits 9.47 ahead of the pivot and .78 under the belly line. */
    public static float forageLift(float pitchDeg) {
        float p=pitchDeg*DEG;
        return .5F-1.5F+.78F*Mth.cos(p)+9.47F*Mth.sin(p);
    }
    /** ROLL: how far the body must sink (units) so the highest corner of body_front (4 wide, 3 tall, pivot at mid height) stays on the waterline. */
    public static float rollDrop(float rollDeg) {
        float r=Math.abs(rollDeg)*DEG,c=Mth.cos(r),s=Mth.sin(r);
        float top=Math.max(1.5F*c+2F*s,Math.max(1.5F*c-2F*s,Math.max(-1.5F*c+2F*s,0F)));
        return top-1.5F;
    }

    // ------------------------------------------------------------------------------------------------------ the animation
    @Override public void setupAnim(SturgeonRenderState st) {
        super.setupAnim(st);
        root.getAllParts().forEach(ModelPart::resetPose);   // every angle below is ADDED to the rest value read here, so no pass can drift it
        State state=st.state;
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float dir=st.individual<.5F?1F:-1F;
        float r=Mth.clamp(st.settled,0,1);
        float speed=Math.min(1,st.walkAnimationSpeed);

        // ---- idle life: three channels with periods 18 (the gills), 25 (the whiskers) and 45 (the tail's drift) ticks, lcm 450 ----
        float breath=Mth.sin(t*Mth.TWO_PI/18F+own);
        float whisk=Mth.sin(t*Mth.TWO_PI/25F+own*1.3F);
        float drift=Mth.sin(t*Mth.TWO_PI/45F+own*.7F);

        // ---- the wave: its phase (the walk position for a fish that is going somewhere, the clock for one that beats in place), its strength ----
        float k,phase;
        switch(state) {
            case CRUISE -> {k=.85F*(.3F+.7F*speed);phase=st.walkAnimationPos/STRIDE*Mth.TWO_PI;}
            case FORAGE -> {k=.4F;phase=t*Mth.TWO_PI/50F+own;}
            case PUSH -> {k=1.2F;phase=t*Mth.TWO_PI/14F+own;}
            case HOLD -> {k=.55F;phase=t*Mth.TWO_PI/26F+own;}
            case ROLL -> {k=.5F;phase=t*Mth.TWO_PI/34F+own;}
            case BREACH -> {k=.7F;phase=t*Mth.TWO_PI/9F+own;}
            case FLEE -> {k=1.45F;phase=t*Mth.TWO_PI/8F+own;}
            case FLOP -> {k=0F;phase=t*Mth.TWO_PI/8F+own;}
            default -> {k=.12F;phase=t*Mth.TWO_PI/60F+own;}
        }
        k*=1F-r;
        float lag=LINK_LAG*Mth.TWO_PI;
        body.yRot+=k*YAW[0]*DEG*Mth.sin(phase);
        head.yRot+=-k*YAW[1]*DEG*Mth.sin(phase-lag*.5F);
        rear.yRot+=k*YAW[2]*DEG*Mth.sin(phase-lag);
        stalk.yRot+=k*YAW[3]*DEG*Mth.sin(phase-2*lag);
        tail.yRot+=k*YAW[4]*DEG*Mth.sin(phase-3*lag);
        // the rest pose is never symmetric: the tail off-centre one way or the other, and a settled fish curls it
        tail.yRot+=dir*(4F*DEG+12F*DEG*r)+.04F*drift*(.3F+r);
        stalk.yRot+=dir*8F*DEG*r;
        rear.yRot+=dir*5F*DEG*r;
        body.yRot+=dir*2F*DEG*r;

        // ---- the body: pitch, lift, roll ----
        float pitchDown=0F,roll=0F,lift=0F;
        switch(state) {
            case CRUISE -> pitchDown=1F*Mth.sin(phase*2F+.6F)*speed*DEG;
            case FORAGE -> {pitchDown=(FORAGE_PITCH+.3F*breath)*DEG;lift=forageLift(FORAGE_PITCH);}
            case HOLD -> pitchDown=4F*DEG;
            case REST -> pitchDown=2F*DEG*r;
            case ROLL -> {roll=st.roll*DEG;lift=-rollDrop(st.roll);}
            case BREACH -> {
                pitchDown=-breachPitch(st.breach)*DEG;
                roll=dir*breachRoll(st.breach)*DEG;
            }
            default -> {}
        }
        body.xRot+=pitchDown;
        body.zRot+=roll;
        body.y-=lift;
        if(state==State.BREACH) {
            // the links curve with the leap: each trails a little more level than the one before
            float p=breachPitch(st.breach),arc=Math.signum(p)*Mth.clamp(Math.abs(p)/75F,0F,1F);
            rear.xRot+=5F*DEG*arc;
            stalk.xRot+=6F*DEG*arc;
            tail.xRot+=6F*DEG*arc;
        }
        if(state==State.FLOP) {
            // out of the water, on its side: the whole fish bends like a bow and whips across, fastest at the tail
            body.yRot+=dir*(.10F+.18F*Mth.sin(phase));
            rear.yRot+=dir*(.35F+.45F*Mth.sin(phase-lag*.8F));
            stalk.yRot+=dir*(.35F+.55F*Mth.sin(phase-lag*1.6F));
            tail.yRot+=dir*(.25F+.60F*Mth.sin(phase-lag*2.4F));
        }

        // ---- the gills pump; the head takes the S out so the nose keeps its heading ----
        head.xScale=1+.025F*breath*(.4F+r);
        head.zScale=1+.012F*breath*(.4F+r);
        head.yRot+=-.5F*body.yRot;
        if(state==State.FORAGE) snout.xRot-=.04F;

        // ---- the fins: still while it cruises (a sturgeon's pectorals steer), braced when it holds, swept back when it pushes ----
        float asym=5F*DEG;                                   // one pectoral 5 degrees lower, which one by individual
        float spread=switch(state) {case HOLD->.14F;case FORAGE->.10F;case PUSH->-.06F;case FLEE->-.12F;default->0F;};
        float common=.04F+spread+.10F*r+.02F*breath*(.3F+r);
        float droopL=common+(dir>0?asym:0F)+.03F*speed*Mth.sin(phase+1F);
        float droopR=common+(dir>0?0F:asym)-.03F*speed*Mth.sin(phase+1F);
        pl.zRot+=droopL;
        pr.zRot-=droopR;
        float sweep=switch(state) {case PUSH->.45F;case FLEE->.55F;case HOLD->.05F;case FORAGE->0F;default->.12F;};
        pl.yRot-=sweep;
        pr.yRot+=sweep;
        dorsal.xRot+=-.03F-.05F*Mth.sin(phase*2F+.8F)*k;
        dorsal.zRot+=.03F*drift*(.3F+r);
        anal.zRot+=.04F*Mth.sin(phase-lag)*k;

        // ---- the whiskers: trail in the current, and feel along the bed in the forage ----
        float feel=state==State.FORAGE?.45F*Mth.sin(t*Mth.TWO_PI/20F+own*.5F):0F;
        barbels.xRot+=.12F+.12F*speed+.07F*whisk+feel;
    }
}
