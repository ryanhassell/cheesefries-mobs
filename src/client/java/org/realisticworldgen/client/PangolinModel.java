package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R318, R334. THE MOUND-BREAKER: a long low body plated in overlapping scales, a small head on a long snout, a tail
 *  as long again as the body, and four short legs with the front pair carrying the digging claws.
 *
 *  <h2>The silhouette, decided before anything else</h2>
 *  What makes a pangolin a pangolin is that it is a WEDGE WITH A TAIL: the body is deepest over the hips and tapers
 *  forwards to a head no wider than the neck, and the tail is as long as everything in front of it and thick at the
 *  root. Nothing else in this mod has that outline, which is what the 32- and 16-pixel silhouettes are for. So the
 *  body is a {@link ModelShapes#run} of four sections that grow and then taper rather than a stack of equal boxes,
 *  and the tail is a {@link ModelShapes#chain} of five links, because it has to be able to CURL and a single box
 *  cannot.
 *
 *  <h2>The scales are what carry the animal at a distance</h2>
 *  Thirteen rows of overlapping plates down the back and tail, each a {@link ModelShapes#plane} lifted at its back
 *  edge so it throws a shadow on the row behind it, every row's angle and lift varied by the jitter sequence and the
 *  two sides of every row on different tracks. That is the whole reason this animal reads from ten blocks away
 *  instead of reading as a grey lump, and it is why the plates are planes and not boxes: a box per scale would be
 *  a hundred and sixty quads and would still look like bricks.
 *
 *  <h2>The curl is the model's hardest job</h2>
 *  R318's threat response is that it rolls into a ball, and the standard's own hard-won lesson (the first upside-down
 *  jellyfish) is that a scaling box is not an animation. So the curl is a REAL articulation: the body's own sections
 *  cannot bend, but everything hung off them can, and the arithmetic is arranged so that at curl 1 the head is tucked
 *  under the chest, the hips are rolled forward, the legs are drawn in against the belly, and the tail comes over the
 *  top and down the far side with each of its five links turning further than the one before it. The scales stand OUT
 *  as it goes, which is what a real one does and what makes the ball read as armour rather than as a pose.
 *
 *  <h2>Nothing is mirror-symmetric</h2>
 *  {@link ModelShapes#pairedLimbs} gives every leg its own fan, droop and roll off the jitter sequence with the two
 *  sides on different tracks; the scale rows lean by their own amounts; the ears sit at different heights; and the
 *  head carries a permanent slight cant so the animal never looks assembled. */
public final class PangolinModel extends EntityModel<PangolinRenderState> {
    /** Legs a side, links in the tail, and rows of scales down the back. */
    public static final int LEGS=2,TAIL=5,ROWS=7;
    /** The distance the game reports walked in one full cycle of the gait. */
    public static final float STRIDE=Mth.TWO_PI;
    /** How far a leg swings through a stance and how far it lifts through a swing. A pangolin walks on the KNUCKLES
     *  of its front feet to keep its claws off the ground, so the front pair lift further and reach less. */
    static final float SWEEP=.72F,CLEAR=.42F;
    /** A leg's rest droop, the roll on the scales, and how much the jitter varies every repeated thing. */
    static final float DROOP=.10F,SPREAD=.26F;
    /** How far EACH LINK of the tail turns as the animal closes, before the taper weights it.
     *
     *  This is the number that decides whether the ball is a ball. The tail is five links of about three units, so
     *  fifteen units of it have to come round; a coil of total turn T has a radius of roughly 15/T, and the turn has
     *  to reach most of a full circle before the tip is back beside the hips instead of hanging below them. At .30 a
     *  link the sum was 3.2 radians -- half a turn -- and the studio measured the last plate six and a half units
     *  under the floor of the animal's own collision box, which is a tail sticking straight down through the ground.
     *  At 1.05 the five links and the hips between them come to about 7.6 radians -- a turn and a fifth -- and the
     *  coil closes at a radius of two units, which is a ball a player could pick up and is small enough to sit inside
     *  the animal's own box. A LOOSER coil is not a smaller fault than a tail hanging down: it simply sticks out of
     *  the top instead of the bottom, and the studio measures both. */
    static final float CURL_TURN=1.55F;

    private final ModelPart body,hips,chest,neck,head,snout,brow;
    private final ModelPart[] tail=new ModelPart[TAIL];
    private final ModelPart[] ears=new ModelPart[2];
    private final ModelPart[][] scales=new ModelPart[2][ROWS];
    private final ModelPart[] tailScales=new ModelPart[TAIL];
    private final ModelPart[][] legs=new ModelPart[2][LEGS],feet=new ModelPart[2][LEGS];
    private final ModelPart[][] claws=new ModelPart[2][LEGS];

    public PangolinModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        hips=body.getChild("hips");
        chest=body.getChild("chest");
        neck=chest.getChild("neck");
        head=neck.getChild("head");
        snout=head.getChild("snout");
        brow=head.getChild("brow");
        ears[0]=head.getChild("ear_right");
        ears[1]=head.getChild("ear_left");
        var attach=hips;
        for(int i=0;i<TAIL;i++) {
            tail[i]=attach.getChild("tail"+i);
            tailScales[i]=tail[i].getChild("plate");
            attach=tail[i];
        }
        for(int s=0;s<2;s++) {
            for(int i=0;i<ROWS;i++) scales[s][i]=body.getChild((s==0?"scale_right":"scale_left")+i);
            for(int i=0;i<LEGS;i++) {
                legs[s][i]=body.getChild((s==0?"leg_right":"leg_left")+i);
                feet[s][i]=legs[s][i].getChild("foot");
                claws[s][i]=feet[s][i].getChild("claw");
            }
        }
    }

    /** THE UV SHEET, laid out by hand and checked by the studio.
     *
     *  A box of size (w,h,d) at {@code texOffs(u,v)} occupies {@code 2(d+w)} texels across and {@code d+h} down, and
     *  the first build simply guessed offsets and collided eighteen ways. The layout is written out here as rows so
     *  the next person to move a part can see what it will land on:
     *  <pre>
     *  v  0-10   the four body sections, the neck, the head and the snout, left to right
     *  v 11-16   the brow, the two ears, the four legs and the four feet
     *  v 17-20   the four claws, each a crossed pair
     *  v 22-62   the tail chain down the left (the chain helper steps its own v), its five plates beside it,
     *            and the two columns of back scales to the right of those
     *  </pre>
     *  ONE TEXEL TO ONE MODEL UNIT throughout, sixteen to a block, so a texel on this animal is the same size as a
     *  texel on the mound it is tearing open (R334). */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: four sections along Z that swell from the shoulders to the hips and taper forward to the neck.
        // The deepest section is pushed a little to one side and a little down, so the animal is not a solid of
        // revolution -- a pangolin carries its weight low and slightly askew as it walks.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-6,
                new ModelShapes.Section(0,0,-3,5,4,0,.2F),
                new ModelShapes.Section(18,0,0,7,6,.25F,0),
                new ModelShapes.Section(40,0,3,8,7,-.2F,-.1F),
                new ModelShapes.Section(64,0,6,6,5,.15F,.3F)),PartPose.offset(0,18.2F,0));
        // The hips, where the tail hangs from, and the chest, which the neck comes off. Two anchors rather than one,
        // so the curl can roll the back half forward while the front half tucks down -- which is what a ball is.
        var hips=body.addOrReplaceChild("hips",CubeListBuilder.create(),PartPose.offset(0,0,5.5F));
        var chest=body.addOrReplaceChild("chest",CubeListBuilder.create(),PartPose.offset(0,0,-5.5F));
        // THE NECK AND THE HEAD. Short thick neck, a wedge of a head no wider than it, and a LONG snout that is most
        // of the head's length -- that is the "long-snouted digger" of R318 and it is what the silhouette is read by
        // from the side. The head carries a permanent slight cant.
        var neck=chest.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(84,0).addBox(-2,-2,-3,4,4,4),PartPose.offsetAndRotation(0,.4F,-.5F,.10F,0,-.04F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(102,0).addBox(-1.5F,-1.8F,-3,3,3,3),PartPose.offsetAndRotation(0,-.2F,-2.6F,.06F,.05F,.03F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(116,0).addBox(-.8F,-1,-4,2,2,4),PartPose.offsetAndRotation(.1F,.2F,-2.6F,.09F,0,0));
        head.addOrReplaceChild("brow",ModelShapes.plane(0,11,ModelShapes.Axis.Y,-1.5F,-1.9F,-2.6F,3,3),PartPose.ZERO);
        // Two small ears at different heights and leaning by different amounts: never mirror-symmetric.
        head.addOrReplaceChild("ear_right",ModelShapes.plane(14,11,ModelShapes.Axis.X,0,-1.2F,-.4F,1,1),
                PartPose.offsetAndRotation(1.4F,-1.4F,-.6F,0,-.22F,-.30F));
        head.addOrReplaceChild("ear_left",ModelShapes.plane(18,11,ModelShapes.Axis.X,0,-1.1F,-.5F,1,1),
                PartPose.offsetAndRotation(-1.5F,-1.6F,-.5F,0,.28F,.36F));
        // THE TAIL: five links, tapering, each hung off the last, with a rest droop so it hangs and trails rather than
        // standing out straight. It is as long as the whole body in front of it, which is the proportion. The chain
        // helper steps its own V down the sheet, so the five links need one offset between them.
        var links=ModelShapes.chain(hips,"tail",TAIL,0,22,0,.2F,.5F,
                new ModelShapes.Taper(3.4F,6,4,.86F,.06F,0,0,.30F));
        // The plates on the tail TAPER WITH IT, for the same reason the back's do: one width for all five links made
        // the tip's plate half again as wide as the link under it, and from the front the tail read as a pair of
        // flat wings hung off the back of the animal rather than as armour lying on it.
        float[] plateWidth={5,4,4,3,3},plateDepth={3,3,3,2,2};
        for(int i=0;i<TAIL;i++)
            links[i].addOrReplaceChild("plate",
                    ModelShapes.plane(20,22+i*5,ModelShapes.Axis.Y,-plateWidth[i]/2,-1.9F,0,plateWidth[i],plateDepth[i]),
                    PartPose.offsetAndRotation(0,0,.4F,ModelShapes.vary(-.20F,.5F,i,1),0,ModelShapes.vary(0,1F,i,2)));
        // THE SCALES: rows of overlapping plates down the back, each lifted at its back edge so it shadows the row
        // behind it, each row its own width and its own lean, and the two sides on different jitter tracks so no row
        // is a mirror of itself. This is what carries the animal at a distance.
        for(int s=0;s<2;s++) for(int i=0;i<ROWS;i++) {
            float t=i/(float)(ROWS-1);
            float z=Mth.lerp(t,-5.2F,5.4F);
            // THE PLATES FOLLOW THE BODY THEY LIE ON, in width and in height, and the first build's did neither: they
            // were one width at one height for all seven rows, so at the shoulders and the hips -- where the body is
            // narrow -- they stood out past it as a pair of flat wings, and from the front the animal read as a
            // paper dart. A scale is a plate of skin lying ON the back; it cannot be wider than the back.
            float half=bodyHalfWidth(z),topOf=bodyTop(z);
            float width=half*.62F;
            float lift=ModelShapes.vary(-.52F,SPREAD,i,s);
            float roll=ModelShapes.vary(.22F,SPREAD*2,i,s+2)*(s==0?1:-1);
            body.addOrReplaceChild((s==0?"scale_right":"scale_left")+i,
                    ModelShapes.plane(s==0?44:62,22+i*6,ModelShapes.Axis.Y,s==0?0:-width,0,-1.8F,width,3.6F),
                    PartPose.offsetAndRotation((s==0?1:-1)*.2F,ModelShapes.vary(topOf,.06F,i,s+4),z,lift,0,roll));
        }
        // THE LEGS: short, stout and set wide, the front pair carrying the claws. Two a side, each with its own fan,
        // droop and roll from the jitter, so the four feet land at four different places. They are SHORT on purpose
        // and their length is what puts the feet exactly on the floor of the animal's own collision box: the first
        // build's legs hung a block and a half through the ground and the studio said so.
        var built=ModelShapes.pairedLimbs(body,"leg",LEGS,3.4F,2.4F,-3.6F,4.2F,-.24F,.30F,DROOP,.12F,SPREAD,
                (side,index)->CubeListBuilder.create().texOffs(22+((side>0?0:LEGS)+index)*10,11)
                        .addBox(-1,0,-1.2F,2,2.4F,2.4F));
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            int slot=s*LEGS+i;
            var foot=built[s][i].addOrReplaceChild("foot",CubeListBuilder.create()
                    .texOffs(64+slot*12,11).addBox(-1.2F,0,-2,2.4F,1F,3),
                    PartPose.offsetAndRotation(0,2.4F,0,ModelShapes.vary(-.16F,SPREAD,i,s+6),0,0));
            // The front claws are long and the back ones are not: the front pair is what opens a mound, and it is the
            // one part of this animal a player is looking at while it works.
            foot.addOrReplaceChild("claw",
                    ModelShapes.crossed(slot*8,17,34+slot*12,17,i==0?3.2F:1.6F,1.6F,2.2F),
                    // Carried FORWARD AND TIPPED UP, not hanging down. A pangolin walks on the knuckles of its
                    // front feet precisely so that its claws never touch the ground, and a claw modelled hanging
                    // below the foot is a claw the studio finds a block under the animal's own collision box.
                    PartPose.offsetAndRotation(0,-.1F,-1.6F,ModelShapes.vary(-2.05F,SPREAD*.5F,i,s+8),0,0));
        }
        return LayerDefinition.create(mesh,128,64);
    }

    /** Half the body's own width at a point along it, and where its top surface is: the four sections' own profile,
     *  read back so the plates that lie on the back are cut to the back they lie on. Written once here rather than as
     *  four numbers in the scale loop, because the day somebody changes a section is the day the two would part. */
    private static float bodyHalfWidth(float z) {
        if(z<-3) return Mth.lerp((z+6)/3,2.2F,2.5F);
        if(z<0) return Mth.lerp((z+3)/3,2.5F,3.5F);
        if(z<3) return Mth.lerp(z/3,3.5F,4.0F);
        return Mth.lerp((z-3)/3,4.0F,3.0F);
    }
    private static float bodyTop(float z) {
        if(z<-3) return Mth.lerp((z+6)/3,-1.8F,-2.0F);
        if(z<0) return Mth.lerp((z+3)/3,-2.0F,-3.0F);
        if(z<3) return Mth.lerp(z/3,-3.0F,-3.5F);
        return Mth.lerp((z-3)/3,-3.5F,-2.5F);
    }

    @Override public void setupAnim(PangolinRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float curl=state.curled,work=state.work,alarm=state.alarm;
        float gait=state.walkAnimationPos/STRIDE;
        // Curled, the animal is not walking whatever the game thinks: the gait is scaled away rather than fought.
        speed*=1-curl;

        // THE BODY. Breathing at rest, dropping onto its legs at speed, and rolling shoulder to shoulder with the
        // gait -- a pangolin is heavy at the hips and the walk is a waddle, not a trot.
        float breath=MobAnimations.breathe(t,.075F,own);
        // The chest is the LAST thing to move and reads a cubed curve rather than a squared one: it is the joint
        // that swings the whole head nine units forward of it, so it has to wait until the head has folded back
        // against the neck. At a squared curve the snout was still nearly four units under the box floor halfway
        // through the motion, which is a head ploughing the ground.
        float tuck=MobAnimations.easeOut(curl),roll=MobAnimations.easeIn(curl)*curl;
        body.y+=.28F*breath*(1-speed)-.5F*speed+.7F*roll;
        body.zRot+=.14F*speed*Mth.sin(gait*Mth.TWO_PI)+.03F*breath*(1-speed);
        body.xRot+=.10F*speed-.08F*work+.022F*Mth.cos(t*.06F+own*1.7F);
        body.yRot+=.06F*Mth.sin(t*.043F+own*2.1F)*(1-speed)*(1-curl);
        // THE CURL, and it is a real articulation. The hips roll the back half forward and the chest tucks the front
        // half down and under, so the two halves close on each other; nothing is scaled and nothing is hidden.
        // THE SIGNS ARE THE WHOLE TRICK, and they are easy to get backwards. The tail lies along the body's +z and
        // rotation about x sends (0,0,1) to (0,-sin,cos): +y is DOWN in model space, so a POSITIVE xRot lifts the
        // tail over the back and a negative one drives it into the ground. The first build had it negative, and
        // winding it tighter made it worse rather than better -- the studio measured the last plate six and a half
        // units under the floor of the collision box at both .30 and .75 a link, which is what a coil going the wrong
        // way looks like in a number. The head hangs off -z, so its signs are the other way round.
        //
        // TUCK LEADS AND ROLL FOLLOWS, and that is not a refinement -- it is what makes the motion possible at all.
        // Driven off the same curve, the end pose was a good ball and the way IN was not: the head swung down through
        // the ground and the tail swung up over the animal's own head before either came back, which the studio caught
        // as five units under the box floor and seven over its ceiling on the MIDDLE frames while the last frame
        // measured clean. So the neck, the head and the tail's own coil read an eased-OUT curve and fold first, and
        // the chest and the hips read an eased-IN one and close round them after. Which is what a real one does: it
        // tucks its head, and then it rolls.
        hips.xRot+=1.05F*roll;
        chest.xRot+=1.55F*roll;
        chest.y+=.9F*roll;

        // THE HEAD AND SNOUT. At rest it casts about at ground level, which is how the animal finds anything; at work
        // it is driven forward and down into the mound; curled it is tucked hard under the chest.
        // THE HEAD COMES UP AND BACK, not down and under, and that is geometry rather than taste. The neck, head
        // and snout are a chain nine units long hung off a pivot five units above the ground, so a fold that takes it
        // DOWNWARD puts the snout through the floor at every intermediate angle however the timing is arranged --
        // measured at 3.4 to 5.4 units under it across four attempts at the easing. Folded upward the same chain
        // sweeps over the shoulders, and the tail coming over the top closes on it there. Which is also what the
        // animal does: in a pangolin's ball the head is in the middle with the tail wrapped over it.
        float fold=MobAnimations.ease(Math.clamp((tuck-.12F)/.88F,0,1));
        neck.xRot+=.22F*Mth.sin(t*.05F+own)*(1-work)*(1-curl)+.30F*work-1.55F*fold;
        neck.yRot+=.30F*Mth.sin(t*.037F+own*1.3F)*(1-work)*(1-curl);
        head.xRot+=.18F*Mth.cos(t*.06F+own*2.3F)*(1-curl)+.16F*work-.95F*tuck-.14F*alarm;
        head.yRot+=.12F*Mth.sin(t*.028F+own)*(1-curl);
        // The snout works constantly and never regularly: a long beat under a short one, so it reads as sniffing.
        snout.xRot+=.11F*Mth.sin(t*.42F)+.05F*Mth.sin(t*1.13F+own)+.10F*work-.85F*tuck;
        snout.yRot+=.07F*Mth.sin(t*.31F+1.1F);
        // The brow plane follows the head's OWN motion a beat late, which is what makes a head read as carried.
        brow.xRot+=.05F*MobAnimations.breathe(MobAnimations.lag(t,3F),.075F,own);
        for(int e=0;e<2;e++) {
            ears[e].yRot+=(e==0?-1:1)*(.18F*Mth.sin(t*(.09F+.03F*e)+own+e*2.1F)+.30F*alarm);
            ears[e].xRot+=.14F*Mth.cos(t*.07F+e*1.4F)-.40F*curl;
        }

        // THE TAIL. It hangs and trails at rest, each link reading the wave a beat behind the link in front of it --
        // the lag is the whole difference between a tail that is carried and a tail that is welded on. CURLED, it
        // comes over the top and down the far side, each link turning further than the last.
        for(int i=0;i<TAIL;i++) {
            float lag=MobAnimations.lag(t,2.2F*i);
            float along=i/(float)(TAIL-1);
            // THE CURL TRAVELS FROM THE TIP INWARD. Every link driven off one curve swings the whole fifteen units
            // of tail out as a rigid bar before any of it coils, and a bar that long cannot stay inside the animal
            // while it does. Given its own start, the tip is already coiled before the root has begun, so what swings
            // in at the end is a coil and not a bar -- which is both the smaller motion and the one a real tail makes.
            float own2=MobAnimations.ease(Math.clamp((tuck-(1-along)*.42F)/.58F,0,1));
            tail[i].xRot+=CURL_TURN*own2*(1+along*.5F)
                    +.05F*MobAnimations.breathe(lag,.075F,own)*(1-curl);
            tail[i].yRot+=(.16F*Mth.sin(lag*.055F+own+i*.5F)*(1-speed)
                    +.20F*speed*Mth.sin(gait*Mth.TWO_PI-i*.55F))*(1-curl);
            tail[i].zRot+=.05F*Mth.cos(lag*.04F+i*.9F)*(1-curl);
            // The plates stand OUT as it curls, which is what a real one does and is what makes the ball read as
            // armour rather than as a pose.
            tailScales[i].xRot+=.34F*own2+.06F*Mth.sin(lag*.09F+i);
        }

        // THE SCALES over the back: they lift a little with every breath and stand well out in the ball, each row on
        // its own beat so the back ripples rather than flexing as one plate.
        for(int s=0;s<2;s++) for(int i=0;i<ROWS;i++) {
            float beat=t*.08F+own+i*.42F+s*1.7F;
            scales[s][i].xRot+=-.05F*Mth.sin(beat)*(1-curl)-.34F*curl-.10F*alarm;
            scales[s][i].zRot+=(s==0?1:-1)*(.05F*Mth.cos(beat*.8F)+.16F*curl);
        }

        // THE LEGS. A walking gait with the feet PLANTED: each leg turns at a constant rate while its foot is down and
        // swings back quickly when it is up, and the foot counter-rotates by exactly what the leg turned. The front
        // pair lift further, because a pangolin walks on its knuckles to keep the claws clear of the ground. At work
        // the front pair are up at the mound and the back pair are braced; curled, all four are drawn in.
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            float phase=gait+(i==0?0:.5F)+s*.25F;
            float pull=MobAnimations.stance(phase),off=MobAnimations.lift(phase);
            float swing=SWEEP*(pull-.5F)*speed;
            float lift=CLEAR*off*speed*(i==0?1.35F:1);
            var leg=legs[s][i];var foot=feet[s][i];var claw=claws[s][i];
            float digging=i==0?work:0;
            leg.xRot+=-swing-lift-1.15F*digging*(.5F+.5F*Mth.sin(t*.55F+s*2.3F))+1.25F*curl;
            leg.zRot+=side*(.10F*off*speed+.55F*curl+.05F*Mth.sin(t*.06F+ModelShapes.jitter(i,s)*3)*(1-speed));
            foot.xRot+=swing*.75F+.42F*lift+.55F*digging-.85F*curl;
            claw.xRot+=-.30F*digging*(.5F+.5F*Mth.cos(t*.55F+s*2.3F+1.1F))+.55F*curl
                    +.05F*Mth.sin(t*.11F+i*1.9F+ModelShapes.jitter(i,s+4)*3);
        }
        float quiet=1-Math.max(Math.max(alarm,curl),Math.max(speed,work));
        if(state.sleep>0&&quiet>0) lieDown(MobAnimations.ease(state.sleep*quiet),t,own);
    }

    /** The forelegs fold forward, the heels back and the chin comes down between the
     *  wrists. A relaxed tail trails into the chamber instead of closing over the head. */
    private void lieDown(float amount,float t,float own) {
        float breath=MobAnimations.breathe(t,.058F,own);
        body.y=Mth.lerp(amount,body.y,19.94F+.11F*breath);
        body.xRot*=1-amount;
        body.yRot*=1-amount;
        body.zRot*=1-amount;
        neck.xRot=Mth.lerp(amount,neck.xRot,.40F);
        neck.yRot=Mth.lerp(amount,neck.yRot,.16F*Mth.cos(own));
        head.xRot=Mth.lerp(amount,head.xRot,-.08F-.017F*breath);
        head.yRot*=1-amount;
        snout.xRot=Mth.lerp(amount,snout.xRot,-.16F)-.05F*amount*(1-amount);
        snout.yRot*=1-amount;
        for(var ear:ears) ear.xRot=Mth.lerp(amount,ear.xRot,-.34F);
        for(int i=0;i<TAIL;i++) {
            tail[i].xRot=Mth.lerp(amount,tail[i].xRot,i==0?-.20F:.035F);
            tail[i].yRot=Mth.lerp(amount,tail[i].yRot,.045F*Mth.sin(own));
            tail[i].zRot*=1-amount;
        }
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            var leg=legs[s][i];var foot=feet[s][i];
            leg.xRot=Mth.lerp(amount,leg.xRot,i==0?-.92F:.92F);
            leg.yRot*=1-amount;
            leg.zRot*=1-amount;
            // Keep soles at y=24 while a 2.4 unit shin folds and the back rises and falls.
            leg.y=Mth.lerp(amount,leg.y,23-body.y-2.4F*Mth.cos(leg.xRot))-1.65F*amount*(1-amount);
            foot.xRot=Mth.lerp(amount,foot.xRot,-leg.xRot);
            claws[s][i].xRot=Mth.lerp(amount,claws[s][i].xRot,-2.48F);
        }
    }
}
