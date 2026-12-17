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
import org.realisticworldgen.fabric.DungBeetle;

public final class DungBeetleModel extends EntityModel<DungBeetleRenderState> {
    /** Legs a side. */
    public static final int LEGS=3;
    /** The distance the game reports walked in one full cycle of the gait. */
    public static final float STRIDE=Mth.TWO_PI;
    /** How far a leg swings through a stance and lifts through a swing. */
    static final float SWEEP=.62F,CLEAR=.55F;
    /** A leg's rest droop, the bank that keeps a flat leg from vanishing edge on, and the jitter's share. */
    static final float DROOP=.22F,BANK=.52F,SPREAD=.24F;
    /** How far the body pitches nose-down at full roll: the animal really does stand on its head. */
    static final float NOSE_DOWN=.55F;
    /** FR-B1 (user 2026-10-27: "make it smaller too"). The body is drawn at BODY_SCALE of the geometry below, so it is
     *  {@link DungBeetle#BODY_BLOCKS} blocks long; the ball is drawn at BALL_SCALE of its geometry (9 units across), so it
     *  is {@link DungBeetle#BALL_BLOCKS} blocks across and still bigger than the beetle. Both scales are measured by
     *  {@code DungBeetleAlwaysRollsTests}. */
    static final float BODY_SCALE=.30F,BALL_SCALE=DungBeetle.BALL_BLOCKS*16F/9F;
    /** Model units from the body pivot down to the soles of the feet, and from the pivot back to the end of the abdomen
     *  (both in the geometry's own units, before BODY_SCALE): what puts the beetle ON the floor and the ball against its
     *  hind legs. */
    static final float FOOT=2.8F,REAR=6.5F,BALL_HALF=4.5F;

    private final ModelPart body,pronotum,head,shovel,horn;
    private final ModelPart[] elytra=new ModelPart[2];
    private final ModelPart[] antennae=new ModelPart[2];
    private final ModelPart[][] legs=new ModelPart[2][LEGS],feet=new ModelPart[2][LEGS];
    private final ModelPart ball;

    public DungBeetleModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        pronotum=body.getChild("pronotum");
        head=pronotum.getChild("head");
        shovel=head.getChild("shovel");
        horn=head.getChild("horn");
        elytra[0]=body.getChild("elytron_right");
        elytra[1]=body.getChild("elytron_left");
        antennae[0]=head.getChild("antenna_right");
        antennae[1]=head.getChild("antenna_left");
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            legs[s][i]=body.getChild((s==0?"leg_right":"leg_left")+i);
            feet[s][i]=legs[s][i].getChild("foot");
        }
        ball=root.getChild("ball");
    }

    /** THE UV SHEET, laid out by hand and checked by the studio.
     *
     *  A box of size (w,h,d) at {@code texOffs(u,v)} occupies {@code 2(d+w)} texels across and {@code d+h} down. The
     *  layout is written out here as rows so the next person to move a part can see what it will land on:
     *  <pre>
     *  v  0-10   the three abdomen sections, the pronotum, the head and the shovel
     *  v 12-22   the two wing cases, the horn and the two antennae (each a crossed pair)
     *  v 24-30   the six legs, and the six feet beside them
     *  v 32-45   the ball, in three sections
     *  </pre>
     *  ONE TEXEL TO ONE MODEL UNIT throughout (R334): this beetle is drawn well over life size, but a texel on it is
     *  still the same size as a texel on the grass it is walking over. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE ABDOMEN under the wing cases: three sections that swell and taper, pushed a little off centre. It is
        // mostly hidden, which is correct -- what a player sees is the elytra over it -- but it is there so the seam
        // between the wing cases is a real gap with a body behind it and not a painted line.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-2,
                new ModelShapes.Section(0,0,1,6,3,0,0),
                new ModelShapes.Section(20,0,4,7,3,.2F,-.15F),
                new ModelShapes.Section(42,0,6,5,2,-.15F,.1F)),PartPose.offset(0,21.2F,0));
        // THE PRONOTUM: the domed plate over the shoulders, wider than it is long, which is the beetle's own
        // proportion and is half of what the silhouette is read by.
        var pronotum=body.addOrReplaceChild("pronotum",CubeListBuilder.create()
                .texOffs(58,0).addBox(-4,-2,-3,8,3,4),PartPose.offsetAndRotation(0,-.5F,-1.6F,-.10F,0,-.03F));
        // THE HEAD, and the shovel that makes it a DUNG beetle: a flat plane standing proud of the face, which is the
        // blade it digs with. And the horn.
        var head=pronotum.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(84,0).addBox(-2.5F,-1,-2.5F,5,2,3),PartPose.offsetAndRotation(0,-.2F,-2.8F,.14F,.04F,0));
        head.addOrReplaceChild("shovel",ModelShapes.plane(102,0,ModelShapes.Axis.Y,-3,0,-4.5F,6,4.5F),
                PartPose.offsetAndRotation(0,.6F,-2,-.30F,0,.05F));
        head.addOrReplaceChild("horn",ModelShapes.crossed(48,12,58,12,3.2F,1.8F,1.6F),
                PartPose.offsetAndRotation(.15F,-.9F,-1.8F,-1.05F,.06F,0));
        head.addOrReplaceChild("antenna_right",ModelShapes.crossed(72,12,78,12,2.2F,1.2F,1.2F),
                PartPose.offsetAndRotation(1.9F,-.4F,-1.6F,-.20F,-.72F,-.24F));
        head.addOrReplaceChild("antenna_left",ModelShapes.crossed(86,12,92,12,2.0F,1.2F,1.2F),
                PartPose.offsetAndRotation(-2.0F,-.5F,-1.5F,-.28F,.66F,.30F));
        // THE ELYTRA: two separate plates meeting at a seam down the middle, each domed and each its own size. They
        // meet at the seam.
        body.addOrReplaceChild("elytron_right",CubeListBuilder.create()
                .texOffs(0,12).addBox(0,-2.2F,-1.6F,4,3,7),PartPose.offsetAndRotation(.15F,-.4F,.4F,-.05F,0,-.07F));
        body.addOrReplaceChild("elytron_left",CubeListBuilder.create()
                .texOffs(24,12).addBox(-4,-2.1F,-1.6F,4,3,7),PartPose.offsetAndRotation(-.15F,-.45F,.5F,-.03F,0,.09F));
        // THE LEGS: crossed planes, three a side, fanned from well forward to well back and OFF CENTRE, so the six
        // feet land at six different places rather than at three pairs of them. The foot's own length is what puts
        // the beetle ON the floor of its collision box rather than through it.
        var built=ModelShapes.pairedLimbs(body,"leg",LEGS,3.2F,.9F,-2.2F,4.4F,-.86F,1.06F,DROOP,BANK,SPREAD,
                (side,index)->ModelShapes.plane(((side>0?0:LEGS)+index)*14,24,ModelShapes.Axis.Y,
                        side>0?0:-4,-.5F,-1.2F,4,2.4F));
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            int slot=s*LEGS+i;
            built[s][i].addOrReplaceChild("foot",
                    ModelShapes.plane(84+slot*7,24,ModelShapes.Axis.X,0,-.4F,-1.4F,2.2F,2.8F),
                    PartPose.offsetAndRotation(s==0?4:-4,0,0,0,0,
                            (s==0?1:-1)*ModelShapes.vary(1.22F,SPREAD,i,s+6)));
        }
        // THE BALL. Bigger than the beetle, as R321 asks, and built as three boxes that narrow at both ends rather
        // than as one cube: a cube would read as a crate being pushed. It is hung off the ROOT and not off the body,
        // because it is not part of the animal -- it rolls on its own axis while the beetle turns on its.
        root.addOrReplaceChild("ball",ModelShapes.run(ModelShapes.Axis.Y,-4,
                new ModelShapes.Section(0,32,-2,7,7),
                new ModelShapes.Section(30,32,2,9,9),
                new ModelShapes.Section(68,32,4,7,7)),PartPose.offset(0,19.5F,-6));
        return LayerDefinition.create(mesh,128,64);
    }

    @Override public void setupAnim(DungBeetleRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float rolling=state.rolling;
        float gait=state.walkAnimationPos/STRIDE;

        // Every beetle is its own size. The body and the ball are scaled separately (FR-B1), each about its own pivot,
        // and the pivots are put where the soles and the ball's underside meet the floor (y = 24).
        float r=BODY_SCALE*state.size,m=BALL_SCALE*state.size;
        body.xScale=body.yScale=body.zScale=r;
        ball.xScale=ball.yScale=ball.zScale=m;

        // THE BALL, drawn in EVERY state (FR-B1: the beetle always has it). Resting, it lies beside the beetle; rolling,
        // it is ahead of it (the model's front, the direction of travel) with the beetle's hind end against it. It
        // turns by the DISTANCE TRAVELLED.
        float radius=BALL_HALF*m;
        float rollZ=2.4F*state.size;                               // the beetle sits behind the ball, centred with it
        float ballZ=rollZ-(REAR*r+radius-.6F*state.size);
        ball.visible=true;
        ball.xRot=state.spin;
        ball.zRot=.18F*Mth.sin(state.spin*.5F);
        ball.y=24-radius;
        ball.x=Mth.lerp(rolling,2.2F*state.size+radius+.3F,0F);
        ball.z=Mth.lerp(rolling,-1F*state.size,ballZ);

        // THE BODY. It breathes at rest. ROLLING it stands on its head, nose down and abdomen up, TURNED ROUND (a beetle
        // pushes a ball backwards with its hind pair), which is the pose a dung beetle is recognised by.
        float breath=MobAnimations.breathe(t,.11F,own);
        body.y=24-FOOT*r+r*(.18F*breath*(1-speed)-2.3F*rolling);
        body.z=Mth.lerp(rolling,0F,rollZ);
        body.xRot+=NOSE_DOWN*rolling+.035F*breath*(1-speed);
        body.yRot+=Mth.PI*rolling+.05F*Mth.sin(t*.05F+own*2.3F)*(1-speed)*(1-rolling);
        body.zRot+=.08F*speed*Mth.sin(gait*Mth.TWO_PI)+.03F*breath*(1-speed);

        // THE HEAD AND THE SHOVEL. The head casts about slowly.
        pronotum.xRot+=.06F*MobAnimations.breathe(MobAnimations.lag(t,2.5F),.11F,own);
        head.xRot+=.10F*Mth.cos(t*.07F+own*1.7F);
        head.yRot+=.14F*Mth.sin(t*.04F+own)*(1-rolling);
        shovel.xRot+=.05F*Mth.sin(t*.06F+own);
        horn.xRot+=.06F*Mth.sin(t*.05F+own*1.3F)-.1F*rolling;
        for(int a=0;a<2;a++) {
            antennae[a].yRot+=(a==0?-1:1)*.34F*Mth.sin(t*(.13F+.04F*a)+own+a*2.2F);
            antennae[a].xRot+=-.16F*Mth.cos(t*.09F+own+a)-.40F*rolling;
        }
        // THE ELYTRA are shut; each on its own faint beat, so they never move as one plate.
        for(int e=0;e<2;e++) {
            float side=e==0?1:-1;
            elytra[e].zRot+=side*.04F*Mth.sin(t*(.08F+.02F*e)+own+e*1.6F);
            elytra[e].xRot+=.03F*MobAnimations.breathe(MobAnimations.lag(t,4F+e),.11F,own);
        }

        // THE LEGS. The walking gait keeps the feet planted: each leg turns at a constant rate while its foot is down
        // and swings back quickly when it is up, and the foot counter-rotates by what the leg turned. ROLLING, the
        // front two pairs are on the GROUND and the hind pair is up on the BALL pushing -- which is the thing that
        // makes the pose read as pushing rather than as standing beside something.
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            // A tripod gait: the front and back of one side move with the middle of the other.
            float phase=gait+(i==1?.5F:0)+s*.5F;
            float pull=MobAnimations.stance(phase),off=MobAnimations.lift(phase);
            float swing=SWEEP*(pull-.5F)*speed;
            var leg=legs[s][i];var foot=feet[s][i];
            boolean hind=i==LEGS-1;
            float push=rolling*(hind?1:0);
            float plant=rolling*(hind?0:1);
            leg.yRot+=side*(swing+.10F*off*speed+.06F*Mth.sin(t*.07F+ModelShapes.jitter(i,s)*3)*(1-speed))
                    +side*(-.55F*push+.30F*plant);
            leg.zRot+=side*(-CLEAR*off*speed-1.15F*push+.42F*plant
                    +.05F*Mth.sin(t*.10F+i*1.7F+own)*(1-speed));
            // On the ball, the hind legs work in alternation at the ball's own rate, which is what actually turns it.
            leg.xRot+=push*.45F*Mth.sin(state.spin*.5F+s*Mth.PI);
            foot.zRot+=side*(-swing*.8F-.30F*off*speed+.85F*push-.28F*plant
                    +.045F*Mth.sin(t*.12F+i*2.3F+ModelShapes.jitter(i,s+4)*3));
            foot.yRot+=side*(.10F*swing+.25F*push);
        }
    }
}
