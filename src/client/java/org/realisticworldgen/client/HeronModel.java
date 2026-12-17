package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** R314, R430. THE GREY HERON, rebuilt a second time on the second {@link BirdBody}.
 *
 *  What was wrong with the first rebuild, from its own angle sheets beside the beaver and the hermit crab: a level CRATE
 *  of a body in four steps, a folded wing standing off the shoulder as a dark slab with three primaries fanned out of
 *  the back of it, a neck of five cubes each at its own angle, a head of black-and-white checks with a yellow fork for a
 *  bill, and in the air a jumble of sticks. None of which is a heron.
 *
 *  A heron standing in the shallows is a pale grey BODY TILTED UP at the breast on two long legs, the folded wing lying
 *  flat along its side with the black flight feathers along the bottom of it and the tips over the tail, a long neck in
 *  an S that is white in front, a white face with a black stripe from the eye running back into two long plumes, and a
 *  yellow dagger. In the air it is two broad, bowed wings -- grey above with black flight feathers -- beating slowly,
 *  with the neck drawn back so the head sits on the shoulders and the legs trailing straight out past the tail.
 *
 *  THE NECK is five short links, and every pose of it is written as the angle each link makes with the VERTICAL in the
 *  world, so a pose means the same thing whatever the body is doing and the head can be held level by arithmetic. It
 *  RETRACTS as well as bends: roosting, sitting and flying, each link slides down inside the one below it, which is how
 *  a heron's neck vanishes into its shoulders and the one thing five boxes at angles could never do. */
public final class HeronModel extends EntityModel<HeronRenderState> {
    /** Links in the neck, and their measurements: base first. */
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(3,3,0),new BirdBody.Link(3,2,0),
            new BirdBody.Link(2,2,0),new BirdBody.Link(2,2,0),new BirdBody.Link(2,2,0)};
    public static final int NECK=5;
    /** THE STALK: a duty of .72 so both feet are down through the middle of every step, fourteen units a cycle, and the
     *  foot brought RIGHT UP out of the water. Unchanged; it was measured and it is right. */
    public static final Gait.Cycle STALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.STALK_DUTY,14);
    public static final float STRIDE=14/Gait.UNITS_PER_POS;
    /** The leg: hip to the backward ankle, ankle to foot, the toes. */
    static final float HIP_Y=2.4F,UPPER=4.3F,LOWER=8.8F,TOE=3.2F,CLEAR=4.5F,SOLE=1F;
    static final float STAND_Y=9F;
    static final float[] LEG_X={1.5F,-1.5F},LEG_Z={.9F,.5F};
    /** A heron stands with its body TILTED UP at the breast. Level, the first rebuild was a crate on stilts. */
    static final float STAND_PITCH=-.42F;

    /** THE WING: a deep broad arm, a hand longer again, and a round-ended tip -- twenty-two units a side spread, which
     *  is a heron's span against its height. Folded, the arm hangs five units down the flank (its elbow folded to five
     *  eighths) and covers it from the shoulder to the rump, the hand lies under it a unit below the back line, and
     *  the tip runs on out over the tail. */
    static final BirdBody.Wing WING=new BirdBody.Wing(8,7,9,5,5,5);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.07F,.34F,5/8F);
    /** Swing and wrist fold of a beat: a broad slow wing folds little. Cruising it beats for three quarters of each
     *  cycle and holds the rest; climbing, all of it. */
    static final float SWING=1.05F,FOLD_AT=.55F,CRUISE_SHARE=.72F;

    /** THE NECK'S POSES, as each link's lean off the vertical in the world, positive toward the bill.
     *  STAND is the S it holds over the water; TALL is the same neck drawn up straight and high, for a bird that is
     *  watching something or has a fish; SPEAR is the strike, all of it forward and down; TUCK is the retracted neck of a
     *  roosting, sitting or flying heron, which RETRACT slides together as well. BEG is a nestling's, straight up. */
    static final float[] STAND={1.05F,.30F,-.30F,-.40F,.45F},TALL={.62F,.20F,.02F,-.05F,.18F},
            SPEAR={1.62F,1.72F,1.82F,1.90F,1.96F},TUCK={.15F,.95F,-.85F,.55F,1.25F},BEG={.10F,.04F,-.02F,-.04F,0F};
    /** How far a retracted link slides down into the one below. */
    static final float RETRACT=.72F;
    /** How far behind the link under it each link unfolds in a strike. */
    static final float LAG=.12F;
    static final float LUMP_WIDTH=1.15F,LUMP_SWELL=.9F;

    private final Gait.Foot foot=new Gait.Foot();
    private final ModelPart body,head,billUpper,billLower,crest,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],lumps=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    public static final int TAIL=3;

    public HeronModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);lumps[i]=neck[i].getChild("lump");at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        crest=head.getChild("crest");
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
        // THE BODY: a core that carries the back line unbroken, a deep breast hung below and in front of it, and a
        // narrower rump running on behind to the tail. Laid OVER one another, never end to end.
        var shape=BirdBody.slab(0,0,5,-2.5F,5,-5,10);
        BirdBody.slab(shape,32,0,4,-1.5F,5,-6,6);
        BirdBody.slab(shape,54,0,3,-.5F,3,3,5);
        var body=root.addOrReplaceChild("body",shape,PartPose.offsetAndRotation(0,STAND_Y,0,STAND_PITCH,0,0));
        // THE TAIL: short and square, three feathers that shut into one and fan on a landing.
        BirdBody.tail(body,80,48,0,0F,7.5F,TAIL,3,3,.05F);
        // THE NECK, out of the top of the breast. Posed by setupAnim.
        var links=BirdBody.neck(body,0,16,0,-1F,-4.5F,NECK_LINKS);
        for(var link:links)
            // THE LUMP of a swallowed fish, one on every link and never more than one shown. All five share one block
            // of texels, which is how a thing that repeats is drawn.
            link.addOrReplaceChild("lump",CubeListBuilder.create().texOffs(16,16).addBox(-1.5F,-1,-1.5F,3,2,3),
                    PartPose.ZERO);
        // THE HEAD: a small skull on the neck's tip, a six-unit dagger in two mandibles, and the eyes painted on it
        // under lids that blink.
        var head=BirdBody.skull(links[NECK-1],72,0,-2,0,0,3,3,4,1,1);
        BirdBody.mandible(head,"bill_upper",true,88,0,0,-3,2,1,2,1,1,4);
        BirdBody.mandible(head,"bill_lower",false,100,0,0,-3,2,1,2,1,1,2);
        BirdBody.lids(head,112,0,1.5F,-.5F,-1.5F,1);
        // THE PLUMES: two long black feathers off the back of the crown, as one plane trailing down the nape.
        head.addOrReplaceChild("crest",CubeListBuilder.create().texOffs(112,4).addBox(0,-.5F,0,0,1,4),
                PartPose.offsetAndRotation(.3F,-1.2F,.8F,-.55F,.10F,0));
        // THE WINGS, folded against the flanks.
        BirdBody.wing(body,1,3.05F,-2.3F,-3.5F,WING,0,48,32,48,60,48);
        BirdBody.wing(body,-1,-3.05F,-2.3F,-3.5F,WING,0,56,32,56,60,56);
        // THE LEGS, with the knee buried and the backward ankle a wader has.
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,1,1F,false,20,80,30,80,36,80,46,80);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,1,1F,false,58,80,68,80,74,80,84,80);
        return LayerDefinition.create(mesh,128,128);
    }

    @Override public void setupAnim(HeronRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float fly=state.fly,alert=state.alert,strike=state.strike,roost=state.roost,brood=state.brood,chick=state.chick;
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float gait=pos/STALK.stride(),drive=Gait.settle(speed);
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        float crouch=off[0]*launching,spring=off[1]*launching,stroke=off[2]*launching;
        float[] flare=BirdAnimations.flare(state.land);
        // How much of the bird is in the air: the take-off hands over to the flight number as it goes. SETTLED is how
        // far the take-off has handed over to the flying pose, so nothing snaps on the tick the launch ends.
        float air=Math.max(fly,spring);
        float settled=launching>0?MobAnimations.ease(Mth.clamp((state.launch-.55F)/.45F,0,1)):1;
        float cruising=fly*settled;
        float still=(1-air)*(1-drive)*(1-brood);
        float breath=MobAnimations.breathe(t,.055F,own)*(1-alert*.8F);
        // THE PREEN: the bird's own slow clock, a bout every minute and a half or so, and only standing easy.
        float preening=still*(1-alert)*(1-roost)*(1-chick);
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0031F+own*.7F,.25F));
        preening*=preen[0]>0?1:0;

        // ---- THE BODY ----
        float sink=Gait.sink(STALK,pos,2,UPPER+LOWER)*drive;
        // Crouching for the spring it SINKS on its legs and tips forward; springing it goes up and comes level; in the
        // air it flies level; landing it rears nose-up to brake.
        body.y=STAND_Y+sink+2.4F*crouch-2.2F*spring*(1-settled)-1.0F*cruising-3.2F*flare[1]*fly+.25F*strike*(1-air)+4.6F*brood-.6F*roost;
        body.xRot=Mth.lerp(air,STAND_PITCH,.06F)+.28F*crouch-.35F*spring*(1-stroke)
                +.34F*strike*(1-air)-.36F*flare[1]*fly+.10F*state.climb*fly
                +.12F*roost+.22F*brood-.10F*alert+.02F*breath+.10F*preening*preen[0];
        body.zRot=Gait.roll(STALK,pos,2)*drive*.07F+.015F*breath+still*.012F*BirdAnimations.shift(t,own);
        body.yRot=still*.03F*Mth.sin(t*.031F+own*1.7F);

        // ---- THE TAIL ----
        float fan=Mth.clamp(.08F+.85F*flare[1]*fly+.30F*air+.25F*strike,0,1);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            tail[i].yRot=side*fan*.36F;
            tail[i].xRot=.10F-.10F*air-.55F*flare[1]*fly+.18F*crouch+.05F*Mth.sin(t*.06F+own+i*.6F)*still;
            tail[i].zRot=side*(.04F+.10F*fan);
        }

        // ---- THE NECK ----
        // Out of the fold toward TALL by how far the server has it reaching; into the strike by the strike; back into
        // the TUCK roosting, sitting and flying. Every lean is in the WORLD, so the body's own pitch is taken out.
        float out=Mth.clamp(state.neck+alert*.8F,0,1);
        float tuck=Mth.clamp(roost*.9F+brood+Mth.lerp(settled,.35F*air,air)-strike,0,1);
        float extend=Mth.clamp(strike*1.1F,0,1);
        float retract=tuck*RETRACT;
        float prev=body.xRot,column=0;
        // A TURN STARTS AT THE BILL: the game's head yaw, carried mostly by the head and the rest down the neck.
        float look=BirdAnimations.look(state.yRot,75)*(1-brood);
        float at=(1-state.swallow)*(NECK-1);
        for(int i=0;i<NECK;i++) {
            float lean=Mth.lerp(out,STAND[i],TALL[i]);
            lean=Mth.lerp(tuck,lean,TUCK[i]);
            lean=Mth.lerp(BirdAnimations.foldNeck(extend,i,NECK,LAG),lean,SPEAR[i]);
            lean=Mth.lerp(chick,lean,BEG[i]);
            // A preen brings the head down and round to the shoulder: the upper neck swings back over the body.
            lean+=preening*preen[0]*(i<2?-.25F:-.55F);
            // THE HEAD HANGS IN ONE PLACE while the body stalks under it and then darts forward: a sawtooth.
            lean+=drive*BirdAnimations.bob(gait+i*.05F,.09F)*(1-alert)*(i>=2?1:.4F);
            lean+=still*.025F*MobAnimations.breathe(MobAnimations.lag(t,3F*i),.055F,own);
            neck[i].xRot=lean-prev;
            prev=lean;column=lean;
            neck[i].yRot=still*.05F*Mth.sin(t*.037F+own+i*.7F)*(1-alert*.85F)
                    +state.work*.20F*Mth.sin(t*.55F+i*.9F)
                    +preening*preen[1]*.22F+look*.07F;
            neck[i].zRot=state.work*.14F*Mth.sin(t*.47F+i*1.3F)+preening*preen[1]*.10F;
            // RETRACTED, each link slides down into the one below: the neck vanishes into the shoulders.
            if(i>0) neck[i].y=-NECK_LINKS[i-1].length()*(1-retract);
            // A chick has almost no neck.
            if(chick>0&&i>0) neck[i].y*=1-chick*.5F;
            // THE LUMP travels DOWN, swelling only the link it is passing through.
            float near=Math.max(0,1-Math.abs(i-at)/LUMP_WIDTH);
            float lump=state.swallow>0&&state.swallow<1?near*near*LUMP_SWELL:0;
            lumps[i].visible=lump>.04F;
            lumps[i].xScale=lumps[i].zScale=lump;
            lumps[i].yScale=.6F+.4F*lump;
            lumps[i].y=-NECK_LINKS[i].length()*Mth.clamp(at-i+.5F,0,1);
        }

        // ---- THE HEAD ----
        // Held LEVEL in the world whatever the neck is doing, and pointed down into the water on a strike.
        float throwIt=state.swallow>0&&state.swallow<1?Mth.sin(state.swallow*Mth.PI):0;
        float pitch=.05F+1.15F*BirdAnimations.foldNeck(extend,NECK-1,NECK,LAG)-.20F*throwIt-.10F*alert
                +.30F*roost+.15F*cruising-.45F*chick+.55F*preening*preen[0]+.02F*Mth.sin(t*.047F+own)*still;
        head.xRot=pitch-column;
        head.yRot=look*.65F+state.work*.50F*Mth.sin(t*.42F)
                +still*(1-alert*.9F)*(1-preening)*BirdAnimations.headTurn(t*.0043F+own,.45F)
                +preening*preen[1]*1.1F;
        head.zRot=state.work*.40F*Mth.sin(t*.36F+1.1F)+preening*preen[1]*.30F;
        head.xScale=head.yScale=head.zScale=1+chick*.25F;
        billUpper.zScale=billLower.zScale=1-chick*.55F;
        // The gape, the chick's begging, and the bill working at the feathers through a preen.
        billLower.xRot=state.gape*.42F+preening*preen[2]*.25F+chick*(.35F+.35F*Mth.sin(t*.9F+own));
        billUpper.xRot=-state.gape*.12F-preening*preen[2]*.06F;
        // THE BLINK: the lid drawn over the painted eye, quickly, now and then -- and half shut roosting.
        float blink=Math.max(BirdAnimations.blink(t*.0089F+own*1.3F),roost*.6F);
        lidRight.yScale=lidLeft.yScale=blink*(1-alert);
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;
        crest.xScale=crest.yScale=crest.zScale=1-chick;
        crest.xRot=-.55F+.10F*Mth.sin(t*.085F+own)*still+.45F*air-.20F*alert;
        crest.zRot=.08F*Mth.sin(t*.063F+own+1.4F)*still;

        // ---- THE WINGS ----
        // Open by the flight number -- and in a take-off by the spring, since the wings go up as the legs push. A strike
        // half-opens them for balance; sitting, they are lifted a little over the eggs.
        float open=Math.max(air,Math.max(.25F*strike*(1-air),.12F*brood));
        open=Math.max(open,crouch);
        float share=Mth.lerp(state.climb,CRUISE_SHARE,1F);
        var armBeat=BirdAnimations.flapGlide(state.beat,share,2,SWING,FOLD_AT,t,own);
        var handBeat=BirdAnimations.flapGlide(state.beat-.035F,share,2,SWING,FOLD_AT,t,own);
        // Landing, the flight settles into a held glide under the cup; the legs do the rest.
        armBeat=BirdAnimations.mix(armBeat,BirdAnimations.glide(t,own),flare[0]*.85F);
        handBeat=BirdAnimations.mix(handBeat,BirdAnimations.glide(t,own),flare[0]*.85F);
        if(launching>0) {
            // THE TAKE-OFF STROKE: the wings go up as it crouches and springs, then the first and biggest downstroke --
            // from high over the back to a little below level, never to the ground it is leaving -- and only then the
            // ordinary beat.
            float raised=-1.25F*Math.max(crouch,spring);
            float down=MobAnimations.ease(stroke);
            var first=new BirdAnimations.Beat(Mth.lerp(down,raised,.42F),.35F*stroke,.25F*(1-stroke),1,-.25F*stroke,stroke);
            var firstHand=new BirdAnimations.Beat(Mth.lerp(MobAnimations.ease(stroke-.08F),raised*1.1F,.40F),.35F*stroke,
                    .30F*(1-stroke),1,-.2F*stroke,stroke);
            float into=MobAnimations.ease(Mth.clamp((state.launch-.84F)/.16F,0,1));
            armBeat=BirdAnimations.mix(first,armBeat,into);
            handBeat=BirdAnimations.mix(firstHand,handBeat,into);
        }
        float settle=still*BirdAnimations.ruffle(t*.0037F+own*2.2F);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            BirdAnimations.wing(wings[s],side,FOLD,open,armBeat,handBeat,flare[0]*fly,
                    settle+.4F*alert+.3F*preening*preen[0]*(preen[1]*side>0?1:0));
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=1-chick*.55F;
        }

        // ---- THE LEGS ----
        // Landing, the feet are brought FORWARD to take the ground -- last of all, and fast -- and the solver reaches them
        // for the ground in front of the bird, so a leg reaching down can never go through the floor it is reaching for.
        float reach=flare[2]*fly;
        float trail=cruising*(1-reach);
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[s],HIP_Y,LEG_Z[s],body.xRot,body.zRot,SOLE);
            Gait.path(foot,STALK.phase(pos,s,2),STALK.duty(),STALK.reach()*drive,stand,CLEAR*drive);
            foot.back=Mth.lerp(reach,foot.back,-5.5F-.4F*s);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            // IN THE AIR the legs trail straight out behind past the tail: the heron's flying silhouette.
            float drawn=roost*(s==0?1.30F:.15F)+brood*1.95F;
            thighs[s].xRot=Mth.lerp(trail,foot.upper,1.40F-body.xRot)-drawn;
            thighs[s].yRot=side*(.04F+.08F*foot.clearance/CLEAR);
            thighs[s].zRot=side*(s==0?-.05F:.06F)+side*drawn*.25F+Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER);
            shanks[s].xRot=Mth.lerp(trail,foot.lower,.05F)+drawn*1.95F;
            feet[s].xRot=Mth.lerp(trail,foot.ankle-body.xRot-foot.clearance*.10F,1.1F)-drawn*.9F;
            feet[s].yRot=side*(s==0?.10F:-.13F);
            if(chick>0) {
                shanks[s].yScale=1-chick*.5F;
                thighs[s].yScale=1-chick*.3F;
                thighs[s].xRot+=chick*.5F;
            }
            float shift=still*(1-alert)*.04F*BirdAnimations.shift(t+s*47,own+s*2.4F);
            thighs[s].xRot+=shift;shanks[s].xRot-=shift*1.4F;
        }
    }
}
