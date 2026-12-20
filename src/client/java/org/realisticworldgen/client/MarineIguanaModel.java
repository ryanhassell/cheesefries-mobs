package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.HashMap;

public final class MarineIguanaModel extends EntityModel<MarineIguanaRenderState> {
    public static final int ADULT_TEX=64,HATCHLING_TEX=32;
    /** The individual (0 to 1) whose phase is the pick's own. */
    public static final float REF_INDIVIDUAL=.37F;
    /** The pick's loops in ticks (its studio states' tick counts): stand 80, bask 80, swim 30, cling_graze 60, walk 30. */
    public static final float STAND_TICKS=80F,BASK_TICKS=80F,SWIM_TICKS=30F,GRAZE_TICKS=60F,WALK_TICKS=30F;
    /** Radians of cycle per unit of walk position: the walk (about 10 ticks a cycle at a full run of the animation) and the trot (about 6). The pick's 30-tick
     *  walk is its studio loop; a lizard that covers three units a tick cannot step once in 30 ticks. */
    public static final float WALK_RATE=.8F,TROT_RATE=1.3F;

    /** name, parent, u, v, box W x H x D, box centre x, bottom height, front z, pivot (x, height, z): MarineIguanaCandidates.P, verbatim. */
    private record P(String name,String parent,int u,int v,int w,int h,int d,float cx,float h0,float z0,
                     float px,float ph,float pz) {}

    private static P p(String n,String par,int u,int v,int w,int h,int d,float cx,float h0,float z0,float px,float ph,float pz) {
        return new P(n,par,u,v,w,h,d,cx,h0,z0,px,ph,pz);
    }

    // ---- Look B, texture 64x64 ----
    private static final P[] B = {
        p("neck","",40,0, 2,2,2, 0,1,-1, 0,2,1),
        p("head","neck",0,0, 3,2,3, 0,1.5F,-4, 0,2.5F,-1),
        p("jaw","head",12,0, 3,1,2, 0,.5F,-4, 0,1.5F,-2),
        p("body","",24,0, 4,2,3, 0,1,0, 0,2,1.5F),
        p("crest","body",0,8, 0,1,7, 0,3,-1, 0,3,2.5F),
        p("tail_1","",14,8, 2,3,3, 0,0,3, 0,1.5F,3),
        p("tail_2","tail_1",24,8, 1,2,3, 0,.75F,6, 0,1.75F,6),
        p("tail_3","tail_2",32,8, 1,2,3, 0,.25F,9, 0,1.25F,9),
        p("leg_fr","",40,8, 1,2,2, -2.4F,0,-1.75F, -2.4F,2,-.75F),
        p("leg_fl","",46,8, 1,2,2, 2.4F,0,-1.75F, 2.4F,2,-.75F),
        p("leg_hr","",52,8, 1,2,2, -2.4F,0,1.25F, -2.4F,2,2.25F),
        p("leg_hl","",58,8, 1,2,2, 2.4F,0,1.25F, 2.4F,2,2.25F)};

    // ---- Hatchling B, texture 32x32 ----
    private static final P[] B_YOUNG = {
        p("body","",0,0, 2,1,2, 0,1,0, 0,1.5F,1),
        p("head","",8,0, 2,1,2, 0,1.25F,-2, 0,1.75F,0),
        p("jaw","head",16,0, 2,1,2, 0,.25F,-2, 0,1.25F,-1),
        p("tail_1","",24,0, 1,2,2, 0,0,2, 0,1,2),
        p("tail_2","tail_1",0,6, 1,1,1, 0,.5F,4, 0,1,4),
        p("leg_fr","",4,6, 1,1,1, -1.1F,0,-.5F, -1.1F,1,0),
        p("leg_fl","",8,6, 1,1,1, 1.1F,0,-.5F, 1.1F,1,0),
        p("leg_hr","",12,6, 1,1,1, -1.1F,0,1, -1.1F,1,1.5F),
        p("leg_hl","",16,6, 1,1,1, 1.1F,0,1, 1.1F,1,1.5F)};

    /** The picked look B, adult. */
    public static LayerDefinition adult() {return layer(B,64,64);}
    /** The picked look B, hatchling, at its own size. */
    public static LayerDefinition hatchling() {return layer(B_YOUNG,32,32);}
    public static LayerDefinition createBodyLayer() {return adult();}
    public static LayerDefinition createHatchlingLayer() {return hatchling();}

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var at=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            P par=r.parent().isEmpty()?null:at.get(r.parent());
            float ox=par==null?r.px():r.px()-par.px(),oy=par==null?24F-r.ph():par.ph()-r.ph(),oz=par==null?r.pz():r.pz()-par.pz();
            float bx=r.cx()-r.w()/2F-r.px(),by=-(r.h0()+r.h()-r.ph()),bz=r.z0()-r.pz();
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(bx,by,bz,r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,PartPose.offset(ox,oy,oz)));
            at.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    // ---------------------------------------------------------------------------------------------------- the rig
    /** The pick's {@code k}: 1 for the adult, .5 for the hatchling (how far the body drops to lie flat). */
    private final float k;
    private final ModelPart body,neck,crest,front,head,jaw,t1,t2,t3,fl,fr,hl,hr;
    private final ModelPart[] all,legs;
    private final float[][] rest;
    /** The leg box's height and half depth (model units), for the foot-on-the-floor solve. */
    private final float legH,legHalfD;

    public MarineIguanaModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        neck=root.hasChild("neck")?root.getChild("neck"):null;
        crest=body.hasChild("crest")?body.getChild("crest"):null;
        front=neck!=null?neck:root.getChild("head");
        head=neck!=null?neck.getChild("head"):front;
        jaw=head.getChild("jaw");
        t1=root.getChild("tail_1");
        t2=t1.getChild("tail_2");
        t3=t2.hasChild("tail_3")?t2.getChild("tail_3"):null;
        fl=root.getChild("leg_fl");fr=root.getChild("leg_fr");hl=root.getChild("leg_hl");hr=root.getChild("leg_hr");
        legs=new ModelPart[]{fl,fr,hl,hr};
        all=new ModelPart[]{body,crest,front,head,jaw,t1,t2,t3,fl,fr,hl,hr};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) rest[i]=all[i]==null?null:snap(all[i]);
        k=neck!=null?1F:.5F;
        legH=neck!=null?2F:1F;legHalfD=neck!=null?1F:.5F;
    }

    private static float[] snap(ModelPart m) {return new float[]{m.x,m.y,m.z,m.xRot,m.yRot,m.zRot};}
    private static void put(ModelPart m,float[] s) {m.x=s[0];m.y=s[1];m.z=s[2];m.xRot=s[3];m.yRot=s[4];m.zRot=s[5];}
    private static float clampYaw(float v) {return Math.max(-.26F,Math.min(.26F,v));}
    private static float sin(float x) {return (float)Math.sin(x);}
    private static float cos(float x) {return (float)Math.cos(x);}

    /** Back to the rest pose: every pose below SETS its values from here, never adds to the last frame's. */
    private void reset() {for(int i=0;i<all.length;i++) if(all[i]!=null) put(all[i],rest[i]);}

    /** The cycle of a walking pose: radians off the walk position; 0 for any other pose. */
    static float cycle(MarineIguanaRenderState.Pose pose,float pos) {
        return switch(pose) {case WALK->pos*WALK_RATE;case TROT->pos*TROT_RATE;default->0F;};
    }

    /** A time-driven loop's angle: the age over the loop's ticks, in radians, put out of step by the individual (the pick's phase at {@link #REF_INDIVIDUAL}). */
    static float loop(float age,float ticks,float individual) {return age/ticks*Mth.TWO_PI+(individual-REF_INDIVIDUAL)*Mth.TWO_PI;}

    /** How far below a leg's hip its lowest box corner hangs (model units), the box 1 wide, {@code h} tall and {@code 2 hd} deep hanging from the hip, turned by the
     *  part's rotations the way the game turns it (x, then y, then z): the foot's reach to the floor. */
    static float footReach(float xr,float yr,float zr,float h,float hd) {
        float low=-1e9F;
        for(int i=0;i<8;i++) {
            float x=(i&1)==0?-.5F:.5F,y=(i&2)==0?0F:h,z=(i&4)==0?-hd:hd;
            float y1=y*cos(xr)-z*sin(xr),z1=y*sin(xr)+z*cos(xr);
            float x2=x*cos(yr)+z1*sin(yr);
            low=Math.max(low,x2*sin(zr)+y1*cos(zr));
        }
        return low;
    }
    /** Sets a leg's hip height so its lowest corner just touches the floor (y 24). */
    private void plant(ModelPart leg) {leg.y=24F-footReach(leg.xRot,leg.yRot,leg.zRot,legH,legHalfD);}

    @Override public void setupAnim(MarineIguanaRenderState state) {
        super.setupAnim(state);
        reset();
        var pose=state.pose;
        float age=state.ageInTicks,ind=state.individual;
        switch(pose) {
            case IDLE->{
                // the pick's "stand": a small breath at the head
                float s=sin(loop(age,STAND_TICKS,ind));
                head.xRot+=s*.01F;}
            case WALK->{
                // the pick's "walk", term for term
                float t=cycle(pose,BabyWalk.pos(state.walkAnimationPos,state.isBaby)),s=sin(t);
                float sw=s*.55F;
                fl.xRot+=sw;hr.xRot+=sw;fr.xRot-=sw;hl.xRot-=sw;
                fl.zRot-=.35F;hl.zRot-=.35F;fr.zRot+=.35F;hr.zRot+=.35F;
                body.yRot=-s*.06F;
                head.yRot=s*.1F;
                t1.yRot=clampYaw(s*.2F);
                t2.yRot=sin(t-1.2F)*.4F;
                if(t3!=null) t3.yRot=sin(t-2.4F)*.5F;}
            case TROT->{
                // NEW (the pick never drew a trot; design: S-trunk, tail lag). The walk's own leg swing (.55: the most the pick's gait swings, for the hatchling too)
                // and splay at a faster cycle, the trunk bending deeper in an S (body one way, the head back the other), the tail lagging a little more behind
                float t=cycle(pose,BabyWalk.pos(state.walkAnimationPos,state.isBaby)),s=sin(t);
                float sw=s*.55F;
                fl.xRot+=sw;hr.xRot+=sw;fr.xRot-=sw;hl.xRot-=sw;
                fl.zRot-=.35F;hl.zRot-=.35F;fr.zRot+=.35F;hr.zRot+=.35F;
                body.yRot=-s*.12F;
                head.yRot=s*.2F;
                if(neck!=null) neck.yRot=-s*.06F;
                t1.yRot=clampYaw(s*.26F);
                t2.yRot=sin(t-1.4F)*.5F;
                if(t3!=null) t3.yRot=sin(t-2.8F)*.6F;}
            case BASK,SNEEZE->{
                // the pick's "bask", term for term
                float t=loop(age,BASK_TICKS,ind),s=sin(t);
                body.y+=k;front.y+=.5F*k;
                for(ModelPart m:legs) m.y+=k;
                fr.zRot+=1.05F;hr.zRot+=1.05F;fl.zRot-=1.05F;hl.zRot-=1.05F;
                fr.yRot-=.35F;fl.yRot+=.35F;hr.yRot+=.35F;hl.yRot-=.35F;
                head.xRot-=.25F;
                t1.yRot=clampYaw(.12F+s*.02F);
                t2.yRot=.2F;
                if(t3!=null) t3.yRot=.3F;
                jaw.xRot=Math.max(0,s)*.05F;
                if(pose==MarineIguanaRenderState.Pose.SNEEZE) sneeze(state.sneeze);}
            case SWIM->{
                // the pick's "swim", term for term
                float t=loop(age,SWIM_TICKS,ind),s=sin(t);
                for(ModelPart m:legs) m.xRot+=1.25F;
                fr.zRot+=.25F;hr.zRot+=.25F;fl.zRot-=.25F;hl.zRot-=.25F;
                body.yRot=s*.1F;
                head.yRot=-s*.12F;
                t1.yRot=clampYaw(sin(t-.8F)*.3F);
                t2.yRot=sin(t-1.8F)*.55F;
                if(t3!=null) t3.yRot=sin(t-2.8F)*.7F;}
            case CLING_GRAZE->cling(loop(age,GRAZE_TICKS,ind));
            case FREEZE->{
                // NEW: still and watching. The head comes up off the shoulders, the forelegs brace a hair wider, the jaw shut; only a breath moves (the
                // iguana stays frozen until it slips into the water)
                float s=sin(loop(age,STAND_TICKS,ind));
                head.xRot+=-.28F+s*.01F;front.xRot+=-.06F;
                fr.zRot+=.12F;fl.zRot-=.12F;
                t1.yRot=.04F;}
        }
    }

    /** NEW (the sneeze is not in the pick; it is the bask with the head thrown back and snapped forward over the 14 ticks of the salt puff): the head lifts
     *  and the jaw gapes over the first 60%, the snap forward takes the next 12%, and it settles back by the end. Nothing else leaves the bask. */
    private void sneeze(float u) {
        float up=Math.clamp(u/.6F,0F,1F);up=up*up*(3-2*up);
        float snap=Math.clamp((u-.6F)/.12F,0F,1F),settle=Math.clamp((u-.72F)/.28F,0F,1F);
        float toss=up*(1F-snap)+(-.25F)*snap*(1F-settle);   // 1 = thrown back, -.25 = the snap's dip
        head.xRot-=.38F*toss;front.xRot-=.1F*toss;
        jaw.xRot+=.25F*up*(1F-snap)+.2F*snap*(1F-settle);
    }

    /** The pick's cling_graze with its ONE named fix. The pick's channels run as drawn: the head nods ({@code .1+max(0,s)*.1} off the neck's own pitch, the jaw
     *  working {@code max(0,s)*.1}), the tail wags ({@code t1 s*.1}, {@code t2 sin(t-1.5)*.2}), the legs grip at the pick's angles (fore -.5 and hind +.3 on x),
     *  and the body and neck pitch the pick's {@code .2} nose-down. What the pick left wrong is where the body and the feet are while it does: it pitched the body
     *  about its middle with the hips left where they were and the body and tail lifted by hand, so the forefeet went through the rock ({@code .45}), the hind
     *  feet hung in the air ({@code .15}) and the tail floated a unit off it. Here every foot is PLANTED by its own reach (the lowest corner of each leg just on the
     *  floor), the legs spread wider ({@link #SPLAY} instead of the pick's .3, so the hips come down to the body's own height), the body is hung on its hips, the
     *  neck follows it, and the crest is held level along the back and the tail's root rises with it and runs down to the floor. */
    private void cling(float t) {
        float s=sin(t);
        float th=.2F;
        body.xRot+=th;front.xRot+=th;
        fl.xRot-=.5F;fr.xRot-=.5F;hl.xRot+=.3F;hr.xRot+=.3F;
        fl.zRot-=SPLAY;fr.zRot+=SPLAY;hl.zRot-=SPLAY;hr.zRot+=SPLAY;
        for(ModelPart m:legs) plant(m);
        float hip=(fl.y+fr.y+hl.y+hr.y)/4F;
        float lift=hip-body.y;                       // negative: the body rises to its hips
        body.y=hip;
        front.y+=lift+.1F*k-NECK_UP*k;
        if(crest!=null) crest.xRot-=th;              // the crest stays level along the back, so it does not fly off the tail
        float root=Math.max(0F,-lift);
        t1.y-=root;t1.xRot-=root/3.4F;t2.xRot+=root/3.4F;
        head.xRot+=.1F+Math.max(0,s)*.1F+HEAD_DOWN;
        jaw.xRot=Math.max(0,s)*.1F;
        t1.yRot=clampYaw(s*.1F);
        t2.yRot=sin(t-1.5F)*.2F;
    }
    /** How wide the legs spread in cling_graze (the pick's grip splays .3; the bask's is 1.05). */
    static final float SPLAY=.95F;
    /** How much further than the pick's nod the head is tipped to bring the snout to the rock (the nod's own range rides on top). */
    static final float HEAD_DOWN=-.4F;
    /** How far the neck's root is raised off the shoulders so the lowered head's jaw meets the rock instead of going through it (adult units; the hatchling's half). */
    static final float NECK_UP=.5F;
}
