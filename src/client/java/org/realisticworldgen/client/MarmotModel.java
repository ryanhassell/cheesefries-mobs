package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.realisticworldgen.fabric.fauna.Marmot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** PF-D1c. THE MARMOT, the judge-passed look B "golden" (11 parts) and its pup (9 parts), FROZEN: every box, pivot, rest rotation, deformation, texture origin and the 64 x 32
 *  size below is the candidate's {@code MarmotCandidates} B and B_YOUNG row for row (art/marmot/MarmotCandidates.java, the studio source of pf/marmot-art
 *  round 7), and {@code MarmotInstallTests.theInstallIsThePick} reads that file and compares them. The install changes nothing of the look.
 *  <pre>
 *   adult (11): body 5x4x6 > belly 6x4x4 (the seat), head 4x4x3 > muzzle 2x2x2, ear_r/l 1x1x1 | tail 2x2x3 | leg_fr/fl 2x3x2 (children of the body) | leg_hr/hl 2x3x2 (the hips' own)
 *   pup (9):    body 4x3x3 > belly 5x2x2, head 3x3x3 > muzzle 1x1x1 | tail 1x1x2 | leg_fr/fl 1x2x1 > | leg_hr/hl 1x2x1  (its layer is already half a marmot: no age scale on top)
 *  </pre>
 *  The motion is the pick's poser (idle, walk, graze, sentinel, whistle, bolt) carried onto the render contract {@link MarmotRenderState}: the rise on ONE hinge at
 *  the hips (body up 90 degrees and SEATED, belly, both hind feet and the tail on the ground, fore legs on the chest), which the renderer eases from the server's
 *  state. Every part is a rigid box on a hinge; nothing is scaled in the animation. */
public final class MarmotModel extends EntityModel<MarmotRenderState> {
    public static final int TEX_W=64,TEX_H=32;

    /** name, parent, texture origin, box (x0,x1,h0,h1,z0,z1 absolute; h is height above the ground), pivot (x,h,z absolute), rotation degrees, deformation. */
    public record P(String name,String parent,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,
                    float px,float ph,float pz,float rx,float ry,float rz,float def) {}
    private static P p(String n,String par,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,
                       float px,float ph,float pz,float rx,float ry,float rz,float def) {
        return new P(n,par,u,v,x0,x1,h0,h1,z0,z1,px,ph,pz,rx,ry,rz,def);
    }

    /** MarmotCandidates.B. */
    public static final P[] ADULT_ROWS = {
        p("body","",0,0, -2.5F,2.5F,2,6,-2,4, 0,2,4, 0,0,0, 0),
        p("belly","body",22,0, -3,3,1,5,.25F,4.25F, 0,2,4, 0,0,0, -.02F),
        p("head","body",42,0, -2,2,2.5F,6.5F,-4,-1, 0,4.5F,-1.5F, 0,0,0, .02F),
        p("muzzle","head",0,10, -1,1,2.75F,4.75F,-5,-3, 0,3.75F,-3, 0,0,0, 0),
        p("ear_r","head",8,10, -2.25F,-1.25F,6,7,-3,-2, -1.75F,6,-2.5F, 0,0,-10, -.02F),
        p("ear_l","head",12,10, 1.25F,2.25F,6,7,-3,-2, 1.75F,6,-2.5F, 0,0,5, -.02F),
        p("tail","body",16,10, -1,1,2.5F,4.5F,3.75F,6.75F, 0,3.5F,3.75F, -15,0,0, 0),
        p("leg_fr","body",0,15, -2.25F,-.25F,0,3,-1.75F,.25F, -1.25F,3,-.75F, 0,0,0, -.02F),
        p("leg_fl","body",8,15, .25F,2.25F,0,3,-1.75F,.25F, 1.25F,3,-.75F, 0,0,0, -.02F),
        p("leg_hr","",16,15, -2.75F,-.75F,0,3,1.75F,3.75F, -1.75F,3,2.75F, 0,0,0, -.02F),
        p("leg_hl","",24,15, .75F,2.75F,0,3,1.75F,3.75F, 1.75F,3,2.75F, 0,0,0, -.02F)};

    /** MarmotCandidates.B_YOUNG. */
    public static final P[] YOUNG_ROWS = {
        p("body","",0,0, -2,2,1,4,-1,2, 0,1,2, 0,0,0, 0),
        p("belly","body",14,0, -2.5F,2.5F,.75F,2.75F,.25F,2.25F, 0,1,2, 0,0,0, -.02F),
        p("head","body",28,0, -1.5F,1.5F,1.5F,4.5F,-3,0, 0,3,-.5F, 0,0,0, .02F),
        p("muzzle","head",40,0, -.5F,.5F,1.75F,2.75F,-3.5F,-2.5F, 0,2.25F,-2.5F, 0,0,0, 0),
        p("tail","body",44,0, -.5F,.5F,2,3,1.5F,3.5F, 0,2.5F,1.5F, -15,0,0, 0),
        p("leg_fr","body",50,0, -1.75F,-.75F,0,2,-.75F,.25F, -1.25F,2,-.25F, 0,0,0, -.02F),
        p("leg_fl","body",54,0, .75F,1.75F,0,2,-.75F,.25F, 1.25F,2,-.25F, 0,0,0, -.02F),
        p("leg_hr","",58,0, -1.75F,-.75F,0,2,.75F,1.75F, -1.25F,2,1.25F, 0,0,0, -.02F),
        p("leg_hl","",0,6, .75F,1.75F,0,2,.75F,1.75F, 1.25F,2,1.25F, 0,0,0, -.02F)};

    /** The pick's layer builder, unchanged. */
    public static LayerDefinition layer(P[] rows) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            P par=r.parent().isEmpty()?null:abs.get(r.parent());
            float ox=par==null?0:par.px(),oh=par==null?0:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x0()-r.px(),-(r.h1()-r.ph()),r.z0()-r.pz(),
                    r.x1()-r.x0(),r.h1()-r.h0(),r.z1()-r.z0(),new CubeDeformation(r.def()));
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px()-ox,(par==null?24:0)-(r.ph()-oh),r.pz()-oz,(float)Math.toRadians(r.rx()),
                            (float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
            abs.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS);}
    public static LayerDefinition createYoungLayer() {return layer(YOUNG_ROWS);}

    // ---------------------------------------------------------------- the rig

    /** The walk position to radians of leg swing (one stride per about 9.4 units of position at .67). */
    public static final float WALK_RATE=.6662F;
    /** The walk speed (0 to 1, the game's) from which it is a bolt, not a walk. */
    public static final float BOLT_AT=.65F;
    /** The depth a hidden marmot sinks, model units. */
    public static final float SINK_DEPTH=8F;

    private final boolean young;
    private final ModelPart body,head,tail,fl,fr,hl,hr,earR,earL,belly;
    private final float hip,bellyZ0,body0,bodyY0,bodyZ0,head0,headY0,tail0,fl0,fr0,hl0,hr0,fy0,fz0,hy0,hz0,er0,el0,ty0,tz0,hlY0,hrY0,hrZ0,rootY0;
    private final float[] headT,tailT,flT,frT;
    private static final ModelPart NONE=new ModelPart(List.of(),Map.of());
    private static ModelPart opt(ModelPart p,String n) {return p.hasChild(n)?p.getChild(n):NONE;}
    private static final float UP=(float)Math.toRadians(90),CU=(float)Math.cos(UP),SU=(float)Math.sin(UP);

    public MarmotModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        hip=young?1F:2F;
        body=root.getChild("body");head=body.getChild("head");tail=body.getChild("tail");
        earR=opt(head,"ear_r");earL=opt(head,"ear_l");belly=opt(body,"belly");
        fl=body.getChild("leg_fl");fr=body.getChild("leg_fr");hl=root.getChild("leg_hl");hr=root.getChild("leg_hr");
        bellyZ0=belly.z;body0=body.xRot;bodyY0=body.y;bodyZ0=body.z;head0=head.xRot;headY0=head.yRot;tail0=tail.xRot;
        fl0=fl.xRot;fr0=fr.xRot;hl0=hl.xRot;hr0=hr.xRot;fy0=fl.y;fz0=fl.z;hy0=head.y;hz0=head.z;er0=earR.zRot;el0=earL.zRot;
        ty0=tail.y;tz0=tail.z;hlY0=hl.y;hrY0=hr.y;hrZ0=hr.z;rootY0=root.y;
        // The seat (the pick's rounds 2 to 7): head, fore legs and tail are put at heights above the ground and distances behind the hips of the UPRIGHT body.
        headT=at(young?4.33F:8.11F,young?1.9F:1.6F);
        tailT=at(young?.5F:1F,young?2.8F:3.6F);
        flT=at(young?3.5F:6.2F,young?.4F:-1.15F);
        frT=at(young?3.0F:5.2F,young?.4F:-1.15F);
    }
    /** A child pivot wanted h units above the ground and z units behind the hips of the UPRIGHT body (seat 0), as that child's y and z in the body's frame. */
    private static float[] at(float h,float z) {return new float[]{-(h*CU+z*SU),-h*SU+z*CU};}

    private static float ramp(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}

    public ModelPart body() {return body;}
    public boolean isYoung() {return young;}

    // ---------------------------------------------------------------- the animation

    @Override public void setupAnim(MarmotRenderState s) {
        super.setupAnim(s);
        float ind=s.individual,t=s.ageInTicks;
        float stand=Math.max(0F,Math.min(1F,s.stand)),sink=Math.max(0F,Math.min(1F,s.sink));
        float speed=Math.min(1F,s.walkAnimationSpeed*1.6F),pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby)*WALK_RATE;
        boolean bolt=s.walkAnimationSpeed>=BOLT_AT,walk=!bolt&&s.walkAnimationSpeed>=.04F&&stand<.05F;
        boolean graze=s.work==Phase.GRAZE&&!walk&&!bolt;
        float breathT=t*6.2832F/(80F*(1F+.1F*ind))+ind*6.28F;
        float s1=stand;
        // The rise: body up 90 degrees on the hips and dropped until its rear face lies on the ground.
        float drop=hip,slide=young?1.35F:1.25F,sw=0F,pair=1F;
        if(walk) sw=(float)Math.sin(pos)*.26F*speed;
        if(bolt) {sw=(float)Math.sin(pos)*.35F;pair=-1F;}
        body.xRot=body0-UP*s1;
        body.y=bodyY0+drop*s1;
        body.z=bodyZ0-slide*s1;
        if(belly!=NONE) belly.z=bellyZ0-.25F*s1;
        float breath=(float)Math.sin(breathT)*.03F*(1F-s1)*(walk||bolt?.3F:1F);
        body.xRot+=breath;
        if(bolt) {body.xRot+=(float)Math.sin(pos*2)*.12F;body.y=bodyY0-Math.abs((float)Math.sin(pos))*1.0F;}
        body.zRot=walk?(float)Math.sin(pos)*.05F*speed:0F;
        float down=graze?(.5F+.5F*(float)Math.sin(t*6.2832F/(70F*(1F+.1F*ind))+ind*6F))*.55F:0F;
        float whistle=s.work==Phase.WHISTLE?.26F*s1:0F;
        head.xRot=head0+UP*s1-whistle+down+(float)Math.sin(breathT)*.03F+(graze?(float)Math.sin(t*.6F)*.05F:0F);
        head.y=hy0+(headT[0]-hy0)*s1;head.z=hz0+(headT[1]-hz0)*s1;
        // The head leads a turn (the game's head yaw) in the field, and sweeps slowly on watch.
        float look=(float)Math.toRadians(Math.max(-35F,Math.min(35F,s.yRot)));
        head.yRot=headY0+(s.work==Phase.SENTRY?(float)Math.sin(t*6.2832F/240F+ind*6F)*.8F*s1:look*(1F-s1)+(float)Math.sin(breathT*.7F)*.1F);
        fl.xRot=fl0+UP*s1+sw+(graze?-.15F*down:0F);fr.xRot=fr0+UP*s1-sw*pair+(graze?-.15F*down:0F);
        fl.y=fy0+(flT[0]-fy0)*s1;fl.z=fz0+(flT[1]-fz0)*s1;
        fr.y=fy0+(frT[0]-fy0)*s1;fr.z=fz0+(frT[1]-fz0)*s1;
        // The hind legs fold forward and lie flat; the hip comes down exactly as far as the turning leg needs.
        float sit=UP,fold=sit*s1,legLen=young?2F:3F,legHalf=young?.5F:1F;
        hl.xRot=hl0-sw-sit*s1;hr.xRot=hr0+sw*pair-sit*s1;
        float sinkLeg=legLen-(legLen*(float)Math.cos(fold)+legHalf*(float)Math.sin(fold));
        hl.y=hlY0+sinkLeg;hr.y=hrY0+sinkLeg;hr.z=hrZ0-(young?.25F:.5F)*s1;
        if(walk||bolt) {
            float a=Math.abs(sw),lift=Math.max(0F,legLen*(float)Math.cos(a)+legHalf*(float)Math.sin(a)-legLen);
            float roll=Math.abs(body.zRot)*(young?1.75F:2.75F);
            hl.y-=lift;hr.y-=lift;fl.y-=lift+roll;fr.y-=lift+roll;
        }
        tail.xRot=tail0+(UP-tail0)*s1+(bolt?.9F:0F)+(float)Math.sin(breathT*2)*.08F*(1F-s1)+(walk?(float)Math.sin(pos*2)*.1F*speed:0F);
        tail.y=ty0+(tailT[0]-ty0)*s1;tail.z=tz0+(tailT[1]-tz0)*s1;
        if(earR!=NONE) {earR.zRot=er0+(s.work==Phase.IDLE&&!walk&&!bolt?(float)Math.max(0,Math.sin(t*.19F+ind*9F))*.15F:0F);earL.zRot=el0;}
        // A quick shake from nose to tail on emerging from loose spoil. Never delay flight or a warning.
        if(s.dustAge>0&&s.dustAge<Marmot.DUST_TICKS&&!young&&!walk&&!bolt
                &&stand==0&&sink==0&&s.work==Phase.IDLE&&s.warningAge==0) {
            float age=s.dustAge;
            float strength=ramp(age/3)*(1-ramp((age-10)/(Marmot.DUST_TICKS-10)));
            float shake=(float)Math.sin(age*1.15F)*strength;
            head.zRot=.29F*shake;
            head.yRot+=.19F*shake;
            earR.zRot+=.23F*shake;
            earL.zRot+=.23F*shake;
            tail.yRot=.46F*strength*(float)Math.sin((age-2)*1.15F);
        }
        // A listener breaks off grazing. The head comes up first, then the tail flags.
        // The hindquarters, feet and stride stay free to bolt on the same tick.
        if(s.warningAge>0&&sink==0&&stand==0&&s.work!=Phase.WHISTLE&&s.work!=Phase.SENTRY) {
            float age=s.warningAge;
            float alert=ramp(age/3F)*(1-ramp((age-7)/(Marmot.LISTEN_TICKS-7F)));
            float flag=ramp((age-1)/4F)*(1-ramp((age-6)/(Marmot.LISTEN_TICKS-6F)));
            head.xRot-=(down+(young?.41F:.34F))*alert;
            tail.xRot+=(bolt?.22F:.80F)*flag;
            if(earR!=NONE) {
                earR.zRot+=.24F*alert;
                earL.zRot-=.24F*alert;
            }
        }
        // Under the ground: the whole marmot sinks (a hidden one is drawn inside its mouth's block).
        root().y=rootY0+sink*SINK_DEPTH;
    }

    /** The poses the model tells apart (the render state's work, aliased). */
    public static final class Phase {
        private Phase() {}
        public static final org.realisticworldgen.fabric.fauna.Marmot.Work IDLE=org.realisticworldgen.fabric.fauna.Marmot.Work.IDLE,
                GRAZE=org.realisticworldgen.fabric.fauna.Marmot.Work.GRAZE,SENTRY=org.realisticworldgen.fabric.fauna.Marmot.Work.SENTRY,
                WHISTLE=org.realisticworldgen.fabric.fauna.Marmot.Work.WHISTLE;
    }
}
