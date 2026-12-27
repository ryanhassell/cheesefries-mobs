package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.fauna.Giraffe;
import org.realisticworldgen.fabric.fauna.GiraffeBrowseLessonGoal;

import java.util.ArrayList;
import java.util.HashMap;

public final class GiraffeModel extends EntityModel<GiraffeRenderState> {
    public static final int TEX_W=128,TEX_H=88;
    /** The calf's scale, its neck's, its head's and its ossicones' (the candidates' CALF, CALF_NECK, CALF_HEAD, CALF_NUB). */
    public static final float CALF=.46F,CALF_NECK=.8F,CALF_HEAD=1.08F,CALF_NUB=.45F;

    /** name ("+" = one more cube on the part before it), parent, u, v, pivot (x, height above ground, z), box origin from the pivot in model axes (y down),
     *  size, rotation x, y, z in degrees, the inflation of the cube. */
    public record P(String name,String parent,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,
                    float rx,float ry,float rz,float gx,float gy,float gz) {}
    private static P p(String n,String par,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,
                       float rx,float ry,float rz) {
        return new P(n,par,u,v,px,ph,pz,bx,by,bz,w,h,d,rx,ry,rz,0,0,0);
    }
    private static P cube(int u,int v,float bx,float by,float bz,int w,int h,int d,float grow) {
        return new P("+","",u,v,0,0,0,bx,by,bz,w,h,d,0,0,0,grow,grow,grow);
    }

    /** The accepted look A, GiraffeCandidates rows (the cow, the bull and the calf). */
    public static final P[] ROWS = {
        p("body","",0,0, 0,30,0, -6,-6,-11, 12,12,22, 0,0,0),
        new P("+","",0,66, 0,0,0, -5.5F,-9,-16F, 11,12,6, 0,0,0, -.8F,0,0),
        new P("shoulder","body",68,0, 0,36,1, -4.5F,0,-15, 9,8,16, -34,0,0, -.3F,0,0),
        new P("neck_base","body",64,34, 0,36,-9, -5,-13,-4.75F, 10,16,9, 25,0,0, -.6F,.55F,.3F),
        new P("neck_mid","neck_base",54,66, 0,47,-11, -3.5F,-12,-2.0F, 7,14,7, 0,0,0, .4F,.9F,.95F),
        new P("neck_top","neck_mid",34,66, 0,57,-11, -2.5F,-10,-1.25F, 5,12,5, 0,0,0, .9F,.9F,1.6F),
        new P("head","neck_top",102,34, 0,65,-12.2F, -3,-3.25F,-3, 6,5,6, -13,0,0, .5F,.5F,.5F),
        cube(68,24, -2,-2,-7, 4,4,5, 0),
        cube(86,24, -2,.25F,-5, 4,4,6, -.1F),
        p("ossicone_r","head",106,24, -1.5F,68.75F,-11.2F, -.5F,-3,-.5F, 1,4,1, -10,0,-4),
        p("ossicone_l","head",110,24, 1.5F,68.75F,-11.2F, -.5F,-3,-.5F, 1,4,1, -10,0,2),
        p("ear_r","head",106,29, -3.5F,67.25F,-9.7F, -3,0,-.5F, 3,2,1, 0,38,-24),
        p("ear_l","head",120,27, 3.5F,67.25F,-9.7F, 0,0,-.5F, 3,2,1, 0,-38,19),
        p("tail","",120,0, 0,35,10.5F, -.5F,0,-.5F, 1,10,1, 8,0,0),
        cube(114,27, -1,10,-.5F, 2,5,1, 0),
        p("leg_fr","",0,34, -3.75F,26,-7.5F, -2,-2,-2, 4,28,4, 0,0,0),
        p("leg_fl","",16,34, 3.75F,26,-7.5F, -2,-2,-2, 4,28,4, 0,0,0),
        p("leg_hr","",32,34, -3.75F,24,8, -2,-2,-2, 4,26,4, 0,0,0),
        p("leg_hl","",48,34, 3.75F,24,8, -2,-2,-2, 4,26,4, 0,0,0)};

    /** The layer of the look at its authored size (one layer for the cow, the bull and the calf; the calf is scaled in the pose). */
    public static LayerDefinition layer(P[] rows,int texW,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var at=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(int i=0;i<rows.length;i++) {
            P r=rows[i];
            if(r.name().equals("+")) continue;
            var boxes=new ArrayList<P>();
            boxes.add(r);
            for(int j=i+1;j<rows.length&&rows[j].name().equals("+");j++) boxes.add(rows[j]);
            P par=r.parent().isEmpty()?null:at.get(r.parent());
            float ox=par==null?r.px():r.px()-par.px(),oy=par==null?24F-r.ph():par.ph()-r.ph(),oz=par==null?r.pz():r.pz()-par.pz();
            var cubes=CubeListBuilder.create();
            for(P b:boxes) cubes.texOffs(b.u(),b.v()).addBox(b.bx(),b.by(),b.bz(),b.w(),b.h(),b.d(),new CubeDeformation(b.gx(),b.gy(),b.gz()));
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,PartPose.offsetAndRotation(ox,oy,oz,rad(r.rx()),rad(r.ry()),rad(r.rz()))));
            at.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,texW,texH);
    }
    public static LayerDefinition createBodyLayer() {return layer(ROWS,TEX_W,TEX_H);}

    private static float rad(float d) {return d*(float)Math.PI/180F;}
    private static float sin(float x) {return (float)Math.sin(x);}
    private static float clamp(float v,float lo,float hi) {return Math.max(lo,Math.min(hi,v));}
    private static float smooth(float x) {x=clamp(x,0F,1F);return x*x*(3F-2F*x);}

    // ---------------------------------------------------------------- the gaits

    /** The PACE (both legs of a side together), a foot down for .6 of the cycle; 32 units of ground a cycle: the candidates' own. */
    public static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.PACE,.6F,32F);
    /** The gallop (drawn here, the look never drew it): four beats gathered in two couplets, 88 units of ground a cycle (about 5.5 blocks). */
    public static final Gait.Cycle GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,88F);
    /** The cycle the calf measures its walk position in: the same gait over {@link #CALF} of the ground (its model is scaled, so its feet travel
     *  {@link #CALF} as far in the world), while the foot paths below stay in the model's own cow-sized frame. */
    public static Gait.Cycle forCalf(Gait.Cycle cycle,boolean calf) {return calf?cycle.scaled(CALF):cycle;}

    // ---------------------------------------------------------------- the rig

    private final boolean calf;
    private final Gait.Cycle walkGait;
    private final ModelPart body,base,mid,top,head,earR,earL,tail,fl,fr,hl,hr,ossR,ossL;
    private final float bodyY0,legY0,hindY0,foreZ0,hindZ0,tailY0,tail0,earR0,earL0,earRy,earLy,oR0,oL0,rootY0;
    private final float foreLen=26F,hindLen=24F,foreZ=7.5F,hindZ=8F;
    private final float base0=25F,mid0=0F,top0=0F,head0=-13F;   // the neck is straight at rest (one throat plane); the head keeps its 13 degrees
    private final Gait.Foot foot=new Gait.Foot();

    public GiraffeModel(ModelPart root,boolean calf) {this(root,calf,PACE);}
    /** The walk's gait is a parameter only so a test can put the diagonal trot in and watch the same-side check fail (the H9 fixture). */
    GiraffeModel(ModelPart root,boolean calf,Gait.Cycle walk) {
        super(root);
        this.calf=calf;this.walkGait=walk;
        body=root.getChild("body");base=body.getChild("neck_base");mid=base.getChild("neck_mid");top=mid.getChild("neck_top");head=top.getChild("head");
        earR=head.getChild("ear_r");earL=head.getChild("ear_l");ossR=head.getChild("ossicone_r");ossL=head.getChild("ossicone_l");
        tail=root.getChild("tail");fl=root.getChild("leg_fl");fr=root.getChild("leg_fr");hl=root.getChild("leg_hl");hr=root.getChild("leg_hr");
        bodyY0=body.y;legY0=fl.y;hindY0=hl.y;foreZ0=fl.z;hindZ0=hl.z;tailY0=tail.y;
        tail0=tail.xRot;earR0=earR.zRot;earL0=earL.zRot;earRy=earR.yRot;earLy=earL.yRot;oR0=ossR.xRot;oL0=ossL.xRot;rootY0=root.y;
    }
    public boolean isCalf() {return calf;}

    /** One rigid leg of the pace: the sole follows {@link Gait#path}, the leg points at it ({@link Gait#solveOne}) and the hip slides along the line of the leg
     *  inside the body to make up the length. The sole of a rigid leg tilts with the leg, so the path is raised by what the low edge of the sole hangs under its
     *  middle and that edge stays on the ground through the whole stance. {@code pos} is the walk position (the baby's scale already taken out).
     *  @param index fore right 0, fore left 1, hind right 2, hind left 3 */
    private void plant(ModelPart leg,Gait.Cycle gait,int index,float pos,float length,float halfSole,float clear,float y0,float z0,float amount) {
        var phased=forCalf(gait,calf);
        float tilt=0;
        for(int i=0;i<3;i++) {
            Gait.path(foot,phased.phase(pos,index,4),gait.duty(),gait.reach(),length,clear);
            foot.down-=tilt;
            Gait.solveOne(foot,length,0);
            tilt=halfSole*Math.abs((float)Math.sin(foot.upper));
        }
        leg.xRot=foot.upper*amount;leg.y=y0+foot.slideY*amount;leg.z=z0+foot.slideZ*amount;
    }

    /** The idle channels' periods in ticks (breath, nod, tail); the individual stretches each by up to a tenth and shifts its phase. */
    public static final int[] IDLE_PERIODS={80,113,53};
    /** The loop of each held state, in ticks (the candidates' studio loops). */
    private static float period(Giraffe.Work work) {
        return switch(work) {case BROWSE_HIGH->60F;case DRINK_SPLAY->70F;case STOOP->60F;case NECK->40F;case LOOKOUT->100F;case KICK->20F;case SLEEP->160F;default->80F;};
    }

    @Override public void setupAnim(GiraffeRenderState s) {
        super.setupAnim(s);
        float ind=s.individual;
        float t=(s.ageInTicks/(period(s.work)*(1F+.1F*ind)))*(float)(Math.PI*2)+ind*6.28F;
        float b=base0,m=mid0,p=top0,h=head0,yaw=0,roll=0,rollMid=0;
        boolean stoop=s.stoop&&s.work!=Giraffe.Work.BROWSE_HIGH&&s.work!=Giraffe.Work.DRINK_SPLAY&&s.work!=Giraffe.Work.NECK&&s.work!=Giraffe.Work.KICK;
        if(calf) {
            var root=root();
            root.xScale=root.yScale=root.zScale=CALF;root.y=rootY0+24F*(1F-CALF);
            base.yScale=CALF_NECK;
            head.xScale=head.zScale=CALF_HEAD;head.yScale=CALF_HEAD/CALF_NECK;
            ossR.yScale=ossL.yScale=CALF_NUB;
        }
        boolean look=false,drinkCap=false;
        float pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby);
        float speed=Math.min(1F,s.walkAnimationSpeed*1.6F);
        switch(s.work) {
            case WALK->{
                legs(walkGait,pos,3F,speed);
                body.zRot=sin(pos*.5F)*.02F*speed;
                // the nod runs up the neck: the root leads, the middle and the top follow a little late
                float n=pos*.78F;
                b+=(4F+sin(2*n-.6F)*3F)*speed;m+=sin(2*n-1.0F)*2F*speed;p+=sin(2*n-1.4F)*2F*speed;h+=sin(2*n-.2F)*4F*speed;
            }
            case GALLOP->{
                // The rocking canter (drawn here; the look never drew it): the pairs reach in turn, the body rolls fore and aft, and the neck swings
                // against it, the head thrown forward and level and the tail up.
                legs(GALLOP,pos,3F,speed);
                float n=pos*.3F;
                body.xRot=sin(n-.9F)*.05F*speed;
                // Hold the belly over the rear hips through the paired footfalls. Ease
                // back into the rise between the last toe-off and the next touchdown.
                float phase=forCalf(GALLOP,calf).phase(pos,2,4);
                float flight=1F-GALLOP.pattern().foot(3)-GALLOP.duty();
                float tAir=clamp((phase-(float)Math.floor(phase)-GALLOP.duty())/flight,0F,1F);
                float arc=sin((float)Math.PI*tAir);
                float support=hindZ*sin(body.xRot)+.2F*speed; // .2 of overlap at full reach
                float lift=Math.abs(sin(n))*1.4F*speed;
                body.y=bodyY0-lift+Math.max(0F,support+lift)*(1F-arc*arc);
                b+=(10F+sin(n+.6F)*7F)*speed;m+=sin(n+.3F)*3F*speed;p+=sin(n)*3F*speed;h+=(sin(n-.2F)*5F+5F)*speed;
                tail.xRot=tail0-.5F*speed;
            }
            case BROWSE_HIGH->{b=7F;m=0F;p=0F;h=-38F+sin(t*4)*2F;}   // straight, no backward bend to open the throat side of a cap
            case DRINK_SPLAY->{
                // the forequarters drop about the hind hips: the body pitches, the forelegs splay to take up the drop
                float sp=rad(20F);
                body.xRot=sp;
                body.y=bodyY0+hindZ*sin(sp);                     // what the pitch would raise the hind hips by, taken out again
                float drop=(hindZ+foreZ)*sin(sp);               // the drop of the fore hips
                float splay=(float)Math.acos(clamp(1F-drop/foreLen,.3F,1F));
                fl.zRot=-splay;fr.zRot=splay;fl.y=fr.y=legY0+drop-2F*sin(splay);   // less what the low corner of the tilted sole hangs under its middle
                b=90F;m=28F+sin(t)*1.5F;p=14F;h=-75F+sin(t*2)*1.5F;drinkCap=true;
            }
            case STOOP->{b=86F;m=2F;p=0F;h=-39F+sin(t)*1F;}   // nearly level
            case NECK->{
                // the swing starts at neck_mid: the root only leans into it
                b=44F+sin(2*t)*6F;m=0F;p=2F;h=-14F;
                yaw=sin(t+.8F)*60F;roll=sin(t)*8F;rollMid=sin(t)*10F;
                body.zRot=-sin(t)*.03F;
                fl.xRot=.15F;fr.xRot=.1F;hl.xRot=-.12F;hr.xRot=-.1F;
            }
            case LOOKOUT->{b=9F;m=0F;p=0F;h=-11F;yaw=sin(t)*90F;look=true;}
            case KICK->{
                // The foreleg lift and the one kick (drawn here; the look never drew it). The tell lifts one foreleg forward over 10 ticks, the weight
                // goes back on the hind legs and the neck leans away and the head comes up; the strike snaps the leg out and it drops back.
                float lift=smooth(s.lift()),strike=s.strike();
                float out=strike<=0F?0F:strike<.3F?smooth(strike/.3F):1F-smooth((strike-.3F)/.7F);
                // The synced tell stays fully raised through the kick. Lower it with
                // the retracting stroke so the next gait does not drop a raised hoof.
                if(strike>.3F) lift=out;
                ModelPart leg=ind<.5F?fl:fr;
                leg.xRot=-(.85F*lift+.7F*out);
                leg.y=legY0-1.5F*lift-1F*out;
                body.xRot=-.04F*lift-.05F*out;
                b=base0-13F*lift-5F*out;m=-3F*lift;p=-2F*lift;h=head0-4F*lift+6F*lift-4F*out;
            }
            case SLEEP->{
                // Standing asleep (drawn here; the look never drew it): the neck sagged forward and down, the head low and heavy, the breath slow, the
                // tail still. The legs stand.
                b=55F+sin(t)*1F;m=30F;p=24F;h=-40F;   // the neck sags forward and DOWN joint by joint, the head hangs
                body.xRot=sin(t)*.006F;
            }
            default->{   // idle
                float breath=sin(s.ageInTicks*6.2832F/(IDLE_PERIODS[0]*(1F+.1F*ind))+ind*6.28F);
                b+=breath*1F;m+=sin(t-.5F)*.7F;p+=sin(t-1F)*.7F;h+=sin(t*2+.5F)*1.5F;
                body.xRot=breath*.004F;
            }
        }
        if(stoop) {   // a ceiling over the head under any other work: the neck low and nearly level, the head carried forward
            b=86F;m=2F;p=0F;h=-39F;
        }
        base.xRot=rad(clamp(b,5F,90F));mid.xRot=rad(clamp(m,-40F,40F));top.xRot=rad(clamp(p,-40F,40F));
        head.xRot=rad(clamp(h,drinkCap?-80F:-40F,45F));
        base.yRot=rad(clamp(yaw*.13F,-12F,12F));mid.yRot=rad(clamp(yaw*.19F,-30F,30F));top.yRot=rad(clamp(yaw*.19F,-30F,30F));
        head.yRot=rad(clamp(yaw*.49F,-45F,45F));
        base.zRot=rad(clamp(roll,-8F,8F));mid.zRot=rad(clamp(rollMid,-10F,10F));top.zRot=rad(clamp(rollMid,-10F,10F));
        head.zRot=rad(clamp(rollMid*1.2F,-15F,15F));
        float tailBeat=s.work==Giraffe.Work.WALK?.12F:.05F;
        if(s.work!=Giraffe.Work.GALLOP) tail.xRot=tail0+tailBeat*sin(t*2);
        tail.zRot=sin(t)*.25F*(s.work==Giraffe.Work.SLEEP?.1F:1F);
        float f=sin(t*3);
        earR.zRot=earR0-(f>.85F?.45F*(f-.85F)/.15F:0)+sin(t*2+.4F)*.05F;
        earL.zRot=earL0+(f>.9F?.45F*(f-.9F)/.1F:0)-sin(t*2)*.05F;
        earR.yRot=look?earRy-.5F:earRy;earL.yRot=earLy;
        if(s.work==Giraffe.Work.SLEEP) {earR.zRot=earR0+.25F;earL.zRot=earL0-.25F;}
        float lag=s.work==Giraffe.Work.NECK?sin(t+1.2F)*.12F:0F;
        ossR.xRot=oR0+lag;ossL.xRot=oL0+lag;
        if(!calf) {
            base.xScale=.88F; base.zScale=.92F;
            if(!stoop && s.work!=Giraffe.Work.DRINK_SPLAY && s.work!=Giraffe.Work.SLEEP) {
                top.xRot-=rad(8); head.xRot+=rad(4);
            }
            head.xScale=1.04F; head.zScale=1.13F;
            earL.xScale=earR.xScale=1.24F; earL.yScale=earR.yScale=1.06F;
            tail.yScale=1.22F; tail.xRot-=rad(2);
        }
        if(!calf&&s.work==Giraffe.Work.BROWSE_HIGH&&s.stoop) {
            // A four-block crown needs a forward reach. Keep the horns below
            // it even at bull scale, tipping the lips up for the pluck.
            float nip=s.lessonWeight()*smooth(1-Math.abs(s.lesson-GiraffeBrowseLessonGoal.PLUCK)/5);
            float lean=(s.scale>1?51.5F:39.6F)+1.8F*(1-nip);
            base.xRot=rad(lean);
            head.xRot=rad(-lean-32F+sin(t*4)*1.7F*(1-nip));
        }
        if(calf&&s.lessonWeight()>0) {
            // Watch the adult first, then stretch the last few inches and chew.
            float weight=s.lessonWeight(),time=s.lesson;
            float stretch=smooth((time-GiraffeBrowseLessonGoal.PLUCK)/13F);
            float chew=smooth((time-GiraffeBrowseLessonGoal.CATCH)/3F);
            float nod=chew*(5F+sin((time-GiraffeBrowseLessonGoal.CATCH)*1.5F)*4F);
            base.xRot+=weight*(rad(15F-8F*stretch+chew*4F)-base.xRot);
            mid.xRot*=1-weight;
            top.xRot*=1-weight;
            head.xRot+=weight*(rad(-31F-7F*stretch+nod)-head.xRot);
            body.xRot*=1-weight;
            earL.yRot-=weight*.22F;
            earR.yRot+=weight*.22F;
        }
    }

    /** The four legs of a gait at this walk position, blended with standing by how fast the animal is walking. */
    private void legs(Gait.Cycle gait,float pos,float clear,float amount) {
        plant(fr,gait,0,pos,foreLen,2F,clear,legY0,foreZ0,amount);
        plant(fl,gait,1,pos,foreLen,2F,clear,legY0,foreZ0,amount);
        plant(hr,gait,2,pos,hindLen,2F,clear,hindY0,hindZ0,amount);
        plant(hl,gait,3,pos,hindLen,2F,clear,hindY0,hindZ0,amount);
    }

}
