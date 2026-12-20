package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.realisticworldgen.fabric.fauna.Ostrich;

import java.util.HashMap;

public final class OstrichModel extends EntityModel<OstrichRenderState> {
    public static final int ADULT_W=64,ADULT_H=64,YOUNG_W=32,YOUNG_H=32;

    /** name, parent, box (x0,x1,h0,h1,z0,z1 absolute), pivot (x,h,z absolute), net origin (u,v) or -1,-1 for the shelf pack. */
    public record P(String name,String parent,float x0,float x1,float h0,float h1,float z0,float z1,float px,float ph,float pz,int u,int v) {}
    private static P p(String n,String par,float x0,float x1,float h0,float h1,float z0,float z1,float px,float ph,float pz) {
        return new P(n,par,x0,x1,h0,h1,z0,z1,px,ph,pz,-1,-1);
    }
    private static P q(String n,String par,float x0,float x1,float h0,float h1,float z0,float z1,float px,float ph,float pz,int u,int v) {
        return new P(n,par,x0,x1,h0,h1,z0,z1,px,ph,pz,u,v);
    }

    /** The accepted look A, adult: OstrichCandidates A. */
    public static final P[] ADULT_ROWS = {
        q("body","",-4,4,14,21,-7,7, 0,16,0, 0,0),
        q("crop","body",-2.5F,2.5F,18,24,-8.5F,-3.5F, 0,20,-6, 44,0),
        q("neck_low","crop",-2,2,22,29,-8,-4, 0,23,-6, 22,51),
        q("neck_up","neck_low",-1.5F,1.5F,27,35,-7.5F,-4.5F, 0,28,-6, 52,21),
        q("head","neck_up",-2,2,33,37,-10,-4, 0,34,-6, 44,11),
        q("bill","head",-1.5F,1.5F,33.2F,35.2F,-13,-9, 0,34,-6, 46,52),
        q("wing_r","body",-4.8F,-3.8F,13,19,-4,8, -4,19,2, 0,21),
        q("wing_l","body",3.8F,4.8F,13,19,-4,8, 4,19,2, 26,21),
        q("tail","body",-3,3,17,23,5,10, 0,20,6, 0,39),
        q("thigh_r","body",-3.9F,-.9F,9,17,-2,2, -2.4F,16,0, 22,39),
        q("shank_r","thigh_r",-3.4F,-1.4F,0,11,-1,1, -2.4F,10,0, 50,39),
        q("foot_r","shank_r",-3.9F,-.9F,0,1,-3.9F,1.1F, -2.4F,.5F,0, 0,50),
        q("thigh_l","body",.9F,3.9F,9,17,-2,2, 2.4F,16,0, 36,39),
        q("shank_l","thigh_l",1.4F,3.4F,0,11,-1,1, 2.4F,10,0, 38,51),
        q("foot_l","shank_l",.9F,3.9F,0,1,-3.9F,1.1F, 2.4F,.5F,0, 0,56)};

    /** The accepted chick A: OstrichCandidates CHICK_A (shelf-packed nets). */
    public static final P[] YOUNG_ROWS = {
        p("body","",-2.5F,2.5F,3,6,-3,3, 0,4,0),
        p("neck","body",-1.5F,1.5F,4,9,-3.5F,-.5F, 0,5,-2),
        p("head","neck",-2.5F,2.5F,8,11,-4.5F,-.5F, 0,9,-2),
        p("bill","head",-1,1,8,9,-5.5F,-3.5F, 0,9,-2),
        p("leg_r","body",-2.4F,-.4F,.4F,4.4F,-1,1, -1.4F,3.5F,0),
        p("leg_l","body",.4F,2.4F,.4F,4.4F,-1,1, 1.4F,3.5F,0),
        p("wing_r","body",-3F,-2F,3.9F,5.9F,-1,2, -2.5F,5.9F,.5F),
        p("foot_r","leg_r",-2.5F,-.5F,0,1,-1.9F,1.1F, -1.4F,.5F,0),
        p("foot_l","leg_l",.5F,2.5F,0,1,-1.9F,1.1F, 1.4F,.5F,0),
        p("wing_l","body",2F,3F,3.9F,5.9F,-1,2, 2.5F,5.9F,.5F)};

    /** Lays every box's net (2d+2w by d+h) where its row says, else shelf-packs left to right, top to bottom in row order: the candidates' own layer, node for node. */
    public static LayerDefinition layer(P[] rows,int texW,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        defs.put("",mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0)));
        int cx=0,cy=0,shelf=0;
        for(P r:rows) {
            int w=Math.round(r.x1()-r.x0()),h=Math.round(r.h1()-r.h0()),d=Math.round(r.z1()-r.z0());
            int tw=2*(d+w),th=d+h;
            if(r.u()<0&&cx+tw>texW) {cx=0;cy+=shelf;shelf=0;}
            if(r.u()<0&&cy+th>texH) throw new IllegalStateException("ostrich skin sheet "+texW+"x"+texH+" too small at "+r.name());
            int u=cx,v=cy;
            if(r.u()>=0) {u=r.u();v=r.v();if(u+tw>texW||v+th>texH) throw new IllegalStateException("ostrich net off the sheet at "+r.name());}
            else {cx+=tw;shelf=Math.max(shelf,th);}
            P par=r.parent().isEmpty()?null:abs.get(r.parent());
            float ox=par==null?0:par.px(),oh=par==null?0:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create().texOffs(u,v).addBox(r.x0()-r.px(),-(r.h1()-r.ph()),r.z0()-r.pz(),w,h,d);
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offset(r.px()-ox,-(r.ph()-oh),r.pz()-oz)));
            abs.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,texW,texH);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,ADULT_W,ADULT_H);}
    public static LayerDefinition createChickLayer() {return layer(YOUNG_ROWS,YOUNG_W,YOUNG_H);}

    // ---------------------------------------------------------------- the rig

    private final boolean chick;
    private final ModelPart r,body,neck,crop,nl,nu,head,wr,wl,tail,tr,tl,sr,sl,fr,fl,lr,ll;
    private final float by,tz,lry,lly;

    public OstrichModel(ModelPart root,boolean chick) {
        super(root);
        this.chick=chick;
        r=root.getChild("r");body=r.getChild("body");
        wr=body.getChild("wing_r");wl=body.getChild("wing_l");
        by=body.y;
        if(chick) {
            neck=body.getChild("neck");head=neck.getChild("head");
            lr=body.getChild("leg_r");ll=body.getChild("leg_l");fr=lr.getChild("foot_r");fl=ll.getChild("foot_l");
            lry=lr.y;lly=ll.y;tz=0F;
            crop=null;nl=null;nu=null;tail=null;tr=null;tl=null;sr=null;sl=null;
        } else {
            crop=body.getChild("crop");nl=crop.getChild("neck_low");nu=nl.getChild("neck_up");head=nu.getChild("head");
            tail=body.getChild("tail");
            tr=body.getChild("thigh_r");tl=body.getChild("thigh_l");sr=tr.getChild("shank_r");sl=tl.getChild("shank_l");
            fr=sr.getChild("foot_r");fl=sl.getChild("foot_l");
            tz=tr.z;lry=0F;lly=0F;neck=null;lr=null;ll=null;
        }
    }
    public ModelPart rig() {return r;}
    public boolean isChick() {return chick;}

    // ---------------------------------------------------------------- the state of the game, as the look's state and phase

    /** Walk position (vanilla's, the baby's 3 taken out by {@link BabyWalk}) per leg cycle. The adult's walk puts a foot down for .6 of the cycle and carries it
     *  7 units back, so a cycle covers 7/.6 = 11.7 units = .73 blocks = 2.9 positions (vanilla advances the position four to the block); the run's 12 over .4 is 30 units, but
     *  the position moves one a tick at most, so the sprint's cycle is held to 7.5 positions (the legs cannot keep up with .97 blocks a tick, as no vanilla animal's do). */
    public static final float WALK_POS=2.9F,RUN_POS=7.5F,CHICK_WALK_POS=1.1F,CHICK_RUN_POS=.75F;
    /** The look's own loops, in ticks (the studio's), so the game plays them at the speed the sheets were judged at. */
    public static final float IDLE_TICKS=100F,PECK_TICKS=50F,SIT_TICKS=100F,TELL_TICKS=40F,KICK_TICKS=16F,DUST_TICKS=30F,SLEEP_TICKS=200F,
            CHICK_IDLE_TICKS=80F,CHICK_PECK_TICKS=30F,CHICK_SLEEP_TICKS=200F;

    private static float frac(float x) {return x-(float)Math.floor(x);}

    /** The look's state name for a work state of the entity. A chick has idle, walk, peck (run is its walk at a faster rate, sleep its own new pose). */
    public static String stateOf(Ostrich.Work work,boolean chick) {
        return switch(work) {
            case IDLE->"idle";case WALK->"walk";case RUN->chick?"walk":"run";case PECK->"peck";case SIT_NEST->chick?"idle":"sit_nest";
            case TELL_WINGS->chick?"idle":"tell_wings";case KICK->chick?"idle":"kick";case DUST_ROLL->chick?"idle":"dust_roll";
            case SLEEP->"sleep";};
    }
    /** The 0..1 phase of the look's loop for a work state: a gait follows the walk position, the rest follow the clock (the individual shifts it so two do not turn together). Pure. */
    public static float phaseOf(Ostrich.Work work,boolean chick,float walkPos,float age,float individual) {
        return switch(work) {
            case WALK->frac(walkPos/(chick?CHICK_WALK_POS:WALK_POS));
            case RUN->frac(walkPos/(chick?CHICK_RUN_POS:RUN_POS));
            case PECK->frac(age/(chick?CHICK_PECK_TICKS:PECK_TICKS)+individual);
            case SIT_NEST->frac(age/SIT_TICKS+individual);
            case TELL_WINGS->frac(age/TELL_TICKS);
            case KICK->frac(age/KICK_TICKS);
            case DUST_ROLL->frac(age/DUST_TICKS);
            case SLEEP->frac(age/(chick?CHICK_SLEEP_TICKS:SLEEP_TICKS)+individual);
            case IDLE->frac(age/(chick?CHICK_IDLE_TICKS:IDLE_TICKS)+individual);
        };
    }

    @Override public void setupAnim(OstrichRenderState s) {
        super.setupAnim(s);
        root().getAllParts().forEach(ModelPart::resetPose);
        float pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby);
        pose(stateOf(s.work,chick),phaseOf(s.work,chick,pos,s.ageInTicks,s.individual));
    }

    // ---------------------------------------------------------------- the poses

    private static float rad(float deg) {return (float)Math.toRadians(deg);}
    private static float ramp(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}

    /** Poses one frame of the look's loop, outright (the angles are WORLD leans, the parent's turn taken out): the candidates' poserA, a state name
     *  (a studio suffix is stripped) and a phase 0..1 round the state's cycle. The parts must be at rest (the caller resets the pose). */
    public void pose(String state,float phase) {
        String name=state.replaceAll("_(side|front|3q|above)$","");
        if(chick) poseChick(name,phase);
        else poseAdult(name,phase);
        if(!chick) {
            crop.xScale=1.1F; crop.zScale*=.98F;
            wl.xScale=wr.xScale=1.72F; wl.zScale=wr.zScale=1.12F;
            tail.xScale=1.15F; tail.yScale=.86F; tail.zScale=1.13F; tail.xRot-=rad(7);
            // Preserve the tip of the beak at the feeding contact and the tucked sleeping pose.
            boolean upright=!name.equals("peck") && !name.equals("sleep") && !name.equals("dust_roll");
            nl.xScale=.72F; nl.zScale=.77F;
            if(upright){
                nl.yScale=1.16F; nl.xRot+=rad(19);
                nu.yScale=1.11F; nu.xRot-=rad(34);
                head.xRot+=rad(18);
            }
            head.xScale=1.25F; head.yScale=.88F; head.zScale=1.09F;
            if(name.equals("idle")) head.yRot*=.28F;
            var bill=head.getChild("bill");
            bill.xScale=1.18F; bill.yScale=.81F; bill.zScale=.96F; bill.xRot+=rad(2);
        }
    }

    private void poseChick(String name,float phase) {
        float t=phase*(float)(Math.PI*2),pitch=0F,neckLean=rad(6),headWorld=0F,yaw=0F,swR=0F,swL=0F,liftR=0F,liftL=0F,bob=0F;
        switch(name) {
            case "idle"->{yaw=rad(25)*(float)Math.sin(t);neckLean+=rad(3)*(float)Math.sin(t+.6F);bob=.08F*(float)Math.sin(2*t);}
            case "walk"->{
                // a planted scurry: the stance foot travels 2.2 units back under the hip at a constant speed, the body drops so its sole stays on the ground,
                // and the other foot is carried forward 1.55 units up.
                float[] gr=chickStep(phase),gl=chickStep(phase+.5F);
                swR=gr[0];liftR=gr[1];swL=gl[0];liftL=gl[1];
                bob=-3F*(1F-(float)Math.cos(liftR>0F?swL:swR));
                neckLean+=rad(5)*(float)Math.sin(2*t);yaw=rad(6)*(float)Math.sin(t);
            }
            case "peck"->{float d=ramp((phase<.5F?phase*2F:(1F-phase)*2F)*1.8F);
                pitch=rad(16)*d;neckLean=rad(6)+rad(97)*d;headWorld=rad(90)*d;}
            case "sleep"->{
                // NEW (the look never drew a chick asleep): the body sinks its 3 units onto the ground, the legs fold under it, the neck lies forward and low.
                float s=(float)Math.sin(t);
                swR=rad(SLEEP_LEGS);swL=rad(SLEEP_LEGS);liftR=.5F;liftL=.5F;neckLean=rad(85)+rad(1.5F)*s;headWorld=rad(10);pitch=rad(-1)+rad(1)*s;
                bob=by+(float)(Math.cos(pitch)+3*Math.abs(Math.sin(pitch)));
            }
            default->{}
        }
        body.y=by-bob;body.xRot=pitch;
        neck.xRot=neckLean-pitch;head.xRot=headWorld-neckLean;head.yRot=yaw;
        lr.xRot=swR-pitch;ll.xRot=swL-pitch;fr.xRot=-swR;fl.xRot=-swL;lr.y=lry-liftR;ll.y=lly-liftL;
        // The straight leg and sole reach 3.5 units below the hip even as the body bobs.
        if(name.equals("idle")||name.equals("peck")) lr.y=ll.y=(-body.y-3.5F)/(float)Math.cos(pitch);
        wr.zRot=rad(3)+rad(2)*(float)Math.sin(t);wl.zRot=-rad(3)-rad(2)*(float)Math.sin(t+1F);
    }
    /** The chick's folded legs when asleep, degrees: set by LOOKING at the sleep sheet. */
    static final float SLEEP_LEGS=90F;

    private void poseAdult(String name,float phase) {
        float t=phase*(float)(Math.PI*2);
        boolean tuck=false;
        float pitch=0F,low=8F,up=2F,headW=0F,headYaw=0F,upYaw=0F,headTurnBack=0F,rollR=1.5F,rollL=1F,tailUp=15F,roll=0F;
        float aR=-10F,aL=-4F,kR=17F,kL=8F,fR=0F,fL=0F,drop=Float.NaN,breath=0F;
        switch(name) {
            case "idle"->{
                float s=(float)Math.sin(t);
                headYaw=40F*s;upYaw=20F*s;low+=4F*(float)Math.sin(t+.8F);up+=1F*(float)Math.sin(t+.8F);
                rollR+=2F+2F*s;rollL+=2F+2F*(float)Math.sin(t+1.3F);tailUp+=2F*(float)Math.sin(t+.5F);breath=(float)Math.sin(2*t);
            }
            case "walk"->{
                float s=(float)Math.sin(t);
                float hip=15.25F+.15F*(float)Math.cos(2*t);
                float[] gr=gait(phase,.6F,7F,3.8F,hip),gl=gait(phase+.5F,.6F,7F,3.8F,hip);
                aR=gr[0];kR=gr[1];fR=16F*gr[2];aL=gl[0];kL=gl[1];fL=16F*gl[2];drop=16F-hip;
                low+=6F*(float)Math.sin(2*t);up+=3F*(float)Math.sin(2*t);headYaw=5F*s;
                rollR+=2F+1.5F*(float)Math.sin(2*t);rollL+=2F+1.5F*(float)Math.sin(2*t+1F);tailUp+=2F*(float)Math.sin(2*t);
            }
            case "run"->{
                t+=(float)(Math.PI/4);
                float hip=14.2F+.3F*(float)Math.cos(2*t);
                float[] gr=gait(phase+.125F,.4F,12F,4.5F,hip),gl=gait(phase+.625F,.4F,12F,4.5F,hip);
                aR=gr[0];kR=gr[1];fR=25F*gr[2];aL=gl[0];kL=gl[1];fL=25F*gl[2];drop=16F-hip;
                pitch=3F;low=20F+3F*(float)Math.sin(2*t);up=12F;headW=-4F;
                rollR=38F+3F*(float)Math.sin(2*t);rollL=36F+3F*(float)Math.sin(2*t+1.2F);tailUp=24F;
            }
            case "peck"->{
                float d=ramp((phase<.5F?phase*2F:(1F-phase)*2F)*1.8F);
                float tap=phase>.2F&&phase<.8F?(float)Math.sin(phase*Math.PI*6)*3F:0F;
                pitch=28F*d;low=8F+(128F+tap)*d;up=2F+153F*d;headW=105F*d;
                aR=-10F-30F*d;kR=17F+63F*d;aL=-4F-30F*d;kL=8F+62F*d;tailUp=15F+6F*d;
            }
            case "sit_nest"->{
                float s=(float)Math.sin(t);
                tuck=true;aR=-100F;aL=-98F;kR=178F;kL=176F;low=3F+2F*s;up=0F;headYaw=25F*s;upYaw=10F*s;
                rollR=2F;rollL=1.5F;tailUp=6F;breath=s;
            }
            case "tell_wings"->{
                float s=ramp(phase*4F)*(phase>.8F?ramp((1F-phase)*5F):1F);
                rollR=1.5F+68F*s+3F*s*(float)Math.sin(t*4);rollL=1F+67F*s+3F*s*(float)Math.sin(t*4+1F);
                low=8F+7F*s;up=2F+10F*s;headW=12F*s;pitch=3F*s;tailUp=15F+15F*s;
            }
            case "kick"->{
                float s=ramp(phase<.4F?phase/.4F:phase<.6F?1F:(1F-phase)/.4F);
                aR=-8F-52F*s;kR=14F-12F*s;fR=-20F*s;pitch=-8F*s;low=8F-10F*s;up=2F-6F*s;
                rollR=1.5F+16F*s;rollL=1F+18F*s;tailUp=15F-6F*s;
            }
            case "dust_roll"->{
                float s=(float)Math.sin(t);
                tuck=true;aR=-100F;aL=-98F;kR=178F;kL=176F;roll=16F*s;
                low=40F+8F*(float)Math.sin(2*t);up=70F;headW=40F;headYaw=-20F*s;
                rollR=30F+26F*Math.max(0F,s)+6F*(float)Math.sin(4*t);rollL=30F+26F*Math.max(0F,-s)+6F*(float)Math.sin(4*t+1F);tailUp=26F;
            }
            case "sleep"->{
                float s=(float)Math.sin(t);
                tuck=true;aR=-100F;aL=-98F;kR=178F;kL=176F;low=80F;up=140F+1.5F*s;headW=38F;
                rollR=2F;rollL=1.5F;tailUp=4F;breath=s;
            }
            default->{}
        }
        float ankR=16F-6F*(float)Math.cos(rad(aR))-9.5F*(float)Math.cos(rad(aR+kR));
        float ankL=16F-6F*(float)Math.cos(rad(aL))-9.5F*(float)Math.cos(rad(aL+kL));
        body.xScale=1.19F; body.zScale=1.14F;
        if(tuck) {
            // Rest on the lowest corner of the rolling belly. Tuck knees and wing tips against the flanks.
            drop=16F-(float)(2*Math.cos(rad(roll))+4*body.xScale*Math.abs(Math.sin(rad(roll))));
            wl.y=wr.y=-4.4F;
            tr.y=tl.y=-.25F;
        } else {
            if(Float.isNaN(drop)) drop=Math.min(ankR,ankL)-.5F;
            wl.yScale=wr.yScale=1.27F;
            wl.xRot-=rad(6); wr.xRot-=rad(6);
        }
        // a foot only droops once its ankle is clear of the ground, so a toe never dips under it
        fR=fR>0?fR*Math.min(1F,(ankR-drop-.5F)/2.5F):fR;fL=fL>0?fL*Math.min(1F,(ankL-drop-.5F)/2.5F):fL;
        body.y=by+drop;body.xRot=rad(pitch);body.zRot=rad(roll);
        crop.zScale=1F+.03F*breath;
        nl.xRot=rad(low-pitch);nu.xRot=rad(up-low);nu.yRot=rad(upYaw);
        if(headTurnBack>0) {head.yRot=(float)Math.PI;head.xRot=rad(up+8F);}
        else {head.yRot=rad(headYaw);head.xRot=rad(headW-up);}
        wr.zRot=rad(rollR);wl.zRot=-rad(rollL);
        tail.xRot=rad(tailUp);
        // folded legs ride inside the body: slid 2.5 back so no thigh end shows at the breast, and rolling WITH the body in the dust
        tr.z=tz+(tuck?2.5F:0F);tl.z=tz+(tuck?2.5F:0F);
        tr.xRot=rad(aR-pitch);tl.xRot=rad(aL-pitch);
        sr.xRot=rad(kR);sl.xRot=rad(kL);
        fr.xRot=rad(fR-aR-kR);fl.xRot=rad(fL-aL-kL);
        if(name.equals("idle")||name.equals("peck")) {
            plant(tr,sr,fr);
            plant(tl,sl,fl);
        }
    }

    /** Project the scaled body's pitch onto the leg. Keep the tilted shank's lowest corner
     *  inside the flat foot as the hips sink into the peck. */
    private void plant(ModelPart thigh,ModelPart shank,ModelPart foot) {
        double y=Math.cos(body.xRot),z=body.zScale*Math.sin(body.xRot);
        double upper=Math.atan2(z,y)+thigh.xRot,lower=upper+shank.xRot;
        double c=Math.cos(lower),s=Math.sin(lower);
        double reach=Math.hypot(y,z)*(6*Math.cos(upper)+10*c+Math.abs(s));
        thigh.y=(float)((-body.y-reach)/y);
        double extra=.5*c+Math.abs(s)-.5;
        foot.xRot=(float)-lower;
        foot.y=(float)(9.5+extra*c);
        foot.z=(float)(-extra*s);
    }

    /** Two-link leg (thigh 6, shank 9.5, the knee folding the shank back): the thigh's world lean and the knee's angle, in degrees, that put the ankle dz behind and dy under the hip. */
    private static float[] ik(float dz,float dy) {
        double d=Math.min(15.3,Math.sqrt(dz*dz+dy*dy));
        double g=Math.acos((36+90.25-d*d)/114.0),al=Math.acos((36+d*d-90.25)/(12*d)),phi=Math.atan2(dz,dy);
        return new float[]{(float)Math.toDegrees(phi-al),(float)Math.toDegrees(Math.PI-g)};
    }
    /** The chick's step: {leg angle, lift}. Half the cycle on the ground (the foot 1.1 ahead of the hip to 1.1 behind, linear), half in the air. */
    private static float[] chickStep(float u) {
        u-=(float)Math.floor(u);
        if(u<.5F) return new float[]{(float)Math.asin((-1.1F+4.4F*u)/3F),0F};
        float w=(u-.5F)*2F;
        return new float[]{(float)Math.asin(1.1F*(float)Math.cos(Math.PI*w)/3F),1.55F*(float)Math.sin(Math.PI*w)};
    }
    /** One leg of a gait: planted for the first duty of its cycle, the ankle carried back at a CONSTANT rate along the ground (no skate), then lifted and swung forward.
     *  Returns the thigh's lean, the knee's angle and how far into the air the foot is (0 to 1). */
    private static float[] gait(float u,float duty,float stride,float lift,float hip) {
        u-=(float)Math.floor(u);
        float dz,dy=hip-.5F,air=0F;
        if(u<duty) dz=-stride/2+stride*(u/duty);
        else {
            float w=(u-duty)/(1F-duty);
            air=(float)Math.sin(Math.PI*w);dz=stride/2-stride*(.5F-.5F*(float)Math.cos(Math.PI*w));dy-=lift*air;
        }
        float[] r=ik(dz,dy);
        return new float[]{r[0],r[1],air};
    }
}
