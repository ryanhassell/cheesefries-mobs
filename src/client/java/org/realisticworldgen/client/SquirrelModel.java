package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R306, R334, R400. The squirrel. What stops a squirrel reading as a rat is not its colour: it is that HALF ITS
 *  SILHOUETTE IS TAIL, that the tail is held UP over its back in an S and not dragged behind it, that its ears carry
 *  tufts, that its hind feet are long and its haunches big, and that it SITS UP. So those are the model:
 *
 *  <ul>
 *  <li>THE TAIL IS A PLUME OF FOUR LINKS, each a thin core with fur standing off it as two crossed planes -- one on edge,
 *      so from the side the tail is taller than the animal, and one flat, so from behind it is wider -- and the fur runs
 *      longer than each core so the links overlap into one brush. The links carry a rest curl: up off the rump, up along
 *      the back, and the tip turned back over, which is the squirrel's S.</li>
 *  <li>THE BODY IS A BACK THAT ARCHES: a narrow chest, a fuller belly, and haunches wider than both, pivoted at the HIPS,
 *      so sitting up is one turn about the haunches and a run is the spine closing and opening over them.</li>
 *  <li>THE HEAD IS ROUND AND SHORT-MUZZLED, with ears set high and a TUFT off each, the tufts standing past the skull --
 *      a rat's head is a long wedge with its ears set low, and that is the difference at sixteen pixels.</li>
 *  <li>THE HIND LEG IS A HAUNCH, A SHIN AND A LONG FOOT; the foreleg is a slim arm and a HAND that holds a nut. Both are
 *      solved from where their feet must be ({@link Gait}), because a squirrel's run is a BOUND -- both hands down, then
 *      both long hind feet landing IN FRONT of them -- and a bound driven by swinging angles skates.</li>
 *  </ul>
 *
 *  THE POSES ARE THE ANIMAL. A run, a dead stop SAT UP with the tail flicked, a climb up a trunk and a climb DOWN it head
 *  first (the whole animal turned in the plane of the bark about its own middle), a leap stretched out with the tail
 *  streaming behind as a rudder, a dig with the hands going like a terrier's, a nut turned in the hands at the mouth, a
 *  scold from the bark with the tail jerking at every call, and a face at the mouth of a hollow. */
public final class SquirrelModel extends EntityModel<SquirrelRenderState> {
    /** THE BOUND, declared as the ground it covers in a cycle: both hands, then both hind feet, and flight between. A duty
     *  under a half, which is what lets a small animal cover twelve units of ground on legs five long. */
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,.40F,12);
    /** The walk-position divisor, for the studio. */
    public static final float STRIDE=12/Gait.UNITS_PER_POS;
    /** Where the body hangs standing, where the hips come down to sitting, and the bark's own numbers. */
    static final float STAND_Y=19.6F,SIT_Y=21.3F,BARK_Y=21F,BARK_Z=-.55F;
    /** The fore limb: arm and the hand's depth under the wrist. The hind limb: haunch and shin. */
    static final float ARM=2.5F,HAND=1F,THIGH=2.6F,SHIN=2.6F;
    /** Where the shoulders and the hips are on the body, which is pivoted at the hips. */
    static final float SHOULDER_X=1.6F,SHOULDER_Y=1.8F,SHOULDER_Z=-6.4F,HIP_X=2.4F,HIP_Y=.8F,HIP_Z=-1.3F;
    /** The tail's rest curl, link by link: up off the rump, up the back, and the tip turned back over. POSITIVE turns a
     *  backward-pointing part UPWARD in model space, where y runs down. */
    static final float[] CURL={1.25F,.30F,.10F,-.55F};
    /** Where the bark is, in model units in front of the animal. */
    public static final float BARK=-(float)(org.realisticworldgen.fabric.Squirrel.HALF*16+.16);

    private final ModelPart body,neck,head,muzzle,nut,cone;
    private final ModelPart[] ears=new ModelPart[2],tufts=new ModelPart[2];
    private final ModelPart[] arms=new ModelPart[2],hands=new ModelPart[2],thighs=new ModelPart[2],shins=new ModelPart[2],feet=new ModelPart[2];
    private final ModelPart[] tail=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public SquirrelModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        for(int s=0;s<2;s++) {
            ears[s]=head.getChild(s==0?"ear_right":"ear_left");
            tufts[s]=ears[s].getChild("tuft");
            arms[s]=body.getChild(s==0?"arm_right":"arm_left");
            hands[s]=arms[s].getChild("hand");
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shins[s]=thighs[s].getChild("shin");
            feet[s]=shins[s].getChild("foot");
        }
        nut=hands[0].getChild("nut");
        cone=hands[0].getChild("cone");
        var at=body;
        for(int i=0;i<4;i++) {tail[i]=at.getChild("tail"+i);at=tail[i];}
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The back, pivoted at the HIPS: a narrow chest, a fuller belly pushed down, and haunches wider than both.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-8,
                new ModelShapes.Section(0,0,-5,4,4,0,.2F),
                new ModelShapes.Section(0,7,-2,5,5,0,.5F),
                new ModelShapes.Section(0,15,0,5,5,0,-.1F)),PartPose.offset(0,STAND_Y,3.5F));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(16,0).addBox(-1.5F,-1.5F,-2,3,3,2),
                PartPose.offsetAndRotation(0,-.6F,-7.6F,-.25F,0,0));
        // A ROUND head, short in the face: four units every way, and a muzzle half that, set low.
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(26,0).addBox(-2,-2.6F,-4,4,4,4),
                PartPose.offsetAndRotation(0,-.6F,-1.4F,.25F,0,0));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(42,0).addBox(-1,-1,-2,2,2,2),
                PartPose.offset(0,.5F,-3.6F));
        // The ears set HIGH and back on the skull, each with its TUFT standing off the tip -- never square to each other.
        ear(head,0,1.3F,-2.4F,-1.2F,50,0,58,0);
        ear(head,1,-1.4F,-2.5F,-1.0F,54,0,58,3);
        // The arms: slim, set under the chest, each with a HAND that grips. The right hand holds what it carries.
        arm(body,0,16,5,16,8);
        arm(body,1,20,5,22,8);
        // The acorn and the cone, in the right hand, shown only when carried.
        var hand=body.getChild("arm_right").getChild("hand");
        hand.addOrReplaceChild("nut",CubeListBuilder.create().texOffs(40,14).addBox(-1,-1,-1,2,2,2),
                PartPose.offset(-1.1F,.2F,-1.6F));
        hand.addOrReplaceChild("cone",CubeListBuilder.create().texOffs(48,14).addBox(-1,-1,-1.5F,2,2,3),
                PartPose.offsetAndRotation(-1.2F,0,-1.4F,0,.35F,0));
        // The hind legs: a HAUNCH, a shin and a LONG FOOT, the foot a plane lying flat, heel behind the ankle.
        hind(body,0,28,8,48,8,16,14);
        hind(body,1,38,8,52,8,28,14);
        // THE PLUME. Four links, each a thin core with fur standing off it on edge and lying flat, the fur longer than the
        // core so the links run together into one brush, and the whole curled up over the back.
        int[][] core={{0,22,3,2},{10,22,4,2},{22,22,4,2},{34,22,3,1}};
        int[][] edge={{0,28,4,4},{8,28,5,6},{18,28,5,6},{28,28,4,5}};
        int[][] flat={{0,41,4,4},{18,41,6,5},{0,46,6,5},{26,46,5,4}};
        PartDefinition at=body;
        for(int i=0;i<4;i++) {
            int len=core[i][2],girth=core[i][3];
            var link=at.addOrReplaceChild("tail"+i,CubeListBuilder.create().texOffs(core[i][0],core[i][1])
                            .addBox(-girth/2F,-girth/2F,0,girth,girth,len)
                            // On edge: from the side, the tail is taller than the animal.
                            .texOffs(edge[i][0],edge[i][1]).addBox(0,-edge[i][3]/2F,-.5F,0,edge[i][3],edge[i][2])
                            // Flat: from behind, it is wider than the haunches.
                            .texOffs(flat[i][0],flat[i][1]).addBox(-flat[i][2]/2F,0,-.5F,flat[i][2],0,flat[i][3]),
                    i==0?PartPose.offsetAndRotation(0,-1.2F,.2F,CURL[0],.04F,0)
                        :PartPose.offsetAndRotation(0,0,core[i-1][2],CURL[i],ModelShapes.jitter(i,3)*.06F,ModelShapes.jitter(i,5)*.05F));
            at=link;
        }
        return LayerDefinition.create(mesh,64,64);
    }
    private static void ear(PartDefinition head,int side,float x,float y,float z,int u,int v,int tu,int tv) {
        var ear=head.addOrReplaceChild(side==0?"ear_right":"ear_left",
                ModelShapes.plane(u,v,ModelShapes.Axis.Z,-1,-3,0,2,3),
                PartPose.offsetAndRotation(x,y,z,-.20F,side==0?-.62F:.66F,side==0?.18F:-.22F));
        // The tuft: a plane standing off the ear's tip, drawn with its own ragged edge.
        ear.addOrReplaceChild("tuft",ModelShapes.plane(tu,tv,ModelShapes.Axis.Z,-1,-3,0,2,3),
                PartPose.offsetAndRotation(side==0?.2F:-.2F,-2.6F,.1F,-.25F,0,side==0?.12F:-.15F));
    }
    private static void arm(PartDefinition body,int side,int au,int av,int hu,int hv) {
        float x=side==0?SHOULDER_X:-SHOULDER_X;
        var arm=body.addOrReplaceChild(side==0?"arm_right":"arm_left",
                CubeListBuilder.create().texOffs(au,av).addBox(-.5F,0,-.5F,1,(int)ARM,1),
                PartPose.offset(x,SHOULDER_Y,SHOULDER_Z));
        arm.addOrReplaceChild("hand",CubeListBuilder.create().texOffs(hu,hv).addBox(-.5F,0,-1.5F,1,1,2),
                PartPose.offset(0,ARM,0));
    }
    private static void hind(PartDefinition body,int side,int tu,int tv,int su,int sv,int fu,int fv) {
        float x=side==0?HIP_X:-HIP_X;
        // The haunch is drawn round the hip joint, bulging forward of it, so the thigh reads as the muscle it is.
        var thigh=body.addOrReplaceChild(side==0?"thigh_right":"thigh_left",
                CubeListBuilder.create().texOffs(tu,tv).addBox(side==0?-1.2F:-.8F,-1,-2,2,3,3),
                PartPose.offset(x,HIP_Y,HIP_Z));
        var shin=thigh.addOrReplaceChild("shin",CubeListBuilder.create().texOffs(su,sv).addBox(-.5F,0,-.5F,1,3,1),
                PartPose.offset(0,THIGH-.4F,0));
        shin.addOrReplaceChild("foot",ModelShapes.plane(fu,fv,ModelShapes.Axis.Y,-1,0,-3,2,4),
                PartPose.offset(0,SHIN,0));
    }

    @Override public void setupAnim(SquirrelRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float bark=Mth.clamp(state.bark,0,1),down=Mth.clamp(state.headDown,0,1),sit=Mth.clamp(state.sit,0,1);
        float leap=Mth.clamp(state.leaping,0,1),dig=Mth.clamp(state.dig,0,1),chew=Mth.clamp(state.chew,0,1);
        float den=Mth.clamp(state.den,0,1),scold=Mth.clamp(state.scold,0,1),flick=Mth.clamp(state.flick,0,1);
        float ground=Math.max(0,1-bark-leap-den);
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*ground*(1-sit)*(1-dig);
        float breath=MobAnimations.breathe(t,.16F,own);
        float still=(1-drive)*(1-leap);

        // ---- THE BODY ----
        // On the ground the back ARCHES AND OPENS once a bound, and the body rises as it leaves the ground.
        var cycle=BOUND;
        float p=pos/cycle.stride()*Mth.TWO_PI;
        float airborne=1-Math.max(down(cycle,pos,0),down(cycle,pos,2));
        body.y=ground*(Mth.lerp(sit,STAND_Y,SIT_Y)-dig*.9F-drive*1.4F*airborne+Gait.sink(cycle,pos,4,THIGH+SHIN)*drive)
                +bark*(BARK_Y-14*down)+leap*(STAND_Y-2.6F)+den*21.6F;
        body.z=3.5F*ground+bark*BARK_Z+leap*3.5F+den*6.5F;
        // Sitting up is one turn about the haunches; on the bark the body stands vertical, and head down it is turned
        // right round IN THE PLANE OF THE BARK about its own middle, so its belly stays against the tree.
        float leapPitch=Mth.lerp(state.leap,-.35F,.40F);
        body.xRot=ground*(-1.15F*sit+.30F*dig+drive*(.10F*Mth.sin(p+.6F)))+bark*-Mth.HALF_PI+leap*leapPitch+den*-.35F
                +.03F*breath*still;
        body.zRot=bark*Mth.PI*down+scold*.05F*MobAnimations.tremble(t,1.9F);
        body.yRot=ground*.04F*Mth.sin(t*.04F+own)*still;
        body.zScale=1+.03F*breath*still*(1-bark);
        // In the den the back is folded small behind the face and the neck brings the face back to full size.
        float fold=1-.42F*den;
        body.xScale=body.yScale=body.zScale*=fold;
        neck.xScale=neck.yScale=neck.zScale=1/fold;

        // ---- THE HEAD: quick, never still, and down to its work ----
        float slot=t/9F+state.individual*23;
        int k=Mth.floor(slot);
        float snap=MobAnimations.ease(Mth.clamp((slot-k)*4,0,1));
        float look=Mth.lerp(snap,ModelShapes.jitter(k,11),ModelShapes.jitter(k+1,11));
        neck.xRot=-.25F+sit*.95F-dig*.35F+bark*.55F*(1-down)+den*.30F-drive*.06F*Mth.sin(p-.4F);
        head.xRot=.25F+sit*.15F+dig*.45F-bark*.20F+chew*(.10F*Mth.sin(t*1.7F))+Gait.level(body.xRot,.5F)*drive;
        head.yRot=.55F*look*still*(1-chew)+scold*.25F*Mth.sin(t*.9F);
        head.zRot=.12F*ModelShapes.jitter(k,13)*still;
        muzzle.xRot=chew*.12F*Mth.sin(t*2.3F);
        // The nose never stops: a squirrel is smelling everything.
        muzzle.y=.5F+.10F*Mth.sin(t*1.1F+own)*still;
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // The ears flick back when it is alarmed and swivel independently at rest, a beat apart.
            ears[s].xRot=-.20F-.35F*scold-.25F*flick+.10F*Mth.sin(t*.13F+own+side*1.7F)*still;
            ears[s].zRot=side*((s==0?.18F:-.22F)+.08F*Mth.sin(t*.11F+own+side));
            tufts[s].zRot=side*((s==0?.12F:-.15F)+.12F*Mth.sin(MobAnimations.lag(t,4)*.13F+own+side*1.7F));
        }

        // ---- THE TAIL: the S held over the back, flicked, streamed, pressed to the bark ----
        // A flick is a JERK up from the base, and each link answers it a beat later than the one before, so it runs up
        // the tail like a whip. Scolding, it jerks on every call.
        float jerk=Math.max(flick,scold*Math.max(0,Mth.sin(t*1.25F)));
        for(int i=0;i<4;i++) {
            float lag=MobAnimations.lag(t,i*1.5F);
            float whip=jerk*(i==0?.45F:.30F)*Mth.cos(i*.9F);
            float curl=CURL[i]*(1-.75F*leap)*(1-.70F*bark);
            tail[i].xRot=curl+whip+.05F*Mth.sin(lag*.12F+own)*still
                    // Running, the tail rides the bound a beat behind the spine; leaping, it streams straight out
                    // behind as a rudder.
                    +drive*.18F*Mth.sin(p-1.2F-i*.5F)-leap*(i==0?.20F:.05F)
                    // Sitting up, the body has turned up about the haunches and taken the tail's root with it, so
                    // the whole S has to be turned back up the back by as much.
                    +sit*(i==0?1.05F:.08F)+dig*(i==0?.35F:0)
                    // On the bark it is held UP over the back on the way up -- a trailing tail on a squirrel this
                    // size would hang a body-length below its feet -- and straight out behind, which is UP the tree,
                    // on the way down head first.
                    +bark*(i==0?Mth.lerp(down,2.40F,-.20F):.05F);
            tail[i].yRot=.08F*Mth.sin(lag*.07F+own+i)*still+bark*(i==0?.30F:.04F);
            tail[i].visible=den<.5F;
        }

        // ---- THE LIMBS ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // THE HANDS. On the ground they are solved onto it; sat up they come to the chest, and to the mouth to eat.
            float stand=Gait.toGround(body.y,side*SHOULDER_X,SHOULDER_Y,SHOULDER_Z,body.xRot,body.zRot,HAND);
            Gait.path(foot,cycle.phase(pos,s,4),cycle.duty(),cycle.reach()*drive,stand,2.2F*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solveOne(foot,ARM,0);
            float onGround=ground*(1-sit);
            arms[s].xRot=onGround*foot.upper
                    // Sat up: to the chest, and higher to hold a nut at the mouth.
                    +sit*(-1.10F-.55F*chew)
                    // Digging: fast, alternating, like a terrier's.
                    +dig*.50F*Mth.sin(t*1.6F+s*Mth.PI)
                    // On the bark, spread and reaching up it, in a bound of its own.
                    +bark*(-.35F+.45F*Mth.sin(t*.9F+s*.4F)*state.climb)
                    // Leaping, both stretched forward to land.
                    +leap*-1.25F;
            arms[s].y=SHOULDER_Y+onGround*foot.slideY;
            arms[s].z=SHOULDER_Z+onGround*foot.slideZ;
            arms[s].zRot=side*(-.06F+bark*.65F+sit*.20F*chew);
            hands[s].xRot=onGround*(foot.ankle-body.xRot)+sit*(.5F+.3F*chew)+bark*.9F+leap*.3F;
            arms[s].visible=den<.5F;

            // THE HIND LEGS: two links and a long flat foot, solved onto the ground, folded under the haunch to sit.
            float hipStand=Gait.toGround(body.y,side*HIP_X,HIP_Y,HIP_Z,body.xRot,body.zRot,0);
            Gait.path(foot,cycle.phase(pos,2+s,4),cycle.duty(),cycle.reach()*drive,hipStand,2.4F*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,THIGH,SHIN,true);
            thighs[s].xRot=onGround*foot.upper+sit*-.85F+bark*(.55F+.40F*Mth.sin(t*.9F+s*.4F+Mth.PI)*state.climb)+leap*1.1F;
            shins[s].xRot=onGround*foot.lower+sit*1.9F+bark*-.9F+leap*.3F;
            // The foot lies flat on the floor whatever the leg above it does; on the bark it grips it, turned back.
            feet[s].xRot=onGround*(foot.ankle-body.xRot)+sit*(-1.05F-body.xRot*0)+bark*-.2F+leap*.8F;
            thighs[s].zRot=side*(bark*.55F+leap*.1F);
            thighs[s].visible=den<.5F;
        }
        nut.visible=state.carry==1;
        cone.visible=state.carry==2;
        // What it is chewing turns in its hands.
        nut.yRot=cone.yRot=chew*t*.25F;
    }
    /** Whether a foot is down at this walk position. */
    private static float down(Gait.Cycle cycle,float pos,int index) {
        float p=cycle.phase(pos,index,4);p-=Mth.floor(p);
        return p<cycle.duty()?1:0;
    }
}
