package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

public final class BelugaModel extends EntityModel<BelugaRenderState> {
    public static final int TEX_W=128,TEX_H=96,CALF_TEX_W=128,CALF_TEX_H=16;

    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {}

    private static final P[] CALF={
        new P("chest","",0,0, -3F,-3F,-3F,6,6,6, 0F,21F,-2F, 0F,0F,0F),
        new P("head","chest",42,0, -2F,-2F,-4F,4,4,4, 0F,0F,-3F, 0F,0F,0F),
        new P("melon","head",58,0, -3F,-4F,-3F,6,4,3, 0F,1F,-2F, 0F,0F,0F),
        new P("beak","head",0,12, -2F,-0.5F,-2F,4,1,2, 0F,1.5F,-4F, 0F,0F,0F),
        new P("jaw","head",90,0, -2F,0F,-3F,4,1,3, 0F,2F,-2F, 0F,0F,0F),
        new P("abdomen","chest",24,0, -2.5F,-2.5F,0F,5,5,4, 0F,-0.5F,3F, 0F,0F,0F),
        new P("stock","abdomen",76,0, -2F,-2F,0F,4,4,3, 0F,-0.5F,4F, 0F,0F,0F),
        new P("fluke","stock",104,0, -3.5F,-0.5F,0F,7,1,3, 0F,-0.5F,3F, 0F,0F,0F),
        new P("flipper_l","chest",12,12, -3F,-0.5F,-1F,3,1,2, 3F,0.5F,-1F, 0F,-25F,20F),
        new P("flipper_r","chest",22,12, 0F,-0.5F,-1F,3,1,2, -3F,0.5F,-1F, 0F,25F,-20F)};

    /** The part names of each layer, the pick's, for the tests. */
    public static List<String> adultParts() {return List.of("chest","neck","skull","melon","beak","jaw","abdomen","stock_0","stock_1","fluke","flipper_l","flipper_r");}
    public static List<String> calfParts() {return Arrays.stream(CALF).map(P::name).toList();}

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var chest=mesh.getRoot().addOrReplaceChild("chest",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6F,-6F,-7F,12F,12F,14F),PartPose.offset(0F,18F,-10F));
        var neck=chest.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(74,26).addBox(-5F,-5.5F,-5F,10F,10F,6F),PartPose.offset(0F,0F,-6F));
        var skull=neck.addOrReplaceChild("skull",CubeListBuilder.create()
                .texOffs(0,26).addBox(-5.5F,-4.4F,-8F,11F,9F,9F),PartPose.offset(0F,-0.5F,-3F));
        skull.addOrReplaceChild("melon",CubeListBuilder.create()
                .texOffs(26,44).addBox(-4.5F,-3.9F,-5F,9F,6F,7F),PartPose.offset(0F,-1.5F,-5F));
        skull.addOrReplaceChild("beak",CubeListBuilder.create()
                .texOffs(86,44).addBox(-4F,-2.1F,-4.5F,8F,3F,5F),PartPose.offset(0F,2F,-7F));
        skull.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(58,44).addBox(-4F,0F,-5F,8F,2F,6F),PartPose.offset(0F,2.9F,-6F));
        var abdomen=chest.addOrReplaceChild("abdomen",CubeListBuilder.create()
                .texOffs(52,0).addBox(-5F,-5.3F,-1F,10F,10F,12F),PartPose.offset(0F,0F,6F));
        var stock_0=abdomen.addOrReplaceChild("stock_0",CubeListBuilder.create()
                .texOffs(40,26).addBox(-3.5F,-4F,-1F,7F,8F,10F),PartPose.offset(0F,-1F,10F));
        var stock_1=stock_0.addOrReplaceChild("stock_1",CubeListBuilder.create()
                .texOffs(0,44).addBox(-2F,-2.5F,-1F,4F,5F,9F),PartPose.offset(0F,-0.5F,8F));
        stock_1.addOrReplaceChild("fluke",CubeListBuilder.create()
                .texOffs(0,58).addBox(-8F,-1F,-1F,16F,2F,5F)
                .texOffs(98,58).addBox(4F,-0.4F,1F,6F,1F,5F)
                .texOffs(0,65).addBox(-10F,-0.4F,1F,6F,1F,5F),PartPose.offset(0F,0.5F,7F));
        chest.addOrReplaceChild("flipper_l",CubeListBuilder.create()
                .texOffs(42,58).addBox(-1F,-1F,-2F,9F,2F,5F),PartPose.offsetAndRotation(5F,2F,-4F,0F,-0.506145F,0.366519F));
        chest.addOrReplaceChild("flipper_r",CubeListBuilder.create()
                .texOffs(70,58).addBox(-8F,-1F,-2F,9F,2F,5F),PartPose.offsetAndRotation(-5F,2F,-4F,0F,0.506145F,-0.366519F));
        return LayerDefinition.create(mesh,128,96);
    }

    public static LayerDefinition createCalfLayer() {return layer(CALF,CALF_TEX_W,CALF_TEX_H);}

    private static LayerDefinition layer(P[] rows,int texW,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,texW,texH);
    }

    // ------------------------------------------------------------------------------------------------------ the numbers of the motion

    /** Ticks of one stroke: cruise 36 to 44 and flee 18 to 22 (beluga.md 10); the calf's strokes are quicker (the plan: 30). */
    public static final float SWIM_PERIOD=40F,FLEE_PERIOD=20F,CALF_SWIM_PERIOD=30F,CALF_FLEE_PERIOD=16F;
    /** The idle channels' periods in ticks: the breath, the flipper scull (about 70), the head looking on the neck (about 110), the fluke drift
     *  (about 90). Their least common multiple is far over 400, and the UUID's individual shifts the phase and size of every one. */
    public static final int[] IDLE_PERIODS={80,70,110,90};
    /** The plan's section 6 table: each link's pitch in degrees at the full stroke and its lag in cycles behind the head (the candidate drew .6 of it). */
    private static final float STROKE=.6F;
    private static final float[][] LINKS={ // neck, skull, chest, abdomen, stock_0, stock_1, fluke
        {2,0},{2,.03F},{2,.05F},{5,.10F},{8,.15F},{11,.20F},{20,.30F}};
    private static final float[][] CALF_LINKS={ // head, chest, abdomen, stock, fluke (the calf has no neck link)
        {3,0},{5,.05F},{5,.10F},{11,.17F},{18,.28F}};

    // the channels of one state's pose (added to the rest pose)
    private static final int NECK=0,SKULL=1,CHEST=2,ABD=3,ST0=4,ST1=5,FLUKE=6,
            CHEST_Y=7,CHEST_Z=8,MELON_Z=9,MELON_X=10,JAW=11,FL_Z=12,FR_Z=13,FL_Y=14,FR_Y=15,ROLL=16,NECK_YAW=17,SKULL_YAW=18,N=19;

    private static final int[] WAVE={NECK,SKULL,CHEST,ABD,ST0,ST1,FLUKE},CALF_WAVE={SKULL,CHEST,ABD,ST1,FLUKE};
    private static final BelugaRenderState.Pose[] POSES=BelugaRenderState.Pose.values();

    static float c01(float v) {return Math.clamp(v,0,1);}
    /** A 0..1 envelope over a state's progress: it rises over the first {@code edge} of it, holds, and falls over the last {@code edge}. */
    static float hold(float p,float edge) {
        float e=Math.min(c01(p/edge),c01((1-p)/edge));
        return e*e*(3-2*e);
    }
    private static float rad(float deg) {return deg*Mth.DEG_TO_RAD;}

    /** The wave: every link's pitch is its table amplitude at the phase {@code ph} (radians) less its lag, times {@code gain}. */
    private static void wave(float[] o,float ph,float gain,boolean calf) {
        var links=calf?CALF_LINKS:LINKS;
        int[] at=calf?CALF_WAVE:WAVE;
        for(int i=0;i<links.length;i++) o[at[i]]+=rad(links[i][0])*STROKE*gain*Mth.sin(ph-links[i][1]*Mth.TWO_PI);
    }

    /** One state's pose in {@code o}. {@code t} is the animation clock in ticks, {@code p} the 0..1 progress of the state, {@code own} the UUID's 0..1. */
    static void pose(BelugaRenderState.Pose s,float p,float t,float own,boolean calf,float[] o) {
        Arrays.fill(o,0F);
        float ph0=own*Mth.TWO_PI,amp=.8F+.4F*own;
        switch(s) {
            case IDLE -> {
                // logging at the surface, level and slow: a breath, the flipper scull, the head looking on the neck, the fluke drifting
                o[CHEST_Y]=-.35F*amp*Mth.sin(t/IDLE_PERIODS[0]*Mth.TWO_PI+ph0);
                float scull=rad(7F)*amp*Mth.sin(t/IDLE_PERIODS[1]*Mth.TWO_PI+ph0*1.3F);
                o[FL_Z]=scull;o[FR_Z]=-rad(7F)*amp*Mth.sin(t/IDLE_PERIODS[1]*Mth.TWO_PI+ph0*1.3F+1.9F);
                float look=Mth.sin(t/IDLE_PERIODS[2]*Mth.TWO_PI+ph0*.7F);
                o[NECK_YAW]=rad(5F)*amp*look;o[SKULL_YAW]=rad(6F)*amp*Mth.sin(t/IDLE_PERIODS[2]*Mth.TWO_PI+ph0*.7F-.7F);
                float drift=Mth.sin(t/IDLE_PERIODS[3]*Mth.TWO_PI+ph0*.5F);
                o[FLUKE]=rad(4F)*amp*drift;o[ST1]=rad(1.5F)*amp*Mth.sin(t/IDLE_PERIODS[3]*Mth.TWO_PI+ph0*.5F-.5F);
                o[SKULL]=rad(.8F)*amp*Mth.sin(t/IDLE_PERIODS[0]*Mth.TWO_PI+ph0-.4F);
            }
            case SWIM,FLEE -> {
                boolean flee=s==BelugaRenderState.Pose.FLEE;
                float period=flee?(calf?CALF_FLEE_PERIOD:FLEE_PERIOD):(calf?CALF_SWIM_PERIOD:SWIM_PERIOD);
                float ph=t/period*Mth.TWO_PI+ph0;
                wave(o,ph,flee?1.7F:1F,calf);
                float scull=rad(6F)*Mth.sin(ph);
                if(flee) { // the dash: the flippers swept back and held tight, the melon pulled in
                    o[FL_Z]=scull-rad(8F);o[FR_Z]=-scull+rad(8F);o[FL_Y]=rad(18F);o[FR_Y]=-rad(21F);o[MELON_Z]=.6F;
                } else {o[FL_Z]=scull;o[FR_Z]=-Mth.sin(ph+.5F)*rad(6F);}
            }
            case BLOW -> {
                // at the surface, the blowhole up: the head and neck lift, the chest heaves once
                float e=Mth.sin(Mth.PI*c01(p));
                o[NECK]=-rad(7F)*e;o[SKULL]=-rad(9F)*e;o[CHEST_Y]=-.9F*e;o[CHEST]=-rad(3F)*e;
                o[FL_Z]=rad(3F)*Mth.sin(t*.3F+ph0);o[FR_Z]=-rad(3F)*Mth.sin(t*.3F+ph0+1.4F);
            }
            case DIVE -> {
                // the arch down, flukes last: the head and chest go under first, the stock and fluke follow (a later part of the same curve)
                float e=hold(p,.45F),late=c01((p-.15F)/.85F);
                late=late*late*(3-2*late);
                o[NECK]=rad(10F)*e;o[SKULL]=rad(12F)*e;o[CHEST]=rad(26F)*e;o[ABD]=rad(8F)*late;o[ST0]=rad(7F)*late;o[ST1]=rad(6F)*late;
                o[FLUKE]=rad(12F)*late;o[CHEST_Y]=-2.5F*e;
                float ph=t/(calf?CALF_SWIM_PERIOD:SWIM_PERIOD)*Mth.TWO_PI+ph0;
                wave(o,ph,.4F,calf);
                o[FL_Z]=rad(4F)*Mth.sin(ph);o[FR_Z]=-rad(4F)*Mth.sin(ph+.5F);
            }
            case SING -> {
                // head nod on the neck, the melon pushed forward on its hinge and 1 unit of slide, the jaw parted (the pink shows)
                float e=hold(p,.18F);
                o[JAW]=.15F*e;o[MELON_Z]=-1F*e;o[MELON_X]=-rad(6F)*e;
                o[NECK]=rad(8F)*e*Mth.sin(p*Mth.TWO_PI*2F);o[SKULL]=rad(3F)*e*Mth.sin(p*Mth.TWO_PI*2F-.5F);
                o[CHEST_Y]=-1.6F*e;
                o[FL_Z]=rad(5F)*Mth.sin(t*.16F+ph0);o[FR_Z]=-rad(5F)*Mth.sin(t*.16F+ph0+1.1F);
                wave(o,t/(calf?CALF_SWIM_PERIOD:SWIM_PERIOD)*Mth.TWO_PI+ph0,.25F,calf);
            }
            case RUB -> {
                // a roll of 90 degrees about the long axis, held; the lower flipper is laid back along the bed, the upper one up
                float e=hold(p,.2F);
                o[ROLL]=Mth.HALF_PI*e;
                o[FL_Z]=rad(72F)*e;o[FL_Y]=rad(10F)*e;o[FR_Z]=rad(12F)*e*Mth.sin(t*.2F+ph0);
                o[FLUKE]=rad(5F)*Mth.sin(t*.25F+ph0);o[ST1]=rad(3F)*Mth.sin(t*.25F+ph0-.5F);
                o[CHEST_Y]=0F;
                wave(o,t/(calf?CALF_SWIM_PERIOD:SWIM_PERIOD)*Mth.TWO_PI+ph0,.25F,calf);
            }
            case FEED -> {
                // a short suction lunge: the head drops and drives forward, the jaw opens to the strike and snaps shut
                float open=p<.45F?Mth.sin(Mth.HALF_PI*c01(p/.45F)):c01(1-(p-.45F)/.2F);
                float drive=Mth.sin(Mth.PI*c01(p));
                o[JAW]=.3F*open;o[NECK]=rad(6F)*drive;o[SKULL]=rad(5F)*drive;o[CHEST_Z]=-1.6F*drive;o[MELON_Z]=.5F*open;
                o[CHEST_Y]=.5F*drive;o[ST1]=-rad(5F)*drive;o[FLUKE]=-rad(8F)*drive;
                o[FL_Z]=-rad(5F)*drive;o[FR_Z]=rad(5F)*drive;
            }
            case SPYHOP -> {
                // head and chest pitched up 40 to 60 degrees, out of the water, the rear bent back toward level so the tail stays shallow
                float e=hold(p,.25F);
                o[NECK]=-rad(14F)*e;o[SKULL]=-rad(14F)*e;o[CHEST]=-rad(24F)*e;o[ABD]=rad(14F)*e;o[ST0]=rad(8F)*e;o[ST1]=rad(5F)*e;
                o[CHEST_Y]=-3.5F*e;
                o[NECK_YAW]=rad(8F)*e*Mth.sin(p*Mth.TWO_PI*1.5F);o[SKULL_YAW]=rad(6F)*e*Mth.sin(p*Mth.TWO_PI*1.5F-.6F);
                o[FL_Z]=rad(9F)*e;o[FR_Z]=-rad(9F)*e;o[FL_Y]=-rad(5F)*e;o[FR_Y]=rad(5F)*e;
                o[FLUKE]=rad(4F)*Mth.sin(t*.2F+ph0);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------ the rig

    private final boolean calf;
    private final ModelPart chest,neck,skull,melon,beak,jaw,abdomen,stock0,stock1,fluke,flipperL,flipperR;

    public BelugaModel(ModelPart root) {
        super(root);
        calf=!root.getChild("chest").hasChild("neck");
        chest=root.getChild("chest");
        neck=calf?null:chest.getChild("neck");
        skull=calf?chest.getChild("head"):neck.getChild("skull");
        melon=skull.getChild("melon");
        beak=skull.getChild("beak");
        jaw=skull.getChild("jaw");
        abdomen=chest.getChild("abdomen");
        stock0=calf?abdomen.getChild("stock"):abdomen.getChild("stock_0");
        stock1=calf?null:stock0.getChild("stock_1");
        fluke=(calf?stock0:stock1).getChild("fluke");
        flipperL=chest.getChild("flipper_l");
        flipperR=chest.getChild("flipper_r");
        // Build the box paths once when baking this layer, before the first pod arrives.
        bounds=new CanopyRenderer.Branch(root);
        root.visit(transforms,(pose,path,i,cube)->{
            if(bounds!=null&&!bounds.capture(path,i,cube))bounds=null;
        });
    }

    public boolean isCalf() {return calf;}

    private final float[] mix=new float[N],one=new float[N];

    @Override public void setupAnim(BelugaRenderState st) {
        super.setupAnim(st);
        var poses=POSES;
        Arrays.fill(mix,0F);
        float t=st.ageInTicks;
        if(st.weight==null||st.weight.length!=poses.length) {
            pose(st.pose,st.progress,t,st.individual,calf,mix);
        } else {
            for(int i=0;i<poses.length;i++) {
                float w=st.weight[i];
                if(w<=1e-4F) continue;
                pose(poses[i],st.progress,t,st.individual,calf,one);
                for(int k=0;k<N;k++) mix[k]+=w*one[k];
            }
        }
        apply(mix);
        // a turn: the head yaws on the neck AHEAD of the chest (the chest stays on the body's heading), and the inside flipper drops
        float yaw=Math.clamp(st.yRot,-45F,45F);
        float turn=rad(yaw);
        if(calf) skull.yRot+=turn;
        else {neck.yRot+=turn*.4F;skull.yRot+=turn*.6F;}
        flipperL.zRot+=rad(14F)*Math.max(0F,yaw/30F);
        flipperR.zRot-=rad(14F)*Math.max(0F,-yaw/30F);
        // the pitch of the look (the game's head pitch), small: a swimmer lifts its head on the neck
        float look=Math.clamp(st.xRot,-30F,30F);
        skull.xRot+=rad(look)*.3F;
        keepOffTheBed();
    }

    /** The box floor, in model units (the chest's belly rests on it at rest), and how far under it a pose may go (FAUNA-STANDARD Z3: the studio's
     *  check 7 fails a model that sinks more than a unit). A roll, a dive or a lunge swings a corner under the floor; the whole animal then rises by
     *  exactly that much, as a body that turns in water does, so the lowest point of any state stays on the bottom of its own box. */
    public static final float FLOOR=24F,SINK_OK=.5F;

    private CanopyRenderer.Branch bounds;
    private final PoseStack transforms=new PoseStack();
    private final Vector3f corner=new Vector3f();
    private float low;
    private void measure(CanopyRenderer.Branch branch) {
        transforms.pushPose();
        branch.part.translateAndRotate(transforms);
        for(int i=0;i<branch.cubes.size();i++)measure(transforms.last(),branch.cubes.get(i));
        for(int i=0;i<branch.children.size();i++)measure(branch.children.get(i));
        transforms.popPose();
    }

    private void measure(PoseStack.Pose pose,ModelPart.Cube cube) {
        // Each axis contributes independently to model Y. Project the deepest
        // corner with the same JOML operation used by the eight-corner check.
        var m=pose.pose();
        float x=m.m01()<0?cube.minX:cube.maxX;
        float y=m.m11()<0?cube.minY:cube.maxY;
        float z=m.m21()<0?cube.minZ:cube.maxZ;
        low=Math.max(low,m.transformPosition(x/16F,y/16F,z/16F,corner).y*16F);
    }

    private void keepOffTheBed() {
        low=-1e9F;
        if(bounds!=null)measure(bounds);
        else root.visit(transforms,(pose,path,i,cube)->measure(pose,cube));
        if(low>FLOOR+SINK_OK) chest.y-=low-FLOOR-SINK_OK;
    }

    private void apply(float[] c) {
        if(neck!=null) {neck.xRot+=c[NECK];neck.yRot+=c[NECK_YAW];}
        skull.xRot+=c[SKULL]+(calf?c[NECK]:0F);
        skull.yRot+=c[SKULL_YAW]+(calf?c[NECK_YAW]:0F);
        chest.xRot+=c[CHEST];chest.y+=c[CHEST_Y];chest.z+=c[CHEST_Z];chest.zRot+=c[ROLL];
        abdomen.xRot+=c[ABD];
        stock0.xRot+=calf?c[ST1]+c[ST0]:c[ST0];
        if(stock1!=null) stock1.xRot+=c[ST1];
        fluke.xRot+=c[FLUKE];
        melon.z+=c[MELON_Z];melon.xRot+=c[MELON_X];
        jaw.xRot+=c[JAW];
        flipperL.zRot+=c[FL_Z];flipperR.zRot+=c[FR_Z];flipperL.yRot+=c[FL_Y];flipperR.yRot+=c[FR_Y];
    }
}
