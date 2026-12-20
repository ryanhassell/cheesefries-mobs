package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** A compact adult with a broad, unbroken blaze. The cub has a separate neck pivot and denser skin. */
public final class BadgerModel extends EntityModel<BadgerRenderState> {
    public static final int TEX_W=64,TEX_H=32,CUB_TEX_W=64,CUB_TEX_H=64;
    /** The adult uses one model unit per texture pixel. */
    public static final float ADULT_SCALE=1F;
    /** The cub is the cub rig drawn at this scale. */
    public static final float CUB_SCALE=.375F;
    /** The walk position of a young animal runs three times as fast (vanilla's positionScale), so the cub's cycles are this much longer. */
    public static final float CUB_CYCLE=1.5F;

    /** Ground per cycle in model units (FAUNA-STANDARD 7 A3 over a hip height of 3.5). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,4.9F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,8.4F),
            RUN=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,12.6F);

    /** The four idle periods in ticks (a breath, an ear flick, a tail drift, a glance) and the dig's stroke clock. */
    public static final int BREATH=48,EAR=130,TAIL=90,GLANCE=170,DIG_PERIOD=40,DIG_HOLD=8;
    /** How far under the ground the body sinks at burrowed 1.0, authored units, and the pitch of the dive. */
    public static final float SINK=8.5F,CUB_SINK=17F,DIVE=.62F;
    /** The head's own share of a pitch or a yaw never passes these (radians): inside the no-gap limits of the join. */
    public static final float HEAD_MAX_PITCH=.7F,HEAD_MAX_YAW=.6F,NECK_SHARE=.4F;
    public static float sink(boolean cub) {return cub?CUB_SINK:SINK;}

    /** One box of the pick: name, parent, texture u and v, the pivot's x, HEIGHT above the ground, and z, the box's origin from the pivot
     *  (model axes, y down), its size, and the pivot's pitch. */
    record Row(String name,String parent,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,float rx) {}
    private static Row r(String n,String par,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,float rx) {
        return new Row(n,par,u,v,px,ph,pz,bx,by,bz,w,h,d,rx);
    }
    static final float HEAD_PITCH=.14F,TAIL_PITCH=-.52F;

    static final Row[] ADULT={
        r("core","",0,0, 0,3,-.5F, -2,-1.5F,-2.5F, 4,3,5, 0),
        r("hips","",24,0, 0,3.38F,3.42F, -3,-2,-2.5F, 6,4,5, 0),
        r("skull","",0,10, 0,2.93F,-4.12F, -2,-2,-1.16F, 4,4,2, HEAD_PITCH),
        r("snout","skull",14,10, 0,2.18F,-5.85F, -1,-1,-.63F, 2,2,1, 0),
        r("ear_r","skull",22,10, -1.68F,3.56F,-3.63F, -1,-2,-.5F, 2,2,1, -.14F),
        r("ear_l","skull",30,10, 1.68F,3.56F,-3.63F, -1,-2,-.5F, 2,2,1, 0),
        r("leg_fr","",0,16, -1.5F,3,-1, -1,0,-1, 2,2,2, 0),
        r("leg_fl","",10,16, 1.5F,3,-1, -1,0,-1, 2,2,2, 0),
        r("foot_r","leg_fr",0,22, -1.5F,1,-1, -1,0,-2.5F, 2,1,3, 0),
        r("foot_l","leg_fl",14,22, 1.5F,1,-1, -1,0,-2.5F, 2,1,3, 0),
        r("leg_hr","",20,16, -2,2,4, -1,0,-1, 2,2,2, 0),
        r("leg_hl","",30,16, 2,2,4, -1,0,-1, 2,2,2, 0),
        r("tail","",40,16, 0,3.76F,5.35F, -1,-.5F,0, 2,1,3, TAIL_PITCH)};

    static final Row[] CUB={
        r("chest","",0,17, 0,6.5F,0, -4.5F,-3.5F,-7, 9,7,8, 0),
        r("hips","",0,0, 0,6.5F,0, -5.5F,-4.5F,0, 11,8,9, 0),
        r("neck","chest",0,32, 0,6.5F,-5, -4,-3,-5, 8,6,6, 0),
        r("head","neck",34,17, 0,6.9F,-8.5F, -4,-3.5F,-5, 8,7,7, HEAD_PITCH),
        r("snout","head",40,8, 0,6.05F,-12.75F, -2,-1.5F,-3, 4,3,3, 0),
        r("ear_r","head",0,46, -2.68F,10.2F,-9.45F, -1.5F,-2,-1, 3,3,2, -.14F),
        r("ear_l","head",12,46, 2.68F,10.2F,-9.45F, -1.5F,-2,-1, 3,3,2, 0),
        r("leg_fr","",28,32, -2.5F,4,-3.5F, -1.5F,0,-1.5F, 3,4,3, 0),
        r("leg_fl","",40,32, 2.5F,4,-3.5F, -1.5F,0,-1.5F, 3,4,3, 0),
        r("leg_hr","",52,32, -3.5F,4,5.5F, -1.5F,0,-1.5F, 3,4,3, 0),
        r("leg_hl","",28,39, 3.5F,4,5.5F, -1.5F,0,-1.5F, 3,4,3, 0),
        r("tail","",48,0, 0,7.9F,8.2F, -2,-1.5F,-1, 4,3,4, TAIL_PITCH)};

    /** The pick's rows, for the tests: the adult's and the cub's. */
    static Row[] rows(boolean cub) {return cub?CUB:ADULT;}
    /** The height of the body pivot: the core's own pivot height. */
    static float bodyHeight(boolean cub) {return rows(cub)[0].ph();}

    public static LayerDefinition createBodyLayer() {return layer(ADULT,false);}
    public static LayerDefinition createCubLayer() {return layer(CUB,true);}

    private static float muzzleDepth(boolean cub) {return cub?.21F:.72F;}
    private static float muzzleHeight(boolean cub) {return cub?.05F:-.14F;}

    /** Keep the painted stripe aligned to the muzzle while changing the silhouette.
     * The adult has a low, wide chest and long digging nose. The cub has a short
     * neck and soft, high cheeks with smaller ears that sit inside the crown. */
    private static CubeDeformation profile(String part,boolean cub) {
        return switch(part) {
            case "core" -> new CubeDeformation(.44F,.34F,.56F);
            case "skull" -> new CubeDeformation(.055F,-.23F,.84F);
            case "hips" -> cub?new CubeDeformation(-.18F,-.44F,.25F):new CubeDeformation(.01F,-.13F,.33F);
            case "snout" -> new CubeDeformation(cub?.16F:.33F,muzzleHeight(cub),muzzleDepth(cub));
            case "ear_l","ear_r" -> cub?new CubeDeformation(-.32F,-.17F,-.08F):new CubeDeformation(-.29F,-.26F,.13F);
            case "chest" -> new CubeDeformation(.36F,.09F,.70F);
            case "neck" -> new CubeDeformation(-.13F,.12F,-.12F);
            case "head" -> new CubeDeformation(.22F,.19F,.08F);
            case "tail" -> cub?new CubeDeformation(-.31F,-.21F,-.24F):new CubeDeformation(-.11F,.15F,-.28F);
            default -> CubeDeformation.NONE;
        };
    }

    static LayerDefinition layer(Row[] rows,boolean cub) {
        var mesh=new MeshDefinition();
        float bodyPh=rows[0].ph();
        var defs=new java.util.HashMap<String,PartDefinition>();
        var at=new java.util.HashMap<String,Row>();
        defs.put("",mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create(),PartPose.offset(0,Gait.GROUND-bodyPh,0)));
        at.put("",new Row("body","",0,0,0,bodyPh,0,0,0,0,0,0,0,0));
        for(Row row:rows) {
            Row par=at.get(row.parent());
            float ox=row.px()-par.px();
            float oy=par.ph()-row.ph();
            float oz=row.pz()-par.pz();
            var cubes=CubeListBuilder.create().texOffs(row.u(),row.v()).addBox(row.bx(),row.by(),row.bz(),row.w(),row.h(),row.d(),
                    profile(row.name(),cub));
            defs.put(row.name(),defs.get(row.parent()).addOrReplaceChild(row.name(),cubes,PartPose.offsetAndRotation(ox,oy,oz,row.rx(),0F,0F)));
            at.put(row.name(),row);
        }
        var def=cub?LayerDefinition.create(mesh,CUB_TEX_W,CUB_TEX_H):LayerDefinition.create(mesh,TEX_W,TEX_H);
        return def.apply(MeshTransformer.scaling(cub?CUB_SCALE:ADULT_SCALE));
    }

    private final boolean cub;
    private final float k,a,bodyH,restBodyY;
    private final ModelPart body,chest,hips,neck,head,snout,tail;
    private final ModelPart[] ear=new ModelPart[2],leg=new ModelPart[4],foot=new ModelPart[4];
    /** Hip x, y (down from the body pivot) and z of the legs 0 fore-left, 1 fore-right, 2 hind-left, 3 hind-right. */
    private final float[] hipX=new float[4],hipY=new float[4],hipZ=new float[4];
    private final Gait.Foot solved=new Gait.Foot();

    /** {@code cub} is whether this root is the cub layer (the rig differs in size, so the model has to know). */
    public BadgerModel(ModelPart root,boolean cub) {
        super(root);
        this.cub=cub;
        k=cub?CUB_SCALE:ADULT_SCALE;
        a=cub?4F/3F:1F;
        bodyH=bodyHeight(cub);
        body=root.getChild("body");
        restBodyY=body.y;
        chest=body.getChild(cub?"chest":"core");
        hips=body.getChild("hips");
        neck=cub?chest.getChild("neck"):null;
        head=cub?neck.getChild("head"):body.getChild("skull");
        snout=head.getChild("snout");tail=body.getChild("tail");
        ear[0]=head.getChild("ear_l");ear[1]=head.getChild("ear_r");
        leg[0]=body.getChild("leg_fl");leg[1]=body.getChild("leg_fr");leg[2]=body.getChild("leg_hl");leg[3]=body.getChild("leg_hr");
        if(!cub) {foot[0]=leg[0].getChild("foot_l");foot[1]=leg[1].getChild("foot_r");}
        for(int i=0;i<4;i++) {hipX[i]=leg[i].x;hipY[i]=leg[i].y;hipZ[i]=leg[i].z;}
    }
    public BadgerModel(ModelPart root) {this(root,false);}

    // ---------------------------------------------------------------------------------------------------- the nose
    private static Row row(boolean cub,String name) {
        for(var row:rows(cub)) if(row.name().equals(name)) return row;
        throw new IllegalArgumentException(name);
    }
    /** THE JOIN. A whole head pitch (the rest pitch included) as the neck's share and the head's own (relative to the neck). */
    static float[] splitPitch(float whole) {
        float extra=whole-HEAD_PITCH;
        return new float[] {Math.clamp(NECK_SHARE*extra,-.45F,.45F),Math.clamp(HEAD_PITCH+(1F-NECK_SHARE)*extra,-HEAD_MAX_PITCH,HEAD_MAX_PITCH)};
    }
    /** A whole head yaw as the neck's share and the head's own. */
    static float[] splitYaw(float whole) {
        return new float[] {Math.clamp(NECK_SHARE*whole,-.45F,.45F),Math.clamp((1F-NECK_SHARE)*whole,-HEAD_MAX_YAW,HEAD_MAX_YAW)};
    }
    /** The nose tip, authored units: z (negative forward of the body pivot) and the HEIGHT above the ground, for a body lifted by {@code dy}
     *  (up) and pitched by {@code pitch} (nose-down positive) with the WHOLE head pitch {@code skullPitch}, split over the neck and the head
     *  by {@link #splitPitch}. Pure: the tests use it too. */
    static float[] nose(boolean cub,float dy,float pitch,float skullPitch) {
        Row headRow=row(cub,cub?"head":"skull"),snoutRow=row(cub,"snout");
        Row neckRow=cub?row(true,"neck"):headRow;
        float bodyPh=rows(cub)[0].ph();
        float[] sp=cub?splitPitch(skullPitch):new float[]{0,skullPitch};
        float depth=muzzleDepth(cub),height=muzzleHeight(cub);
        float y=height+(headRow.ph()-snoutRow.ph())+snoutRow.by()+snoutRow.h(),   // the snout's lowest front corner from the head pivot (y down)
                z=(snoutRow.pz()-headRow.pz())+snoutRow.bz()-depth;
        float c=Mth.cos(sp[1]),sn=Mth.sin(sp[1]);
        float y1=y*c-z*sn+(neckRow.ph()-headRow.ph()),z1=y*sn+z*c+(headRow.pz()-neckRow.pz());   // from the neck pivot
        c=Mth.cos(sp[0]);sn=Mth.sin(sp[0]);
        float y2=y1*c-z1*sn+(bodyPh-neckRow.ph()),z2=y1*sn+z1*c+neckRow.pz();                    // from the body pivot
        c=Mth.cos(pitch);sn=Mth.sin(pitch);
        float y3=y2*c-z2*sn,z3=y2*sn+z2*c;
        return new float[] {z3,bodyPh+dy-y3};
    }
    /** The skull pitch that puts the nose tip this high above the ground (bisection: the tip falls as the skull pitches down). */
    static float skullPitchFor(boolean cub,float height,float dy,float pitch) {
        float lo=-.9F,hi=1.3F;
        for(int i=0;i<24;i++) {
            float mid=(lo+hi)/2;
            if(nose(cub,dy,pitch,mid)[1]>height) lo=mid; else hi=mid;
        }
        return (lo+hi)/2;
    }
    /** The body lift (up, authored units) that keeps the hind hips at their standing height while the body pitches: sat up (nose-up) lifts the
     *  middle, a nose-down lunge lowers it. */
    float levelHind(float pitch) {
        return (bodyH-hipY[2])-bodyH+hipY[2]*Mth.cos(pitch)-hipZ[2]*Mth.sin(pitch);
    }
    /** The body lift that holds the nose tip at least {@code height} above the ground at this pitch and skull pitch. */
    float liftForNose(float pitch,float skullPitch,float height) {
        return height-nose(cub,0F,pitch,skullPitch)[1];
    }
    /** The idle channels' least common multiple in ticks (A6). */
    public static long idleLcm() {
        long l=1;
        for(int v:new int[] {BREATH,EAR,TAIL,GLANCE}) l=l/gcd(l,v)*v;
        return l;
    }
    private static long gcd(long a,long b) {return b==0?a:gcd(b,a%b);}

    private static float c(float v) {return Math.clamp(v,0,1);}
    private static final float TAU=Mth.TWO_PI;

    /** One dig stroke of one forepaw, 0 at rest to 1 at the held reach: ease out, HOLD, rake back and recover. {@code u} is the paw's own
     *  turn of the {@link #DIG_PERIOD}-tick clock; the paw works through the first half of it, the other paw through the second. */
    static float stroke(float u) {
        u-=Mth.floor(u);
        if(u>=.5F) return 0F;
        float w=u*2F;                              // 0..1 across the paw's 20 ticks
        float hold=DIG_HOLD/(DIG_PERIOD*.5F);
        float rise=.22F,fall=.2F;
        if(w<rise) return MobAnimations.ease(w/rise);
        if(w<rise+hold) return 1F;
        if(w<rise+hold+fall) return 1F-MobAnimations.ease((w-rise-hold)/fall);
        return 0F;
    }

    @Override public void setupAnim(BadgerRenderState s) {
        super.setupAnim(s);
        root.getAllParts().forEach(ModelPart::resetPose);
        var st=s.state;
        float t=s.ageInTicks,ind=s.individual,own=ind*TAU,amp=1F+.3F*(ind-.5F);
        boolean walks=st==BadgerRenderState.State.WALK||st==BadgerRenderState.State.TROT||st==BadgerRenderState.State.RUN;
        var base=st==BadgerRenderState.State.RUN?RUN:st==BadgerRenderState.State.TROT?TROT:WALK;
        var cyc=cub?base.scaled(CUB_CYCLE):base;
        float groundPerPos=Gait.UNITS_PER_POS/(k*(cub?3F:1F));
        float reach=cyc.stride()*groundPerPos*cyc.duty();
        float pos=s.walkAnimationPos;
        float drive=walks?Gait.settle(Math.min(1F,s.walkAnimationSpeed)):0F;
        float wp=pos/cyc.stride()*TAU;
        float b=c(s.burrowed);

        // ---- the life every state has: a breath, an ear, the tail, a glance (four periods, individual phase and size) ----
        float breath=Mth.sin(t*TAU/BREATH+own)*amp;
        float earFlick=Math.max(0F,Mth.sin(t*TAU/EAR+own*1.7F)*Mth.sin(t*TAU/EAR*.37F+own)-.35F)/.65F;
        float tailDrift=Mth.sin(t*TAU/TAIL+own*.6F)*amp;
        float glance=Mth.sin(t*TAU/GLANCE+own*2.3F)*Mth.sin(t*TAU/GLANCE*.5F+own)*amp;

        // ---- the body: lift, pitch, roll, yaw (authored units; dy up, pitch nose-down positive) ----
        float dy=0,pitch=0,roll=0,yaw=0,hipYaw=0,coreYaw=0;
        float headPitch=HEAD_PITCH,headYaw=0,headRoll=0,snoutPitch=0;
        float tailPitch=TAIL_PITCH,tailYaw=0;
        float[] pose=new float[4];          // a leg's own angle where the state places it
        float[] free=new float[4];          // how much of it (0 follows the gait, 1 is placed)
        float[] footBend=new float[4];
        float lowTail=0;
        float lookScale=1F;

        switch(st) {
            case IDLE -> {
                dy=.10F*a*breath;pitch=.012F*breath;
                headYaw=.30F*glance;headPitch+=.04F*breath;
                tailPitch+=.05F*tailDrift;tailYaw=.14F*tailDrift;
            }
            case WALK,TROT,RUN -> {
                float au=1F/(k*(cub?3F:1F)),legLen=cub?4F:2F;        // the cycle in authored units
                float sink=Gait.sink(cyc.scaled(au),pos*au,4,legLen)*drive;
                dy=-sink;
                roll=Gait.roll(cyc,pos,4)*(st==BadgerRenderState.State.TROT?.075F:.05F)*drive;
                pitch=Gait.pitch(cyc.scaled(au),pos*au,4,legLen)*drive*.09F/a;
                // the rolling trot: the hips swing one way as the shoulders swing the other, the spine between them
                float roller=st==BadgerRenderState.State.RUN?.05F:.09F;
                hipYaw=Mth.sin(wp)*roller*drive;
                coreYaw=-Mth.sin(wp-.5F)*roller*.7F*drive;
                headPitch+=.03F+.04F*Mth.sin(wp*2-.9F)*drive;       // carried low, nodding twice a cycle behind the shoulders
                headYaw=-Mth.sin(wp-.9F)*.07F*drive+.1F*glance*(1-drive);
                tailPitch+=.18F*drive+.06F*Mth.sin(wp*2-1.3F)*drive;
                tailYaw=Mth.sin(wp-1.0F)*.16F*drive+.1F*tailDrift*(1-drive);  // the tail follows the hips a beat late
                dy+=.08F*a*breath*(1-drive);
                if(st==BadgerRenderState.State.RUN) {pitch+=.06F;headPitch+=.03F;}
                // the long snout is carried clear of the ground at every beat
                headPitch=Math.min(headPitch,skullPitchFor(cub,(st==BadgerRenderState.State.RUN?2F:1.1F)*a,dy,pitch));
            }
            case SNIFF -> {
                dy=.08F*a*breath;
                headPitch=-.42F+.07F*Mth.sin(t*.9F+own);
                headYaw=.38F*Mth.sin(t*TAU/60F+own);
                snoutPitch=.10F*Mth.sin(t*1.9F+own);
                tailPitch+=.05F*tailDrift;tailYaw=.12F*tailDrift;
                pitch=-.03F;
            }
            case SNUFFLE -> {
                // the nose to the ground line, the head sweeping slowly, the snout working
                dy=-.35F*a;pitch=.07F;
                float chew=Mth.sin(t*.8F+own);
                headPitch=skullPitchFor(cub,(.22F+.14F*chew)*a,dy,pitch);
                headYaw=.34F*Mth.sin(t*TAU/52F+own);
                snoutPitch=.09F*Mth.sin(t*1.7F+own);
                tailPitch+=.10F+.05F*tailDrift;tailYaw=.12F*tailDrift;
                hipYaw=.03F*Mth.sin(t*TAU/52F+own+1F);
                lowTail=.1F;
            }
            case DIG -> {
                // braced against the bank: the body low, the hind legs planted, the forepaws alternate (each stroke held DIG_HOLD ticks)
                float turn=t/DIG_PERIOD+ind;
                float envelope=Math.min(1F,Math.min(c(s.phase)*8F+.35F,c(1F-s.phase)*8F+.35F));
                float sL=stroke(turn)*envelope,sR=stroke(turn+.5F)*envelope;
                dy=(-.45F+.06F*breath)*a;pitch=.14F;
                headPitch=skullPitchFor(cub,1.35F*a,dy,pitch)+.05F*Mth.sin(t*TAU/DIG_PERIOD*2F+own);
                headYaw=.07F*(sL-sR);
                float side=sL-sR;
                roll=.035F*side;hipYaw=.05F*side;coreYaw=-.03F*side;
                pose[0]=Mth.lerp(sL,.30F,-1.25F);pose[1]=Mth.lerp(sR,.30F,-1.25F);
                free[0]=free[1]=1F;
                footBend[0]=.55F*sL;footBend[1]=.55F*sR;
                tailPitch+=.1F;tailYaw=.2F*side;
                snoutPitch=.05F*(sL+sR);
            }
            case GROOM -> {
                // sat back on the haunches, the head turned to the flank, a hind leg scratching
                float scratch=Mth.sin(t*.45F+own);
                pitch=-.20F;dy=levelHind(pitch);
                headPitch=HEAD_PITCH+.28F;headYaw=-.55F+.1F*Mth.sin(t*.3F+own);headRoll=.18F;
                pose[3]=-.45F-.75F*Math.max(0F,scratch);free[3]=1F;
                pose[0]=.2F;pose[1]=.1F;free[0]=free[1]=.5F;
                tailPitch+=-.1F;tailYaw=.3F;footBend[3]=.4F;
                roll=.05F;
            }
            case ENTER,EMERGE -> {
                boolean in=st==BadgerRenderState.State.ENTER;
                // head first into the hole (nose-down, the tail last) or head first out of it (nose-up, the hindquarters last)
                float arc=Mth.sin(b*Mth.PI);
                dy=-b*sink(cub);
                pitch=(in?DIVE:-DIVE)*arc;
                headPitch=HEAD_PITCH+(in?.25F:-.25F)*arc;
                float scrabble=t*TAU/20F;
                pose[0]=Mth.sin(scrabble)*.8F;pose[1]=Mth.sin(scrabble+Mth.PI)*.8F;
                pose[2]=Mth.sin(scrabble+1.6F)*.5F;pose[3]=Mth.sin(scrabble+1.6F+Mth.PI)*.5F;
                for(int i=0;i<4;i++) free[i]=arc;
                tailPitch+=.2F*arc;tailYaw=.15F*tailDrift;
                lookScale=0F;
            }
            case HIDDEN -> {dy=-sink(cub);}
            case DISPLAY -> {
                // the growl: stiff-legged and a little tall, the head low and swinging, the ears flat, the tail up, the weight shifting
                float sway=Mth.sin(t*TAU/34F+own);
                dy=(.30F+.05F*breath)*a;pitch=.05F;
                roll=.03F*sway;
                headPitch=Math.min(HEAD_PITCH+.34F+.04F*Mth.sin(t*.7F),skullPitchFor(cub,.6F*a,dy,pitch));headYaw=.30F*sway;
                tailPitch+=.55F;tailYaw=.10F*sway;
                hipYaw=-.05F*sway;
                pose[0]=-.12F;pose[1]=.12F;free[0]=free[1]=.4F;
            }
            case BITE -> {
                // the lunge: the forebody thrown forward and down, the head thrust out
                float snap=Mth.sin(t*1.3F+own);
                // the hind legs stay planted (the hips stay at their height), so the head carries the lunge: it is pitched no lower than keeps the
                // nose off the ground
                pitch=.12F;
                dy=levelHind(pitch);
                headPitch=Math.min(HEAD_PITCH+.05F+.10F*snap,skullPitchFor(cub,.6F*a,dy,pitch));headYaw=.07F*snap;
                pose[0]=-.55F;pose[1]=-.40F;free[0]=free[1]=1F;
                                tailPitch+=.3F;
            }
            case PLAY -> {
                // the cub's bow and pounce: a hop, the forebody down, the head shaking, the tail whipping
                float hop=Math.abs(Mth.sin(t*.28F+own));
                float bow=Mth.sin(t*.14F+own)*.5F+.5F;
                dy=1.6F*a*hop;pitch=.28F*bow-.10F*(1F-bow);
                headPitch=HEAD_PITCH+.22F*bow;headYaw=.35F*Mth.sin(t*.55F+own);headRoll=.15F*Mth.sin(t*.37F);
                tailPitch+=.3F;tailYaw=.5F*Mth.sin(t*.75F+own);
                float air=c((hop-.55F)/.35F);
                pose[0]=-.6F;pose[1]=-.5F;pose[2]=.55F;pose[3]=.45F;
                for(int i=0;i<4;i++) free[i]=air;
                hipYaw=.12F*Mth.sin(t*.28F+own+.7F);
            }
        }

        // ---- apply the body ----
        body.y=restBodyY-dy;
        body.xRot=pitch;body.zRot=roll;body.yRot=yaw;
        hips.yRot=hipYaw;chest.yRot=coreYaw;
        // The forequarters settle into a sniff as the rump comes up.
        float dip=st==BadgerRenderState.State.SNIFF?.074F:0;
        chest.xRot=cub?0F:.055F+dip;
        hips.xRot=cub?.028F:.045F;

        // ---- the legs: planted by the solver while it walks, placed where a state says ----
        for(int i=0;i<4;i++) {
            boolean hind=i>=2;
            float length=cub?4F:2F,ankle=cub||hind?0F:1F;
            float stand=Gait.toGround(Gait.GROUND-(bodyH+dy),hipX[i],hipY[i],hipZ[i],pitch,roll,0F);
            Gait.path(solved,cyc.phase(pos,i,4),cyc.duty(),reach*drive,stand,(cub?.7F:1F)*a*(st==BadgerRenderState.State.RUN?1.5F:1F)*drive);
            Gait.intoBody(solved,pitch);
            Gait.solveOne(solved,length,ankle);
            float gaitAngle=solved.upper,gy=hipY[i]+solved.slideY,gz=hipZ[i]+solved.slideZ;
            float f=Math.clamp(free[i],0F,1F);
            float angle=Mth.lerp(f,gaitAngle,pose[i]);
            leg[i].xRot=angle;
            leg[i].y=Mth.lerp(f,gy,hipY[i]);
            leg[i].z=Mth.lerp(f,gz,hipZ[i]);
            // a leg grows out of the body: it never slides further out than the part of it that is buried (a hop lifts the foot instead)
            leg[i].y=Math.min(leg[i].y,hipY[i]+(cub?.75F:1F));
            if(foot[i]!=null) {
                // a foot stays flat to the ground on the gait, and bends over the claws when it works
                float flat=-(angle+pitch);
                foot[i].xRot=Mth.lerp(f,flat,footBend[i]);
            }
            // a placed leg never goes through the floor: lift it by what it sinks (the sole is the ankle's depth below the hip)
            if(f>0&&b<=0F) {
                float soleDepth=length*Mth.cos(angle+pitch)+ankle+Math.abs(Mth.sin(angle+pitch))*.6F*a;
                float hipHeight=(bodyH+dy)-(leg[i].y)*Mth.cos(pitch)*Mth.cos(roll)+leg[i].z*Mth.sin(pitch)-hipX[i]*Mth.sin(roll);
                float under=soleDepth-hipHeight;
                if(under>0) leg[i].y-=f*under;
            }
        }

        // ---- the head, the ears, the snout and the tail ----
        boolean looks=st==BadgerRenderState.State.IDLE||walks;
        headPitch+=Math.clamp(s.xRot,-35F,35F)*Mth.DEG_TO_RAD*lookScale*.6F*(looks?1F:.25F);
        headYaw+=Math.clamp(s.yRot,-60F,60F)*Mth.DEG_TO_RAD*lookScale*(looks?1F:.3F);
        if(cub) {
            float[] sp=splitPitch(headPitch),sy=splitYaw(headYaw);
            neck.xRot=sp[0];neck.yRot=sy[0];
            headPitch=sp[1];headYaw=sy[1];
        }
        head.xRot=headPitch;head.yRot=headYaw;
        head.zRot=headRoll;
        snout.xRot=snoutPitch;
        boolean flat=st==BadgerRenderState.State.DISPLAY||st==BadgerRenderState.State.BITE;
        for(int e=0;e<2;e++) {
            float sgn=e==0?1F:-1F,ph=own+e*2.3F;
            float flick=Math.max(0F,Mth.sin(t*TAU/EAR+ph*1.7F)*Mth.sin(t*TAU/EAR*.37F+ph)-.35F)/.65F;
            // never set alike: the right ear is tipped back at rest, the left forward, and they flick on their own clocks
            ear[e].xRot+=-(.10F*flick)+(flat?.55F:0F)+(st==BadgerRenderState.State.SNIFF?-.12F:0F);
            ear[e].zRot=sgn*(.12F*flick+(flat?.25F:0F));
            ear[e].yRot=-sgn*.05F*Mth.sin(t*TAU/EAR*.5F+ph);
        }
        tail.xRot=tailPitch+lowTail;
        tail.yRot=tailYaw;
    }
}
