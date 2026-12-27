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
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** A fishing heron. Four neck joints hold world-space angles so the bill stays level
 *  through the power stroke. The neck retracts into the shoulders in flight. */
public final class HeronModel extends EntityModel<HeronRenderState> {
    static final int[] LENGTH={4,3,3,3};
    public static final int NECK=LENGTH.length;
    public static final Gait.Cycle STALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.STALK_DUTY,14);
    public static final float STRIDE=14/Gait.UNITS_PER_POS;
    static final float HIP_Y=2.4F,UPPER=4F,LOWER=9F,CLEAR=4.5F,SOLE=0F;
    static final float STAND_Y=9F,STAND_PITCH=-.47124F;
    static final float[] LEG_X={1.5F,-1.5F},LEG_Z={.75F,.25F};
    static final BirdBody.Fold FOLD=new BirdBody.Fold(1.55334F,1.44862F,.38397F,1,1,.9F);
    static final float SWING=1.68F,FOLD_AT=.64F,CRUISE_SHARE=.78F;
    static final float[] STAND={.733F,.122F,-.367F,.419F},TALL={.53F,.17F,-.08F,.24F},
            SPEAR={1.344F,1.553F,1.728F,1.885F},TUCK={1.082F,-.524F,.402F,1.117F},BEG={.1F,.04F,-.02F,0};
    static final float[] RETRACT={0,1.99F,1.55F,1.75F};
    static final float LAG=.12F,LUMP_WIDTH=1.15F,LUMP_SWELL=1.22F;

    private final Gait.Foot foot=new Gait.Foot();
    private final ModelPart body,head,billUpper,billLower,crest,lidRight,lidLeft,tail;
    private final ModelPart[] neck=new ModelPart[NECK],lumps=new ModelPart[NECK];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];

    public HeronModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail");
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

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3F,-2.5F,-5.5F,6F,5F,11F)
                .texOffs(34,0).addBox(-2.5F,-2.22F,-6.65F,5F,6F,7F)
                .texOffs(38,26).addBox(-2F,-1.96F,3.5F,4F,4F,4F),PartPose.offsetAndRotation(0F,9F,0F,-0.471239F,0F,0F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(16,36).addBox(-2.5F,-0.12F,-0.25F,5F,2F,5F),PartPose.offsetAndRotation(0F,0F,6F,-0.122173F,0F,0F));
        var neck0=body.addOrReplaceChild("neck0",CubeListBuilder.create()
                .texOffs(0,26).addBox(-1.5F,-4.84F,-1.5F,3F,7F,3F,new CubeDeformation(0.04F)),PartPose.offsetAndRotation(0F,-1.3F,-4.85F,1.20428F,0F,0F));
        var neck1=neck0.addOrReplaceChild("neck1",CubeListBuilder.create()
                .texOffs(52,36).addBox(-1.5F,-3.15F,-1.5F,3F,4F,3F),PartPose.offsetAndRotation(0F,-4F,0F,-0.610865F,0F,0F));
        var neck2=neck1.addOrReplaceChild("neck2",CubeListBuilder.create()
                .texOffs(10,44).addBox(-1F,-3.62F,-1.09F,2F,4F,2F,new CubeDeformation(0.447F)),PartPose.offsetAndRotation(0F,-3F,0F,-0.488692F,0F,0F));
        var neck3=neck2.addOrReplaceChild("neck3",CubeListBuilder.create()
                .texOffs(18,44).addBox(-1F,-3.28F,-1F,2F,4F,2F,new CubeDeformation(0.135F)),PartPose.offsetAndRotation(0F,-3F,0F,0.785398F,0F,0F));
        var head=neck3.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,36).addBox(-1.5F,-1.45F,-3.2F,3F,3F,5F),PartPose.offsetAndRotation(0F,-3F,0F,-0.418879F,0F,0F));
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create()
                .texOffs(20,26).addBox(-0.5F,-0.45F,-7.35F,1F,1F,8F),PartPose.offset(0F,-0.05F,-2.4F));
        head.addOrReplaceChild("bill_lower",CubeListBuilder.create()
                .texOffs(36,36).addBox(-0.5F,0.12F,-6.55F,1F,0F,7F),PartPose.offset(0F,0.6F,-2.4F));
        head.addOrReplaceChild("crest",CubeListBuilder.create()
                .texOffs(0,44).addBox(0F,-0.58F,-0.4F,0F,1F,5F),PartPose.offsetAndRotation(0F,-1.04F,0.95F,-0.296706F,0F,0F));
        var wing_right=body.addOrReplaceChild("wing_right",CubeListBuilder.create(),PartPose.offset(3.24F,-2.15F,-4.5F));
        var arm_right=wing_right.addOrReplaceChild("arm_right",CubeListBuilder.create()
                .texOffs(0,16).addBox(0F,-0.5F,0F,6F,1F,9F,new CubeDeformation(0.16F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,1.55334F));
        var hand_right=arm_right.addOrReplaceChild("hand_right",CubeListBuilder.create()
                .texOffs(34,44).addBox(0F,-0.5F,0.22F,10F,1F,4F),PartPose.offsetAndRotation(6F,0.9F,0F,0F,-1.44862F,0F));
        hand_right.addOrReplaceChild("tip_right",CubeListBuilder.create()
                .texOffs(0,55).addBox(0F,0F,0.22F,5F,0F,4F),PartPose.offsetAndRotation(10F,0F,0F,0F,0F,0.383972F));
        var wing_left=body.addOrReplaceChild("wing_left",CubeListBuilder.create(),PartPose.offset(-3.24F,-2.15F,-4.5F));
        var arm_left=wing_left.addOrReplaceChild("arm_left",CubeListBuilder.create()
                .texOffs(30,16).addBox(-6F,-0.5F,0F,6F,1F,9F,new CubeDeformation(0.16F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,-1.55334F));
        var hand_left=arm_left.addOrReplaceChild("hand_left",CubeListBuilder.create()
                .texOffs(0,50).addBox(-10F,-0.5F,0.22F,10F,1F,4F),PartPose.offsetAndRotation(-6F,0.9F,0F,0F,1.44862F,0F));
        hand_left.addOrReplaceChild("tip_left",CubeListBuilder.create()
                .texOffs(18,55).addBox(-5F,0F,0.22F,5F,0F,4F),PartPose.offsetAndRotation(-10F,0F,0F,0F,0F,-0.383972F));
        var thigh_right=body.addOrReplaceChild("thigh_right",CubeListBuilder.create()
                .texOffs(26,44).addBox(-0.5F,-0.8F,-0.5F,1F,5F,1F,new CubeDeformation(0.17F)),PartPose.offsetAndRotation(1.5F,2.4F,0.75F,1.0821F,0F,0F));
        var shank_right=thigh_right.addOrReplaceChild("shank_right",CubeListBuilder.create()
                .texOffs(12,26).addBox(-0.5F,0F,-0.5F,1F,9F,1F),PartPose.offsetAndRotation(0F,4F,0F,-0.907571F,0F,0F));
        shank_right.addOrReplaceChild("foot_right",CubeListBuilder.create()
                .texOffs(28,50).addBox(-1.5F,-0.04F,-3.5F,3F,0F,5F),PartPose.offsetAndRotation(0F,9F,0F,0.296706F,0F,0F));
        var thigh_left=body.addOrReplaceChild("thigh_left",CubeListBuilder.create()
                .texOffs(30,44).addBox(-0.5F,-0.8F,-0.5F,1F,5F,1F,new CubeDeformation(0.17F)),PartPose.offsetAndRotation(-1.5F,2.4F,0.25F,1.02974F,0F,0F));
        var shank_left=thigh_left.addOrReplaceChild("shank_left",CubeListBuilder.create()
                .texOffs(16,26).addBox(-0.5F,0F,-0.5F,1F,9F,1F),PartPose.offsetAndRotation(0F,4F,0F,-0.837758F,0F,0F));
        shank_left.addOrReplaceChild("foot_left",CubeListBuilder.create()
                .texOffs(44,50).addBox(-1.5F,-0.04F,-3.5F,3F,0F,5F),PartPose.offsetAndRotation(0F,9F,0F,0.279253F,0F,0F));
        // Blink and swallow overlays reuse the cheek and throat on the atlas.
        for(var link:new net.minecraft.client.model.geom.builders.PartDefinition[]{neck0,neck1,neck2,neck3})
            link.addOrReplaceChild("lump",CubeListBuilder.create().texOffs(0,26).addBox(-1.5F,-1,-1.5F,3,2,3),PartPose.ZERO);
        head.addOrReplaceChild("lid_right",CubeListBuilder.create().texOffs(0,42).addBox(0,0,-.5F,0,1,1),
                PartPose.offset(1.52F,-.45F,-.70F));
        head.addOrReplaceChild("lid_left",CubeListBuilder.create().texOffs(0,42).addBox(0,0,-.5F,0,1,1),
                PartPose.offset(-1.52F,-.45F,-.70F));
        return LayerDefinition.create(mesh,64,64);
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
        float settled=launching>0?MobAnimations.ease(Math.clamp((state.launch-.55F)/.45F,0,1)):1;
        float cruising=fly*settled;
        // A stationary bird can have a fish in its bill. Idle turns and preening would swing it off the catch.
        float still=state.fishing?0:(1-air)*(1-drive)*(1-brood);
        float breath=MobAnimations.breathe(t,.055F,own)*(1-alert*.8F);
        // THE PREEN: the bird's own slow clock, a bout every minute and a half or so, and only standing easy.
        float preening=still*(1-alert)*(1-roost)*(1-chick);
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0031F+own*.7F,.25F));
        preening*=preen[0]>0?1:0;

        // Two deep strokes, then a short coast. Shift the wrist by a fraction of one stroke.
        float share=Mth.lerp(state.climb,CRUISE_SHARE,1F);
        var armBeat=BirdAnimations.flapGlide(state.beat,share,2,SWING,FOLD_AT,t,own);
        var handBeat=BirdAnimations.flapGlide(state.beat-.044F,share,2,SWING,FOLD_AT,t,own);
        float heave=cruising*(1-flare[0])*armBeat.elevation();

        // ---- THE BODY ----
        float sink=Gait.sink(STALK,pos,2,UPPER+LOWER)*drive;
        // Crouching for the spring it SINKS on its legs and tips forward; springing it goes up and comes level; in the
        // air it flies level; landing it rears nose-up to brake.
        body.y=STAND_Y+sink-.66F*heave+2.4F*crouch-2.2F*spring*(1-settled)-1.0F*cruising-3.2F*flare[1]*fly+.25F*strike*(1-air)+4.6F*brood-.6F*roost;
        body.xRot=Mth.lerp(air,STAND_PITCH,.070F)-.04F*heave+.28F*crouch-.35F*spring*(1-stroke)
                +.34F*strike*(1-air)-.36F*flare[1]*fly+.10F*state.climb*fly
                +.12F*roost+.22F*brood-.10F*alert+.02F*breath+.10F*preening*preen[0];
        body.zRot=Gait.roll(STALK,pos,2)*drive*.07F+.015F*breath+still*.012F*BirdAnimations.shift(t,own);
        body.yRot=still*.03F*Mth.sin(t*.031F+own*1.7F);

        // Compensate for the body lift while the neck is folded.
        neck[0].y+=.37F*heave;

        // ---- THE TAIL ----
        float fan=Math.clamp(.08F+.85F*flare[1]*fly+.30F*air+.25F*strike,0,1);
        tail.xScale=1+.28F*fan;
        tail.xRot=-.122F+.12F*air-.55F*flare[1]*fly+.18F*crouch+.05F*Mth.sin(t*.06F+own)*still;

        // ---- THE NECK ----
        // Out of the fold toward TALL by how far the server has it reaching; into the strike by the strike; back into
        // the TUCK roosting, sitting and flying. Every lean is in the WORLD, so the body's own pitch is taken out.
        float out=Math.clamp(state.neck+alert*.8F,0,1);
        float tuck=Math.clamp(roost*.9F+brood+Mth.lerp(settled,.35F*air,air)-strike,0,1);
        float extend=Math.clamp(strike*1.1F,0,1);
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
            if(i>0) neck[i].y=-LENGTH[i-1]+tuck*RETRACT[i];
            // A chick has almost no neck.
            if(chick>0&&i>0) neck[i].y*=1-chick*.5F;
            // THE LUMP travels DOWN, swelling only the link it is passing through.
            float near=Math.max(0,1-Math.abs(i-at)/LUMP_WIDTH);
            float lump=state.swallow>0&&state.swallow<1?near*near*LUMP_SWELL:0;
            lumps[i].visible=lump>.04F;
            lumps[i].xScale=lumps[i].zScale=lump;
            lumps[i].yScale=.6F+.4F*lump;
            lumps[i].y=-LENGTH[i]*Math.clamp(at-i+.5F,0,1);
        }

        // ---- THE HEAD ----
        // Held LEVEL in the world whatever the neck is doing, and pointed down into the water on a strike.
        float throwIt=state.swallow>0&&state.swallow<1?Mth.sin(state.swallow*Mth.PI):0;
        float pitch=.05F+1.15F*BirdAnimations.foldNeck(extend,NECK-1,NECK,LAG)-.20F*throwIt-.10F*alert
                +.30F*roost+.024F*cruising-.45F*chick+.55F*preening*preen[0]+.02F*Mth.sin(t*.047F+own)*still;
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
        crest.xRot=-.297F+.10F*Mth.sin(t*.085F+own)*still+.30F*air-.20F*alert;
        crest.zRot=.08F*Mth.sin(t*.063F+own+1.4F)*still;

        // ---- THE WINGS ----
        // Open by the flight number -- and in a take-off by the spring, since the wings go up as the legs push. A strike
        // half-opens them for balance; sitting, they are lifted a little over the eggs.
        float open=Math.max(air,Math.max(.25F*strike*(1-air),.12F*brood));
        open=Math.max(open,crouch);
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
            float into=MobAnimations.ease(Math.clamp((state.launch-.84F)/.16F,0,1));
            armBeat=BirdAnimations.mix(first,armBeat,into);
            handBeat=BirdAnimations.mix(firstHand,handBeat,into);
        }
        float settle=still*BirdAnimations.ruffle(t*.0037F+own*2.2F);
        // The folded wing wraps the flank. As it opens the thin arm clears
        // the trunk at x=3. Seat the pivot just inside by the first glide.
        float inset=.28F*MobAnimations.ease((Math.max(air,crouch)-.15F)*4);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            BirdAnimations.wing(wings[s],side,FOLD,open,armBeat,handBeat,flare[0]*fly,
                    settle+.4F*alert+.3F*preening*preen[0]*(preen[1]*side>0?1:0));
            wings[s].root().x-=side*inset;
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
        // The foot solver uses adult lengths. Seat the shortened legs after the
        // solve, allowing for the raised roost posture, and fade out in flight.
        if(chick>0) body.y+=chick*(5.5F+2.25F*roost)*(1-fly);
    }
}
