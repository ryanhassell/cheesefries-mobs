package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;

/** THE CANYON WREN, THE PICKED LOOK A, EXACTLY (sf2/look-canyon_wren r2, head e30901deb; the standing rule: the woodpecker base is for
 *  part NAMING, part budget and animation only, and never changes a picked look's silhouette, proportions or skin -- the pick wins).
 *
 *  Look A's eight boxes in its own units, with its own offsets and UVs, on its 32 x 32 net: a plump body of 3 x 3 x 4, a head of
 *  2 x 2 x 3, ONE straight bill box of 1 x 1 x 2 hung a hair nose-down, ONE cocked tail slab of 2 x 1 x 4, a one-unit wing slab of
 *  1 x 3 x 4 folded down each flank and a thin short leg (a 1 x 2 x 1 net drawn half a unit thick) on each side. A wren is a plump
 *  little ball with a cocked tail and a needle for a bill; everything else is carried by the skin. The picked size is the game's size
 *  (hitbox .25), so nothing is scaled. The eyes are painted on the head.
 *
 *  NAMING (the woodpecker's layout, where look A has the same part): {@code body}, {@code tail0}, {@code neck0} (an empty joint at the
 *  head's pivot: the game's head lead turns it), {@code head}, {@code bill_upper}, {@code wing_*} (the shoulder) {@code > arm_*} (the
 *  slab) and {@code thigh_*} (the leg). The +x side is "right", as on the woodpecker and the hummingbird. Look A has no hand, tip,
 *  lower bill or foot: its wing is one slab and its leg is one box, so none is invented.
 *
 *  POSES are look A's own numbers (CanyonWrenRig.pose in the studio of the look), blended by the render state: PERCH (a breath, the head
 *  glancing in bursts and held, the tail cocked and flicking once, the weight shifting), BOB (the knees bend, the whole bird drops, the
 *  tail snaps up, twice and a pause), SING (the cascade: head thrown back, bill open on each of eight notes), the GROUND HOP (both feet
 *  together, a crouch, a spring, a landing), CLING (stood on end against the rock, the toes hooked in, the tail out and down), the WALL
 *  HOP and the CRACK PROBE. New in the install, because the game flies it and look A did not: FLY (level, the wings out and beating, the
 *  legs trailed, the tail a little cocked), PREEN, the nest CROUCH and the chick (the same bird at the baby scale, head scaled up, wing
 *  stubs, begging with the head thrown up). */
public final class CanyonWrenModel extends EntityModel<CanyonWrenRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    /** The body's pivot height when it stands on a ledge: legs two long hung from half a unit up inside the belly, body three tall, so the soles are on 24. */
    public static final float STAND=21.1F;
    /** Where the wall is in front of the bird in the studio of the look, and where it is in the game: the perch finder holds the bird's
     *  middle {@code WALL_OFF} (.14 block = 2.24 units) off the face, so the body is moved in by the difference. */
    public static final float STUDIO_WALL=-3.4F,GAME_WALL=-2.24F;
    /** Body centre height when clinging: the tail hangs below it, so the bird is lifted to keep inside its box. */
    static final float CLING=17F;
    /** Flying: level, and a little over the floor. */
    static final float FLY_Y=19.6F,FLY_PITCH=-.05F;

    private final ModelPart body,neck,head,bill,tail;
    private final ModelPart[] wings=new ModelPart[2],legs=new ModelPart[2];

    public CanyonWrenModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail0");
        neck=body.getChild("neck0");
        head=neck.getChild("head");
        bill=head.getChild("bill_upper");
        for(int s=0;s<2;s++) {
            wings[s]=body.getChild(s==0?"wing_right":"wing_left");
            legs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
        }
    }

    /** Look A's eight boxes. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1.5F,-2,3,3,4),PartPose.offset(0,STAND,0));
        // The head: two wide, two tall, three long, its pivot at the neck. The eye is painted on its sides.
        var neck=body.addOrReplaceChild("neck0",CubeListBuilder.create(),PartPose.offset(0,-2F,-1F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(14,0).addBox(-1,-1,-3,2,2,3),PartPose.ZERO);
        // The bill: one unit square, two long, hung from the middle of the head's front face.
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create().texOffs(24,0).addBox(-.5F,-.5F,-2,1,1,2),PartPose.offset(0,.2F,-3));
        // The tail: two wide, one thick, four long, hinged at the rump and cocked up.
        body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(0,17).addBox(-1,-.5F,0,2,1,4),PartPose.offset(0,.1F,1.7F));
        // Wings: a one-unit slab folded down each flank, half sunk into it, hinged at the shoulder (the +x wing is look A's wing_l).
        var right=body.addOrReplaceChild("wing_right",CubeListBuilder.create(),PartPose.offset(1,-1,-.5F));
        right.addOrReplaceChild("arm_right",CubeListBuilder.create().texOffs(10,9).addBox(0,0,0,1,3,4),PartPose.ZERO);
        var left=body.addOrReplaceChild("wing_left",CubeListBuilder.create(),PartPose.offset(-1,-1,-.5F));
        left.addOrReplaceChild("arm_left",CubeListBuilder.create().texOffs(0,9).addBox(-1,0,0,1,3,4),PartPose.ZERO);
        // Legs: thin and short. Each is a 1x2x1 net (the skin is laid on that) drawn half a unit thick, its pivot buried .6 up inside the belly.
        var thin=new CubeDeformation(-.25F,0,-.25F);
        body.addOrReplaceChild("thigh_right",CubeListBuilder.create().texOffs(25,9).addBox(-.5F,0,-.5F,1,2,1,thin),PartPose.offset(.7F,.9F,.2F));
        body.addOrReplaceChild("thigh_left",CubeListBuilder.create().texOffs(20,9).addBox(-.5F,0,-.5F,1,2,1,thin),PartPose.offset(-.7F,.9F,.2F));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    /** Every number one pose sets; {@link #mix} blends two. */
    static final class Pose {
        float bodyPitch=-.22F,bodyY=STAND,bodyZ=0,headPitch=.2F,headYaw=0,headRoll=0,headZ=0,headY=0,headScale=1,headScaleZ=1;
        float tailPitch=.95F,tailYaw=0,billOpen=0;
        float legScale=1,wingOpenL=0,wingOpenR=0,wingBeat=0,legL=.32F,legR=.10F;

        static Pose mix(Pose a,Pose b,float t) {
            var p=new Pose();
            p.bodyPitch=Mth.lerp(t,a.bodyPitch,b.bodyPitch);p.bodyY=Mth.lerp(t,a.bodyY,b.bodyY);p.bodyZ=Mth.lerp(t,a.bodyZ,b.bodyZ);
            p.headPitch=Mth.lerp(t,a.headPitch,b.headPitch);p.headYaw=Mth.lerp(t,a.headYaw,b.headYaw);p.headRoll=Mth.lerp(t,a.headRoll,b.headRoll);
            p.headZ=Mth.lerp(t,a.headZ,b.headZ);p.headY=Mth.lerp(t,a.headY,b.headY);
            p.headScale=Mth.lerp(t,a.headScale,b.headScale);p.headScaleZ=Mth.lerp(t,a.headScaleZ,b.headScaleZ);
            p.tailPitch=Mth.lerp(t,a.tailPitch,b.tailPitch);p.tailYaw=Mth.lerp(t,a.tailYaw,b.tailYaw);p.billOpen=Mth.lerp(t,a.billOpen,b.billOpen);
            p.legScale=Mth.lerp(t,a.legScale,b.legScale);p.wingOpenL=Mth.lerp(t,a.wingOpenL,b.wingOpenL);p.wingOpenR=Mth.lerp(t,a.wingOpenR,b.wingOpenR);
            p.wingBeat=Mth.lerp(t,a.wingBeat,b.wingBeat);p.legL=Mth.lerp(t,a.legL,b.legL);p.legR=Mth.lerp(t,a.legR,b.legR);
            return p;
        }
    }

    /** The head looking about in bursts: turns, holds, turns back -- never a sway. -1 to 1. */
    static float glance(float age,float ind) {
        float s=Mth.sin(age*.06F+ind*9F)+Mth.sin(age*.0431F+ind*3F)*.6F;
        // A dead zone: most of the time the head is square on, and now and then it turns, holds and comes back.
        float over=Math.max(0,Math.abs(s)-.55F);
        return Math.clamp(Math.signum(s)*over*2.4F,-1,1);
    }
    /** A tail flick: mostly still, a quick up-and-settle now and then. 0 to 1. */
    static float flick(float age,float ind) {
        float f=frac(age*.021F+ind);
        return f<.12F?Mth.sin(f/.12F*Mth.PI):0F;
    }
    static float frac(float v) {return v-Mth.floor(v);}

    /** The whole pose of one state: the one place the render contract is read (pure, for the tests and the studio). */
    static Pose pose(CanyonWrenRenderState st) {
        float age=st.ageInTicks,ind=st.individual;
        float fly=Math.clamp(st.fly,0,1);
        boolean clung=st.cling>.5F;
        Pose ground=clung?wall(st,age,ind):st.sing>=0?sing(st):st.bob>=0?bob(st,age,ind):st.moving>.02F?groundHop(st,age,ind):perch(age,ind);
        if(!clung) {
            if(st.preen>=0&&st.sing<0&&st.bob<0) preen(ground,st.preen);
            if(st.crouch>.5F) {
                ground.bodyY+=1.1F;ground.legScale*=.45F;ground.tailPitch-=.2F;ground.headPitch-=.1F;
            }
        }
        float chick=st.chick;
        if(chick>0) {
            // A nestling: a big head, stub wings (setupAnim scales them), begging with the head thrown up and the bill open.
            ground.headScale*=1+.35F*chick;ground.headScaleZ*=1+.35F*chick;
            float beg=Math.clamp(st.beg,0,1)*chick;
            if(beg>0) {
                ground.headPitch=Mth.lerp(beg,ground.headPitch,-.9F-.2F*Math.abs(Mth.sin(age*.9F)));
                ground.billOpen+=beg*(.35F+.15F*Math.abs(Mth.sin(age*1.3F)));
                ground.headYaw*=1-beg;
            }
        }
        if(fly<=0) return ground;
        return Pose.mix(ground,air(st),fly);
    }

    /** The idle of a bird that is never still: a breath, the head glancing in bursts and held, the tail flicking once, the weight shifting. */
    static Pose perch(float age,float ind) {
        var p=new Pose();
        float breath=Mth.sin(age*.19F+ind*Mth.TWO_PI)*.5F+.5F;
        float look=glance(age,ind);
        p.headYaw=look*.75F;p.headRoll=look*.1F;
        p.bodyY+=breath*.12F;
        p.tailPitch+=flick(age,ind)*.35F-breath*.05F;
        p.tailYaw=look*.08F;
        float shift=Mth.sin(age*.043F+ind*7F);
        p.legL+=shift*.06F;p.legR-=shift*.06F;
        p.wingOpenL=.04F*breath;
        return p;
    }

    /** THE WREN'S BOB: the knees bend and the whole bird drops, the tail snapping up as it comes back, twice and a pause. */
    static Pose bob(CanyonWrenRenderState st,float age,float ind) {
        var p=new Pose();
        float cyc=Math.max(st.bob,.001F)*1.25F;
        float on=cyc<1F?1F:0F;
        float sw=Mth.sin(Mth.PI*frac(cyc*2F));
        float b=sw*sw*on;
        p.bodyY+=b;p.bodyPitch+=b*.2F;
        p.headPitch-=b*.2F;
        p.tailPitch+=Mth.sin(Mth.PI*frac(cyc*2F+.25F))*on*.32F;
        p.legScale=(2F-b)/2F;
        p.legL+=b*.25F;p.legR+=b*.3F;
        p.headYaw=glance(age,ind)*.4F;
        return p;
    }

    /** THE CASCADE: head thrown back and bill open on a note, each of the eight notes a little lower than the last. */
    static Pose sing(CanyonWrenRenderState st) {
        var p=new Pose();
        float phase=Math.clamp(st.sing,0,1);
        float song=Math.clamp(phase/.82F,0,1);
        float up=phase<.82F?1F:1F-MobAnimations.ease((phase-.82F)/.18F);
        float notes=song*8F;
        float local=notes-Mth.floor(notes);
        float pulse=phase<.82F?(float)Math.pow(Mth.sin(Mth.PI*Math.clamp(local*1.15F,0,1)),.8):0F;
        float lead=MobAnimations.ease(Math.clamp(phase/.06F,0,1));
        float rise=lead*up;
        p.bodyPitch-=.34F*rise;
        p.bodyY-=.4F*rise;
        p.headPitch+=(-.78F+.56F*song)*rise-.18F*pulse*rise;
        p.billOpen=(.5F-.22F*song)*pulse*up;
        p.headScale=1+.14F*pulse*up;p.headScaleZ=1+.07F*pulse*up;
        p.tailPitch+=-.5F*rise+.22F*pulse*up;
        p.legL+=.34F*rise;p.legR+=.3F*rise;
        p.wingOpenL=.05F+.05F*pulse;p.wingOpenR=.03F+.06F*pulse;
        p.headYaw=Mth.sin(Mth.TWO_PI*phase)*.14F*rise;
        return p;
    }

    /** THE GROUND HOP: both feet together; two hops and a pause, each a crouch, a spring with the legs trailing and the wings flicked, and a landing. */
    static Pose groundHop(CanyonWrenRenderState st,float age,float ind) {
        var p=new Pose();
        float phase=frac(st.hopPhase),amp=Math.clamp(st.moving,0,1);
        boolean on=phase<.8F;
        float h=on?frac(phase/.4F):0F;
        float crouch=on?MobAnimations.ease(Math.clamp(h/.18F,0,1))*(1F-MobAnimations.ease(Math.clamp((h-.18F)/.08F,0,1))):0F;
        float flight=on?Math.clamp((h-.22F)/.56F,0,1):0F;
        float arc=Mth.sin(Mth.PI*flight);
        float land=on&&h>.78F?Mth.sin(Mth.PI*Math.clamp((h-.78F)/.22F,0,1)):0F;
        crouch*=amp;arc*=amp;land*=amp;
        float dip=crouch*.7F+land*.5F;
        p.bodyY+=dip-arc*2F;
        p.bodyPitch+=crouch*.14F-arc*.16F+land*.1F;
        p.headPitch+=-.12F*arc-crouch*.08F;
        p.headYaw=glance(age,ind)*.5F*(1F-arc);
        p.tailPitch+=-.3F*arc+crouch*.22F+land*.4F;
        p.legScale=(2F-dip)/2F-arc*.3F;
        p.legL+=crouch*.35F+arc*.85F;p.legR+=crouch*.3F+arc*.7F;
        p.wingOpenL=arc*.34F;p.wingOpenR=arc*.26F;
        p.wingBeat=Mth.sin(flight*Mth.PI*2F)*arc*.3F;
        if(!on) {float rest=Mth.sin((phase-.8F)/.2F*Mth.PI);p.bodyY+=rest*.15F;p.tailPitch+=flick(age,ind)*.2F;}
        return p;
    }

    /** ON THE WALL: stood on end with the belly to the rock, the toes hooked into it, the tail held out and down; a hop and a probe ride on it. */
    static Pose wall(CanyonWrenRenderState st,float age,float ind) {
        var p=new Pose();
        p.bodyPitch=-1.36F;p.bodyY=CLING;p.bodyZ=-.1F+(GAME_WALL-STUDIO_WALL);
        p.headPitch=.75F;
        p.tailPitch=.55F;
        p.legL=-.28F;p.legR=-.08F;
        float look=glance(age,ind);
        p.headYaw=look*.7F;
        float sway=Mth.sin(age*.17F+ind*Mth.TWO_PI)*.5F+.5F;
        p.bodyY+=sway*.12F;
        p.tailPitch+=flick(age,ind)*.3F;
        if(st.hop>0) {
            // Crouch against the rock, spring, a hand's width of flight with the wings snapped open, catch, settle.
            float phase=Math.clamp(st.hop,0,1);
            float crouch=MobAnimations.ease(phase/.2F)*(1F-MobAnimations.ease((phase-.2F)/.07F));
            float flight=Math.clamp((phase-.24F)/.34F,0,1);
            float arc=Mth.sin(Mth.PI*flight);
            float land=phase>.58F?(1F-MobAnimations.ease((phase-.58F)/.22F)):0F;
            float settle=Mth.sin(Mth.PI*Math.clamp((phase-.58F)/.2F,0,1));
            p.bodyY+=crouch*1.1F-arc*3.2F+settle*.7F;
            p.bodyZ+=crouch*.9F-arc*.6F;
            p.bodyPitch+=crouch*.18F-arc*.12F;
            p.headPitch+=-.4F*arc+crouch*.3F;
            p.headYaw*=1F-arc;
            p.tailPitch+=-.5F*arc+crouch*.5F+settle*.35F;
            float beat=arc>.02F?Mth.sin(flight*Mth.PI*3F):0F;
            p.wingOpenL=arc*.95F+beat*arc*.3F;p.wingOpenR=arc*.8F-beat*arc*.25F;
            p.wingBeat=beat*arc;
            p.legL+=crouch*.9F-arc*.7F+land*.35F;p.legR+=crouch*.7F-arc*.8F+land*.3F;
        }
        float probe=Math.clamp(st.probe,0,1);
        if(probe>0) {
            // The head goes square to the rock, its bill at a crack, and the bill goes in; the body still. The head slides toward the
            // wall along the body's own y, never out of the neck.
            p.headPitch=Mth.lerp(probe,p.headPitch,1.5F);
            p.headYaw*=1-.9F*probe;
            p.headY=.55F*probe;
            p.billOpen=-.1F*probe;
            p.tailPitch+=.18F*probe;
            p.bodyY+=.15F*probe;
            p.legL+=-.1F*probe;
        }
        return p;
    }

    /** IN THE AIR (new in the install: look A's wren never flew): level, the wings out and beating hard, the legs trailed, the tail a little cocked. */
    static Pose air(CanyonWrenRenderState st) {
        var p=new Pose();
        float beat=Mth.sin(st.beat*Mth.TWO_PI);
        p.bodyPitch=FLY_PITCH;p.bodyY=FLY_Y+.35F*beat;
        p.headPitch=.1F;
        p.tailPitch=.45F+.08F*beat;
        // A folded slab points down. Bring it through horizontal and above the back.
        float open=(Mth.HALF_PI+.14F+.94F*beat)/.9F;
        p.wingOpenL=open;p.wingOpenR=open;
        p.wingBeat=Mth.cos(st.beat*Mth.TWO_PI);
        p.legScale=.5F;p.legL=1.05F;p.legR=1.0F;
        return p;
    }

    /** A preen bout: the head round to the flank, the bill nibbling. */
    static void preen(Pose p,float progress) {
        float s=Mth.sin(Mth.PI*Math.clamp(progress,0,1));
        p.headYaw=1.15F*s;p.headPitch=.2F+.55F*s;p.headRoll=.25F*s;
        float nib=Mth.sin(progress*Mth.TWO_PI*5F);
        p.billOpen=.12F*nib*nib*s;
    }

    @Override public void setupAnim(CanyonWrenRenderState st) {
        super.setupAnim(st);
        var p=pose(st);
        float clung=Math.clamp(st.cling,0,1)*(1-Math.clamp(st.fly,0,1));
        float look=BirdAnimations.look(st.yRot,70)*(1-clung);
        body.setPos(0,p.bodyY,p.bodyZ);body.xRot=p.bodyPitch;
        body.zRot=st.sing>=0?Mth.sin(Mth.TWO_PI*st.sing*2F)*.03F:0F;
        neck.setPos(0,-2F+p.headY,-1F+p.headZ);
        neck.yRot=look*.2F;
        head.xRot=p.headPitch;head.yRot=p.headYaw+look*.6F;head.zRot=p.headRoll;
        head.xScale=head.yScale=p.headScale;head.zScale=p.headScaleZ;
        bill.xRot=.14F-p.billOpen;
        tail.xRot=p.tailPitch;tail.yRot=p.tailYaw;
        // Wings: hinged at the shoulder; open = out from the flank on z and the tip swept up on x. A chick's are stubs.
        float stub=1-.55F*st.chick;
        // wing_right is the +x wing: look A's wing_l.
        float air=Math.clamp(st.fly,0,1)*(1-st.chick);
        float sweep=.12F-.19F*p.wingBeat;
        wings[0].zRot=-p.wingOpenL*.9F+.13F;
        wings[1].zRot=p.wingOpenR*.9F-.15F;
        wings[0].xRot=.16F+p.wingBeat*.3F;
        wings[1].xRot=.18F+Mth.lerp(air,-.35F,.3F)*p.wingBeat;
        wings[0].yRot=Mth.lerp(air,p.wingOpenL*.5F,sweep);
        wings[1].yRot=-Mth.lerp(air,p.wingOpenR*.5F,sweep);
        for(var w:wings) {
            w.xScale=w.zScale=stub;
            w.yScale=stub*(1+air*(.52F-.12F*p.wingBeat));
        }
        legs[0].yScale=legs[1].yScale=p.legScale;
        legs[0].xRot=p.legL;legs[1].xRot=p.legR;
    }
}
