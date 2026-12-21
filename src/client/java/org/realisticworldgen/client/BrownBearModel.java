package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.Arrays;

public final class BrownBearModel extends EntityModel<BrownBearRenderState> {
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.BEAR_WALK,.68F,16),
            RUN=new Gait.Cycle(Gait.Pattern.GALLOP,.36F,40);
    /** The walk speed (the game's walkAnimationSpeed) where the bear is in its walk, a lope, and where it is flat out. */
    public static final float WALK_SPEED=.30F,LOPE_SPEED=.62F,RUN_SPEED=1F;
    static final float SLOW_AT=.30F,FAST_AT=.70F;
    /** The claw-sharpening action: 160 ticks, the five rakes land on these ticks so the game can strip bark on the beat. */
    public static final int[] RAKE_TICKS={35,51,67,83,101};
    public static final int RAKE_LENGTH=160;
    public static final int TEX_W=128,ADULT_TEX_H=128,CUB_TEX_H=64;

    private static final int STEPS=16;
    private static final Gait.Cycle[] CYCLES=table(1F),CUB_CYCLES=table(.6F);
    private static Gait.Cycle[] table(float scale) {
        var out=new Gait.Cycle[STEPS+1];
        for(int i=0;i<=STEPS;i++) {
            var c=Gait.Cycle.between(i/(float)STEPS,WALK,RUN);
            out[i]=scale==1F?c:c.scaled(scale);
        }
        return out;
    }
    /** How far up the gaits a walk speed is, 0 (the walk) to 1 (the run). */
    static float upGait(float moving) {return Math.clamp((moving-SLOW_AT)/(FAST_AT-SLOW_AT),0,1);}
    /** The cycle the model walks in at a walk speed: the studio lays its feet on this one. */
    public static Gait.Cycle gait(boolean cub,float moving) {
        return (cub?CUB_CYCLES:CYCLES)[Math.round(upGait(moving)*STEPS)];
    }

    // ------------------------------------------------------------------------------------------------ geometry
    private static final float AD_BY=11,AD_HX=5,AD_FZ=-7,AD_HZ=7,AD_LEG=13;
    private static final float CU_BY=17,CU_HX=3.5F,CU_FZ=-3.5F,CU_HZ=3.5F,CU_LEG=7;
    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {return createBodyLayer(false);}
    public static LayerDefinition createBodyLayer(boolean black) {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-7F,-6F,-11F,14F,12F,21F)
                .texOffs(0,55).addBox(-6.5F,black?-6.25F:-8F,-12F,13F,6F,11F),PartPose.offset(0F,11F,0F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(48,33).addBox(-5F,-5F,-8F,10F,9F,10F),PartPose.offset(0F,0F,-9F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(48,55).addBox(-2.5F,-1.5F,-6F,5F,4F,6F),PartPose.offset(0F,1F,-6F));
        head.addOrReplaceChild("earL",CubeListBuilder.create()
                .texOffs(84,55).addBox(-1.3F,-2.6F,-1F,3F,3F,2F),PartPose.offset(black?3.45F:3.8F,-4.8F,-5.5F));
        head.addOrReplaceChild("earR",CubeListBuilder.create()
                .texOffs(94,55).addBox(-1.7F,-2.6F,-1F,3F,3F,2F),PartPose.offset(black?-3.45F:-3.8F,-4.8F,-5.5F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(70,55).addBox(-1.5F,-1.5F,-1F,3F,3F,4F),PartPose.offset(0F,-2F,9F));
        body.addOrReplaceChild("leg0",CubeListBuilder.create()
                .texOffs(70,0).addBox(-3F,-3F,-3F,6F,16F,6F),PartPose.offset(5F,0F,-7F));
        body.addOrReplaceChild("leg1",CubeListBuilder.create()
                .texOffs(94,0).addBox(-3F,-3F,-3F,6F,16F,6F),PartPose.offset(-5F,0F,-7F));
        body.addOrReplaceChild("leg2",CubeListBuilder.create()
                .texOffs(0,33).addBox(-3F,-3F,-2.8F,6F,16F,6F),PartPose.offset(5F,0F,7F));
        body.addOrReplaceChild("leg3",CubeListBuilder.create()
                .texOffs(24,33).addBox(-3F,-3F,-2.8F,6F,16F,6F),PartPose.offset(-5F,0F,7F));
        head.addOrReplaceChild("salmon",CubeListBuilder.create().texOffs(0,116).addBox(-1,-1.5F,-4.5F,2,3,9),
                PartPose.offset(0,3.5F,-11));
        return LayerDefinition.create(mesh,128,128);
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createCubLayer() {return createCubLayer(false);}
    public static LayerDefinition createCubLayer(boolean black) {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-4.5F,-4F,-6.5F,9F,7F,13F)
                .texOffs(16,20).addBox(-3.5F,black?-4.25F:-5F,-7.5F,7F,4F,7F),PartPose.offset(0F,17F,0F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(44,0).addBox(-4F,-3.5F,-6.5F,8F,7F,7F),PartPose.offset(0F,0F,-5F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(44,20).addBox(-1.5F,-1F,-3.75F,3F,3F,4F),PartPose.offset(0F,1F,-5F));
        head.addOrReplaceChild("earL",CubeListBuilder.create()
                .texOffs(68,20).addBox(-1F,-2F,-1F,2F,2F,2F),PartPose.offset(black?2.50F:2.85F,-3.1F,-4.6F));
        head.addOrReplaceChild("earR",CubeListBuilder.create()
                .texOffs(76,20).addBox(-1F,-2F,-1F,2F,2F,2F),PartPose.offset(black?-2.50F:-2.85F,-3.1F,-4.6F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(58,20).addBox(-1F,-1F,-0.7F,2F,2F,3F),PartPose.offset(0F,-1F,5.7F));
        body.addOrReplaceChild("leg0",CubeListBuilder.create()
                .texOffs(74,0).addBox(-2F,-2F,-2F,4F,9F,4F),PartPose.offset(3.5F,0F,-3.5F));
        body.addOrReplaceChild("leg1",CubeListBuilder.create()
                .texOffs(90,0).addBox(-2F,-2F,-2F,4F,9F,4F),PartPose.offset(-3.5F,0F,-3.5F));
        body.addOrReplaceChild("leg2",CubeListBuilder.create()
                .texOffs(106,0).addBox(-2F,-2F,-2F,4F,9F,4F),PartPose.offset(3.5F,0F,3.5F));
        body.addOrReplaceChild("leg3",CubeListBuilder.create()
                .texOffs(0,20).addBox(-2F,-2F,-2F,4F,9F,4F),PartPose.offset(-3.5F,0F,3.5F));
        head.addOrReplaceChild("salmon",CubeListBuilder.create().texOffs(0,48).addBox(-1,-1,-3,2,2,6),
                PartPose.offset(0,3,-8.5F));
        return LayerDefinition.create(mesh,128,64);
    }

    // ------------------------------------------------------------------------------------------------ one frame of numbers
    // body: drop, forward shift, pitch, roll, yaw; head: x offset, three angles; snout, ears, tail; then four of each leg value.
    private static final int DY=0,DZ=1,PITCH=2,ROLL=3,YAW=4,HXO=5,HEADX=6,HEADY=7,HEADZ=8,SNOUTX=9,EARL=10,EARR=11,TAILX=12,TAILY=13,
            BACK=14,LIFT=18,FW=22,FX=26,FZR=30,LX=34,LY=38,LZ=42,PAW_YAW=46,HEAD_DY=50,HEAD_DZ=51,N=52;
    private static final int K_IDLE=0,K_WALK=1,K_REAR=2,K_SNIFF=3,K_RAKE=4,K_RUB=5,K_SWIPE=6,K_SLEEP=7,K_REST=8,K_EAT=9,K_GRAZE=10,
            K_BROWSE=11,K_FISH=12,K_PLAY=13,K_DEN=14,K_GROGGY=15,K_CHARGE=16,KINDS=17;

    private final boolean cub;
    private final float by,hx,fz,hz,leg,thick,bottom,scale,headDefault;
    private final ModelPart body,tail,head,snout,earL,earR,salmon;
    private final ModelPart[] legs=new ModelPart[4];
    private final ModelPart[] mouth;
    private final org.joml.Matrix3f hipBasis=new org.joml.Matrix3f(),pawBasis=new org.joml.Matrix3f();
    private final Gait.Foot foot=new Gait.Foot();
    private final float[] base=new float[N],out=new float[N],scratch=new float[N],wk=new float[KINDS];

    /** R311: the chain from the root to the snout, which a piece of meat picked up off the ground is carried across. */
    public ModelPart[] toMouth() {return mouth;}

    public BrownBearModel(ModelPart root,boolean cub) {
        super(root,RenderTypes::entityCutout);
        this.cub=cub;
        by=cub?CU_BY:AD_BY;hx=cub?CU_HX:AD_HX;fz=cub?CU_FZ:AD_FZ;hz=cub?CU_HZ:AD_HZ;leg=cub?CU_LEG:AD_LEG;
        thick=cub?4:6;bottom=cub?3:6;scale=cub?.6F:1F;headDefault=cub?.10F:.08F;
        body=root.getChild("body");
        tail=body.getChild("tail");head=body.getChild("head");
        snout=head.getChild("snout");earL=head.getChild("earL");earR=head.getChild("earR");salmon=head.getChild("salmon");
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
        mouth=new ModelPart[]{body,head,snout};
    }

    private void clear(float[] f) {Arrays.fill(f,0F);}
    private void begin(float[] f) {Arrays.fill(f,0F);f[HEADX]=headDefault;}
    private static void add(float[] to,float[] from,float w) {for(int i=0;i<N;i++) to[i]+=from[i]*w;}
    /** Hind-leg stand: the body pivots about the hind hips, which stay where they are on the ground. */
    private void standUp(float[] f,float p) {f[PITCH]=p;f[DY]=hz*Mth.sin(p);f[DZ]=hz*(1-Mth.cos(p));}
    private static float flick(float phase,float at,float width) {
        float w=phase-at;w-=Mth.floor(w);
        return w<width?Mth.sin(w/width*Mth.PI):0;
    }
    private static float frac(float x) {return x-Mth.floor(x);}

    // ------------------------------------------------------------------------------------------------ the poses
    /** Idle: breathing, a slow head turn, an ear flick, the tail. */
    private void idle(float[] f,float phase) {
        float t=phase*Mth.TWO_PI,br=Mth.sin(t);
        begin(f);
        f[DY]=br*.25F;f[ROLL]=.012F*br;
        f[HEADX]+=br*.025F;f[HEADY]=.26F*br+.07F*Mth.sin(2*t+1);
        f[TAILY]=.14F*Mth.sin(2*t);
        f[EARL]=-.55F*flick(phase,.30F,.07F);f[EARR]=.4F*flick(phase,.72F,.07F);
    }

    /** The walk, lope and run as one pose: {@code u} 0 is the walk, 1 the run; the feet are on the cycle at {@code pos}. */
    private void gaitPose(float[] f,Gait.Cycle cyc,float u,float pos) {
        float s=scale;
        float phase=frac(pos/cyc.stride()),t=phase*Mth.TWO_PI;
        begin(f);
        // At the gallop the hind paw comes forward just as the forepaw leaves.
        // Split the extra clearance between the hip and the foot target so the
        // shoulders stay attached and the planted paw still travels the full stride.
        float spread=cyc.pattern()==Gait.Pattern.GALLOP?(cub?2.9F:3.2F):(cub?.6F*u:0);
        for(int i=0;i<4;i++) {
            Gait.path(foot,cyc.phase(pos,i,4),cyc.duty(),cyc.reach(),0,Mth.lerp(u,2.2F,4.6F)*s);
            float shift=(i<2?-spread:spread)*.5F;
            f[LZ+i]=shift;
            f[BACK+i]=foot.back+shift;
            f[LIFT+i]=foot.clearance;
            if(i<2) f[LX+i]=(i==0?.55F:-.55F)*spread*scale; // pass either side of the muzzle
        }
        f[DY]=Gait.sink(cyc,pos,4,leg)*Mth.lerp(u,1F,.5F);
        f[ROLL]=Gait.roll(cyc,pos,4)*Mth.lerp(u,.05F,.02F);
        f[PITCH]=Gait.pitch(cyc,pos,4,leg)*Mth.lerp(u,.06F,.05F);
        float lag=Mth.sin(t-Mth.lerp(u,.9F,.6F));
        f[HEADX]=Mth.lerp(u,.20F,-.05F)+Gait.level(f[PITCH],.6F)+Mth.lerp(u,.03F,.12F)*Mth.sin(2*t-.8F);
        f[HEADY]=Mth.lerp(u,.15F,.05F)*lag;
        f[TAILY]=.12F*Mth.sin(t-1.2F);
        f[EARL]=-.12F*Mth.sin(2*t);f[EARR]=.12F*Mth.sin(2*t+.6F);
    }

    /** Keep the walking footfalls while the nose samples the floor in paired sniffs. */
    private void denWalk(float[] f,float age) {
        System.arraycopy(base,0,f,0,N);
        float t=age*Mth.TWO_PI/42F;
        float sniff=flick(frac(age/42F),.15F,.15F)+flick(frac(age/42F),.36F,.12F);
        f[HEADX]=(cub?.25F:.46F)+.045F*Mth.sin(t)-.09F*sniff;
        f[HEADY]=.30F*Mth.sin(t);
        f[SNOUTX]=-.055F*sniff;
        f[EARL]=-.20F*flick(frac(age/42F),.72F,.09F);
        f[TAILY]=.05F*Mth.sin(t);
    }

    /** Den rest. Lower the chin between two splayed paws. The rear feet fold beside the hips.
     * The cub presses its muzzle forward twice before the breathing loop settles. */
    private void curl(float[] f,float phase) {
        begin(f);
        float breath=Mth.sin(phase*Mth.TWO_PI);
        float burrow=cub?flick(phase,.08F,.19F)+.57F*flick(phase,.31F,.13F):0;
        f[DY]=Gait.GROUND-by-bottom-.12F-.08F*breath;
        f[ROLL]=.008F*breath;
        f[HEADY]=(cub?.065F:.10F)+.012F*breath-.055F*burrow;
        f[HEADX]=.035F+.006F*breath+.02F*burrow;
        f[HEADZ]=-.024F;
        f[HXO]=(cub?.12F:.30F)-.35F*burrow;
        f[HEAD_DZ]=(cub?-.65F:-1.30F)-.28F*burrow;
        f[HEAD_DY]=(cub?-.92F:1.36F)+.075F*breath-.06F*burrow;
        f[EARL]=.20F;f[EARR]=-.27F-.20F*burrow;f[TAILY]=.44F;
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float side=(i%2==0?1:-1);
            f[FW+i]=1;
            f[FX+i]=fore?-1.51F:-1.42F;
            f[PAW_YAW+i]=-side*(fore?.38F:.17F);
            f[LY+i]=bottom-leg*Mth.cos(f[FX+i])-thick*.5F;
            f[LZ+i]=(fore?4.9F:2.9F)*scale;
            f[LX+i]=side*(fore?1.85F:1.10F)*scale;
        }
    }

    private static float ramp(float t,float lo,float hi) {
        float u=Math.clamp((t-lo)/(hi-lo),0F,1F);
        return u*u*(3-2*u);
    }

    /** A long reach through the forepaws, shoulders up, loose ear-lag through a shake. */
    private void wake(float[] f,float t) {
        begin(f);
        float stretch=ramp(t,.05F,.30F)*(1-ramp(t,.36F,.57F));
        float shake=ramp(t,.53F,.62F)*(1-ramp(t,.80F,.89F));
        float wave=t*Mth.TWO_PI*8F;
        f[PITCH]=.29F*stretch;
        f[DY]=2.1F*stretch;
        f[HEADX]=.19F-.33F*stretch-.24F*ramp(t,.42F,.62F)+.19F*ramp(t,.83F,1);
        f[HEADY]=.54F*shake*Mth.sin(wave);
        f[HEADZ]=.16F*shake*Mth.cos(wave);
        f[EARL]=.55F*shake*Mth.sin(wave-1);
        f[EARR]=.55F*shake*Mth.sin(wave-1.6F);
        f[SNOUTX]=.10F*stretch;
        f[BACK]=-6F*stretch;f[BACK+1]=-5.5F*stretch;
        f[TAILY]=.12F*Mth.sin(t*Mth.TWO_PI);
    }

    /** A short rear, two muzzle snaps and a forward drop into the running gait. */
    private void charge(float[] f,float t) {
        float rise=ramp(t,.02F,.31F)*(1-ramp(t,.46F,.81F));
        float snap=flick(t,.27F,.12F)+.8F*flick(t,.43F,.10F);
        System.arraycopy(base,0,f,0,N);
        float pitch=-.96F*rise;
        standUp(f,pitch);
        f[HEADX]=.11F-.4F*rise-pitch-.20F*snap;
        f[SNOUTX]=.13F*snap;
        f[EARL]=.48F*rise;f[EARR]=-.48F*rise;
        for(int i=0;i<2;i++) {
            f[FW+i]=rise;f[FX+i]=-.8F-pitch+(i==0?.13F:-.13F);
            f[FZR+i]=(i==0?-1:1)*.16F;
        }
    }

    private void graze(float[] f,float phase) {
        float t=phase*Mth.TWO_PI,c=Mth.sin(2*t);
        begin(f);
        f[DY]=.1F*scale;f[PITCH]=.10F;f[HEADX]=(cub?.24F:.70F)+.08F*c;f[HEADY]=.18F*Mth.sin(t);
        f[SNOUTX]=.05F*Mth.sin(6*t);f[EARL]=-.2F*flick(phase,.4F,.1F);f[TAILY]=.1F*Mth.sin(t);
        f[BACK]=-1.2F*Mth.sin(t);   // one fore foot steps up now and then
    }
    /** Hook a cane, draw it in under the nose and strip a second mouthful as the paw comes down.
     *  Follow the bear's synced 50-tick harvest. The preferred paw stays the same between bushes. */
    private void browse(float[] f,float phase,float individual) {
        begin(f);
        int paw=individual<.5F?0:1;
        float side=paw==0?1:-1;
        float reach=ramp(phase,.08F,.40F)*(1-ramp(phase,.45F,.80F));
        float pull=ramp(phase,.40F,.56F)*(1-ramp(phase,.56F,.70F));
        float bite=ramp(phase,.66F,.77F)*(1-ramp(phase,.77F,.90F));
        f[PITCH]=.04F+.035F*reach;
        f[FW+paw]=reach;
        f[FX+paw]=-1.08F-f[PITCH];
        f[LX+paw]=side*1.6F*reach;
        // Clear the toes on the way out. Carry the paw lower on the return stroke.
        f[LY+paw]=-2.6F*ramp(phase,.06F,.22F)*(1-ramp(phase,.25F,.44F))
                -1.9F*ramp(phase,.46F,.60F)*(1-ramp(phase,.63F,.82F));
        f[FZR+paw]=-side*.24F;
        f[HEADX]=.24F+.12F*pull+.16F*bite;
        f[HEADY]=side*(.12F*reach-.16F*bite);
        f[SNOUTX]=.09F*(pull+bite);
        f[EARR]=.30F*flick(phase,.53F,.12F);
        f[TAILY]=.12F*side*reach;
    }
    /** Fishing: the head down over the water and STILL (the X sheets have no pounce; the swipe is its own behaviour). */
    private void fish(float[] f,float phase) {
        float t=phase*Mth.TWO_PI;
        begin(f);
        f[DY]=0F;f[PITCH]=.10F;f[HEADX]=(cub?.29F:.38F)+.015F*Mth.sin(t);f[HEADY]=.10F*Mth.sin(t);
        f[EARL]=-.2F*flick(phase,.4F,.08F);f[TAILY]=.06F*Mth.sin(2*t);
    }
    private void upright(float[] f,float phase,boolean sniff) {
        float t=phase*Mth.TWO_PI;
        begin(f);
        float p=sniff?-.80F+.04F*Mth.sin(t):-1.10F+.03F*Mth.sin(t);
        standUp(f,p);
        for(int i=0;i<2;i++) {
            f[FW+i]=1;
            float world=sniff?-1.15F-.06F*Mth.sin(t+i):-.95F+.12F*Mth.sin(t+i*1.4F);
            f[FX+i]=world-p;f[FZR+i]=(i==0?-1:1)*.15F;
        }
        float want=sniff?-.30F+.10F*Mth.sin(3*t):-.45F+.05F*Mth.sin(2*t);
        f[HEADX]=want-p;f[HEADY]=sniff?.55F*Mth.sin(t):.3F*Mth.sin(t);
        f[SNOUTX]=sniff?.1F*Mth.sin(8*t):.03F*Mth.sin(2*t);
        f[TAILY]=.1F*Mth.sin(2*t);f[EARL]=-.3F*flick(phase,.5F,.08F);
    }
    /** Rock back on the hind feet and reach twice, alternating forepaws. */
    private void stickPlay(float[] f,float t) {
        begin(f);
        float up=ramp(t,.12F,.36F)*(1-ramp(t,.75F,1));
        float pitch=-.88F*up;
        standUp(f,pitch);
        f[FW+2]=f[FW+3]=1;
        f[FX+2]=f[FX+3]=-pitch;
        for(int i=0;i<2;i++) {
            float beat=t-i*.24F;
            float tap=ramp(beat,.29F,.42F)*(1-ramp(beat,.42F,.54F));
            float side=i==0?1:-1;
            f[FW+i]=up;
            f[FX+i]=-.80F-.97F*tap-pitch;
            f[LX+i]=side*(.4F*up+.8F*tap);
            f[FZR+i]=-side*(.1F+.19F*tap);
            f[HEADZ]+=side*.13F*tap;
        }
        f[HEADX]=Mth.lerp(up,headDefault,-.24F)-pitch;
        f[TAILY]=.19F*up*Mth.sin(4*Mth.PI*t);
    }

    /** The swipe: wind-up, a heavy swat of the right paw, recovery. {@code u} is the server's phase. */
    private void swipe(float[] f,float u) {
        float t=u*Mth.TWO_PI;
        begin(f);
        float p=-.30F;standUp(f,p);
        f[FW+1]=1;
        float world;
        if(u<.32F) world=Mth.lerp(MobAnimations.ease(u/.32F),-.6F,-2.2F);
        else if(u<.44F) world=Mth.lerp(MobAnimations.easeIn((u-.32F)/.12F),-2.2F,-.15F);
        else world=Mth.lerp(MobAnimations.ease((u-.44F)/.56F),-.15F,-.6F);
        f[FX+1]=world-p;
        f[FZR+1]=Mth.lerp(MobAnimations.ease(Math.clamp((u-.32F)/.12F,0,1)),.5F,-.45F)*(u>.6F?1-MobAnimations.ease((u-.6F)/.4F):1);
        float strike=u>.3F&&u<.55F?Mth.sin((u-.3F)/.25F*Mth.PI):0;
        f[HEADX]=.32F+.35F*strike;f[HEADY]=-.3F*strike;f[ROLL]=-.05F*strike;f[EARL]=-.15F*strike;
        f[TAILY]=.15F*Mth.sin(t);
    }
    private void eat(float[] f,float phase) {
        float t=phase*Mth.TWO_PI;
        begin(f);
        f[DY]=.4F*scale;f[PITCH]=.08F;
        float bite=Mth.sin(3*t);
        f[HEADX]=(cub?.04F:.32F)+.08F*bite;f[HEADY]=.30F*Mth.sin(2*t)+.10F*Mth.sin(6*t);
        f[SNOUTX]=.06F*bite;
        f[EARL]=-.2F*flick(phase,.2F,.08F);f[TAILY]=.12F*Mth.sin(2*t);
    }
    /** Day bed. The bear stays alert and turns its head. */
    private void rest(float[] f,float phase) {
        float t=phase*Mth.TWO_PI;
        begin(f);
        f[DY]=Gait.GROUND-(by+bottom)-(cub?1.2F:0);
        for(int i=0;i<4;i++) {
            f[FW+i]=1;f[FX+i]=i<2?-1.50F:-1.38F;f[FZR+i]=(i%2==0?1:-1)*(i<2?.12F:.45F);
            f[LY+i]=Gait.GROUND-(by+f[DY])-(leg*Math.abs(Mth.cos(f[FX+i]))+thick/2*Math.abs(Mth.sin(f[FX+i])));
            f[LX+i]=(i%2==0?-1:1)*(i<2?0F:.5F);
        }
        f[HEADX]=-.02F+.03F*Mth.sin(t);f[HEADY]=.3F*Mth.sin(t);
        f[EARL]=-.4F*flick(phase,.3F,.06F);f[EARR]=.4F*flick(phase,.8F,.06F);f[TAILY]=.08F*Mth.sin(t);
    }
    /** Claw sharpening, 160 ticks: rear against a trunk (to tick 30), five long downward rakes, alternating paws, landing on
     *  {@link #RAKE_TICKS}, then settle back to all fours. The paw is raised in the ten ticks before a beat and drawn down by it. */
    private void rake(float[] f,float tick,float distance) {
        begin(f);
        float up=MobAnimations.ease(tick/30F)*(1-MobAnimations.ease((tick-118F)/34F));
        float p=-1.2F*up;
        standUp(f,p);
        // Shift the shoulders back enough to clear the muzzle and keep the hind legs vertical.
        f[DZ]+=(12.5F-distance)*up;
        f[FW+2]=f[FW+3]=1;
        f[FX+2]=f[FX+3]=-p;
        float strike=0;
        for(int i=0;i<2;i++) {
            f[FW+i]=up;
            float angle=-1.42F,release=0;
            for(int k=0;k<RAKE_TICKS.length;k++) {
                if(k%2!=i) continue;
                float a=tick-(RAKE_TICKS[k]-16);
                if(a<0||a>26) continue;
                release=ramp(a,0,5)*(1-ramp(a,8,11));
                angle-=.61F*ramp(a,0,11);
                angle+=.94F*ramp(a,11,16)-.33F*ramp(a,16,26);
                strike=Math.max(strike,ramp(a,11,16)*(1-ramp(a,16,21)));
            }
            f[FX+i]=angle-p;
            // As on a climb, project the leading paw corner onto the near face of the log.
            if(up>.5F) {
                float reach=-leg*Mth.sin(angle)+thick*.5F*Math.abs(Mth.cos(angle));
                f[LY+i]=ramp(up,.5F,1)*(-distance+1.6F*release+reach-f[DZ]-Mth.cos(p)*fz)/Mth.sin(p);
            }
        }
        f[HEADX]=Mth.lerp(up,headDefault,-.50F-p)+.18F*strike;
        // On all fours the nose reaches beyond the wrists. Leave room for its sweep on the way up and down.
        float tilt=p+f[HEADX];
        float nose=9F*Mth.cos(p)+12F*Mth.cos(tilt)+3.5F*Math.abs(Mth.sin(tilt))+.45F;
        f[DZ]=Math.max(f[DZ],nose-distance);
        f[HEADY]=.15F*Mth.sin(tick*.07F);
        f[TAILY]=.12F*Mth.sin(tick*.12F);
        f[EARL]=-.2F*strike;
    }

    /** The server faces away from the tree for a rub. Press the upper back against
     * the bark and slide it over a sixteen-tick cycle, with the feet planted. */
    private void rub(float[] f,BrownBearRenderState state) {
        begin(f);
        float up=ramp(state.phase,0,.17F)*(1-ramp(state.phase,.8F,1));
        float beat=Mth.sin(state.ageInTicks*Mth.TWO_PI/16F);
        float pitch=-1.64F*up;
        standUp(f,pitch);
        float slide=up*(.75F+.75F*beat);
        // The tail and rump are closer than the back until the shoulders rotate past vertical.
        float sn=Mth.sin(pitch),cs=Mth.cos(pitch);
        float back=-(state.black?6.25F:8F)*sn-(cs>0?1F:12F)*cs;
        float rump=Math.max(10*cs-6*sn,12*cs-3.5F*sn);
        float contact=state.treeDistance-Math.max(back,rump);
        f[DZ]=Math.min(contact,Mth.lerp(up,f[DZ],contact));
        f[DY]+=slide;
        f[HEADX]=Mth.lerp(up,headDefault,-.35F-pitch+.10F*beat);
        f[HEADY]=.18F*up*beat;
        for(int i=0;i<2;i++) {
            f[FW+i]=up;
            f[FX+i]=-.48F-pitch+(i==0?1:-1)*.09F*beat;
            f[FW+i+2]=1;
            f[FX+i+2]=-pitch;
            f[LY+i+2]=-slide*cs;
            f[LZ+i+2]=slide*sn;
        }
    }

    /** Sit back on the haunches with the forepaws tucked onto the hind feet. Use
     *  the cub's usual ear flicks and gaze without taking steps as the owner moves. */
    private void perch(float phase) {
        idle(out,phase);
        out[PITCH]=-.90F;
        out[DY]=out[ROLL]=0;
        out[HEADX]+=.90F;
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            out[FW+i]=1;
            out[FX+i]=fore?.72F:-.32F;
            out[LZ+i]=fore?-1:0;
        }
        apply(out);
        salmon.visible=false;
    }

    /** Claws travel down the bark on the planted half of the step. Take the clock
     *  from interpolated height so a bear at a nest keeps its footing and a
     *  descending bear retraces the same holds. The route faces the adjacent
     *  block, whose near face is eight model units in front of the bear. */
    private void climb(BrownBearRenderState s) {
        float stride=cub?.65F:1.24F; // rise in blocks per full wrist cycle
        float hindLead=cub?.12F:.20F; // leave space below the descending forepaw
        float foreSpread=cub?.7F:1.5F;
        float step=frac((float)((s.y%stride)/stride)+s.individual);
        begin(out);
        float pitch=-1.48F;
        out[PITCH]=pitch;
        out[DY]=cub?-1.5F:-2.6F;
        out[DZ]=cub?-.85F:5;
        // Tuck the cub's longer muzzle back from the trunk so both ages can look up at the same angle.
        out[HEAD_DY]=cub?-1.60F:0;
        out[HEADX]=-.84F-pitch;
        out[HEADY]=.07F*(ramp(step,0,.46F)-ramp(step,.50F,.96F)-.5F);
        out[EARL]=-.22F*flick(step,.24F,.12F);
        out[EARR]=.20F*flick(step,.74F,.12F);
        for(int i=0;i<4;i++) {
            boolean fore=i<2,left=(i&1)==0;
            float u=frac(step+(left?0:.5F)+(fore?0:hindLead));
            // The opposite paw takes weight before this one lifts away.
            float release=ramp(u,.58F,.73F)*(1-ramp(u,.82F,1));
            float angle=u<.58F?Mth.lerp(u/.58F,-2.03F,-1.13F):Mth.lerp(ramp(u,.58F,1),-1.13F,-2.03F);
            float spread=0;
            if(s.raiding&&!cub&&fore&&u>=.5F) {
                // Keep the other forepaw planted. Lift clear of the bark, hook
                // higher, then pull down on the same beat as the hive strike.
                // Each 26-tick pass sends 0 through .96, including the last one before descent.
                float reachUp=ramp(s.phase,.04F,.48F)*(1-ramp(s.phase,.62F,.96F));
                float hook=ramp(s.phase,.26F,.51F)*(1-ramp(s.phase,.82F,.96F));
                angle=Mth.lerp(reachUp,angle,-2.42F);
                release=Mth.lerp(hook,Math.max(release,flick(s.phase,.06F,.36F)),0);
                spread=ramp(s.phase,.04F,.34F)*(1-ramp(s.phase,.75F,.96F));
            }
            float reach=-leg*Mth.sin(angle)+thick*.5F*Math.abs(Mth.cos(angle));
            // Adult hind cubes sit .2 units farther back on their pivots.
            if(!fore&&!cub) reach-=.2F*Mth.cos(angle);
            out[FW+i]=1;
            out[FX+i]=angle-pitch;
            out[LY+i]=(-8.08F+release*2.2F*scale+reach-out[DZ]-Mth.cos(pitch)*(fore?fz:hz))/Mth.sin(pitch);
            float side=release*.75F*scale+(fore?foreSpread:0);
            // Clear the cheek even when thin, while keeping the shoulder attached.
            if(spread>0)side=Mth.lerp(spread,side,9.1F/body.xScale-hx);
            out[LX+i]=(left?1:-1)*side;
        }
        apply(out);
    }

    /** Four deliberate lifts, with a longer hold for the last bite. */
    private static float bites(float t) {
        return ramp(t,.17F,.24F)-ramp(t,.27F,.34F)
                +ramp(t,.35F,.42F)-ramp(t,.45F,.52F)
                +ramp(t,.53F,.60F)-ramp(t,.63F,.70F)
                +ramp(t,.71F,.76F)-ramp(t,.80F,.85F);
    }

    /** Tuck onto the rump with the hind paws sticking out in front. Keep the
     *  floor under the hips during the change from feet to seat and back. */
    private void sitForComb(float t) {
        float sit=ramp(t,0,.14F)*(1-ramp(t,.86F,1));
        float bite=bites(t);
        float pitch=-1.17F*sit;
        body.xRot=pitch;
        body.z=2.3F*scale*sit;
        // The cub's deep cheeks would hide the comb. Tuck the chin back
        // while sitting and let the larger adult muzzle rise with the bite.
        if(cub) {
            head.y=-2.35F*sit;
            head.z-=.85F*sit;
        } else head.z-=1.25F*bite;
        head.xRot=Mth.lerp(sit,headDefault,(cub?.03F:.16F)+.13F*bite-pitch);
        head.yRot=Mth.lerp(sit,head.yRot,.06F*(1-bite));
        head.zRot=Mth.lerp(sit,head.zRot,-.055F*bite);
        snout.xRot=Mth.lerp(sit,snout.xRot,-.07F*bites(t-.025F));
        earL.zRot-=.28F*flick(t,.36F,.09F);
        earR.zRot+=.25F*flick(t,.68F,.09F);
        tail.xRot=Mth.lerp(sit,tail.xRot,.45F);
        // The comb has at least six solid texels either side of centre.
        // Keep a texel inside each paw even as it appears and disappears.
        float grip=thick*.5F+5F*combScale(t);
        float rear=Mth.lerp(sit,0,cub?-1.28F:-1.425F);
        float rump=bottom*Mth.cos(pitch)-(cub?6.5F:10)*Mth.sin(pitch);
        float footDepth=-hz*Mth.sin(pitch)+leg*Mth.cos(rear)-(thick*.5F+(cub?0:.2F))*Mth.sin(rear);
        body.y=Gait.GROUND-Math.max(rump,footDepth);
        for(int i=0;i<4;i++) {
            var l=legs[i];
            boolean fore=i<2;
            float x=fore?grip:hx+.65F*scale;
            l.x=Mth.lerp(sit,l.x,(i%2==0?x:-x)/body.xScale);
            l.y=0;
            l.z=Mth.lerp(sit,l.z,fore?fz:hz);
            l.xRot=(fore?Mth.lerp(sit,0,-.83F-.37F*bite):rear)-pitch;
            l.zRot=l.yRot=0;
        }
    }

    void toForepaw(PoseStack pose,int side) {
        body.translateAndRotate(pose);
        legs[side].translateAndRotate(pose);
    }

    static float combSize(float t) {
        return ramp(t,.14F,.18F)*(1-.24F*ramp(t,.4F,.78F))*(1-ramp(t,.81F,.86F));
    }

    private float combScale(float t) {return (cub?.30F:.48F)*combSize(t);}

    /** Both forelegs move together while the comb is visible. Place its centre
     *  on their shared wrist line and keep the broad face turned outward. */
    void toComb(PoseStack pose,float t) {
        body.translateAndRotate(pose);
        var paw=legs[0];
        float y=paw.y+leg*Mth.cos(paw.xRot);
        float z=paw.z+leg*Mth.sin(paw.xRot);
        pose.translate(0,y/16,z/16);
        pose.scale(1/body.xScale,1,1);
        pose.rotateDegrees(Axis.XP,-body.xRot*Mth.RAD_TO_DEG-12F+16F*bites(t));
        pose.rotateDegrees(Axis.ZP,180);
        float size=combScale(t);
        pose.scale(size,size,size);
    }

    /** Snap the nose up and shake out the ears. Against bark the head draws back
     * between the forelegs. Keep the jaw steady during a bite. */
    private void shrugOffSting(BrownBearRenderState s) {
        float t=s.raidSting;
        if(cub||t<=0||t>=1) return;
        float weight=Mth.sin(Mth.PI*t);
        weight*=weight;
        float wave=Mth.PI*3*t;
        float shake=weight*Mth.sin(wave);
        float free=s.eatingComb?.35F*(1-bites(s.combProgress)):1;
        head.xRot-=.16F*weight*free;
        head.yRot+=(s.climbing?.018F:.24F)*shake*free;
        if(!s.climbing) head.zRot+=.09F*weight*Mth.cos(wave)*free;
        earL.zRot-=weight*(.42F+.22F*Mth.sin(wave-.8F));
        earR.zRot+=weight*(.42F-.22F*Mth.sin(wave-1.4F));
    }

    /** BD-10. Lift the muzzle quickly, let the ears fold a beat later and keep the legs free to flee. */
    private void bawl(BrownBearRenderState s) {
        float t=s.bawl;
        if(!cub||t<=0||t>=1)return;
        float awake=1-Math.max(s.sleep,s.rest);
        float lift=awake*ramp(t,0,.33F)*(1-ramp(t,.47F,1));
        float fold=awake*ramp(t,.07F,.38F)*(1-ramp(t,.55F,1));
        head.xRot=Mth.lerp(lift,head.xRot,-.54F-body.xRot);
        head.y-=.36F*lift;
        head.yRot*=1-.72F*lift;
        earL.zRot-=.54F*fold;
        earR.zRot+=.54F*fold;
    }

    // ------------------------------------------------------------------------------------------------ the frame to the parts
    @Override public void setupAnim(BrownBearRenderState s) {
        super.setupAnim(s);
        float age=s.ageInTicks,ind=s.individual;
        if(cub&&s.onShoulder) {
            perch(frac(age/80F+ind));
            return;
        }
        if(s.climbing||s.eatingComb) {
            condition(s.fat);
            if(s.climbing) climb(s);
            else sitForComb(s.combProgress);
            shrugOffSting(s);
            salmon.visible=false;
            return;
        }
        float moving=Math.min(1,s.walkAnimationSpeed);
        float u=upGait(moving);
        var cyc=(cub?CUB_CYCLES:CYCLES)[Math.round(u*STEPS)];
        float pos=cub?s.walkAnimationPos/3F:s.walkAnimationPos;      // a baby's walk position runs three times as fast
        float drive=Gait.settle(moving),still=1-drive;

        // ---- the weights, eased on the entity; if they overlap (a transition) they share the frame
        Arrays.fill(wk,0F);
        wk[K_REAR]=s.rear;wk[K_SNIFF]=s.sniff;
        // RubTreeGoal is adult-only. Never project a stale tree contact onto the shorter cub rig.
        wk[K_RUB]=cub?0:s.rub;wk[K_RAKE]=cub?0:s.mark;
        // the swipe is the server's own phase, not eased: fade it in and out at the ends of the stroke
        wk[K_SWIPE]=s.swipe>.001F?Math.min(1F,Math.min(s.swipe/.12F,(1-s.swipe)/.12F)):0F;
        wk[K_SLEEP]=s.sleep;wk[K_REST]=s.rest;wk[K_EAT]=s.feed;wk[K_GRAZE]=s.graze;
        // BROWSE also covers the approach. Keep the walk through the patch and release
        // the pose on the last transmitted phase (49/50), before the next bush.
        if(!cub&&s.browse>0) wk[K_BROWSE]=s.browse*still*ramp(s.phase,0,.18F)*(1-ramp(s.phase,.82F,.98F));
        wk[K_FISH]=s.fish;wk[K_PLAY]=s.play;
        wk[K_DEN]=s.denWalk*(1-s.sleep);
        float groggy=ramp(s.groggy,0,.08F)*(1-ramp(s.groggy,.88F,1));
        float charge=ramp(s.denCharge,0,.1F)*(1-ramp(s.denCharge,.8F,1));
        float wake=Math.max(groggy,charge);
        if(wake>0) {
            for(int i=0;i<KINDS;i++) if(i!=K_SLEEP) wk[i]*=1-wake;
            wk[K_GROGGY]=groggy*(1-s.sleep);
            wk[K_CHARGE]=charge*(1-s.sleep);
        }
        float sum=0;
        for(int i=0;i<KINDS;i++) {if(wk[i]<.002F) wk[i]=0;sum+=wk[i];}
        if(sum>1) for(int i=0;i<KINDS;i++) wk[i]/=sum;
        if(sum>1) sum=1;

        // ---- the gait (idle blended into the walk by speed), then each behaviour over it
        clear(base);
        if(still>.001F) {idle(scratch,frac(age/80F+ind));add(base,scratch,still);}
        if(drive>.001F) {gaitPose(scratch,cyc,u,pos);add(base,scratch,drive);}
        for(int i=0;i<N;i++) out[i]=base[i]*(1-sum);
        if(sum>0) {
            for(int k=0;k<KINDS;k++) {
                float w=wk[k];
                if(w<=0) continue;
                switch(k) {
                    case K_REAR -> upright(scratch,frac(age/64F+ind),false);
                    case K_SNIFF -> upright(scratch,frac(age/56F+ind),true);
                    case K_RAKE -> rake(scratch,s.phase*RAKE_LENGTH,s.treeDistance);
                    case K_RUB -> rub(scratch,s);
                    case K_SWIPE -> swipe(scratch,s.swipe);
                    case K_SLEEP -> curl(scratch,frac(age/(cub?96F:144F)+ind));
                    case K_DEN -> denWalk(scratch,age+ind*42F);
                    case K_GROGGY -> wake(scratch,s.groggy);
                    case K_CHARGE -> charge(scratch,s.denCharge);
                    case K_REST -> rest(scratch,frac(age/100F+ind));
                    case K_EAT -> eat(scratch,frac(age/48F+ind));
                    case K_GRAZE -> graze(scratch,frac(age/64F+ind));
                    case K_BROWSE -> browse(scratch,s.phase,ind);
                    case K_FISH -> fish(scratch,frac(age/96F+ind));
                    default -> {
                        if(cub&&s.stickPlay) stickPlay(scratch,s.phase);
                        else {
                            var run=(cub?CUB_CYCLES:CYCLES)[STEPS];
                            gaitPose(scratch,run,1F,age*.5F*scale+ind*run.stride());
                        }
                    }
                }
                add(out,scratch,w);
            }
        }
        // Let the head lead, with the ears and tail trailing. Apply roll before solving the planted feet.
        if(s.shoreShake>0&&s.shoreShake<1) {
            float t=s.shoreShake;
            float w=still*(1-Math.max(s.sleep,s.rest))*ramp(t,0,.18F)*(1-ramp(t,.68F,1));
            float a=Mth.TWO_PI*(3.6F*t-.65F*t*t);
            out[HEADY]+=w*.43F*Mth.sin(a);
            out[HEADZ]+=w*.19F*Mth.cos(a);
            out[EARL]+=w*.42F*Mth.sin(a-.85F);
            out[EARR]+=w*.42F*Mth.sin(a-1.22F);
            out[ROLL]+=w*.06F*Mth.sin(a-1.65F);
            out[TAILY]+=w*.46F*Mth.sin(a-2.6F);
        }
        apply(out);

        // ---- over the blended pose: the year's fat (a thin bear is a narrower one), and where the animal is looking
        condition(s.fat);
        body.x=s.treeSide*(wk[K_RAKE]+wk[K_RUB]);
        boolean stepping=(drive>0&&sum<1)||wk[K_DEN]>0||wk[K_PLAY]>0;
        float feeding=wk[K_EAT]+wk[K_GRAZE]+wk[K_BROWSE];
        boolean fishing=!stepping&&(wk[K_FISH]>0||wk[K_SWIPE]>0);
        if(stepping||feeding>0||wk[K_SLEEP]>0||wk[K_REST]>0||wk[K_GROGGY]>0||wk[K_CHARGE]>0
                ||wk[K_SNIFF]>0||fishing) clearFloor(feeding,fishing);
        // The head follows the eyes, except where the pose has put it (asleep, lying up, at the bark, striking).
        float freeLook=(1-wk[K_SLEEP])*(1-.7F*wk[K_REST])*(1-wk[K_RAKE])*(1-wk[K_RUB])*(1-wk[K_SWIPE]*.7F);
        freeLook*=1-Math.min(1F,wk[K_DEN]*.82F+wk[K_CHARGE]*.85F+wk[K_GROGGY]);
        // LivingEntityRenderer has already subtracted the body heading.
        float yaw=Math.clamp(s.yRot*(Mth.PI/180F),-.9F,.9F);
        head.yRot+=yaw*.5F*freeLook*(1-.75F*wk[K_BROWSE]);
        // The feeding pose already lowers the muzzle. Adding the look controller's downward
        // pitch a second time puts a cub's chin or the end of a held salmon through the soil.
        float nod=Math.clamp(s.xRot*(Mth.PI/180F),-.8F,.8F)*.5F*freeLook;
        if(nod>0) nod*=1-ramp(feeding+wk[K_FISH],0,.30F);
        head.xRot+=nod;
        // The salmon is drawn only while it is a salmon being eaten.
        salmon.visible=s.salmon&&wk[K_EAT]>.3F;
        if(salmon.visible) {salmon.yRot=.7F+.15F*Mth.sin(out[HEADY]*3);salmon.zRot=.1F;}
        else if(cub)bawl(s);
        else shrugOffSting(s);
    }

    private void condition(float fat) {
        float d=fat-.35F;
        float sx=d<0?1+.25F*d:1+.10F*d;
        body.xScale=sx;head.xScale=1/sx;tail.xScale=1/sx;
        for(var l:legs) l.xScale=1/sx;
    }

    /** Project the physical cuboid of each paw onto the vertical axis. The two
     *  endpoints of a blend can both clear the ground while a corner in between
     *  passes through it. Unfold from the shoulder, keeping the joint inside
     *  the body, and reserve vertical adjustment for the last fraction of a texel. */
    private void clearFloor(float feeding,boolean fishing) {
        hipBasis.rotationZYX(body.zRot,body.yRot,body.xRot).scale(body.xScale,1,1);
        float fold=ramp(wk[K_SLEEP]+wk[K_REST],0,.15F);
        for(var l:legs) {
            l.y=Mth.lerp(fold,l.y,Math.max(0,l.y));
            float hip=body.y+hipBasis.m01()*l.x+hipBasis.m11()*l.y+hipBasis.m21()*l.z;
            float room=Gait.GROUND-hip;
            float sink=reachY(l,l.xRot)-room;
            if(fold>0 && sink>.12F && l.xRot> -1.6F) {
                float low=-1.6F,high=l.xRot;
                // A block leg has no knee. Keep the bottom corner on the floor
                // while swinging the paw forward through the short part of the arc.
                for(int step=0;step<9;step++){
                    float mid=(low+high)*.5F;
                    if(reachY(l,mid)>room) high=mid; else low=mid;
                }
                l.xRot=Mth.lerp(fold,l.xRot,low);
                sink=reachY(l,l.xRot)-room;
            }
            // When the shoulders tip forward over a meal the planted feet may also fall just short.
            // Cubs scenting comb and adults watching bees both rock back on their hind feet.
            // At the bank only the right forepaw leaves the ground during a swipe.
            if((wk[K_SNIFF]>0&&(l==legs[2]||l==legs[3]))||(fishing&&(wk[K_SWIPE]==0||l!=legs[1])))
                l.y-=sink/Math.max(.3F,hipBasis.m11());
            else if(sink>0||feeding>0) l.y-=Math.max(sink,-.35F*feeding)/Math.max(.3F,hipBasis.m11());
        }
    }

    private float reachY(ModelPart l,float angle) {
        pawBasis.set(hipBasis).rotateZYX(l.zRot,l.yRot,angle).scale(l.xScale,1,1);
        float half=thick*.5F;
        // The adult hind leg spans -2.8 to +3.2 along local Z.
        float offset=!cub&&(l==legs[2]||l==legs[3])?.2F:0;
        return offset*pawBasis.m21()+half*(Math.abs(pawBasis.m01())+Math.abs(pawBasis.m21()))
                +Math.max(leg*pawBasis.m11(),-half*pawBasis.m11());
    }

    private void apply(float[] f) {
        body.y=by+f[DY];body.z=f[DZ];body.xRot=f[PITCH];body.zRot=f[ROLL];body.yRot=f[YAW];
        head.y=f[HEAD_DY];head.z=(cub?-5:-9)+f[HEAD_DZ];
        head.x=f[HXO];head.xRot=f[HEADX];head.yRot=f[HEADY];head.zRot=f[HEADZ];snout.xRot=f[SNOUTX];
        earL.zRot=f[EARL];earR.zRot=f[EARR];tail.yRot=f[TAILY];tail.xRot=f[TAILX];
        for(int i=0;i<4;i++) {
            float hxs=(i%2==0?1:-1)*hx,hzs=i<2?fz:hz;
            float down=Gait.toGround(body.y,hxs+f[LX+i],0,hzs+f[LZ+i],f[PITCH],f[ROLL],0);
            foot.back=f[BACK+i];foot.down=down-f[LIFT+i];
            Gait.intoBody(foot,f[PITCH]);
            Gait.solveOne(foot,leg,0);
            foot.down-=.9F*thick/2*Math.abs(Mth.sin(foot.upper));
            Gait.solveOne(foot,leg,0);
            float w=f[FW+i];
            var l=legs[i];
            l.yRot=f[PAW_YAW+i];
            l.xRot=Mth.lerp(w,foot.upper,f[FX+i]);
            l.zRot=Mth.lerp(w,Gait.againstRoll(f[ROLL],0,leg),f[FZR+i]);
            l.x=hxs+f[LX+i];l.z=hzs+f[LZ+i]+(1-w)*foot.slideZ;
            l.y=f[LY+i]+(1-w)*foot.slideY;
        }
    }
}
