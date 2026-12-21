package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R293, R334. The giant isopod: a woodlouse the size of a cat, walking on the floor of the deep sea.
 *
 *  <h2>The back is a CHAIN, and that is the whole model</h2>
 *  Seven plates, each its own PART hanging off the one in front of it, tapering and arching from a narrow first plate
 *  to the widest at the fourth and down again to the last. They are a chain and not a stack because of what the animal
 *  does when it is hit: a woodlouse ROLLS UP, which is the chain closing on itself -- every plate turning by the same
 *  angle until the head meets the tail -- and the pangolin already taught this mod that a curl drawn as a squash of one
 *  box reads as a dead animal being stepped on. Seven links at six tenths of a radian is three hundred and ten degrees,
 *  which is a closed ball with the legs inside it.
 *
 *  <h2>The silhouette is not the oval</h2>
 *  From above a giant isopod is an oval, and an oval is a blob at thirty-two pixels. What saves it is what sticks OUT:
 *  two antennae half the length of the body, held forward and apart and never at the same angle, and the fan of
 *  uropods spread behind the tail plate. Those three are why the silhouette reads, and they are why they are long.
 *  From the SIDE the animal is a low arch with the legs under it and nothing above -- there is no head above the line
 *  of the back, which is what tells it from a crab in one glance.
 *
 *  <h2>Fourteen legs that plant</h2>
 *  Seven pairs, one hung off each plate so they curl with the back rather than staying in a line while it rolls. Each
 *  is two flat blades: an upper length lying nearly level so the fourteen radiate when a player looks down, and a foot
 *  hinged sharply off its end so they still read from the side.
 *
 *  The gait is a METACHRONAL WAVE -- a ripple of footfalls running front to back down each side, the two sides in
 *  antiphase -- at a duty of {@link #DUTY}, so ten of the fourteen feet are on the floor at any moment. It is solved
 *  and not swung. {@link Gait#path} says where the foot must be; the leg is then aimed at that point by a YAW about
 *  the vertical (which is what carries a sideways-lying limb fore and aft) and bent to reach it by
 *  {@link Gait#solve} in the vertical plane it then lies in. Both are exact, so a planted foot is still in the world
 *  while the body walks over it -- which is the fault R334 puts first and the one the studio's skate check measures.
 *
 *  The ground the gait covers is SHORT, four units to a cycle, because the limb is short: a leg asked to reach further
 *  than it is long is clamped by the solver and the last of every step is quietly eaten, which is the fault the crab
 *  shipped with and nobody could see. */
public final class GiantIsopodModel extends EntityModel<GiantIsopodRenderState> {
    /** Plates in the back, and therefore pairs of legs: an isopod has seven of each and they go together. */
    public static final int PLATES=7;
    /** THE GAIT, declared as the ground one cycle covers, in model units. Short, and slow, and both on purpose. */
    public static final float DUTY=.72F;
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,DUTY,3F);
    /** The walk-position divisor, for the studio. */
    public static final float STRIDE=3F/Gait.UNITS_PER_POS;
    /** How far apart in the cycle two neighbouring stations are: the wave runs the length of the animal in about one
     *  cycle, which is what a metachronal ripple is. */
    static final float WAVE=.13F;

    /** The leg: two blades, how far out the foot stands from the hip, and how high it lifts through a swing. */
    static final float UPPER=3F,LOWER=2F,OUT=2.2F,CLEAR=1.0F;
    /** Where the belly line is, under the plate line, and where the hips sit relative to it. Both are constants down
     *  the whole animal, which is what a flat belly buys: one depth to the floor for all fourteen legs. */
    static final float BELLY=1.0F,HIP_Y=.4F;
    /** How high the plate line rides. Low, and lower than anything else in this mod that walks. */
    static final float BACK_Y=21.5F;
    /** How far each plate turns at a full curl: seven of these plus the head and the tail plate close the ring. */
    static final float CURL_LINK=.62F;
    /** How far apart the plates are laid, and the jitter's share in every leg's own angles. */
    static final float PLATE=1.3F,SPREAD=.26F;

    private final Gait.Foot foot=new Gait.Foot();
    private final ModelPart body,head,pleotelson;
    private final ModelPart[] plates=new ModelPart[PLATES];
    private final ModelPart[] antennae=new ModelPart[2],antennaeMid=new ModelPart[2],antennaeTip=new ModelPart[2];
    private final ModelPart[] uropods=new ModelPart[2];
    private final ModelPart[][] coxae=new ModelPart[2][PLATES],legs=new ModelPart[2][PLATES],feet=new ModelPart[2][PLATES];

    public GiantIsopodModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        for(int a=0;a<2;a++) {
            antennae[a]=head.getChild(a==0?"antenna_right0":"antenna_left0");
            antennaeMid[a]=antennae[a].getChild(a==0?"antenna_right1":"antenna_left1");
            antennaeTip[a]=antennaeMid[a].getChild(a==0?"antenna_right2":"antenna_left2");
        }
        var at=body;
        for(int i=0;i<PLATES;i++) {
            at=at.getChild("plate"+i);
            plates[i]=at;
            for(int s=0;s<2;s++) {
                coxae[s][i]=at.getChild((s==0?"coxa_right":"coxa_left")+i);
                legs[s][i]=coxae[s][i].getChild((s==0?"leg_right":"leg_left")+i);
                feet[s][i]=legs[s][i].getChild("foot");
            }
        }
        pleotelson=plates[PLATES-1].getChild("pleotelson");
        uropods[0]=pleotelson.getChild("uropod_right");
        uropods[1]=pleotelson.getChild("uropod_left");
    }

    /** The plates, as WHOLE TEXELS. Width narrow at the neck, widest at the fourth, narrowing again to the tail;
     *  height arched over the middle three. Both are tables and not curves, and that is not laziness: a box of
     *  fractional size gives every face of it a fractional texel origin, so a skin authored one character to one texel
     *  lands half a texel out along the whole back -- which no render shows and no check catches, because the geometry
     *  is perfectly sound. On the grid, the art and the model agree. */
    static final int[] WIDTH={5,6,7,7,7,6,5},HEIGHT={2,3,3,3,3,3,2};
    /** How far out the hips sit: the plate's own half-width, which is where the legs come out from under it. */
    static float halfWidth(int i) {return WIDTH[i]*.5F;}
    /** REJECTED: a back 1.5 to 2.25 units thick. From the side that is a SLIVER -- the silhouette showed a line with a
     *  tail on it and nothing a player could call an animal -- and it is also wrong: a giant isopod is a domed thing,
     *  about as thick as it is half-wide. */
    static float height(int i) {return HEIGHT[i];}
    /** Where the foot of station {@code i} stands fore and aft of its own hip. The front legs reach FORWARD and the
     *  back ones reach BACK, which is what an isopod's do and is where the radiating fan comes from -- it is not a
     *  yaw keyed into the rest pose, it is a consequence of where the feet are. */
    static float station(int i) {
        return Mth.lerp(i/(float)(PLATES-1),-1.2F,1.6F)+ModelShapes.jitter(i,17)*.25F;
    }
    static float outward(int i,int side) {return OUT+ModelShapes.jitter(i,side+19)*.25F;}

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create(),PartPose.offset(0,BACK_Y,0));
        // THE HEAD (cephalon): wide, low and rounded, tucked UNDER the line of the back rather than raised above it,
        // with two enormous antennae off its front corners. Nothing of an isopod stands above its own shell.
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-2F,-2.5F,5,3,3),
                PartPose.offsetAndRotation(0,.15F,-.4F,-.06F,0,0));
        // The antennae: three links each, and the two sides are DIFFERENT -- different lengths, different rest bends,
        // different sweeps -- because a pair of feelers held at the same angle reads as a machine.
        antenna(head,"antenna_right",1,18,0,28,0);
        antenna(head,"antenna_left",-1,36,0,46,0);
        // THE SEVEN PLATES, each a part hanging off the last, so the back can close into a ball. Each one overlaps the
        // one behind it by a quarter of its length, which is what makes a segmented back read as overlapping plates
        // and not as a row of separate boxes.
        var at=body;
        for(int i=0;i<PLATES;i++) {
            float w=halfWidth(i)*2,h=height(i);
            // THE BELLY IS FLAT AND THE BACK DOMES, which is one offset and is the difference between an animal and a
            // slab. A box centred on the chain line bulges DOWN by however much it bulges up, so the plates that make
            // the back highest also make the belly lowest and the profile comes out a flat sliver both ways. Hung from
            // a constant belly line instead, the back rises over the middle three plates and falls again, and the legs
            // all come off the same height -- which is what lets one HIP_Y serve all seven.
            var plate=at.addOrReplaceChild("plate"+i,CubeListBuilder.create().texOffs(0,6+i*5)
                            .addBox(-w/2,BELLY-h,0,w,h,2),
                    PartPose.offsetAndRotation(0,i==0?-.1F:0,i==0?-.4F:PLATE,
                            0,ModelShapes.jitter(i,23)*.035F,ModelShapes.jitter(i,29)*.03F));
            // The legs of this plate, hung from OUTSIDE it and BELOW it.
            //
            // THE COXA IS NOT DECORATION AND IT IS NOT FREE. A part composes its three rotations Z, then Y, then X, so
            // a yaw written on the SAME part as the solve is applied INSIDE it -- the limb no longer lies in the
            // vertical plane the solver put its foot in, and at the half-radian azimuths this animal actually uses the
            // foot lands somewhere else entirely. Split in two, the arithmetic is exact: the coxa carries the azimuth
            // alone, and in the frame it hands on, a rotation about z swings the limb in exactly the vertical plane
            // that contains the target. The bank stays on the LEG, where it rolls the blade about its own length and
            // moves the foot not at all.
            for(int s=0;s<2;s++) {
                int side=s==0?1:-1;
                var coxa=plate.addOrReplaceChild((s==0?"coxa_right":"coxa_left")+i,CubeListBuilder.create(),
                        PartPose.offset(side*(halfWidth(i)-.3F),HIP_Y,PLATE*.5F));
                var leg=coxa.addOrReplaceChild((s==0?"leg_right":"leg_left")+i,
                        ModelShapes.plane(38,12+i*3+s*21,ModelShapes.Axis.Y,side>0?0:-3,-.5F,-1,3,2),
                        PartPose.offsetAndRotation(0,0,0,side*ModelShapes.vary(.26F,SPREAD,i,s+4),0,0));
                leg.addOrReplaceChild("foot",
                        ModelShapes.plane(50,12+i*3+s*21,ModelShapes.Axis.Y,side>0?0:-2,-.5F,-1,2,2),
                        PartPose.offsetAndRotation(side*3,0,0,0,0,side*ModelShapes.vary(1.10F,SPREAD,i,s+8)));
            }
            at=plate;
        }
        // THE TAIL PLATE and the fan behind it: two blades spread out and back, which is the third thing that stops
        // the silhouette from being an oval.
        var tail=at.addOrReplaceChild("pleotelson",CubeListBuilder.create().texOffs(0,42)
                        .addBox(-2.2F,-1F,0,4,2,3),PartPose.offsetAndRotation(0,0,PLATE,.02F,.03F,0));
        tail.addOrReplaceChild("uropod_right",ModelShapes.plane(16,42,ModelShapes.Axis.Y,0,0,0,3,3),
                PartPose.offsetAndRotation(1.4F,.3F,2.6F,.12F,-.62F,.22F));
        tail.addOrReplaceChild("uropod_left",ModelShapes.plane(16,47,ModelShapes.Axis.Y,-3,0,0,3,3),
                PartPose.offsetAndRotation(-1.4F,.25F,2.6F,.09F,.70F,-.18F));
        return LayerDefinition.create(mesh,64,64);
    }
    private static void antenna(PartDefinition head,String name,int side,int u,int v,int tipU,int tipV) {
        // Long: half the animal, which is what a real one has and what gives the silhouette something to be read by.
        // The two sides differ in every term, by construction.
        // REJECTED: a rise of -.18, which is a feeler tipped UP -- the two of them then met over the animal's back
        // and the front silhouette read as a crest with a cross in it. A feeler that reads the floor is held level and
        // swept OUT, so the lean is half again what it was and the rise is nothing.
        float lean=ModelShapes.vary(.78F,.22F,side>0?0:1,side>0?2:5);
        float rise=ModelShapes.vary(.02F,2.5F,side>0?0:1,side>0?7:11);
        var one=head.addOrReplaceChild(name+"0",CubeListBuilder.create().texOffs(u,v)
                        .addBox(-.5F,-.5F,-2.5F,1,1,3),
                PartPose.offsetAndRotation(side*2.1F,-.4F,-2.3F,rise,-side*lean,0));
        var two=one.addOrReplaceChild(name+"1",CubeListBuilder.create().texOffs(u,v+5)
                        .addBox(-.5F,-.5F,-2.5F,1,1,3),
                PartPose.offsetAndRotation(0,0,-2.5F,rise*.4F,-side*lean*.35F,0));
        two.addOrReplaceChild(name+"2",ModelShapes.plane(tipU,tipV,ModelShapes.Axis.X,0,-.5F,-2.5F,1,3),
                PartPose.offsetAndRotation(0,0,-2.5F,rise*.3F,-side*lean*.25F,0));
    }

    @Override public void setupAnim(GiantIsopodRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float curl=state.curled,work=state.gather;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float pos=state.walkAnimationPos;
        // A curled animal does not walk, and a feeding one walks in place at nothing: the drive is what is left.
        float drive=Gait.settle(speed)*(1-curl);
        float flat=1-curl;

        // THE BODY. It breathes under the plates, it rises and falls with the footfalls -- read off the gait rather
        // than keyed -- and it rolls a little, because a metachronal wave hands the weight from side to side.
        float breath=MobAnimations.breathe(t,.07F,own);
        body.y+=.16F*breath*(1-speed)+Gait.sink(WALK,pos,4,UPPER+LOWER)*drive*.7F-1.6F*curl;
        body.zRot+=Gait.roll(WALK,pos,4)*drive*.07F+.03F*breath*(1-speed);
        // NO NOSE-UP PITCH AT A BODY. The first build tipped the whole animal back by a fifth of a radian while it
        // fed, which on a sixteen-unit body is the TAIL FAN going three units into the floor -- and a large render
        // frames the animal and leaves the box out, so nothing showed it. A feeding isopod puts its HEAD down; the
        // body barely moves.
        body.xRot+=.05F*Mth.cos(t*.045F+own*1.7F)+.06F*work+.30F*curl;
        body.yRot+=.04F*Mth.sin(t*.037F+own*2.1F)*(1-speed);

        // THE CURL. Every plate turns by the same angle, so the chain closes into a ring rather than folding at one
        // hinge; the plates also stand a little PROUD as they close, which is what makes the ball read as armour
        // rather than as a squashed body. At rest the same plates breathe, each a beat behind the one in front.
        for(int i=0;i<PLATES;i++) {
            // THE BREATH ALTERNATES DOWN THE CHAIN, and that is not a stylistic choice. Seven chained parts each
            // pitching by the same three hundredths of a radian in the same direction ADD UP: the check found the last
            // plate's foot a unit and a quarter into the floor, because the back had quietly bent into a banana. Plates
            // that breathe against their neighbours cancel along the chain, which is also what a segmented back does.
            float alternate=(i&1)==0?1:-1;
            plates[i].xRot+=CURL_LINK*curl
                    +flat*alternate*.014F*MobAnimations.breathe(MobAnimations.lag(t,1.4F*i),.07F,own)
                    +flat*drive*.015F*Mth.sin(pos/WALK.stride()*Mth.TWO_PI-i*.5F);
            // A hair of yaw and roll down the back as it walks, so the animal flexes between its plates instead of
            // travelling as one shell. Never both plates alike: the jitter is already in the rest pose, and this is
            // on top of it.
            plates[i].yRot+=flat*(drive*.022F*Mth.sin(pos/WALK.stride()*Mth.TWO_PI-i*.62F)
                    +.012F*Mth.sin(t*.041F+i*1.9F+own));
            plates[i].zRot+=flat*.014F*Mth.sin(t*.033F+i*2.3F+own*1.3F);
            plates[i].y+=curl*.06F*i;
        }
        // The head folds under at a curl, comes DOWN at a body, and casts about the rest of the time.
        head.xRot+=.55F*curl+.16F*work+flat*.05F*Mth.sin(t*.06F+own);
        head.yRot+=flat*(1-work)*.14F*Mth.sin(t*.029F+own*1.9F);
        head.y+=curl*.4F;
        // The tail plate closes the ring, and its fan shuts with it.
        pleotelson.xRot+=.75F*curl+flat*.05F*Mth.sin(t*.05F+own+2.2F);
        for(int u=0;u<2;u++) {
            float side=u==0?1:-1;
            uropods[u].yRot+=side*(-.55F*curl+flat*(.13F+.03F*u)*Mth.sin(t*(.044F+.011F*u)+own+u*2.4F));
            uropods[u].xRot+=-.25F*curl+flat*.08F*Mth.cos(t*(.037F+.009F*u)+own+u);
            uropods[u].xScale=uropods[u].zScale=1-.35F*curl;
        }

        // THE ANTENNAE. They sweep the floor in front of the animal, out of step with one another, faster while it is
        // hunting a smell and folded back along the flanks the moment it shuts. The second and third links follow the
        // first a beat late, which is the whole reason a feeler reads as a feeler.
        for(int a=0;a<2;a++) {
            float side=a==0?1:-1;
            // One local phase shift per bite keeps the sweep continuous at any age.
            float rate=.085F+.030F*a;
            float beat=t*rate+own+a*2.1F+.7F*Mth.sin(Mth.TWO_PI*work);
            float sweep=flat*(.34F+.12F*a)*Mth.sin(beat);
            antennae[a].yRot-=side*(sweep+1.05F*curl);
            // A NINE-UNIT FEELER OFF A HEAD TWO UNITS ABOVE THE FLOOR CANNOT PITCH DOWN BY MUCH. A fifth of a
            // radian here plus the head's own dip put the tip a unit and two thirds under the box; the sweep is
            // sideways, which is what a feeler reading the ground actually does.
            antennae[a].xRot+=flat*(.11F*Mth.cos(beat*.73F)-.15F-.23F*work)+.55F*curl-.92F*curl*flat;
            antennaeMid[a].yRot-=side*(flat*.42F*Mth.sin(MobAnimations.lag(beat,2.2F)*1F)+.75F*curl);
            antennaeMid[a].xRot+=flat*.13F*Mth.sin(beat*.61F+1.3F)+.30F*curl;
            antennaeTip[a].yRot-=side*(flat*.50F*Mth.sin(MobAnimations.lag(beat,4.4F)*1F)+.55F*curl);
            antennaeTip[a].xRot+=flat*.16F*Mth.cos(beat*.55F+2.4F);
            // Each link points down local -Z, so negative yaw opens the
            // +X feeler. Extend it first, then dip the tip over the lip.
            float probe=a==0?state.probeRight:state.probeLeft;
            if(probe>0&&curl==0&&work==0) {
                float dip=probe*probe*(.7F+.3F*Mth.sin(t*.33F+own+a*2.1F));
                antennae[a].yRot=Mth.lerp(probe,antennae[a].yRot,-side*.39F-head.yRot-body.yRot);
                antennaeMid[a].yRot=Mth.lerp(probe,antennaeMid[a].yRot,-side*.09F);
                antennaeTip[a].yRot=Mth.lerp(probe,antennaeTip[a].yRot,side*.12F);
                antennae[a].xRot=Mth.lerp(probe,antennae[a].xRot,-.115F);
                antennaeMid[a].xRot=Mth.lerp(probe,antennaeMid[a].xRot,.10F+.14F*dip);
                antennaeTip[a].xRot=Mth.lerp(probe,antennaeTip[a].xRot,.08F+.27F*dip);
            }
        }

        // THE LEGS. Fourteen, solved, in a metachronal wave.
        for(int s=0;s<2;s++) for(int i=0;i<PLATES;i++) {
            float side=s==0?1:-1;
            var leg=legs[s][i];var toe=feet[s][i];
            // Front to back down each side, the two sides half a cycle apart: ten feet down at any moment, and the
            // ripple is visible along the flank, which is the thing a player actually watches on a many-legged animal.
            float phase=pos/WALK.stride()+i*WAVE+s*.5F;
            float hipZ=(i+.5F)*PLATE-.4F;
            float stand=Gait.toGround(body.y,side*(halfWidth(i)-.3F),HIP_Y,hipZ,body.xRot,body.zRot,0);
            Gait.path(foot,phase,WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            // WHERE THE FOOT IS, in the hip's own frame: out to the side by this station's own reach, fore or aft of
            // the hip by this station's own offset plus however far the step has carried it, and down by the depth
            // the path asked for.
            float out=outward(i,s),depth=foot.down;
            float back=station(i)+foot.back;
            float ground=Mth.sqrt(out*out+back*back);
            // A YAW ABOUT THE VERTICAL is what carries a sideways-lying limb fore and aft, and it is exact: turn the
            // whole leg to the azimuth of the foot and the limb then lies in the vertical plane that contains it. The
            // rest fan falls out of this for nothing -- at mid-stance the azimuth IS the station's own offset, so the
            // fourteen legs radiate without a single keyed angle.
            float yaw=(float)Math.atan2(back,out);
            // The two-link solve, with its axes turned a quarter turn as the crab's are: what the solver calls "down"
            // is this animal's OUTWARD and what it calls "back" is its downward.
            foot.back=depth;foot.down=ground;
            Gait.solve(foot,UPPER,LOWER,true);
            coxae[s][i].yRot=side*yaw+side*(-.55F*curl);
            leg.zRot=side*(foot.upper+flat*.035F*Mth.sin(t*.09F+i*1.7F+own)*(1-speed))
                    +side*(-1.15F*curl);
            // The bank is ADDED, never assigned: it is the rest pose's own roll of the blade about its length, which
            // is what lets one plane read from above and from the front, and a leg that overwrites it lies flat and
            // vanishes edge on from one of the two.
            leg.xRot+=side*(.35F*curl)+flat*.03F*Mth.sin(t*.07F+i*2.1F+own);
            toe.zRot=side*(foot.lower+.04F*Mth.sin(t*.11F+i*2.3F+ModelShapes.jitter(i,s+13)*3))
                    +side*(-1.05F*curl);
            toe.yRot+=side*(.35F*foot.clearance/Math.max(.01F,CLEAR)+.50F*curl);
        }
    }
}
