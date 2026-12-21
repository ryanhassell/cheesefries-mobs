package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.fauna.WoodratDenTap;

/** VU-F2, look gate F-B. THE CAVE WOODRAT (bushy-tailed woodrat, the packrat of lava tubes), on the river otter's bar:
 *  simple, because the otter is best BECAUSE it is simple. ELEVEN parts, about a rabbit long (nose to rump eleven units).
 *
 *  <pre>
 *   body        one 5 x 4 x 6 box, plump
 *   head        one 4 x 3 x 4 box hinged at the front of the body; the EYES (high on the sides) are PAINTED on it, flush
 *   snout       a 2 x 2 x 2 box on the head front: the pink-brown nose at its tip, a mouth line under it, whisker dashes on its sides
 *   ear x2      3 x 2 x 1 plates standing up on the crown (a roll of .15, not splayed); the pair never sits alike
 *   tail x2     a flat 4 x 2 x 3 base and 3 x 2 x 3 tip hinged one behind the other, carried level to a little drooping
 *   leg x4      single boxes hinged INSIDE the body (the hip is buried, the lever is five units, 1.5 of it bare below the
 *               belly): fore legs two wide, hind legs two wide and three deep (the haunch)
 *   trinket     a 2 x 2 x 1 plate in the teeth, shown only while it is carrying one
 *  </pre>
 *
 *  GAIT. A diagonal-pair trot at a short quick stride. The legs are one link each, solved with {@link Gait#solveOne}
 *  and the hip slid by what the link is short by, so a planted foot is dead still.
 *
 *  THE DRUM. Alarmed, the rat lifts its head, throws its ears forward and thumps the HIND feet in turn, six beats a loop,
 *  the rump dropping on each blow and the tail rattling. The trinket, when there is one, stays in the teeth.
 *
 *  Not modelled, by design: the whiskers (painted), the toes, the cheeks. */
public final class CaveWoodratModel extends EntityModel<CaveWoodratRenderState> {
    /** The trot: diagonal pairs, down for six tenths of a cycle, six units of ground a cycle. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.TROT,.60F,6F);
    public static final int BEATS=6;

    static final float BODY_Y=20.5F,HIP_Y=-1.5F,LEG=5F,CLEAR=1.2F;
    /** Fore-right, fore-left, hind-right, hind-left. Never a mirrored pair. */
    static final float[] LEG_X={1.5F,-1.5F,1.5F,-1.5F},LEG_Z={-1.9F,-2.0F,1.4F,1.5F};

    private final ModelPart body,head,snout,earLeft,earRight,tail0,tail1,trinket;
    private final ModelPart[] legs=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public CaveWoodratModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        trinket=head.getChild("trinket");
        tail0=body.getChild("tail0");
        tail1=tail0.getChild("tail1");
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
    }

    /** The parts the held trinket rides, for the item layer the build stage adds: body, head. */
    public ModelPart[] toMouth() {return new ModelPart[]{body,head};}

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-2,-3,5,4,6),
                PartPose.offset(0,BODY_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(22,0).addBox(-2,-1.5F,-4,4,3,4),
                PartPose.offsetAndRotation(0,-.5F,-2.6F,.05F,0,0));
        // The snout: a short box on the head front, its top tip the nose, a hair into the head so no seam shows.
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(52,5).addBox(-1,-1,-1.6F,2,2,2),PartPose.offset(0,.5F,-4));
        // Two ears, wide short plates standing on the crown, a little out and a little back.
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(44,10).addBox(-1.5F,-2,-.5F,3,2,1),
                PartPose.offsetAndRotation(1.3F,-1.3F,-1.0F,-.06F,-.22F,.15F));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(36,10).addBox(-1.5F,-2,-.5F,3,2,1),
                PartPose.offsetAndRotation(-1.3F,-1.4F,-.9F,-.03F,.20F,-.14F));
        // The trinket in the teeth: a small plate under the nose, hidden unless the rat is carrying one.
        head.addOrReplaceChild("trinket",CubeListBuilder.create().texOffs(52,10).addBox(-1,-1,-.5F,2,2,1),
                PartPose.offset(0,1.3F,-5.7F));
        // The bushy tail, two flat boxes (wider than tall): a base off the rump and a tip that trails it, level to drooping.
        var tail0=body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(38,0).addBox(-2,-1,0,4,2,3),
                PartPose.offsetAndRotation(0,-.6F,2.8F,-.08F,0,0));
        tail0.addOrReplaceChild("tail1",CubeListBuilder.create().texOffs(52,0).addBox(-1.5F,-1,0,3,2,3),
                PartPose.offsetAndRotation(0,0,2.8F,-.15F,0,0));
        // Four legs, the hip buried in the barrel; fore legs two wide and two deep, hind legs two wide and three deep (the haunch).
        legs(body,0,0,10,2,2);    // fore right
        legs(body,1,8,10,2,2);    // fore left
        legs(body,2,16,10,2,3);   // hind right
        legs(body,3,26,10,2,3);   // hind left
        return LayerDefinition.create(mesh,64,20);   // rows 18 and 19 of the sheet are transparent padding (nativeTextures needs a multiple of 4)
    }

    private static void legs(net.minecraft.client.model.geom.builders.PartDefinition body,int index,int u,int v,int wide,int deep) {
        body.addOrReplaceChild("leg"+index,CubeListBuilder.create().texOffs(u,v)
                        .addBox(-wide/2F,0,-deep/2F,wide,5,deep),
                PartPose.offset(LEG_X[index],HIP_Y,LEG_Z[index]));
    }

    /** A single hind-foot blow of the drum: the foot lifts through the first six tenths of the beat and falls on the
     *  sixtieth, then lies. */
    static float lift(float b) {return b<.6F?Mth.sin(Mth.PI*b/.6F):0;}
    /** The jolt in the rump after the blow lands, dying away over the rest of the beat. */
    static float thump(float b) {return b<.6F?0:1-(b-.6F)/.4F;}

    @Override public void setupAnim(CaveWoodratRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float speed=Math.min(1,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        float drive=Gait.settle(speed),still=1-drive;
        float alert=Math.clamp(st.alert,0,1),carry=Math.clamp(st.carry,0,1);
        float gait=pos/WALK.stride();
        float breath=MobAnimations.breathe(t,.12F,own);
        // The drum: six beats a loop, the left and the right hind foot in turn.
        float beats=st.drumPhase*BEATS;
        int beat=(int)beats;
        float within=beats-beat;
        float blow=alert*thump(within);
        boolean leftBeat=(beat&1)==0;

        // ---- THE BODY ----
        float bob=Mth.abs(Mth.sin(gait*Mth.TWO_PI))*drive;
        body.y=BODY_Y+still*.10F*breath-.30F*bob+.30F*blow+.4F*alert*(1-drive);
        body.xRot=.09F+.04F*Mth.sin(gait*Mth.TWO_PI*2+.6F)*drive+still*.02F*breath-.10F*alert+.05F*Mth.sin(t*.05F+own)*still;
        body.zRot=.03F*Mth.sin(gait*Mth.TWO_PI)*drive+.02F*Mth.sin(t*.031F+own*1.7F)*still;
        body.yRot=.05F*Mth.sin(gait*Mth.TWO_PI)*drive+.05F*Mth.sin(t*.022F+own*2.1F)*still*(1-alert);
        body.yScale=1+still*.020F*breath;
        body.zScale=1+still*.015F*breath;

        // ---- THE HEAD: looking about, nose working; up when alarmed; lifted with a trinket in the teeth ----
        float look=Math.clamp(Mth.sin(t*Mth.PI/70F+own)*3F,-1,1);
        float twitch=Mth.sin(t*.62F+own)*Mth.sin(t*.07F+own*2)*still;
        head.xRot=.05F+.04F*breath*still-.30F*alert-.14F*carry-.05F*bob*Mth.sin(gait*Mth.TWO_PI*2)+.03F*twitch;
        head.yRot=.30F*look*still*(1-alert)+.08F*Mth.sin(gait*Mth.TWO_PI)*drive;
        head.zRot=.07F*Mth.sin(t*.017F+own*3.3F)*still+.05F*Mth.sin(gait*Mth.TWO_PI)*drive;
        snout.xRot=.12F*twitch-.03F*alert+.02F*carry;
        snout.yRot=.07F*Mth.sin(t*.9F+own)*still*(1-alert);
        trinket.visible=carry>.01F;
        trinket.zRot=.35F*carry+.12F*Mth.sin(t*.4F+own)*carry;
        trinket.yScale=trinket.xScale=Math.max(.01F,carry);

        // ---- THE EARS: one at a time, forward and wide when alarmed, laid back at a run or with a trinket ----
        float flickL=Math.max(0,Mth.sin(t*.113F+own))*Math.max(0,Mth.sin(t*.031F+own*1.3F-1));
        float flickR=Math.max(0,Mth.sin(t*.097F+own*2.2F+2.1F))*Math.max(0,Mth.sin(t*.037F+own*.7F+1));
        float back=.28F*drive+.20F*carry;
        earLeft.xRot=-.10F+.38F*alert-back+.35F*flickL*still;
        earLeft.zRot=.15F+.10F*Mth.sin(t*.10F+own)*still+.12F*alert-.06F*back;
        earLeft.yRot=-.22F-.10F*alert+.05F*Mth.sin(t*.068F+own*1.9F)*still;
        earRight.xRot=-.06F+.36F*alert-back+.35F*flickR*still;
        earRight.zRot=-.14F-.09F*Mth.sin(t*.086F+own*1.4F+2.1F)*still-.12F*alert+.06F*back;
        earRight.yRot=.20F+.10F*alert+.05F*Mth.sin(t*.077F+own*2.6F)*still;

        // ---- THE TAIL: a base and a tip that trails it; rattled on the drum, carried up with a trinket ----
        float late=MobAnimations.lag(t,2.4F);
        tail0.xRot=-.08F-.10F*bob*Mth.sin(gait*Mth.TWO_PI+1)+.08F*carry+.12F*alert+.04F*Mth.sin(late*.03F+own)*still;
        tail0.yRot=.12F*Mth.sin(gait*Mth.TWO_PI+.5F)*drive+.07F*Mth.sin(late*.021F+own*1.9F)*still
                +.34F*Mth.sin(t*1.5F+own)*alert;
        tail0.zRot=.03F*Mth.sin(t*.011F+own*3);
        tail1.xRot=-.15F+.10F*Mth.sin(late*.034F+own+1)*still+.06F*carry-.14F*alert*Mth.sin(t*1.1F);
        tail1.yRot=.22F*Mth.sin(gait*Mth.TWO_PI-.4F)*drive+.12F*Mth.sin(late*.027F+own*2.3F+2)*still
                +.46F*Mth.sin(t*1.5F+own-.8F)*alert;

        float tap=0;
        if(st.denTap>0&&st.denTap<WoodratDenTap.DURATION&&alert==0&&carry>0&&speed<.2F) {
            tap=ease(Math.min(st.denTap,WoodratDenTap.DURATION-st.denTap)/5)
                    *ease((.2F-speed)/.14F)*carry;
            settleFind(st.denTap,tap);
        }

        // ---- THE LEGS: one link each, planted exactly ----
        for(int leg=0;leg<4;leg++) {
            boolean fore=leg<2;
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,0);
            Gait.path(foot,WALK.phase(pos,leg,4),WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            if(!fore&&alert>0) {
                // The drum: the struck foot lifts and drops on the beat, the other keeps a small quick tremor.
                boolean mine=(leg==2)==leftBeat;
                float up=mine?lift(within):.18F*Mth.abs(Mth.sin(t*1.7F+leg));
                foot.down-=alert*up*2.6F;
                foot.back-=alert*up*1.5F;
            }
            if(fore&&alert>0) foot.down+=alert*.5F;
            Gait.intoBody(foot,body.xRot);
            Gait.solveOne(foot,LEG,0);
            legs[leg].xRot=foot.upper;
            legs[leg].y=HIP_Y+foot.slideY;
            legs[leg].z=LEG_Z[leg]+foot.slideZ;
            legs[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,LEG)+(leg%2==0?1:-1)*(fore?.03F:.06F);
            legs[leg].yRot=(leg%2==0?1:-1)*.04F+ModelShapes.jitter(leg,7)*.05F;
            float shift=still*(1-alert)*.035F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
            legs[leg].xRot+=shift;
            if(tap>0) {
                legs[leg].y=Mth.lerp(tap,legs[leg].y,HIP_Y);
                legs[leg].z=Mth.lerp(tap,legs[leg].z,LEG_Z[leg]);
                legs[leg].xRot*=1-tap;
                legs[leg].zRot*=1-tap;
            }
        }
    }

    private static float ease(float f) {
        f=Math.clamp(f,0,1);
        return f*f*(3-2*f);
    }

    private void settleFind(float age,float weight) {
        float distance=Math.min(Math.abs(age-WoodratDenTap.FIRST),Math.abs(age-WoodratDenTap.SECOND));
        float dip=ease(1-distance/4);
        // Brace the feet and level the plate so both corners meet the rock together.
        body.y=Mth.lerp(weight,body.y,BODY_Y);
        body.xRot*=1-weight;
        body.yRot*=1-weight;
        body.zRot*=1-weight;
        body.yScale=Mth.lerp(weight,body.yScale,1);
        body.zScale=Mth.lerp(weight,body.zScale,1);
        head.xRot=Mth.lerp(weight,head.xRot,Mth.lerp(dip,-.15F,.292F));
        head.yRot*=1-weight;
        head.zRot*=1-weight;
        trinket.zRot*=1-weight;
        earLeft.xRot+=weight*dip*.28F;
        earRight.xRot+=weight*dip*.22F;
        tail0.xRot+=weight*(.20F+.11F*dip);
        tail1.yRot+=weight*.53F*Mth.sin((age-2)*.40F);
    }
}
