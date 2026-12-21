package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.fauna.RobinBerries;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** SF2-50, USER RULE 2026-10-26. THE AMERICAN ROBIN (look B), built ON {@link WoodpeckerModel}: the same parts under the same names
 *  (a body of three slabs, three tail planes, one neck link, a head with an upper and a lower bill and two painted-eye lids, a worm
 *  held at the bill tip where the woodpecker holds a grub, a wing of arm, hand and tip, a leg of thigh, shank and foot) and the same
 *  way of animating them: the neck and the head written as LEANS IN THE WORLD, the wing opened in a Z by {@link BirdAnimations#wing},
 *  the tail a stack of planes that fans. What the robin changes is the proportions and the pose: a round upright body on two long
 *  legs, a short slender bill, a short broad tail carried cocked, and no bark (no cling, no hole, no nape).
 *
 *  Look B (the picked one) is a plump upright bird -- a slate hood, a brick breast, a painted eye ringed with white, a yellow bill --
 *  that RUNS a few steps, STOPS upright and cocks its head, STABS and PULLS a worm. Those are the states: run (a two-foot gait, every
 *  planted foot dead still, solved from the hip as a two-bone leg in the world's frame), cock (the head rolled to one eye), pull (the
 *  lunge, three tugs with the worm stretched in the bill), song (head up, bill open in bursts, throat pulsing), peck, preen, drink and
 *  stretch, the flap-and-glide flight with its take-off and its landing flare, and the chick. */
public final class RobinModel extends EntityModel<RobinRenderState> {
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(1,3,0)};
    public static final int NECK=1;
    public static final int TAIL=3;
    /** A short-legged biped's run: both feet half a cycle apart, down half of it, six units of ground a cycle (the legs reach about 3). */
    public static final Gait.Cycle RUN=new Gait.Cycle(Gait.Pattern.TROT,.5F,6F);
    /** Standing: the body pitched up (an upright bird), the pivot this high. */
    static final float STAND_PITCH=-.50F,STAND_Y=20.1F;
    /** Flying: level, a little over the floor. */
    static final float FLY_PITCH=.04F,FLY_Y=17.0F;
    /** The body's pitch when it runs (leaning in), stops (upright), sings (breast out), lunges for a worm. */
    static final float RUN_PITCH=-.20F,COCK_PITCH=-.62F,SING_PITCH=-.70F,PULL_PITCH=.30F;
    /** The tail's pitch in the WORLD on a perch: cocked a little above level, as a robin carries it. */
    static final float TAIL_WORLD=.10F;
    /** A short broad rounded wing, the dark slab on the flank of look B: arm 4 by 3, hand 3 by 2, a tip of 1 by 2. */
    static final BirdBody.Wing WING=new BirdBody.Wing(4,3,3,2,1,2);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.5F);
    static final float HIP_Y=.8F,UPPER=2F,LOWER=1F,TOE=2F;
    static final float[] LEG_X={1.0F,-1.0F},LEG_Z={-.4F,-.2F};
    /** The ankle's height when the toes stand on the ground: the sole is {@link BirdBody#SOLE_Y} under it. */
    static final float ANKLE_Y=Gait.GROUND-BirdBody.SOLE_Y;
    static final float CLEAR=1.4F;

    private final ModelPart body,head,billUpper,billLower,grub,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];

    public RobinModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        grub=billUpper.getChild("grub");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a round core that carries the back line, a wider BREAST hung under and in front of it (4 > 3 > 2, look B), a
        // short narrow rump. 8 texels from the breast to the tail's root.
        var shape=BirdBody.slab(0,0,3,-2,4,-2,3);
        BirdBody.slab(shape,12,0,4,-.5F,3,-3,2);
        BirdBody.slab(shape,24,0,2,-1.5F,2,1,2);
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
        // THE TAIL: three planes, short and broad, rooted at a two-wide rump; the outer pair carry the white corners.
        BirdBody.tail(body,40,0,0,-.5F,2.7F,TAIL,2,3,.7F);
        var links=BirdBody.neck(body,0,12,0,0F,-1.8F,NECK_LINKS);
        // THE HEAD: a cube, the slate hood; the eye is painted flush at the middle of each side with a white arc above and below.
        var head=BirdBody.skull(links[NECK-1],12,12,-1,0,0,3,3,3,1,1);
        var upper=BirdBody.mandible(head,"bill_upper",true,26,12,0,-2,1,1,1,1,1,1);
        BirdBody.mandible(head,"bill_lower",false,36,12,0,-2,1,1,1,0,0,0);
        // The same bill-tip worm for the pull and the trip back to the nest.
        upper.addOrReplaceChild("grub",CubeListBuilder.create().texOffs(44,24).addBox(-.5F,-.5F,-4F,1,1,4),
                PartPose.offset(0,-.5F,-2F));
        BirdBody.lids(head,56,24,1.5F,-.5F,-.5F,1);
        BirdBody.wing(body,1,2.0F,-1.5F,-1.5F,WING,0,20,16,20,32,20);
        BirdBody.wing(body,-1,-2.0F,-1.5F,-1.5F,WING,0,24,16,24,32,24);
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,1,false,0,30,4,30,8,30,12,30);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,1,false,20,30,24,30,28,30,32,30);
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(RobinRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float fly=Math.clamp(state.fly,0,1),perch=1-fly;
        float chick=state.chick,beg=Math.clamp(state.beg,0,1)*chick;
        float breath=MobAnimations.breathe(t,.11F,own);
        float moving=perch*Math.clamp(state.walkAnimationSpeed/.35F,0,1);
        float still=perch*(1-moving);
        float pulling=Math.clamp(state.pulling,0,1)*perch,tug=Math.clamp(state.pull,0,1)*perch;
        float free=state.carrying?0:1-pulling;
        float fruit=state.berryTicks<0||state.berryTicks>=RobinBerries.DURATION||fly>0||chick>0||state.crouch>0
                ||state.launch>0&&state.launch<1||free<1||tug>0?0:1;
        float bite=fruit*RobinBerries.bite(state.berryTicks),swallow=fruit*RobinBerries.swallow(state.berryTicks);
        float brace=fruit*Math.clamp(Math.min(state.berryTicks/4,(RobinBerries.DURATION-state.berryTicks)/7),0,1);
        float cock=Math.clamp(state.cock,0,1)*still*free;
        float sing=Math.clamp(state.sing,0,1)*still*free;
        float peck=Math.clamp(state.peck,0,1)*perch*free*(1-fruit);
        float drink=Math.clamp(state.drink,0,1)*still*free,preen=Math.clamp(state.preen,0,1)*still*free,stretch=Math.clamp(state.stretch,0,1)*still;
        float crouch=Math.clamp(state.crouch,0,1)*perch;
        float launching=state.launch>0&&state.launch<1?1:0;
        // Keep the feet planted. The shoulders start the shake, the head and tail follow a little later.
        float age=state.shakeTicks;
        float shake=0,twist=0,headTurn=0,tailTurn=0;
        if(age>=0&&age<BirdRoutine.Act.SHAKE.base&&!state.isBaby&&chick==0&&fly==0&&launching==0&&crouch==0&&moving<.05F
                &&free==1&&tug==0&&cock==0&&fruit==0&&sing==0&&peck==0&&stretch==0&&preen==0&&drink==0) {
            shake=MobAnimations.ease(Math.clamp(Math.min(age/5,(BirdRoutine.Act.SHAKE.base-age)/8),0,1));
            float amplitude=state.individual<.5F?shake:-shake;
            twist=amplitude*Mth.sin(age*1.22F);
            headTurn=amplitude*Mth.sin(age*1.22F-.95F);
            tailTurn=amplitude*Mth.sin(age*1.22F-1.6F);
            brace=Math.max(brace,shake);
        }
        float[] off=BirdAnimations.takeOff(state.launch);
        float cr=off[0]*launching,spring=off[1]*launching;
        float[] flare=BirdAnimations.flare(state.land);
        float gait=state.walkAnimationPos/RUN.stride();

        // ---- THE BODY: standing upright, running in, stopped, singing, lunging for a worm; level in the air ----
        float base=STAND_PITCH;
        base=Mth.lerp(moving,base,RUN_PITCH);
        base=Mth.lerp(cock,base,COCK_PITCH);
        base=Mth.lerp(sing,base,SING_PITCH);
        base=Mth.lerp(pulling,base,PULL_PITCH-.40F*tug);
        base=Mth.lerp(crouch,base,-.16F);
        base+=.55F*peck+.65F*drink-.20F*stretch+.10F*preen;
        base+=.37F*bite-.17F*swallow+.22F*shake;
        float flyPitch=FLY_PITCH-.60F*flare[1]-.18F*state.climb+.12F*cr;
        body.xRot=perch*base+fly*flyPitch+.02F*breath*perch;
        body.y=perch*(STAND_Y+1.9F*crouch+.4F*pulling+.5F*peck+.4F*drink)+fly*FLY_Y+.9F*cr-1.1F*spring;
        body.y-=moving*.35F*Math.abs(Mth.sin(gait*Mth.TWO_PI));
        body.y+=.48F*shake;
        body.z=-.9F*pulling+.5F*tug-.95F*bite;
        body.zRot=(.03F*Mth.sin(t*.031F+own)*still+.012F*BirdAnimations.shift(t,own)*still)*(1-brace);

        // ---- THE TAIL: cocked on a perch (and flicked now and then), a closed blade in the air, fanned to brake ----
        float flick=Math.max(0,Mth.sin(t*.083F+own*3F)-.88F)*5F*still;
        float fan=Math.clamp(.10F+.80F*flare[1]*fly+.35F*sing+.25F*flick+.70F*shake,0,1);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            float world=perch*(TAIL_WORLD+.30F*flick+.12F*sing+.28F*pulling+.08F*moving*Mth.sin(gait*Mth.TWO_PI*2F)-.10F*peck)
                    +fly*(.04F+.04F*Mth.sin(t*.5F+i)+.55F*flare[1]-.10F*state.climb);
            tail[i].xRot=world-body.xRot;
            tail[i].yRot=side*(.06F+fan*.30F)+fly*.06F*Mth.sin(t*.37F+own);
            tail[i].zRot=side*.04F;
            tail[i].yRot+=.21F*tailTurn;
        }

        // ---- THE NECK AND THE HEAD, as leans in the world ----
        float line=Mth.HALF_PI+body.xRot;
        float lean=.20F;
        lean=Mth.lerp(moving,lean,.40F);
        lean=Mth.lerp(cock,lean,.05F);
        lean=Mth.lerp(sing,lean,-.20F);
        lean=Mth.lerp(pulling,lean,.85F-.45F*tug);
        lean+=.85F*peck+.90F*drink+.35F*preen-.15F*stretch;
        lean+=.57F*bite-.20F*swallow;
        lean=Mth.lerp(crouch,lean,.55F);
        lean=Mth.lerp(fly,lean,line*.62F);
        lean=Mth.lerp(beg,lean,0);
        neck[0].xRot=lean-body.xRot+still*.02F*Mth.sin(t*.06F+own);
        neck[0].zRot=.12F*twist;
        float jerk=still*(1-pulling)*(1-preen)*(1-sing*.8F)*BirdAnimations.headTurn(t*.013F+own,1);
        float glance=BirdAnimations.look(state.yRot,70)*(1-pulling);
        jerk*=1-brace;
        glance*=1-brace;
        neck[0].yRot=.25F*jerk+.15F*glance*(1-fly*.7F);
        // The head HOLDS an angle and SNAPS to the next (a robin looks with one eye at a time) -- and at the stop it cocks:
        // rolled to one side, the eye to the ground, held, then to the other.
        float side=Math.clamp(Mth.sin(t*.045F+own*5F)*3F,-1,1);
        float pitch=.12F;
        pitch=Mth.lerp(moving,pitch,.04F);
        pitch=Mth.lerp(cock,pitch,.30F);
        pitch=Mth.lerp(sing,pitch,-.60F);
        pitch=Mth.lerp(pulling,pitch,.95F-.55F*tug);
        pitch+=.35F*peck+.25F*drink+.50F*preen*Mth.sin(t*.30F+own);
        pitch-=.08F*bite+.64F*swallow+.09F*shake;
        pitch=Mth.lerp(fly,pitch,body.xRot*.5F+.02F);
        pitch=Mth.lerp(beg,pitch,-1.0F-.25F*Math.abs(Mth.sin(t*.9F)));
        head.xRot=pitch-lean;
        head.yRot=.35F*jerk+.40F*cock*side+.55F*preen*Mth.sin(t*.12F+own)+.5F*glance*(1-fly*.7F);
        head.zRot=.50F*cock*side+still*.10F*BirdAnimationsJitter.of(t,own)+.30F*preen*Mth.sin(t*.12F+own);
        head.zRot+=.22F*headTurn;
        // The throat pulses with each note.
        float note=Math.clamp(Mth.sin(t*.38F+own)*3F,0,1);
        neck[0].xScale=neck[0].zScale=1+.14F*note*sing;
        // The bill: shut, parted for a note, wide open for a begging chick, working at a preen.
        float call=sing*note;
        billUpper.xRot=-.16F*call-.30F*beg;
        billUpper.xRot-=.08F*bite;
        billLower.xRot=.55F*call+.60F*beg*(.6F+.4F*Mth.sin(t*1.3F))+.15F*preen*Math.abs(Mth.sin(t*.5F))+.30F*drink*Math.abs(Mth.sin(t*.4F));
        billLower.xRot+=.24F*bite+.08F*swallow;
        // Stretch toward the ground as the bill rises, then hang from the bill until the food is delivered.
        float vis=state.carrying?1:Math.clamp(pulling*2F-.2F,0,1);
        grub.visible=vis>0;
        grub.zScale=vis*(.5F+.6F*tug);
        grub.xScale=grub.yScale=vis*(.70F-.16F*tug);
        grub.yRot=.20F*Mth.sin(t*1.4F)*tug;
        float hang=1.06F+.08F*Mth.sin(t*.50F+own);
        grub.xRot=Mth.lerp(pulling,hang,.10F+.62F*tug)-pitch-billUpper.xRot;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;
        head.xScale=head.yScale=head.zScale=1+.35F*chick;

        // ---- THE WINGS: folded on the flank, shrugged at a song, lifted at a stretch; in the air a flap and a glide ----
        float cyc=t/15F+state.individual;
        var beat=BirdAnimations.flapGlide(cyc,.62F,5,1.0F,.8F,t,own);
        var handBeat=BirdAnimations.flapGlide(cyc-.03F,.62F,5,1.0F,.8F,t,own);
        float open=Math.clamp(fly+.45F*cr+spring+.85F*stretch+.55F*shake,0,1);
        float cup=fly*flare[0];
        float settle=still*BirdAnimations.ruffle(t*.0061F+own*2.4F)+.55F*sing;
        for(int s=0;s<2;s++) {
            int sd=s==0?1:-1;
            var armBeat=fly>0&&launching==0?beat:BirdAnimations.Beat.HELD;
            var wristBeat=fly>0&&launching==0?handBeat:BirdAnimations.Beat.HELD;
            if(launching>0) {
                var down=BirdAnimations.beat(state.launch*3.2F,1.0F,.85F);
                armBeat=down;wristBeat=BirdAnimations.beat(state.launch*3.2F-.06F,1.0F,.85F);
            }
            BirdAnimations.wing(wings[s],sd,FOLD,open,armBeat,wristBeat,cup,
                    settle+.3F*preen*(Mth.sin(t*.12F+own)*sd>0?1:0));
            wings[s].root().zRot=.22F*twist;
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=1-.55F*chick;
        }

        // ---- THE LEGS: a two-bone leg solved from the hip to the ground in the world's frame, so a planted foot stays put ----
        float pitchNow=body.xRot,cp=Mth.cos(pitchNow),sp=Mth.sin(pitchNow);
        float anchorCos=Mth.cos(STAND_PITCH),anchorSin=Mth.sin(STAND_PITCH);
        for(int s=0;s<2;s++) {
            float hy=body.y+HIP_Y*cp-LEG_Z[s]*sp;
            float hz=body.z+HIP_Y*sp+LEG_Z[s]*cp;
            float anchor=HIP_Y*anchorSin+LEG_Z[s]*anchorCos;
            float ph=gait+(s==0?0F:.5F);ph-=Mth.floor(ph);
            float dz,lift=0;
            float reach=RUN.reach();
            if(ph<RUN.duty()) dz=-reach/2+reach*(ph/RUN.duty());
            else {
                float u=(ph-RUN.duty())/(1-RUN.duty());
                dz=reach/2-reach*MobAnimations.ease(u);
                lift=CLEAR*Mth.sin(u*Mth.PI);
            }
            float idle=s==0?.35F:-.35F;
            float tz=Mth.lerp(moving,anchor+idle,hz+dz);
            lift*=moving;
            solve(s,hy,hz,tz,ANKLE_Y-lift,pitchNow,fly,state,flare[2]);
            thighs[s].zRot*=1-brace;
            feet[s].yRot*=1-brace;
        }
    }

    /** The two-bone solution (the knee forward, the ankle back, as a bird's), blended into the tucked leg of a flying bird. */
    private void solve(int s,float hy,float hz,float tz,float ty,float pitch,float fly,RobinRenderState state,float reach) {
        float dy=ty-hy,dz=tz-hz;
        float d=Math.clamp(Mth.sqrt(dy*dy+dz*dz),.7F,UPPER+LOWER-.02F);
        float ang=(float)Math.atan2(dz,dy);
        float a=(float)Math.acos(Math.clamp((UPPER*UPPER+d*d-LOWER*LOWER)/(2*UPPER*d),-1,1));
        float b=(float)Math.acos(Math.clamp((LOWER*LOWER+d*d-UPPER*UPPER)/(2*LOWER*d),-1,1));
        float a1=ang-a,a2=ang+b;
        float side=s==0?1:-1;
        // Tucked in flight (trailing back under the tail); brought forward LAST in a landing.
        float tuckThigh=Mth.lerp(reach*Math.clamp(state.land*1.4F,0,1),1.55F,-.55F);
        float tuckShank=Mth.lerp(reach*Math.clamp(state.land*1.4F,0,1),-.55F,-.30F);
        float tuckFoot=Mth.lerp(reach*Math.clamp(state.land*1.4F,0,1),.90F,-.20F);
        // The legs stay solved to the ground through the crouch and the spring, and tuck only once the bird is well up.
        float tuck=MobAnimations.ease(Math.clamp((fly-.40F)/.50F,0,1));
        thighs[s].xRot=Mth.lerp(tuck,a1-pitch,tuckThigh);
        shanks[s].xRot=Mth.lerp(tuck,a2-a1,tuckShank);
        feet[s].xRot=Mth.lerp(tuck,-a2,tuckFoot);
        thighs[s].zRot=side*(-.06F)*(1-tuck)+tuck*side*(-.12F);
        // Sitting, the legs are folded away inside the feathers (the woodpecker hides its thighs in its hole the same way).
        float gone=Math.max(.001F,1-MobAnimations.ease(state.crouch*1.5F-.3F));
        thighs[s].xScale=thighs[s].yScale=thighs[s].zScale=gone;
    }

    /** The small unevenness of a held head: a hash of the time in whole steps. */
    private static final class BirdAnimationsJitter {
        static float of(float t,float own) {
            return org.realisticworldgen.client.mob.ModelShapes.jitter(Mth.floor(t/11F+own*5F),9);
        }
    }
}
