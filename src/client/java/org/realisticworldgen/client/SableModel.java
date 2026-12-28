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

/** SMALL FAUNA 2.20 (SF-32). The installed sable (look A): the sable at vanilla's box economy. ELEVEN parts, every one a plain cuboid (r2: the round-faced, big-eyed, bushy-tailed cut).
 *
 *  <pre>
 *   body    ONE 5 x 4 x 12 box -- the whole long low back. The bound is the body pitching and sinking over the legs; there
 *           is no spine joint (that is what B adds).
 *   head    5 x 5 x 4 (r2: wider and shorter than the first cut -- a round cub face, as wide as the body), snout 2 x 2 x 2
 *   ears    two 2 x 2 x 1 dark slabs wide-set on the crown, a pale inner texel, tilted out (r2: no longer pale horns)
 *   legs    four 2 x 4 x 2 posts, hips buried one unit in the body so only three show; one link, solved with
 *           Gait.solveOne
 *   tail    3 x 3 x 4 root then a 2 x 2 x 3 tip -- two hinges that taper (r3: a bushy tail is a third of the body and well
 *           under its depth, not a block as thick as the animal; carried low with the tip lifted)
 *  </pre>
 *  Eighteen long nose to rump, six and a half of tail. Eyes are painted on the head's front corners, flush. */
public final class SableModel extends EntityModel<SableRenderState> {
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,13),
            CHASE=new Gait.Cycle(Gait.Pattern.BOUND,.38F,18),
            SHAMBLE=new Gait.Cycle(Gait.Pattern.WALK,.64F,7),
            CLIMB=new Gait.Cycle(Gait.Pattern.WALK,.60F,8);
    static final float BODY_Y=19F,HIP_Y=1F,LEG=4F,CLEAR=1.6F;
    static final float[] LEG_X={1.9F,-1.9F,1.9F,-1.9F},LEG_Z={-4.2F,-4.4F,4.0F,4.2F};
    static final float STAND_PITCH=-1.15F;
    static final int[] LEG_U={46,54,46,54},LEG_V={10,10,16,16};

    private final ModelPart body,head,snout,earL,earR,tail,tip;
    private final ModelPart[] leg=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();
    private final CanopyRenderer contact=new CanopyRenderer();

    public SableModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        earR=head.getChild("ear_right");
        earL=head.getChild("ear_left");
        tail=body.getChild("tail");
        tip=tail.getChild("tip");
        for(int i=0;i<4;i++) leg[i]=body.getChild("leg"+i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-2,-6,5,4,12),
                PartPose.offset(0,BODY_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(34,0).addBox(-2.5F,-2.5F,-4,5,5,4),
                PartPose.offset(0,-.6F,-5));
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(52,0).addBox(-1,-1,-2,2,2,2),
                PartPose.offset(0,.4F,-4));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(34,9).addBox(-1,-2,-.5F,2,2,1),
                PartPose.offsetAndRotation(1.6F,-1.5F,-1.4F,0,0,.22F));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(40,9).addBox(-1,-2,-.5F,2,2,1),
                PartPose.offsetAndRotation(-1.6F,-1.5F,-1.2F,0,0,-.20F));
        var tail=body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,16).addBox(-1.5F,-1.5F,0,3,3,4),
                PartPose.offsetAndRotation(0,-.6F,5.5F,-.12F,0,0));
        tail.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(14,16).addBox(-1,-1,0,2,2,3),
                PartPose.offset(0,0,4));
        for(int i=0;i<4;i++) body.addOrReplaceChild("leg"+i,
                CubeListBuilder.create().texOffs(LEG_U[i],LEG_V[i]).addBox(-1,0,-1,2,4,2),
                PartPose.offset(LEG_X[i],HIP_Y,LEG_Z[i]));
        return LayerDefinition.create(mesh,64,32);
    }

    static float c01(float v) {return Math.clamp(v,0,1);}

    @Override public void setupAnim(SableRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float stand=c01(st.stand),climb=c01(st.climb),down=c01(st.descend),curl=c01(st.curl),eat=c01(st.eat),chase=c01(st.chase);
        var pet=st.companion;
        float meal=pet.meal()*(1-climb),nap=pet.rest*(1-climb)*(1-meal);
        float quiet=1-nap-meal;
        curl=curl*quiet+nap;
        stand=stand*quiet+.56F*meal;
        eat*=quiet;
        chase*=quiet;
        float up=Math.max(stand,climb);
        float grounded=(1-up)*(1-curl);
        float speed=Math.min(1,st.walkAnimationSpeed)*quiet;
        float still=(1-Gait.settle(speed))*grounded*(1-eat);
        float breath=MobAnimations.breathe(t,.10F,own);
        var cycle=Gait.Cycle.between(chase,Gait.Cycle.between(Math.clamp((speed-.075F)/.05F,0,1),SHAMBLE,BOUND),CHASE);
        float pos=st.walkAnimationPos;
        float drive=Gait.settle(speed)*grounded*(1-eat*.9F);
        float sink=Gait.sink(cycle,pos,4,LEG)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,LEG)*drive;
        float gait=pos/cycle.stride();

        // ---- THE BODY: one box. Ground pose first, then the upright poses blended over it.
        float gy=BODY_Y+sink*.9F+still*.14F*breath+eat*.4F-chase*.8F;
        float gp=nose*.06F+still*.03F*breath+eat*.08F+chase*.10F;
        float gz=lean*.09F+still*.016F*Mth.sin(t*.023F+own*1.7F);
        float standY=24-(2*Mth.cos(STAND_PITCH)-6F*Mth.sin(STAND_PITCH));
        float climbPitch=-1.50F+down*3.0F;
        body.y=Mth.lerp(curl*curl,Mth.lerp(climb,Mth.lerp(stand,gy,standY),11.9F+down*.1F),21.85F);
        body.xRot=Mth.lerp(climb,Mth.lerp(stand,gp,STAND_PITCH),climbPitch);
        body.yRot=still*.03F*Mth.sin(t*.019F+own*2.3F)+climb*down*Mth.PI+curl*.15F;
        body.zRot=gz*(1-up);
        body.zScale=1+still*.02F*breath-curl*.21F;
        body.xScale=1+curl*.035F*breath;

        // ---- THE HEAD
        float bite=eat>0?MobAnimations.stroke(st.phase*6%1,.35F):0;
        head.xRot=.04F+still*.04F*breath+chase*.30F
                +stand*(.55F+.14F*Mth.sin(t*.07F+own))
                +eat*(.30F+bite*.20F)
                +climb*(.10F-down*.55F)
                +curl*.02F;
        head.yRot=still*.18F*Mth.sin(t*.0145F+own*2.7F)+stand*.75F*Mth.sin(t*.045F+own)
                +climb*.18F*Mth.sin(t*.05F+own)+curl*2.25F;
        head.zRot=still*.05F*Mth.sin(t*.012F+own*3.3F)+curl*.05F;
        // Pull the neck back onto the near shoulder as the spine rounds.
        head.x=-1.30F*curl;
        head.y=-.6F-curl*(st.kit?1.10F:.18F);
        head.z=-5F+curl*1.45F;
        snout.xRot=bite*.20F;
        earL.zRot=-.18F-.10F*Mth.sin(t*.086F+own*1.4F+2.1F)-chase*.35F;
        earR.zRot=.22F+.12F*Mth.sin(t*.10F+own)+chase*.35F;
        earR.xRot=-chase*.25F+stand*.10F*Mth.sin(t*.13F+own);
        earL.xRot=-chase*.25F;
        float scent=st.kit?0:c01(st.scent)*stand*(1-curl)*(1-climb)*(1-chase)*(1-eat)*(1-c01(st.tailPuff));
        if(scent>0) {
            // Counter the upright spine to point the nose at the opening, then sniff twice.
            float sniff=Math.max(0,1-Math.abs(st.phase-.46F)*12)+Math.max(0,1-Math.abs(st.phase-.66F)*12);
            head.xRot=Mth.lerp(scent,head.xRot,-body.xRot+Math.clamp(st.xRot*Mth.DEG_TO_RAD,-.9F,.25F)-.09F*sniff);
            head.yRot*=1-scent;
            snout.xRot-=.18F*sniff*scent;
            earL.xRot-=.26F*scent;
            earR.xRot-=.26F*scent;
        }
        // Rise onto the haunches for two quick bites, wipe one cheek, then cock the head.
        float nibble=meal*(pet.beat(.24F,.076F)+pet.beat(.39F,.086F));
        float wipe=meal*pet.beat(.61F,.16F),tilt=meal*pet.beat(.81F,.13F);
        head.xRot=Mth.lerp(meal,head.xRot,.42F)+.105F*nibble-.20F*tilt;
        head.yRot=Mth.lerp(meal,head.yRot,-.14F*wipe);
        head.zRot+=.24F*tilt-.12F*wipe;
        snout.xRot+=.18F*nibble;
        earR.zRot+=.28F*tilt;
        earL.xRot-=.3F*wipe;
        earR.xRot-=.52F*nap;
        earL.xRot-=.47F*nap;
        if(st.kit) {head.xScale=head.yScale=head.zScale=1.35F;}

        // ---- THE TAIL: two hinges, the tip a beat behind the base
        float late=MobAnimations.lag(t,3F);
        tail.xRot=-.08F+drive*.14F*Mth.sin((gait-.12F)*Mth.TWO_PI)+still*.05F*Mth.sin(late*.03F+own*1.2F)
                +stand*1.58F+climb*.68F+chase*.12F-eat*.10F-curl*.01F;
        tail.yRot=still*.07F*Mth.sin(late*.024F+own*2.1F)+drive*.10F*Mth.sin((gait-.3F)*Mth.TWO_PI)-curl*1.99F;
        tip.xRot=.26F+drive*.20F*Mth.sin((gait-.28F)*Mth.TWO_PI)+still*.06F*Mth.sin(late*.04F+own*2.0F)+climb*.25F-curl*.20F;
        tip.yRot=still*.10F*Mth.sin(late*.03F+own*1.1F)-curl*.85F;
        tail.yRot+=meal*.49F;
        tip.yRot+=meal*(.22F+.38F*pet.beat(.87F,.12F))+.04F*nap*breath;
        float puff=c01(st.tailPuff);
        tail.xScale=tail.yScale=1+.45F*puff;
        tail.z=5.5F-stand*1.5F;tail.y=-.6F-stand*.5F;

        // ---- THE LEGS
        float cp=pos/CLIMB.stride();
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float stand0=Gait.toGround(gy,LEG_X[i],HIP_Y,LEG_Z[i],gp,gz,0);
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*drive,stand0,CLEAR*drive);
            Gait.intoBody(foot,gp);
            Gait.solveOne(foot,LEG,0);
            float shift=still*.04F*Mth.sin(t*.0125F+own*3.1F+i*1.9F);
            float xr=foot.upper+shift,yy=HIP_Y+Math.clamp(foot.slideY*drive,-1F,.8F),zz=LEG_Z[i]+foot.slideZ*drive;
            float zr=(i%2==0?1:-1)*(fore?.05F:.09F);
            // sat up: the fore paws hang before the chest, the haunches are folded forward along the ground
            float sx=fore?1.15F+.12F*Mth.sin(t*.08F+own+i):-.35F;
            xr=Mth.lerp(stand,xr,sx);
            // on bark: each leg works its own beat along the trunk, splayed, belly to the bark
            float ph=(down>.5F?-cp:cp)+(i==0?0:i==1?.5F:i==2?.25F:.75F);
            float cx=.55F*Mth.sin(ph*Mth.TWO_PI);
            xr=Mth.lerp(climb,xr,cx);
            zr=Mth.lerp(climb,zr,(i%2==0?1:-1)*(fore?.35F:.45F));
            // curled: paws tucked flat along the belly
            xr=Mth.lerp(curl,xr,fore?1.38F:-1.38F);yy=Mth.lerp(curl,yy,.30F);
            if(fore&&meal>0) {
                float wash=i==0?wipe:0;
                xr=Mth.lerp(meal,xr,-1.11F)+.08F*nibble-.52F*wash;
                zr=Mth.lerp(meal,zr,i==0?.25F:-.25F)-.52F*wash;
                zz-=.85F*meal-.69F*wash;
                yy+=.52F*meal-.17F*wash;
            }
            leg[i].xRot=xr;leg[i].zRot=zr;leg[i].y=yy;leg[i].z=zz;
            leg[i].yRot=(i%2==0?1:-1)*(.04F+.05F*foot.clearance/CLEAR*drive);
        }
        if(meal>0||nap>0)contact.settle(body);
    }
}
