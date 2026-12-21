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

/** SMALL FAUNA 2.23 (SF2-29, installed by SF2-57). The octopus, the picked LOOK B (round 2): fourteen parts.
 *
 *  <pre>
 *   mantle   one 6 x 5 x 7 box behind the head, tipped up at the back
 *   head     one 7 x 4 x 4 box; the eyes are PAINTED flush on its two side faces, never a part
 *   arm 0..3 the four FRONT arms: a 3 x 2 x 5 base with a 2 x 1 x 5 tip hinged on its end (the curl and the reach)
 *   arm 4..7 the four BACK arms: one part each, a tapering run of two boxes
 *  </pre>
 *
 *  Every part is a sibling of the root, so the mantle can breathe and the head can turn without carrying the arms, and one
 *  {@code dy}/{@code dz} moves the whole body. An arm is aimed by a yaw (its azimuth round the head) and a lift (a pitch). The
 *  four colour states are four skins of one 64 x 52 layout and are never geometry (the renderer picks the skin; a swap is one
 *  whole-skin change, never a blend).
 *
 *  What it reads of the animal ({@link OctopusRenderState}): {@code den} (low, arms tucked under, only the eyes and arm tips
 *  out), {@code crawl}/{@code walk} (the arm gait: each tip planted dead still on the bed while the body goes over it),
 *  {@code pounce} (gather, web flung wide, release), {@code jetting}/{@code jetPhase} (arms drawn into one trailing bundle and a
 *  slow refill then a hard squeeze of the mantle) and {@code reach} (one front arm unrolls toward a player and rolls back). Idle is
 *  never mirror-symmetric: arms drift out of step, one lifted, one swung, one tip turned out where its twin turns in. */
public class OctopusModel extends EntityModel<OctopusRenderState> {
    /** Where each arm points, measured from straight ahead, positive to the +x side. */
    static final float[] PHI={.40F,-.40F,1.0F,-1.0F,1.75F,-1.75F,2.55F,-2.55F};
    /** The back arms are shorter, as an octopus's are. */
    static final float[] LEN={1F,1F,.95F,.95F,.88F,.88F,.80F,.80F};
    static final float RX=2.6F,RZ=1.8F,ARM_CZ=-2.4F,ARM_Y=18.6F;
    static final float MANTLE_Y=16.9F,MANTLE_Z=-2F,HEAD_Y=17.5F,HEAD_Z=-2.6F;
    /** How far below an arm's axis the ground is: the height of the arm pivot over the floor less the arm's own half thickness. */
    static final float STAND=4.4F;
    /** The arm crawl: eight arms, each down for .7 of the cycle, the cycle six units of ground, the arms a beat apart. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.7F,6F);
    /** Model units of ground one gait cycle covers; the renderer turns the entity's blocks walked into cycles with it. */
    public static final float STRIDE=WALK.ground();
    static final float[] OFF={0F,.5F,.25F,.75F,.375F,.875F,.625F,.125F};

    /** Every arm owns its own 18 x 13 block of the 64 x 52 skin (three to a row), so no two arms share a texel. */
    static int cellU(int k) {return (k%3)*18;}
    static int cellV(int k) {return 13+(k/3)*13;}
    /** The idle is never mirror-symmetric: one front arm lifted with its tip rolled up, one side arm swung forward with a
     *  curled tip, one back arm raised and swung, one tip turned out where its twin turns in. */
    static final float[] IDLE_LIFT={0F,.34F,0F,.10F,-.10F,.34F,.16F,-.06F};
    static final float[] IDLE_YAW={0F,-.06F,-.36F,.12F,-.18F,.34F,0F,.30F};
    static final float[] IDLE_CURL={0F,.80F,.55F,0F,0F,0F,0F,0F};

    private static float armX(int k) {return RX*Mth.sin(PHI[k]);}
    private static float armZ(int k) {return ARM_CZ-RZ*Mth.cos(PHI[k]);}

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        root.addOrReplaceChild("mantle",CubeListBuilder.create().texOffs(0,0).addBox(-3,-3,0,6,6,7),PartPose.offset(0,MANTLE_Y,MANTLE_Z));
        root.addOrReplaceChild("head",CubeListBuilder.create().texOffs(26,0).addBox(-3.5F,-2,-2,7,4,4),PartPose.offset(0,HEAD_Y,HEAD_Z));
        for(int k=0;k<8;k++) {
            var pose=PartPose.offset(armX(k),ARM_Y,armZ(k));
            if(k<4) {
                var arm=root.addOrReplaceChild("arm"+k,CubeListBuilder.create().texOffs(cellU(k),cellV(k)).addBox(-1.5F,-1,0,3,2,5),pose);
                arm.addOrReplaceChild("tip"+k,CubeListBuilder.create().texOffs(cellU(k),cellV(k)+7).addBox(-1,0,0,2,1,5),PartPose.offset(0,0,5));
            } else {
                root.addOrReplaceChild("arm"+k,ModelShapes.run(ModelShapes.Axis.Z,0,
                        new ModelShapes.Section(cellU(k),cellV(k),6,3,2),new ModelShapes.Section(cellU(k),cellV(k)+8,10,2,1,0,.5F)),pose);
            }
        }
        return LayerDefinition.create(mesh,64,52);
    }

    private final Gait.Foot footRaw=new Gait.Foot();
    private final ModelPart mantle,head;
    private final ModelPart[] arms=new ModelPart[8],tips=new ModelPart[8];

    public OctopusModel(ModelPart root) {
        super(root);
        mantle=root.getChild("mantle");
        head=root.getChild("head");
        for(int k=0;k<8;k++) {
            arms[k]=root.getChild("arm"+k);
            if(k<4&&arms[k].hasChild("tip"+k)) tips[k]=arms[k].getChild("tip"+k);
        }
    }

    @Override public void setupAnim(OctopusRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float breath=Mth.sin(t*.09F+own);
        float pn=st.pounce;
        float web=pn>0?MobAnimations.easeOut(Math.clamp((pn-.35F)/.15F,0,1))*(1-MobAnimations.ease((pn-.75F)/.25F)):0;
        float gather=pn>0?MobAnimations.ease(Math.min(1,pn/.35F))*(1-MobAnimations.ease((pn-.8F)/.2F))*(1-web):0;
        float jb=st.jetting,dn=st.den;
        // the entity's reach is already one smooth out-and-back (0 at both ends, 1 half way)
        float r=MobAnimations.ease(Math.clamp(st.reach,0F,1F));
        // The dart moves the whole animal. Let the arms gather and open
        // instead of planting walking feet underneath the moving web.
        float walk=st.walk*(1-dn)*(1-jb)*(1-Math.min(1,gather+web));
        float idle=(1-walk)*(1-jb)*(1-dn)*(1-gather)*(1-web)*(1-Math.min(1,r*3));
        // the mantle's pulse in a jet: a slow refill, then a hard squeeze
        float jp=st.jetPhase;
        float fill=jp<.7F?MobAnimations.ease(jp/.7F):1-MobAnimations.easeOut((jp-.7F)/.3F);
        float dy=1.0F*dn-1.0F*gather-3.0F*jb;
        float dz=-2.4F*web+.8F*gather;

        mantle.y=MANTLE_Y+dy;mantle.z=MANTLE_Z+dz;
        mantle.xRot=.12F+.04F*breath*(1-jb)-.30F*web+.10F*r-.22F*dn+.40F*jb;
        mantle.yRot=.05F*Mth.sin(t*.037F+own)*(1-jb);
        float bs=.035F*breath*(1-jb)+.26F*fill*jb;
        mantle.xScale=1+bs;mantle.yScale=1+bs;mantle.zScale=1+.10F*fill*jb;

        head.y=HEAD_Y+dy+.18F*breath*(1-jb);head.z=HEAD_Z+dz;
        head.xRot=-.05F+.06F*Mth.sin(t*.041F+own*2)-.20F*r+.12F*web+.15F*jb;
        head.yRot=.13F*Mth.sin(t*.031F+own*1.3F)*(1-jb)+.30F*r;

        // Only the near arm leaves the den. Uncurl the tip, skim the
        // one-pixel shell surface and fold it back under the mantle.
        int brushArm=st.brush>0?0:1;
        float brush=Math.abs(st.brush)*dn*(1-r)*(1-jb)*(1-walk);
        for(int k=0;k<8;k++) {
            float phi=PHI[k];
            boolean hooked=tips[k]!=null;
            float spread=1+.65F*web-.35F*gather-.85F*jb-.55F*dn;
            if(k==0) spread*=1-.75F*r;
            float straight=-(float)Math.asin(Math.min(.97F,STAND/(10F*LEN[k])));
            float rest=hooked?Mth.lerp(walk,-.62F,straight):straight;
            float yaw=Mth.PI-phi*spread+.09F*Mth.sin(t*.043F+own+k*1.9F)*(1-jb)*(1-dn)+jb*.06F*Mth.sin(t*.6F-k)+IDLE_YAW[k]*idle;
            float lift=rest+.07F*(.5F+.5F*Mth.sin(t*.057F+own*2+k*2.3F))*(1-jb)*(1-walk)
                    +IDLE_LIFT[k]*idle+.85F*gather*(k<4?1F:.35F)+.12F*web+.62F*jb+.14F*dn+(k==0?.62F*r:0)+(k==1?.10F*r:0);
            float len=LEN[k]*(1+.15F*web-.40F*dn+.06F*jb+(k==0?.28F*r:0));
            float swing=0;
            if(walk>0) {
                // THE CRAWL: each arm's tip is planted exactly -- it goes straight back at a constant rate while it is down
                // and comes forward on an arc -- and the arm is aimed at that point, so nothing skates.
                float cf=hooked?.75F:.8F;   // the studio follows the middle of the tip's sole: that is where the foot is
                float restLen=10F*LEN[k]*cf,horizontal=restLen*Mth.cos(straight),yaw0=Mth.PI-phi;
                Gait.path(footRaw,st.crawl+OFF[k],WALK.duty(),WALK.reach(),STAND*cf,2.4F*cf);
                float tx=horizontal*Mth.sin(yaw0),ty=footRaw.down,tz=horizontal*Mth.cos(yaw0)+footRaw.back;
                float pl=10F*len*cf*Mth.cos(lift);
                float px=pl*Mth.sin(yaw),py=-10F*len*cf*Mth.sin(lift),pz=pl*Mth.cos(yaw);
                float bx=Mth.lerp(walk,px,tx),by=Mth.lerp(walk,py,ty),bz=Mth.lerp(walk,pz,tz);
                float l=Mth.sqrt(bx*bx+by*by+bz*bz);
                yaw=(float)Math.atan2(bx,bz);lift=-(float)Math.asin(Math.clamp(by/l,-1F,1F));len=l/(10F*cf);
                swing=footRaw.clearance/(2.4F*cf);
            }
            var arm=arms[k];
            arm.x=armX(k);arm.y=ARM_Y+dy;arm.z=armZ(k)+dz;
            arm.yRot=yaw;arm.xRot=lift;arm.zScale=len;
            if(hooked) {
                float curl=(.34F+.10F*(.5F+.5F*Mth.sin(t*.071F+own+k*1.7F)))*(1-walk)
                        +.55F*swing*walk+.45F*gather+.45F*dn+IDLE_CURL[k]*idle;
                curl*=1-jb;
                if(k==0) curl=Mth.lerp(r,curl,0F);
                tips[k].xRot=curl;
                tips[k].yRot=(k==3?.34F:-Math.signum(phi)*.28F)*(1-jb)*(1-walk)*(k==0?1-r:1F);
                if(k==brushArm&&brush>0) {
                    float spreadAngle=Mth.lerp(MobAnimations.ease(st.sweep),.41F,.24F);
                    arm.yRot=Mth.lerp(brush,yaw,Mth.PI-Math.copySign(spreadAngle,phi));
                    arm.xRot=Mth.lerp(brush,lift,-.24F);
                    arm.zScale=Mth.lerp(brush,len,1.04F);
                    tips[k].xRot=Mth.lerp(brush,curl,-.06F);
                    tips[k].yRot*=1-brush;
                }
            }
        }
    }
}
