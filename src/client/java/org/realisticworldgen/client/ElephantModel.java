package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.ElephantSaltGoal;
import org.realisticworldgen.fabric.fauna.ElephantSprayGoal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ElephantModel extends EntityModel<ElephantRenderState> {
    public static final int ADULT_W=256,ADULT_H=192,CALF_W=64,CALF_H=64;
    /** The individual (0 to 1) whose idle phase is the pick's own phase. */
    public static final float REF_INDIVIDUAL=.37F;
    /** The pick's idle loop in ticks (its studio state "idle", 80): the idle phase the pick's formulas read is ticks over this. */
    public static final float IDLE_LOOP=80F;
    /** The pick's leg swing, radians: the walk's amplitude for the adult and the calf. The amble never passes it. */
    public static final float WALK_AMP=.24F,CALF_WALK_AMP=.34F;

    /** Radians of cycle per unit of walk position, chosen so the planted foot is carried back as fast as the ground goes by: a leg of length L swings +-amp, so one
     *  cycle puts 4*amp*L units under the foot, and the game's walk position runs about 4 per block moved. */
    public static float walkRate(boolean calf) {
        float units=calf?4F*CALF_WALK_AMP*8F:4F*WALK_AMP*20F;
        return Mth.TWO_PI/(units/16F*4F)/(calf?BABY_WALK_SCALE:1F);
    }
    /** Vanilla's {@code LivingEntity.updateWalkAnimation} passes {@code isBaby()?3:1} as the position scale to {@code WalkAnimationState.update}, so a calf's
     *  walk position runs three times the adult's for the same ground speed; the calf's rate is divided by it. ElephantInstallTests reads the 3 off vanilla's bytecode. */
    public static final float BABY_WALK_SCALE=3F;

    /** name, parent ("" = root), box size w h d, box origin bx by bz, pose px py pz (relative to the parent), rotation degrees rx ry. The pick's rows B and B_YOUNG. */
    private record P(String name,String parent,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float ry) {}
    private static P p(String n,String par,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float ry) {
        return new P(n,par,w,h,d,bx,by,bz,px,py,pz,rx,ry);
    }

    private static final P[] B={
        p("body","",24,19,43, -12F,-9.5F,-21.5F, 0F,-3.5F,0F, 0F,0F),
        p("back","",20,2,37, -10F,-1F,-18.5F, 0F,-13.5F,0F, 0F,0F),
        p("head","",15,17,14, -7.5F,-8.5F,-14F, 0F,-10F,-20.5F, 6F,0F),
        p("lip","head",6,3,5, -3F,-1.5F,-2.5F, 0F,8.5F,-10.5F, 0F,0F),
        p("ear_l","",0,22,20, 0F,-11F,0F, 7.1F,-7.5F,-26.5F, 0F,50F),
        p("ear_r","",0,22,20, 0F,-11F,0F, -7.1F,-7.5F,-26.5F, 0F,-50F),
        p("tr1","head",6,12,6, -3F,0F,-3F, 0F,2F,-15F, -12F,0F),
        p("tr2","tr1",5,10,5, -2.5F,0F,-2.5F, 0F,11F,0F, 6F,0F),
        p("tr3","tr2",4,9,4, -2F,0F,-2F, 0F,9F,0F, 10F,0F),
        p("tusk_l","head",2,2,14, -1F,-1F,-12.5F, 5.5F,6F,-13F, 29F,-6F),
        p("tusk_r","head",2,2,14, -1F,-1F,-12.5F, -5.5F,6F,-13F, 29F,6F),
        p("fore_l","",9,20,9, -4.5F,0F,-4.5F, 6.5F,4F,-14F, 0F,0F),
        p("fore_r","",9,20,9, -4.5F,0F,-4.5F, -6.5F,4F,-14F, 0F,0F),
        p("hind_l","",9,20,10, -4.5F,0F,-5F, 6.5F,4F,15.5F, 0F,0F),
        p("hind_r","",9,20,10, -4.5F,0F,-5F, -6.5F,4F,15.5F, 0F,0F),
        p("tail","",2,14,2, -1F,0F,-1F, 0F,-12F,21.5F, 8F,0F),
        p("tuft","tail",1,4,3, -.5F,13F,-1.5F, 0F,0F,0F, 0F,0F)};

    private static final P[] B_YOUNG={
        p("body","",9,8,13, -4.5F,-4F,-6.5F, 0F,14F,0F, 0F,0F),
        p("head","",7,7,7, -3.5F,-3.5F,-7F, 0F,12.5F,-5.5F, 5F,0F),
        p("lip","head",3,2,3, -1.5F,-1F,-1.5F, 0F,3.5F,-4.5F, 0F,0F),
        p("ear_l","",0,7,8, 0F,-3.5F,0F, 3.1F,12.5F,-8.5F, 0F,50F),
        p("ear_r","",0,7,8, 0F,-3.5F,0F, -3.1F,12.5F,-8.5F, 0F,-50F),
        p("tr1","head",3,4,3, -1.5F,0F,-1.5F, 0F,1.5F,-7F, -9F,0F),
        p("tr2","tr1",2,4,2, -1F,0F,-1F, 0F,3F,0F, 4F,0F),
        p("tr3","tr2",2,3,2, -1F,0F,-1F, 0F,2F,0F, 0F,0F),
        p("leg_fl","",3,8,4, -1.5F,0F,-2F, 2.5F,16F,-3.5F, 0F,0F),
        p("leg_fr","",3,8,4, -1.5F,0F,-2F, -2.5F,16F,-3.5F, 0F,0F),
        p("leg_hl","",3,8,4, -1.5F,0F,-2F, 2.5F,16F,3.5F, 0F,0F),
        p("leg_hr","",3,8,4, -1.5F,0F,-2F, -2.5F,16F,3.5F, 0F,0F),
        p("tail","",1,6,1, -.5F,0F,-.5F, 0F,11F,6.5F, 5F,0F)};

    /** Shelf-packs the boxes' nets (2*(d+w) by d+h) into the texture, tallest first (the pick's own packer, the one the skin was typed on). */
    private static Map<String,int[]> pack(P[] rows,int tw,int th) {
        List<P> order=new ArrayList<>(List.of(rows));
        order.sort(Comparator.comparingInt((P r)->-(r.d()+r.h())).thenComparing(P::name));
        Map<String,int[]> out=new HashMap<>();
        int x=0,y=0,shelf=0;
        for(P r:order) {
            int w=2*(r.d()+r.w()),h=r.d()+r.h();
            if(x+w>tw) {x=0;y+=shelf;shelf=0;}
            if(y+h>th) throw new IllegalStateException("elephant UV does not fit "+tw+"x"+th+" at "+r.name());
            out.put(r.name(),new int[]{x,y});
            x+=w;shelf=Math.max(shelf,h);
        }
        return out;
    }

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var uv=pack(rows,tw,th);
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            int[] o=uv.get(r.name());
            var cubes=CubeListBuilder.create().texOffs(o[0],o[1]).addBox(r.bx(),r.by(),r.bz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),0F)));
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    public static LayerDefinition createBodyLayer() {return layer(B,ADULT_W,ADULT_H);}
    public static LayerDefinition createCalfLayer() {return layer(B_YOUNG,CALF_W,CALF_H);}

    // ---------------------------------------------------------------------------------------------------- the rig
    private final boolean calf;
    private final ModelPart body,rise,head,earL,earR,tr1,tr2,tr3,tail,fl,fr,hl,hr;
    private final ModelPart[] all;
    /** Rest pose of every part in {@link #all}: x y z xRot yRot zRot. */
    private final float[][] rest;
    /** The ear's rest yaw (the pick's {@code earY}, 50 degrees). */
    private final float earY;

    public ElephantModel(ModelPart root) {
        super(root);
        calf=!root.hasChild("back");
        body=root.getChild("body");rise=calf?null:root.getChild("back");head=root.getChild("head");
        earL=root.getChild("ear_l");earR=root.getChild("ear_r");
        tr1=head.getChild("tr1");tr2=tr1.getChild("tr2");tr3=tr2.getChild("tr3");tail=root.getChild("tail");
        fl=root.getChild(calf?"leg_fl":"fore_l");fr=root.getChild(calf?"leg_fr":"fore_r");
        hl=root.getChild(calf?"leg_hl":"hind_l");hr=root.getChild(calf?"leg_hr":"hind_r");
        var list=new ArrayList<>(List.of(body,head,earL,earR,tr1,tr2,tr3,tail,fl,fr,hl,hr));
        if(rise!=null) list.add(rise);
        all=list.toArray(new ModelPart[0]);
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) rest[i]=new float[]{all[i].x,all[i].y,all[i].z,all[i].xRot,all[i].yRot,all[i].zRot};
        earY=earL.yRot;
    }

    /** Back to the rest pose: every pose below SETS its values from here, never adds to the last frame's. */
    private void reset() {
        for(int i=0;i<all.length;i++) {
            var p=all[i];var s=rest[i];
            p.x=s[0];p.y=s[1];p.z=s[2];p.xRot=s[3];p.yRot=s[4];p.zRot=s[5];
        }
    }
    private float r(ModelPart p,int axis) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i][axis];throw new IllegalArgumentException();}
    private float rx(ModelPart p) {return r(p,3);}
    private float ypos(ModelPart p) {return r(p,1);}

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float smooth(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}

    /** The cycle (radians) of a walking pose from the walk position, 0 for any other pose. */
    static float cycle(ElephantRenderState.Pose pose,float pos,boolean calf) {
        return pose==ElephantRenderState.Pose.WALK||pose==ElephantRenderState.Pose.AMBLE?pos*walkRate(calf):0F;
    }

    @Override public void setupAnim(ElephantRenderState state) {
        super.setupAnim(state);
        reset();
        var pose=state.pose;
        float k=calf?.4F:1F;
        float t=state.ageInTicks*Mth.TWO_PI/IDLE_LOOP+(state.individual-REF_INDIVIDUAL)*Mth.TWO_PI;
        switch(pose) {
            case WALK,AMBLE->walk(cycle(pose,state.walkAnimationPos,calf),pose==ElephantRenderState.Pose.AMBLE,k);
            case DIG->dig(Math.clamp(state.digPhase,0F,1F));
            default->{
                idle(t);
                extras(state,pose,k);
            }
        }
        if(rise!=null) {rise.y=ypos(rise)+(body.y-ypos(body));rise.xRot=body.xRot-rx(body);}
        if(!calf) {
            rise.xScale=1.02F; rise.yScale=1.42F; rise.zScale=.95F; rise.xRot-=.035F;
            head.xScale=1.05F; head.yScale=1.03F; head.zScale=1.04F; head.xRot-=.035F;
            earL.yScale=earR.yScale=1.06F; earL.zScale=earR.zScale=1.12F;
            earL.yRot+=.12F; earR.yRot-=.12F;
            tr1.xScale=1.06F;
            tr3.xScale=.93F; tr3.yScale=.98F; tr3.zScale=.96F;
            if(pose==ElephantRenderState.Pose.IDLE||pose==ElephantRenderState.Pose.WALK||pose==ElephantRenderState.Pose.AMBLE
                    ||pose==ElephantRenderState.Pose.SALT||pose==ElephantRenderState.Pose.SPRAY||pose==ElephantRenderState.Pose.DUST) {
                tr1.xRot+=.140F; tr2.xRot+=.070F; tr3.xRot-=.593F;
            }
            if(pose==ElephantRenderState.Pose.SALT) salt(state);
            if(pose==ElephantRenderState.Pose.DRINK&&state.draw>0) {
                // Aim two pixels below grade at the source surface, then return to the held lip pose.
                float dip=smooth((state.draw-.84F)/.16F);
                head.y=Mth.lerp(dip,head.y,-6F);
                head.xRot=Mth.lerp(dip,head.xRot,.45F);
                reach(.45F,32F,-state.drawReach-head.z,false,state.draw,0);
            }
            if(pose==ElephantRenderState.Pose.DUST) dust(state.dustTime);
            var left=head.getChild("tusk_l");
            var right=head.getChild("tusk_r");
            left.xScale=right.xScale=left.yScale=right.yScale=1.08F;
            left.zScale=right.zScale=1.19F; left.xRot-=.157F; right.xRot-=.157F;
        }
        if(pose==ElephantRenderState.Pose.SPRAY) spray(state);
    }

    /** Draw a pinch of soil, then swing the trunk out to the side and flick the tip back.
     * Blend from and back into the current idle swing, including its individual phase. */
    private void dust(float t) {
        float reach=smooth(t/14F)*smooth((64-t)/19F);
        float lift=smooth((t-19)/19F),bend=smooth((t-21)/17F),flick=smooth((t-24)/14F);
        // Clear the floor through the low phase of the individual idle swing.
        head.y+=1.10F*reach*reach*reach*(1-lift)-2.9F*reach*(1-reach);
        head.xRot=Mth.lerp(reach,head.xRot,Mth.lerp(lift,.27F,-.235F));
        tr1.xRot=Mth.lerp(reach,tr1.xRot,Mth.lerp(lift,-.91F,-1.43F));
        tr2.xRot=Mth.lerp(reach,tr2.xRot,Mth.lerp(bend,.155F,-1.25F));
        tr3.xRot=Mth.lerp(reach,tr3.xRot,Mth.lerp(flick,.18F,-.94F));
        tr1.yRot+=.25F*reach*lift;
        tr1.zRot-=.31F*reach*lift;
        earL.yRot+=.24F*reach*lift;
        earR.yRot-=.13F*reach*lift;
    }

    /** The adult has just drunk. Only the calf needs to reach down for a mouthful.
     * Lift from the root, uncurl the middle, then turn the tip back above the tusks. */
    private void spray(ElephantRenderState state) {
        float t=state.sprayTime;
        float dip=calf&&state.scoop?smooth(t/ElephantSprayGoal.DIP)*(1-smooth((t-14)/12F)):0;
        float start=calf?14:3;
        float fall=smooth((ElephantSprayGoal.DURATION-t)/18F);
        float up=smooth((t-start)/(ElephantSprayGoal.JET-start))*fall;
        float middle=smooth((t-start-3)/(ElephantSprayGoal.JET-start-3))*fall;
        float tip=smooth((t-start-6)/(ElephantSprayGoal.JET-start-6))*fall;
        head.y+=1.21F*dip;
        head.xRot=Mth.lerp(up,Mth.lerp(dip,head.xRot,.445F),-.23F);
        tr1.xRot=Mth.lerp(up,Mth.lerp(dip,tr1.xRot,-.675F),-1.16F);
        tr2.xRot=Mth.lerp(middle,Mth.lerp(dip,tr2.xRot,-.06F),-1.50F);
        tr3.xRot=Mth.lerp(tip,Mth.lerp(dip,tr3.xRot,.02F),-1.13F);
        earL.yRot+=.19F*up;
        earR.yRot-=.19F*up;
    }

    // ---------------------------------------------------------------------------------------------------- the pick's poser, term for term
    /** The pick's walk ({@code t} is its cycle). {@code amble} adds the new pose's own extras after the picked terms. */
    private void walk(float t,boolean amble,float k) {
        body.xRot=rx(body)+sin(t)*.006F;
        body.y=ypos(body)+Math.abs(sin(t))*.3F*k;
        // lateral sequence: hind left, fore left, hind right, fore right, a quarter apart; the swing is small enough that one foot is always down.
        float amp=calf?CALF_WALK_AMP:WALK_AMP;
        hl.xRot=rx(hl)+amp*sin(t);
        fl.xRot=rx(fl)+amp*sin(t-1.57F);
        hr.xRot=rx(hr)+amp*sin(t-3.14F);
        fr.xRot=rx(fr)+amp*sin(t-4.71F);
        head.xRot=rx(head)+sin(t*2)*.03F;
        float fan=sin(t*2+.6F)*.16F;
        earL.yRot=earY+fan;earR.yRot=-(earY+fan);
        tr1.xRot=rx(tr1)+sin(t)*.09F;tr2.xRot=rx(tr2)+sin(t-.8F)*.09F;
        tr3.xRot=rx(tr3)+sin(t-1.6F)*.08F;
        tail.xRot=rx(tail)+sin(t*2-1F)*.12F;
        if(amble) {
            // NEW (the pick drew only the walk): the same legs, carried a little higher and prouder, the ears and trunk thrown wider
            body.y+=Math.abs(sin(t))*.2F*k;
            head.xRot-=.05F;
            float more=sin(t*2+.6F)*.10F;
            earL.yRot+=more;earR.yRot-=more;
            tr1.xRot+=sin(t)*.05F-.05F;tr2.xRot+=sin(t-.8F)*.05F;tr3.xRot=rx(tr3)+sin(t-1.6F)*.06F;
            tail.xRot+=.1F;
        }
    }

    /** The pick's dig; {@code phase} is its loop phase (0 to 1), here the progress of the server's dig. */
    private void dig(float phase) {
        float t=phase*Mth.TWO_PI;
        body.xRot=rx(body)+sin(t)*.006F;
        float d=smooth(phase<.2F?phase/.2F:phase>.8F?(1F-phase)/.2F:1F);
        float scrape=sin((phase-.2F)/.6F*(float)Math.PI*4F)*(phase>.2F&&phase<.8F?1F:0F);
        head.xRot=rx(head)+d*.25F;
        tr1.xRot=rx(tr1)-d*.75F+scrape*.03F;
        tr2.xRot=rx(tr2)+d*.05F+scrape*.05F;
        tr3.xRot=rx(tr3)+scrape*.06F;
        float ear=sin(t*3)*.04F;
        earL.yRot=earY-.1F*d+ear;earR.yRot=-(earY-.1F*d+ear);
        fl.xRot=rx(fl)-d*.05F+(scrape>0F?scrape*.28F:0F);
        tail.xRot=rx(tail)+sin(t*2)*.1F;
    }

    /** The pick's idle (its default branch), {@code t} the pick's idle phase. */
    private void idle(float t) {
        body.xRot=rx(body)+sin(t)*.006F;
        float fan=sin(t*2)*.12F+Math.max(0F,sin(t))*.1F;
        earL.yRot=earY+fan;earR.yRot=-(earY+fan*.85F-.02F);
        tr1.xRot=rx(tr1)+sin(t)*.07F;tr2.xRot=rx(tr2)+sin(t-.9F)*.07F;
        tr3.xRot=rx(tr3)+sin(t-1.8F)*.07F;
        head.xRot=rx(head)+sin(t+.8F)*.02F;
        tail.xRot=rx(tail)+sin(t*2-1F)*.12F;
    }

    // ---------------------------------------------------------------------------------------------------- the poses the pick never drew
    /** Touch twice, lift a taste to the lip, then relax back into the current idle swing. */
    private void salt(ElephantRenderState s) {
        if(s.scale>=1&&Math.abs(s.saltHeight-ElephantSaltGoal.TUSK_HEIGHT)<1F) {
            scrape(s);
            return;
        }
        float t=s.saltTime;
        float active=smooth(t/ElephantSaltGoal.FIRST)*smooth((ElephantSaltGoal.DURATION-t)/11F);
        float curl=smooth((t-ElephantSaltGoal.SECOND-2F)/16F);
        float lift=1.5F*Math.abs(sin((t-ElephantSaltGoal.FIRST)*Mth.PI/(ElephantSaltGoal.SECOND-ElephantSaltGoal.FIRST)));
        boolean wall=s.saltHeight>.65F;
        float high=Math.clamp((s.saltHeight-3F)/16F,0,1);
        float pitch=wall?.35F-.25F*high:.25F;
        float y=wall?-6F-4F*high:-8F;
        // Undo head rotation and scale before solving the eleven-pixel base and the
        // extended distal pair. At a wall the elbow bends down, at a shelf it bends out.
        float dy=24F-s.saltHeight-y-(wall?0:lift+.5F);
        // Leave the width of the tilted tip between its centreline and the salt.
        float dz=-s.saltReach-head.z+(wall?lift+1.27F-.73F*high:0);
        float dip=active*active*active;
        float raise=smooth((t-ElephantSaltGoal.SECOND-1F)/7F);
        head.y=Mth.lerp(dip,head.y,Mth.lerp(raise,y,ypos(head)));
        head.xRot=Mth.lerp(dip,head.xRot,Mth.lerp(raise,pitch,.15F));
        reach(pitch,dy,dz,wall,active,curl);
    }

    private void reach(float pitch,float dy,float dz,boolean wall,float active,float curl) {
        float c=Mth.cos(pitch),sn=Mth.sin(pitch);
        float down=(dy*c+dz*sn)/head.yScale-tr1.y;
        float back=(dz*c-dy*sn)/head.zScale-tr1.z;
        float base=tr2.y,end=tr3.y+9F*tr3.yScale;
        float bend=(float)Math.acos(Math.clamp((down*down+back*back-base*base-end*end)/(2*base*end),-1,1));
        if(wall) bend=-bend;
        float reach=(float)(Math.atan2(back,down)-Math.atan2(end*Mth.sin(bend),base+end*Mth.cos(bend)));
        tr1.xRot=Mth.lerp(active,tr1.xRot,Mth.lerp(curl,reach,-.55F));
        tr2.xRot=Mth.lerp(active,tr2.xRot,Mth.lerp(curl,bend,1.24F));
        tr3.xRot=Mth.lerp(active,tr3.xRot,curl*2.06F);
    }

    /** Fold the trunk clear, rake twice with the tusks, then bring the tip to the lip. */
    private void scrape(ElephantRenderState s) {
        float t=s.saltTime,first=ElephantSaltGoal.FIRST,second=ElephantSaltGoal.SECOND;
        float work=smooth(t/(first-4))*smooth((ElephantSaltGoal.DURATION-t)/11F);
        float taste=smooth((t-second-3)/13F);
        float stroke=smooth((t-first+3)/6F)-smooth((t-first-3)/6F)+smooth((t-second+3)/6F);
        float recoil=smooth((t-first-2)/4F)*smooth((second-2-t)/4F);
        head.xRot=Mth.lerp(work,head.xRot,Mth.lerp(taste,-.57F+.29F*stroke,.15F));
        // The leading corner of the pitched tusk reaches 50.9 px. Take up only the
        // last fraction of a step at the shoulders, easing back between scrapes.
        float brace=smooth(t/5F)*smooth((second+12-t)/6F);
        head.z+=brace*(51F-s.saltReach+1.65F*recoil);
        head.y-=.8F*recoil;
        tr1.xRot=Mth.lerp(work,tr1.xRot,Mth.lerp(taste,.40F,-.55F));
        tr2.xRot=Mth.lerp(work,tr2.xRot,Mth.lerp(taste,.44F,1.24F));
        tr3.xRot=Mth.lerp(work,tr3.xRot,Mth.lerp(taste,1.55F,2.06F));
    }

    /** Curl from ground to the lower lip. The calf's 3/2/3 links need a shallower hook than the adult's 11/9/9. */
    private void curlToLip(float amount) {
        tr1.xRot=Mth.lerp(amount,rx(tr1)-.30F,calf?-.40F:-.55F);
        tr2.xRot=Mth.lerp(amount,rx(tr2)-.15F,calf?.65F:1.24F);
        tr3.xRot=Mth.lerp(amount,rx(tr3)+.05F,calf?1.86F:2.06F);
    }

    /** Each runs on top of {@link #idle}'s channels (the pick's idle), so a pose that leaves a part alone leaves the pick's idle on it. */
    private void extras(ElephantRenderState s,ElephantRenderState.Pose pose,float k) {
        float age=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        switch(pose) {
            case DRINK->{
                // the trunk curls back under the chin to the mouth, the head a little low: held, the ears alive
                head.xRot+=.12F;
                curlToLip(1);
                tr3.xRot+=.035F*sin(age*.12F+own);
                earL.yRot=earY-.05F+.04F*sin(age*.08F+own);earR.yRot=-(earY-.05F+.04F*sin(age*.08F+own+1F));}
            case BROWSE->{
                // the trunk reaches and tears (head down, trunk forward to the ground), then curls to the mouth, over and over
                float c=smooth(.5F+.5F*sin(age*.09F+own));      // 0 reach, 1 to the mouth
                head.xRot=rx(head)+Mth.lerp(c,calf?.18F:.115F,.10F);
                curlToLip(c);
                earL.yRot=earY+.06F*sin(age*.1F+own);earR.yRot=-(earY+.06F*sin(age*.1F+own+1F));}
            case PUSH->{
                // head to the trunk of the tree, the trunk held out in front of the face and hooked (it was tucked back between the forelegs, which hid it: the trunk is 6 wide and the
                // gap between the forelegs 4), the forelegs braced and the hind legs driving: progress is the server's push
                float g=smooth(s.pushPhase<.2F?s.pushPhase/.2F:s.pushPhase>.85F?(1F-s.pushPhase)/.15F:1F);
                float heave=g*(.5F+.5F*sin(s.pushPhase*Mth.TWO_PI*5F));
                head.xRot+=(calf?.18F:.28F)*g;
                head.y+=1F*g;
                tr1.xRot=rx(tr1)-.7F*g;tr2.xRot=rx(tr2)+.45F*g;tr3.xRot=rx(tr3)+.6F*g;
                body.xRot+=.03F*g+.01F*heave;
                fl.xRot=rx(fl)+.1F*g;fr.xRot=rx(fr)+.07F*g;
                hl.xRot=rx(hl)-.16F*g-.04F*heave;hr.xRot=rx(hr)-.12F*g-.05F*heave;
                earL.yRot=earY+.04F*g*sin(age*.2F+own);earR.yRot=-(earY+.04F*g*sin(age*.2F+own+1F));}
            case RING->{
                // the herd's ring round the calves: ears spread, head up, the trunk raised to scent and sway, a fore foot shifting
                float sway=sin(age*.07F+own);
                head.xRot-=.12F;
                tr1.xRot=rx(tr1)-.7F+.08F*sway;tr2.xRot=rx(tr2)-.4F+.08F*sin(age*.07F+own-.8F);tr3.xRot=rx(tr3)-.3F;
                float spread=.5F+.05F*sin(age*.11F+own);
                earL.yRot=earY+spread;earR.yRot=-(earY+spread-.03F);
                fl.xRot=rx(fl)-.06F*Math.max(0F,sin(age*.05F+own));
                body.xRot-=.01F;}
            case MOCK_CHARGE->{
                // the tell: ears flung wide, head up, the trunk raised high, a fore foot pawing
                float g=smooth(s.tellProgress);
                float shake=sin(age*.9F);
                head.xRot-=.18F*g;
                tr1.xRot=rx(tr1)-2.2F*g+.03F*shake*g;tr2.xRot=rx(tr2)-.25F*g;tr3.xRot=rx(tr3)-.25F*g;
                earL.yRot=earY+.6F*g+.03F*shake;earR.yRot=-(earY+.6F*g-.03F*shake);
                fl.xRot=rx(fl)-.2F*g*Math.max(0F,sin(age*.35F))*(calf?1.4F:1F);
                tail.xRot+=.3F*g;}
            case SLEEP->{
                // asleep on its feet: head hung low (lowered, not lifted), ears still and laid against the head, the trunk curled so its tip rests on the ground, a slow deep breath, one hind foot rested
                float slow=sin(age*.045F+own);
                body.y+=.12F*slow*k;
                head.xRot=rx(head)+.14F;head.y+=(calf?.9F:2F)+.06F*slow;
                earL.yRot=earY-.25F;earR.yRot=-(earY-.22F);
                tr1.xRot=rx(tr1)+.02F;tr2.xRot=rx(tr2)+(calf?.25F:.205F);tr3.xRot=rx(tr3)+.5F;
                tail.xRot=rx(tail)+.05F+.03F*slow;
                // Compensate for the drop of each tilted foot's lowest corner.
                hl.xRot=rx(hl)-.07F;hl.y-=calf?.12F:.31F;
                fr.xRot=rx(fr)+.02F;fr.y-=calf?.04F:.09F;}
            default->{}
        }
    }
}
