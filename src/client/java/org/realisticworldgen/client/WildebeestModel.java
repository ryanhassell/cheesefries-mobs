package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WildebeestModel extends EntityModel<WildebeestRenderState> {
    public static final int TEX_W=128,ADULT_H=128,YOUNG_H=64;
    public static final float RIG_Y=10F,YOUNG_SCALE=.45F;
    /** The idle channels' periods in ticks: the breath, the toss, the tail. */
    public static final int[] IDLE_PERIODS={80,80,27};

    /** One box: name, parent ("" is the rig), size w h d, box origin, pivot (absolute model coordinates for a rig child, else relative), rotation in degrees (the candidates' row). */
    public record P(String name,String parent,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float ry,float rz) {}
    private static P p(String n,String par,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float ry,float rz) {
        return new P(n,par,w,h,d,bx,by,bz,px,py,pz,rx,ry,rz);
    }

    /** The accepted look, adult: WildebeestCandidates.adult(). */
    public static final P[] ADULT_ROWS={
        p("fore","",10,12,12, -5F,-6F,-11F, 0F,9.5F,-1F, 0F,0F,0F),
        p("hump","fore",8,3,10, -4F,-8F,-11.5F, 0F,0F,0F, 0F,0F,0F),
        p("hind","",8,9,19, -4F,-4.5F,-1F, 0F,10.5F,0F, -3F,0F,0F),
        p("neck","fore",7,10,9, -3.5F,-5F,-7F, 0F,-1.5F,-8F, 10F,0F,0F),
        p("head","neck",6,6,11, -3F,-3F,-9F, 0F,-2F,-5F, 22F,0F,0F),
        p("muzzle","head",8,7,3, -4F,-3.5F,-10F, 0F,0F,0F, 0F,0F,0F),
        p("boss","head",12,3,2, -6F,-4.5F,-2F, 0F,0F,0F, 0F,0F,0F),
        p("horn_l","boss",2,4,2, -1F,-4F,-1F, 6F,-3.5F,-1F, -35F,0F,-10F),
        p("horn_r","boss",2,4,2, -1F,-4F,-1F, -6F,-3.5F,-1F, -35F,0F,10F),
        p("ear_l","head",3,2,1, -.5F,-1F,-.5F, 3F,-.5F,-1.25F, 0F,0F,25F),
        p("ear_r","head",3,2,1, -2.5F,-1F,-.5F, -3F,-.5F,-1.25F, 0F,0F,-40F),
        p("beard","head",2,7,7, -1F,2F,-7F, 0F,0F,0F, 0F,0F,0F),
        p("mane","neck",0,4,10, 0F,-3.5F,-7.5F, 0F,-4.5F,0F, 0F,0F,22F),
        p("foreleg_l","",3,11,3, -1.5F,0F,-1.5F, 3F,13F,-8F, 0F,0F,0F),
        p("foreleg_r","",3,11,3, -1.5F,0F,-1.5F, -3F,13F,-8F, 0F,0F,0F),
        p("hindleg_l","",3,10,3, -1.5F,0F,-1.5F, 2F,14F,14.5F, 0F,0F,0F),
        p("hindleg_r","",3,10,3, -1.5F,0F,-1.5F, -2F,14F,14.5F, 0F,0F,0F),
        p("tail","hind",2,6,2, -1F,0F,-1F, 0F,-3.5F,18F, 8F,0F,8F),
        p("tuft","tail",3,8,3, -1.5F,5F,-1.5F, 0F,0F,0F, 0F,0F,0F)};

    /** The accepted look, calf: WildebeestCandidates.young() (drawn at {@link #YOUNG_SCALE}). */
    public static final P[] YOUNG_ROWS={
        p("body","",10,10,22, -5F,-5F,-10F, 0F,8F,0F, 0F,0F,0F),
        p("withers","body",8,2,8, -4F,-6F,-10.5F, 0F,0F,0F, 0F,0F,0F),
        p("neck","body",7,8,7, -3.5F,-4F,-5F, 0F,-1.5F,-7.5F, -20F,0F,0F),
        p("head","neck",6,6,9, -3F,-3F,-6F, 0F,0F,-4.5F, 45F,0F,0F),
        p("muzzle","head",5,5,3, -2.5F,-2.5F,-7F, 0F,0F,0F, 0F,0F,0F),
        p("ear_l","head",3,2,1, -.5F,-1F,-.5F, 3F,-1.8F,-1.5F, 0F,0F,0F),
        p("ear_r","head",3,2,1, -2.5F,-1F,-.5F, -3F,-1.8F,-1.5F, 0F,0F,-15F),
        p("leg_fl","",3,12,3, -1.5F,0F,-1.5F, 3F,12F,-7F, 0F,0F,0F),
        p("leg_fr","",3,12,3, -1.5F,0F,-1.5F, -3F,12F,-7F, 0F,0F,0F),
        p("leg_hl","",3,12,3, -1.5F,0F,-1.5F, 3F,12F,8F, 0F,0F,0F),
        p("leg_hr","",3,12,3, -1.5F,0F,-1.5F, -3F,12F,8F, 0F,0F,0F),
        p("tail","body",2,8,2, -1F,0F,-1F, 0F,-3F,12F, 8F,0F,6F)};

    /** The calf's neck (7 x 8 x 7 in the skin) is drawn 5.9 x 7 x 5.5 so its front end sits inside the 6 x 6 head at every pitch and yaw (round 7); the UV is unchanged. */
    public static final Map<String,CubeDeformation> YOUNG_DEFORM=Map.of("neck",new CubeDeformation(-.55F,-.5F,-.75F));

    /** Shelf-packs the boxes' nets (2*(d+w) by d+h) into the texture, tallest first: the candidates' own packing, which the typed skins were laid on. */
    public static Map<String,int[]> pack(P[] rows,int th) {
        List<P> order=new ArrayList<>(List.of(rows));
        order.sort(Comparator.comparingInt((P r)->-(r.d()+r.h())).thenComparing(P::name));
        Map<String,int[]> out=new HashMap<>();
        int x=0,y=0,shelf=0;
        for(P r:order) {
            int w=2*(r.d()+r.w()),h=r.d()+r.h();
            if(x+w>TEX_W) {x=0;y+=shelf;shelf=0;}
            if(y+h>th) throw new IllegalStateException("wildebeest UV does not fit "+TEX_W+"x"+th+" at "+r.name());
            out.put(r.name(),new int[]{x,y});
            x+=w;shelf=Math.max(shelf,h);
        }
        return out;
    }

    /** The layer of the accepted look at its authored size ({@code scale} 1) or scaled (the calf's .45). */
    static LayerDefinition layer(P[] rows,int th,float scale,Map<String,CubeDeformation> deform) {
        var uv=pack(rows,th);
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        PartDefinition rig=mesh.getRoot().addOrReplaceChild("rig",CubeListBuilder.create(),PartPose.offset(0F,RIG_Y,0F));
        defs.put("",rig);
        for(P r:rows) {
            int[] o=uv.get(r.name());
            var cubes=CubeListBuilder.create().texOffs(o[0],o[1]).addBox(r.bx(),r.by(),r.bz(),r.w(),r.h(),r.d(),deform.getOrDefault(r.name(),CubeDeformation.NONE));
            float py=r.parent().isEmpty()?r.py()-RIG_Y:r.py();
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),py,r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        var l=LayerDefinition.create(mesh,TEX_W,th);
        return scale==1F?l:l.apply(MeshTransformer.scaling(scale));
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,ADULT_H,1F,Map.of());}
    public static LayerDefinition createCalfLayer() {return layer(YOUNG_ROWS,YOUNG_H,YOUNG_SCALE,YOUNG_DEFORM);}

    // ---------------------------------------------------------------- the rig

    private final boolean calf;
    private final ModelPart rig,fore,hind,neck,head,tail,tuft,earL,earR,fl,fr,hl,hr;
    /** The rest values, read off the baked (and, for the calf, scaled) parts as the candidates' poser reads them. */
    private final float rigY,rigZ,fore0,hind0,tail0,tailZ,earL0,earR0,k,neckRest,headRest,neckLo,neckHi,headLo,headHi,legLen,hipY,hipZ,hindZ;

    public WildebeestModel(ModelPart root) {
        super(root);
        rig=root.getChild("rig");
        calf=!has(rig,"hump");
        fore=find(rig,calf?"body":"fore");
        hind=calf?null:find(rig,"hind");
        neck=find(rig,"neck");head=find(rig,"head");tail=find(rig,"tail");tuft=calf?null:find(rig,"tuft");
        earL=find(rig,"ear_l");earR=find(rig,"ear_r");
        fl=find(rig,calf?"leg_fl":"foreleg_l");fr=find(rig,calf?"leg_fr":"foreleg_r");
        hl=find(rig,calf?"leg_hl":"hindleg_l");hr=find(rig,calf?"leg_hr":"hindleg_r");
        rigY=rig.y;rigZ=rig.z;fore0=fore.xRot;hind0=hind==null?0F:hind.xRot;tail0=tail.xRot;tailZ=tail.zRot;earL0=earL.zRot;earR0=earR.zRot;
        k=calf?YOUNG_SCALE:1F;
        neckRest=calf?-20F:10F;headRest=calf?45F:22F;
        neckLo=calf?-30F:-15F;neckHi=calf?30F:45F;headLo=calf?25F:15F;headHi=calf?60F:55F;
        legLen=calf?12F:11F;hipY=calf?2F:3F;hipZ=calf?-7F:-8F;hindZ=calf?8F:12.75F;
    }

    private static boolean has(ModelPart at,String name) {return find(at,name)!=null;}
    private static ModelPart find(ModelPart at,String name) {
        if(at.hasChild(name)) return at.getChild(name);
        for(String c:new String[]{"fore","body","hind","neck","head","boss","tail"}) if(at.hasChild(c)) {
            var f=find(at.getChild(c),name);
            if(f!=null) return f;
        }
        return null;
    }
    /** Whether this is the calf's rig. */
    public boolean calf() {return calf;}

    // ---------------------------------------------------------------- the poses

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float tau(float age,int period,float own) {return (age/period+own)*(float)(Math.PI*2);}
    private static float smooth(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}
    private static float[] lerp(float[] a,float[] b,float x) {
        float[] o=new float[a.length];
        for(int i=0;i<o.length;i++) o[i]=a[i]+(b[i]-a[i])*x;
        return o;
    }
    /** The canter's bound (the candidates' {@code gallop}): the herd run, rocking fore and hind, the neck low and riding the fore. */
    private static float[] gallop(float t) {
        return new float[]{-Math.abs(sin(t*.5F+.4F))*2.2F,sin(t+.5F)*.05F,sin(t+1.2F)*.07F,-sin(t+1.2F)*.05F,
                15F+sin(t+.8F)*5F,.4F+sin(t*2F)*.12F,
                sin(t)*.7F,sin(t+.4F)*.7F,sin(t+2.5F)*.7F,sin(t+2.9F)*.7F,-10F,0F,0F};
    }
    private static float[] leapShape() {
        return new float[]{-3F,.12F,-.05F,.08F,-20F,.2F,-1.0F,-.9F,.85F,.95F,-10F,0F,0F};
    }
    private static float[] swimShape(float t) {
        return new float[]{7.5F+sin(t*2F)*.35F,-.08F+sin(t)*.02F,0F,0F,-25F+sin(t+.8F)*2F,.9F,
                sin(t)*.8F,sin(t+1.6F)*.8F,sin(t+3.1F)*.8F,sin(t+4.5F)*.8F,-15F,0F,0F};
    }
    /** GALLOP (a new pose): the canter's bound with the legs reaching a fifth further and the neck a little lower. */
    private static float[] fullGallop(float t) {
        var v=gallop(t);
        for(int i=6;i<=9;i++) v[i]*=1.2F;
        v[0]*=1.15F;v[4]+=3F;
        return v;
    }
    /** BOLT (a new pose): the gallop's reach with the head thrown up (a startled run), the tail raised. */
    private static float[] bolt(float t) {
        var v=gallop(t);
        for(int i=6;i<=9;i++) v[i]*=1.25F;
        v[0]*=1.2F;v[4]-=9F;v[10]+=8F;v[5]+=.25F;
        return v;
    }

    /** Turn the forward hoof out of the muzzle's path. Offset each upper pivot so the
     * lowest corner of its tilted 3-wide leg still meets the ground. */
    private void hoof(ModelPart part,float pitch,float outward,float c,float s,float reach) {
        part.yRot=-outward;
        float cy=(float)Math.cos(outward),cx=(float)Math.cos(pitch),sx=sin(pitch);
        float down=legLen*(c*cx-s*cy*sx)+1.5F*(s*sin(outward)+Math.abs(c*sx+s*cy*cx));
        part.y+=(reach-down)/c;
    }

    @Override public void setupAnim(WildebeestRenderState state) {
        super.setupAnim(state);
        float age=state.ageInTicks,own=state.individual;
        float pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby),speed=Math.min(1F,state.walkAnimationSpeed),amp=.35F+.65F*speed;
        float t=0F;
        boolean wag=false;
        float earLAdd=0F,earRAdd=0F,tailZAdd=0F;
        float rigZAdd=0F,rigYaw=0F,lower=0F;
        float tuftX=0F,tuftY=0F,tuftZ=0F;
        float[] v;
        switch(state.pose) {
            case WALK -> {
                t=pos*.6662F;float s=sin(t)*.44F*amp;
                v=new float[]{-Math.abs(sin(t))*.25F,0F,sin(t*2F)*.01F,0F,sin(t*2F)*4F,sin(t*2F)*.06F,s,-s,-s,s,0F,0F,0F};
                wag=true;
            }
            case CANTER -> {t=pos*.85F;v=gallop(t);wag=true;}
            case GALLOP -> {t=pos*1.1F;v=fullGallop(t);wag=true;}
            case BOLT -> {t=pos*1.3F;v=bolt(t);wag=true;}
            case SWIM -> {t=tau(age,20,own);v=swimShape(t);wag=true;}
            case PLUNGE -> {
                float ph=Math.max(0F,Math.min(1F,state.plungePhase));wag=true;
                if(ph<.3F) v=gallop(ph/.3F*(float)Math.PI*4F);
                else if(ph<.5F) {
                    float u=(ph-.3F)/.2F;
                    v=lerp(gallop(0F),leapShape(),sin(u*(float)Math.PI*.5F));
                    v[0]-=2.5F*sin(u*(float)Math.PI);
                } else if(ph<.7F) {
                    float u=smooth((ph-.5F)/.2F);
                    v=lerp(leapShape(),swimShape(0F),u);
                    v[1]+=.3F*sin(u*(float)Math.PI);
                    v[4]+=30F*sin(u*(float)Math.PI);
                } else if(ph<.92F) v=swimShape((ph-.7F)/.22F*(float)Math.PI*4F);
                else v=lerp(swimShape(0F),gallop(0F),smooth((ph-.92F)/.08F));
            }
            case MILL -> {
                t=tau(age,70,own);
                float ph=(age/70F+own)%1F;
                float s=sin(t)*.3F;
                float stamp=ph>.6F&&ph<.8F?sin((ph-.6F)/.2F*(float)Math.PI):0F;
                v=new float[]{-Math.abs(sin(t))*.3F,0F,0F,0F,-10F+sin(t*2F)*4F,sin(t*3F)*.1F,s-.6F*stamp,-s,-s,s,-5F-8F*stamp,sin(t)*20F,sin(t)*15F};
                if(!calf&&state.grunt>0) {
                    // Brief lift through the existing neck hinge. Leave the stamp alone.
                    v[4]-=7F*state.grunt;
                    earLAdd=.18F*state.grunt;
                    earRAdd=-.18F*state.grunt;
                }
                rigYaw=sin(t)*.14F;
                tailZAdd=sin(t*2F)*.18F;
            }
            case SLEEP -> {
                t=tau(age,120,own);
                float br=sin(t)*.15F;
                v=new float[]{(calf?9F:7F)+br,0F,0F,0F,20F+br*4F,calf?.1F:.18F,-1.4F,-1.36F,-1.4F,-1.43F,5F,8F,4F};
                earLAdd=.2F;
                // the tail hangs down the rump and the tuft turns about the END of the tail (5.5 down it), not the tail root, so it stays joined
                tuftX=1.0F;tuftY=5.5F*(1F-(float)Math.cos(1.0));tuftZ=-5.5F*(float)Math.sin(1.0);
            }
            default -> {
                float ph=(age/IDLE_PERIODS[1]+own)%1F;
                t=tau(age,IDLE_PERIODS[0],own);
                float toss=ph>.55F&&ph<.85F?sin((ph-.55F)/.3F*(float)Math.PI):0F;
                float flick=ph>.2F&&ph<.35F?sin((ph-.2F)/.15F*(float)Math.PI):0F;
                v=new float[]{0F,0F,sin(t)*.012F,0F,sin(t)*3F,sin(t*3F)*.07F,0F,0F,0F,0F,-15F*toss,sin(t)*3F,0F};
                tailZAdd=sin(t*3F)*.1F;
                earLAdd=-.35F*flick;earRAdd=.35F*toss;
                tuftX=sin(t*3F-1.1F)*.28F;
                if(state.pose==WildebeestRenderState.Pose.GRAZE||state.pose==WildebeestRenderState.Pose.DRINK) {
                    boolean drink=state.pose==WildebeestRenderState.Pose.DRINK;
                    lower=smooth(state.dip);
                    // The calf's layer already scales its rig. Pivot about the hind hips and
                    // compensate for the outer corners of the two spreading forehooves.
                    float th=(float)Math.toRadians(calf?17:6)*lower;
                    float c=(float)Math.cos(th),s=sin(th),back=calf?2:4;
                    float dy=back-(back*c-hindZ*s);
                    rigZAdd=hindZ-(back*s+hindZ*c);
                    float reach=24F-(RIG_Y+dy+hipY*c-hipZ*s);
                    float spread=(float)Math.acos(Math.min(1,reach/legLen))+.14F*lower;
                    float out=(calf?.87F:.57F)*lower;
                    float brace=calf?.56F*lower:Math.min(1F,1.5F*(float)Math.sqrt(lower));
                    fl.x+=brace;fr.x-=brace;
                    hoof(fl,-spread-th,out,c,s,reach);
                    hoof(fr,spread-th,out,c,s,reach);
                    v[0]=dy/k;v[1]=th;v[2]*=1-lower;
                    v[6]=-spread-th;v[7]=spread-th;v[8]=v[9]=-th;
                    // A steady reach with a short swallow at the bank. On grass, sweep side to side.
                    float beat=tau(age,drink?26:54,own);
                    float swallow=drink?(float)Math.pow(Math.max(0,sin(beat)),4):0;
                    float bend=(calf?50:28)+(drink?-(calf?28:17)*swallow:sin(2*beat));
                    v[4]+=(bend-v[4])*lower;
                    v[5]*=1-lower;
                    v[10]+=((calf?2:-5)+(drink?-(calf?15:7)*swallow:2*sin(4*beat))-v[10])*lower;
                    v[11]+=((drink?1:4)*sin(beat)-v[11])*lower;
                    earLAdd+=.22F*lower*swallow;
                    tailZAdd+=.12F*lower*sin(beat);
                }
            }
        }
        rig.y=rigY+v[0]*k;rig.z=rigZ+rigZAdd;rig.xRot=v[1];rig.yRot=rigYaw;
        fore.xRot=fore0+v[2];if(hind!=null) hind.xRot=hind0+v[3];
        float np=Math.max(neckLo,Math.min(neckHi,neckRest+v[4])),hp=Math.max(headLo,Math.min(headHi,headRest+v[10]));
        neck.xRot=(float)Math.toRadians(np);head.xRot=(float)Math.toRadians(hp);
        neck.yRot=(float)Math.toRadians(Math.max(-20F,Math.min(20F,v[11])));head.yRot=(float)Math.toRadians(Math.max(-15F,Math.min(15F,v[12])));
        tail.xRot=tail0+v[5];tail.zRot=tailZ+tailZAdd;
        earL.zRot=earL0+earLAdd;earR.zRot=earR0+earRAdd;
        fl.xRot=v[6];fr.xRot=v[7];hl.xRot=v[8];hr.xRot=v[9];
        if(tuft!=null) {
            tuft.xRot=wag?sin(t*2F-1F)*.3F:tuftX;
            tuft.y=wag?0F:tuftY;tuft.z=wag?0F:tuftZ;
        }
        if(!calf) {
            fore.xScale=1.08F; fore.yScale=1.06F; fore.zScale=1.01F; fore.xRot+=.070F;
            hind.xScale=1.08F; hind.yScale=1.10F; hind.zScale=.88F; hind.xRot+=.052F;
            hl.z=hr.z=hindZ;
            var hump=fore.getChild("hump");
            hump.xScale=1.07F; hump.yScale=1.11F; hump.zScale=1.01F;
            hump.xRot+=.052F; hump.y+=.5F;
            neck.xScale=1.14F; neck.yScale=1.13F; neck.zScale=1.05F;
            neck.xRot-=.262F;
            head.xScale=1.02F; head.zScale=.99F; head.xRot+=.192F;
            var nose=head.getChild("muzzle");
            nose.xScale=.88F; nose.yScale=.8F;
            var beard=head.getChild("beard");
            beard.xScale=1.55F; beard.yScale=1.19F; beard.zScale=.9F; beard.xRot-=.105F;
            if(state.pose==WildebeestRenderState.Pose.IDLE||state.pose==WildebeestRenderState.Pose.DRINK
                    ||state.pose==WildebeestRenderState.Pose.GRAZE)beard.xRot+=.36F*lower-.20F*(1-lower);
            var boss=head.getChild("boss");
            boss.xScale=1.18F; boss.yScale=.76F; boss.zScale=1.38F; boss.y-=.8F;
            var left=boss.getChild("horn_l");
            var right=boss.getChild("horn_r");
            left.xScale=right.xScale=.77F; left.yScale=right.yScale=1.41F;
            left.zScale=right.zScale=.74F; left.xRot+=.384F; right.xRot+=.384F;
            left.zRot=-.34F; right.zRot=.34F;
            var mane=neck.getChild("mane");
            mane.yScale=1.1F; mane.zScale=1.16F; mane.xRot-=.017F; mane.zRot=.32F;
            tail.xScale=.77F; tail.yScale=1.14F; tail.zScale=.79F; tail.xRot+=.157F;
        }
    }
}
