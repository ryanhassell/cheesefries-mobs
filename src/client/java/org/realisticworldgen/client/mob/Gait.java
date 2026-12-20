package org.realisticworldgen.client.mob;

import net.minecraft.util.Mth;

public final class Gait {
    private Gait() {}

    /** Model units of ground per unit of {@code walkAnimationPos}: four per block, sixteen units to a block. See the
     *  class comment -- this is the number the whole library exists to stop people guessing. */
    public static final float UNITS_PER_POS=4;
    /** The game's own counter saturates once an animal covers this much ground in a tick, in blocks; past it the cycle
     *  rate stops following the speed and anything will skate. Nothing here is anywhere near it. */
    public static final float SATURATES_AT=.25F;
    /** THE GROUND, in model y. A model's y runs DOWNWARD from an origin the entity renderer puts a block and a half
     *  over the animal's feet, so the floor an animal stands on is y = 24 and a foot is planted when its sole is there.
     *  Every {@code stand} in this library is measured to it, which is what lets a body breathe, sink and pitch while
     *  its feet stay exactly on the floor rather than floating over it or sinking into it. */
    public static final float GROUND=24;
    /** A baby's walk position is multiplied by three by {@code WalkAnimationState.positionScale}, so a calf drawn at
     *  scale {@code s} covers {@code 3 s} times the ground per cycle that its stride is drawn for. Feed the result to
     *  {@link Cycle#scaled} and a calf plants its feet too. */
    public static float babyGround(float renderScale) {return 1/(3*renderScale);}

    // ---------------------------------------------------------------- footfall patterns

    /** WHEN each foot comes down, as a phase of the cycle, for the four legs in the order this mod counts them:
     *  fore-first-side, fore-second-side, hind-first-side, hind-second-side. A pattern IS the gait -- it is the whole
     *  of what makes a trot a trot and a plod a plod -- so a walk and a run are two patterns and never one cycle played
     *  at two rates, which R334 names in as many words.
     *
     *  A two-legged animal has no pattern to choose: its feet are half a cycle apart and {@link Cycle#phase} says so
     *  directly, so a heron picks its duty and nothing else. */
    public enum Pattern {
        /** FOUR BEATS, lateral sequence: hind foot, then the fore foot of the same side, then the other hind, then the
         *  other fore. The gait of everything heavy and unhurried, and the one a musk ox plods in. Three feet are on
         *  the ground at any moment, which is why nothing that walks this way ever looks like it might fall over. */
        WALK(.75F,.25F,.5F,0F),
        /** TWO BEATS, diagonal pairs: a reindeer's own gait, and the one it covers a route at. The body is carried on
         *  one diagonal and then the other, which is why it rises and falls twice a stride and hardly rolls at all. */
        TROT(0F,.5F,.5F,0F),
        /** TWO BEATS, LATERAL pairs: the two legs of one side together. Fast, and it rolls like a ship. */
        PACE(0F,.5F,0F,.5F),
        /** A pace with the pairs broken a little apart, which is what a bear actually does: the two legs of a side
         *  swing NEARLY together. Exactly together is a pantomime horse; this is the rolling amble. */
        AMBLE(0F,.5F,.12F,.62F),
        /** Both fore feet, then both hind: the otter's own, and what a small long-backed animal does instead of running.
         *  The spine is half the stride. */
        BOUND(0F,.05F,.45F,.5F),
        /** FOUR BEATS again but gathered into two couplets with flight between them: the transverse gallop, which is
         *  the only way anything covers more ground in a stride than its legs are long. Lead on the second side. */
        GALLOP(.55F,.68F,0F,.13F),
        /** A BEAR'S OWN WALK: a four-beat LATERAL SEQUENCE in lateral couplets. Each hind foot lands, and the fore foot of
         *  the SAME side lands a fifth of a cycle later (the existing {@link #AMBLE} lands each hind before the OPPOSITE
         *  fore, a diagonal-sequence near-pace). Added for the brown bear remodel; no other animal uses it. */
        BEAR_WALK(.20F,.70F,0F,.50F),
        /** THE ROTARY GALLOP, the gait of the cats, the deer and the antelopes: four beats in a rotation (hind foot, the other
         *  hind foot, the fore foot on the side of the SECOND hind, then the other fore), so the feet land in a ring and the
         *  two hind feet strike close together, then the two fore feet. The existing {@link #GALLOP} is the transverse gallop
         *  (the fore feet follow the hind on the SAME diagonal). Added for BIG FAUNA (the snow leopard, the saiga); only a
         *  GALLOP-duty cycle should use it. */
        ROTARY(.64F,.52F,0F,.12F);

        private final float[] feet;
        Pattern(float a,float b,float c,float d) {feet=new float[]{a,b,c,d};}
        /** The phase at which leg {@code index} puts its foot down. Index is {@code pair*2+side}: 0 fore-first-side,
         *  1 fore-second-side, 2 hind-first-side, 3 hind-second-side. */
        public float foot(int index) {return feet[index&3];}
    }
    /** How much of the cycle a foot is down for, by gait: over a half means feet overlap and the animal is never
     *  airborne; under a half means it flies between beats. */
    public static final float WALK_DUTY=.65F,PLOD_DUTY=.70F,TROT_DUTY=.48F,AMBLE_DUTY=.60F,
            STALK_DUTY=.72F,BOUND_DUTY=.42F,GALLOP_DUTY=.33F;
    /** A SHORT-LEGGED BIPED'S duty -- a gannet's shuffle, a pelican's waddle, a penguin's. It is high, and that is the
     *  whole character of a waddle: with both feet down for half of every cycle the bird is never off the ground, and
     *  it cannot be, because it has nothing to land on. What LOOKS like the walk in all three of them is not the legs
     *  at all -- it is the ROLL that a duty this high forces, since a body that is handed from one foot to the other
     *  without ever being carried by both alone has to lean over each one in turn to get there. */
    public static final float WADDLE_DUTY=.76F;

    /** ONE GAIT: its footfall pattern, how much of a cycle a foot is down for, and how far the animal travels in one
     *  full cycle, in MODEL UNITS. That last is the important one and is the reason this is a record rather than three
     *  loose floats -- see the class comment. A gait is a length, a rhythm and a duty together, and changing one
     *  without the others is what produces a walk played fast. */
    public record Cycle(Pattern pattern,float duty,float ground) {
        /** The divisor that turns the game's {@code walkAnimationPos} into cycles of THIS gait. A model's {@code STRIDE}
         *  constant is this and nothing else. */
        public float stride() {return ground/UNITS_PER_POS;}
        /** How far a foot travels backwards under its hip while it is down: the ground the animal covers in that time,
         *  which is the whole cycle's ground times the share of it the foot is down for. */
        public float reach() {return ground*duty;}
        /** The same gait over more or less ground -- a calf, or a blend between two gaits. */
        public Cycle scaled(float by) {return new Cycle(pattern,duty,ground*by);}
        /** Somewhere between two gaits, for an animal changing up: the pattern switches at the half way mark and the
         *  duty and the stride cross over smoothly, so a reindeer breaking from a trot into a gallop lengthens its
         *  stride as it goes rather than jumping to a new one. */
        public static Cycle between(float t,Cycle slow,Cycle fast) {
            float p=Math.clamp(t,0,1);
            return new Cycle(p<.5F?slow.pattern():fast.pattern(),
                    Mth.lerp(p,slow.duty(),fast.duty()),Mth.lerp(p,slow.ground(),fast.ground()));
        }
        /** Where leg {@code index} is in its own step at this walk position, 0 to 1 from the moment its foot lands. */
        public float phase(float pos,int index,int legs) {
            return pos/stride()+(legs==2?index*.5F:pattern.foot(index));
        }
    }

    /** A walk position a fraction of a CYCLE earlier, for a part that answers the GAIT a beat late -- a hump riding on
     *  the shoulders, a head swinging over whichever one is taking the weight, a skirt of hair. {@link MobAnimations#lag}
     *  is the same idea for anything driven by the clock; this is its form for anything driven by the ground, and it
     *  matters that they are different, because a gait's beat changes rate with the animal and a breath does not. */
    public static float lagPos(float pos,Cycle cycle,float turns) {return pos-turns*cycle.stride();}

    // ---------------------------------------------------------------- one leg

    /** One leg's answer, reused between frames so a walking animal allocates nothing. Everything is in the HIP's own
     *  frame: {@code back} is model +z (behind the animal, since a model faces -z) and {@code down} is model +y, which
     *  runs downward. Angles are radians about x, in the sense the game turns a part: positive swings a foot back. */
    public static final class Foot {
        /** Where the foot is, behind the hip and below it, in model units. */
        public float back,down;
        /** 1 while the foot is on the ground, 0 while it is in the air: what a footfall particle or a step sound reads. */
        public float contact;
        /** How far the foot is off the ground through the swing, in model units. */
        public float clearance;
        /** The solved rotations: the upper link about the hip, the lower link RELATIVE to the upper, and the foot
         *  relative to the lower -- three numbers for three nested parts. */
        public float upper,lower,ankle;
        /** What the solver could NOT reach, along the leg's own line: a leg asked for a foot further away than it is
         *  long is stretched by this much, and a caller with a translatable hip can slide it by {@link #slideZ} and
         *  {@link #slideY} instead of letting the foot fall short. Zero on a leg that can reach, which is every leg
         *  here at rest. */
        public float over,slideZ,slideY;
    }

    /** WHERE a foot is at this phase of its step, before any leg has been asked to reach it.
     *
     *  Through the stance it goes STRAIGHT BACKWARDS at a constant rate -- that is the plant, and it is the whole of
     *  it: the body moves forward at a constant rate, so a foot that is to stay still in the world must move backwards
     *  through the body's frame at exactly that rate, in a straight line, at a constant height. Through the swing it
     *  comes up, forward and down again on an eased arc, so it leaves the ground and arrives at it slowly and spends
     *  its speed in the middle where nothing is touching.
     *
     *  @param reach how far back the foot travels while it is down -- {@link Cycle#reach()}
     *  @param stand how far below the hip the foot rides when it is planted
     *  @param clear how high it lifts clear at the top of the swing */
    public static Foot path(Foot out,float phase,float duty,float reach,float stand,float clear) {
        float p=phase-Mth.floor(phase);
        if(p<duty) {
            float s=p/duty;
            out.back=reach*(s-.5F);
            out.down=stand;
            out.clearance=0;
            out.contact=1;
        } else {
            float u=(p-duty)/(1-duty);
            // Eased at both ends: the foot is set down and picked up slowly and travels fast in between, which is what
            // stops the landing frame reading as a stamp. A linear return lands at full speed and always will.
            out.back=reach*(.5F-MobAnimations.ease(u));
            out.clearance=clear*Mth.sin(u*Mth.PI);
            out.down=stand-out.clearance;
            out.contact=0;
        }
        return out;
    }

    /** TWO LINKS BENT SO THE FOOT LANDS WHERE {@link #path} PUT IT. The law of cosines, and it is exact.
     *
     *  {@code kneeForward} is the joint's direction and it is not a detail: a hind leg's stifle points forward and a
     *  foreleg's elbow points BACK, and an animal built with four of the same joint reads as a toy. A wader's ankle
     *  points back as well, which is why a heron's leg looks like it bends the wrong way and why building both of its
     *  segments the same way gives a chicken on stilts.
     *
     *  A foot asked for further away than the leg is long cannot be reached; the leg is straightened at it and the
     *  shortfall is reported in {@link Foot#over}, with {@link Foot#slideZ} and {@link Foot#slideY} giving the caller
     *  the hip translation that would close it. */
    public static Foot solve(Foot out,float upperLength,float lowerLength,boolean kneeForward) {
        float aim=(float)Math.atan2(out.back,Math.max(.001F,out.down));
        float want=Mth.sqrt(out.back*out.back+out.down*out.down);
        float most=upperLength+lowerLength,least=Math.abs(upperLength-lowerLength);
        // Never dead straight and never folded flat: both are singular, and a leg that snaps through either reads as a
        // knee popping. A hair inside each end costs nothing and removes the pop entirely.
        float d=Math.clamp(want,least+.02F,most-.02F);
        out.over=want-d;
        out.slideZ=out.over*Mth.sin(aim);out.slideY=out.over*Mth.cos(aim);
        float k=kneeForward?1:-1;
        float hip=(float)Math.acos(Math.clamp((upperLength*upperLength+d*d-lowerLength*lowerLength)
                /(2*upperLength*d),-1,1));
        float knee=(float)Math.acos(Math.clamp((upperLength*upperLength+lowerLength*lowerLength-d*d)
                /(2*upperLength*lowerLength),-1,1));
        out.upper=aim-k*hip;
        out.lower=k*(Mth.PI-knee);
        // The foot itself stays FLAT: it undoes both links, so the sole lies on the ground however the leg is bent,
        // which is the difference between an animal walking on its feet and one walking on the ends of its shins.
        out.ankle=-(out.upper+out.lower);
        return out;
    }

    /** A leg of ONE link with a foot on the end -- a bear's, an otter's -- solved the only way one link can be: it
     *  points at the foot, and the length it is short or long by is handed back as a hip slide. The slide is along the
     *  leg's own line, so a caller that applies it moves the shoulder up into the body rather than moving the foot, and
     *  at a walking stride it is a texel or so and disappears inside the animal.
     *
     *  @param ankle how far the ankle rides above the sole, so a plantigrade foot is kept flat on the ground */
    public static Foot solveOne(Foot out,float length,float ankle) {
        float z=out.back,y=Math.max(.001F,out.down-ankle);
        float want=Mth.sqrt(z*z+y*y);
        out.upper=(float)Math.atan2(z,y);
        out.lower=0;
        out.over=want-length;
        out.slideZ=out.over*Mth.sin(out.upper);out.slideY=out.over*Mth.cos(out.upper);
        out.ankle=-out.upper;
        return out;
    }

    /** THE STRIDE IS NEVER SCALED BY SPEED, and getting this wrong is how a careful implementation skates anyway.
     *
     *  The instinct -- vanilla's own, and the first pass of every animal here -- is to multiply the swing by
     *  {@code walkAnimationSpeed} so a slow animal takes small steps. It is wrong twice over. The game's walk position
     *  ALREADY advances more slowly for a slower animal, so the cycle is already longer; multiplying the reach as well
     *  shortens the step a second time, and the feet then cover a fraction of the ground the animal does. Measured on
     *  the reindeer, a stride scaled by a walk speed of .3 moved its feet four units a cycle while it travelled eleven.
     *
     *  What speed is allowed to do is SETTLE: over a narrow band near a standstill the legs are eased onto their
     *  standing pose, so an animal coming to a halt puts its feet down instead of freezing mid-stride. Inside that band
     *  it is moving under a fiftieth of a block a tick and the error is a fraction of a texel; outside it the stride is
     *  exact at every speed. The band has to be NARROW, which is not obvious until an animal needs it: a wading heron
     *  travels at .027 blocks a tick, which the game reports as a walk speed of .11, so a band set at .18 would have
     *  shortened its stride by two fifths and skated the one animal whose entire character is the deliberateness of
     *  its step.
     *
     *  And .08 was still too wide. A gannet shuffling along a ledge is reported at .07 -- INSIDE the band -- so the
     *  whole of its walk was drawn at 87 per cent of its own stride: the check measured 4.3 units of ground a cycle
     *  against the 5 the gait declares, and the missing seventh was this band and nothing else. At .045 every animal
     *  in this mod walks outside it, and what is left is the thing the band is actually for: the last tenth of a
     *  second of coming to a stop. */
    public static final float SETTLE=.045F;
    /** How much of the gait to show, given the game's {@code walkAnimationSpeed}: see {@link #SETTLE}. */
    public static float settle(float walkSpeed) {return Math.clamp(walkSpeed/SETTLE,0,1);}

    /** The whole step for one leg of a quadruped in one call: where the foot goes, and what the two links must do.
     *
     *  @param amount {@link #settle} of the game's walk speed -- NOT the walk speed itself. */
    public static Foot step(Foot out,Cycle cycle,int index,int legs,float pos,float amount,
            float upperLength,float lowerLength,float stand,float clear,boolean kneeForward) {
        float a=Math.clamp(amount,0,1);
        path(out,cycle.phase(pos,index,legs),cycle.duty(),cycle.reach()*a,stand,clear*a);
        return solve(out,upperLength,lowerLength,kneeForward);
    }

    // ---------------------------------------------------------------- the buried hip

    /** THE HIP IS NOT WHERE THE LEG COMES OUT OF THE FEATHERS, and getting that wrong is what stopped three birds in
     *  this mod from being able to walk at all.
     *
     *  A gannet, a pelican and a penguin were each built with the leg's PIVOT at the top of the leg's own BOX -- which
     *  is to say at the animal's belly line, because that is where the drawn part starts. That gives a lever of four
     *  units under a body fifteen off the ground, and a four-unit lever cannot put a foot anywhere except straight
     *  under itself: at a stride of five units it is asked to reach a point four and a half away and falls half a unit
     *  short at both ends of every step. The pelican did not even reach the floor standing still -- its soles rode two
     *  and a half texels ABOVE the ground in every state it had, which no picture showed, because a render frames the
     *  animal and leaves the ground out.
     *
     *  In a real bird the femur and most of the tibia are inside the body: what emerges from the feathers is the
     *  tarsus, and the joint it swings about is up inside the flank. So the pivot belongs there too -- and since a
     *  {@link net.minecraft.client.model.geom.PartPose} and the box it carries are set independently, that costs
     *  NOTHING: raise the part's offset by however much, draw the same box that much further down inside the part, and
     *  the animal looks identical while its lever grows by the difference. Same geometry, same texels, same skin, and
     *  a leg that can reach.
     *
     *  Two rules keep it honest, and both are load-bearing:
     *  <ul>
     *  <li>the box's TOP must still sit at or above the belly it comes out of, or the walk opens a gap between the
     *      leg and the bird;</li>
     *  <li>the sole must sit on {@link #GROUND} with the leg straight down, so the animal's standing pose is the one
     *      the solver's rest position agrees with.</li>
     *  </ul>
     *  Those two fix the pivot's height between them, and {@link #hip} is that arithmetic. What is left over is the
     *  lever, and a lever of about one and a half times the drawn leg is enough for any waddle. */
    public static float hip(float soleY,float legLength) {return soleY-legLength;}

    // ---------------------------------------------------------------- what the body does about it

    /** HOW FAR THE BODY SINKS at this phase, in model units, because the legs holding it up are not straight down.
     *
     *  A leg carrying weight with its foot out in front of or behind the hip holds that hip LOWER than one standing
     *  square, by exactly what the geometry says, and the body rides at the mean of what the feet that are down allow.
     *  So the back rises and falls twice a stride in a trot, twice in a four-beat walk and once in a bound, and nobody
     *  had to key any of it: it is the footfall pattern, read back. This is R334's "the body answers the legs" written
     *  as arithmetic rather than as three sines an author has to keep in phase with the feet by hand. */
    public static float sink(Cycle cycle,float pos,int legs,float legLength) {
        // THE LEG THAT CAN HOLD THE BODY HIGHEST IS THE ONE THAT DOES, because a leg pushes and cannot pull. So it is
        // the LEAST of the drops and not their mean -- and that is not a refinement, it is the only version that is
        // CONTINUOUS. A mean over the feet that are down divides by a count that changes by one at every footfall, and
        // the body then pops four times a stride: measured on the reindeer's four-beat walk, six tenths of a unit in
        // one frame, which showed up in the skate check as a planted hoof leaping three times its own travel, because
        // the hips it is hanging from moved. The least is safe from it, since a leg lands and leaves at the FAR end of
        // its own stance, where its drop is greatest and it is never the one being chosen.
        float least=Float.MAX_VALUE;
        for(int i=0;i<legs;i++) {
            float p=cycle.phase(pos,i,legs);p-=Mth.floor(p);
            if(p>=cycle.duty()) continue;
            float back=cycle.reach()*(p/cycle.duty()-.5F);
            least=Math.min(least,drop(legLength,back));
        }
        // With no foot down at all -- the flight phase of a gallop or a bound -- the body holds the height the last
        // foot left it at, which is the height the next one will catch it at: the same number, so nothing jumps.
        return least==Float.MAX_VALUE?drop(legLength,cycle.reach()/2):least;
    }
    /** How much lower a leg of the given length holds its hip when its foot is that far fore or aft of it. */
    static float drop(float legLength,float back) {
        return legLength-Mth.sqrt(Math.max(.01F,legLength*legLength-back*back));
    }

    /** WHICH WAY THE BODY LEANS, -1 onto the second side to +1 onto the first, from which feet are carrying it. A pace
     *  or an amble hands the animal from one side to the other and rolls hard -- which is a bear's walk entirely -- and
     *  a trot, carried on a diagonal each time, barely rolls at all. Again: the pattern, read back. */
    public static float roll(Cycle cycle,float pos,int legs) {
        float first=0,second=0;
        for(int i=0;i<legs;i++) {
            float p=cycle.phase(pos,i,legs);p-=Mth.floor(p);
            // Weight comes onto a foot as it lands and off it as it leaves: a half-sine over the stance rather than a
            // flag, or the body snaps from side to side instead of being handed over.
            float load=p<cycle.duty()?Mth.sin(p/cycle.duty()*Mth.PI):0;
            if(i%2==0) first+=load; else second+=load;
        }
        // Damped rather than normalised, so that a gait with a flight phase -- where the sum goes to nothing -- eases
        // back to level instead of dividing by nearly zero and snapping.
        return (first-second)/Math.max(.7F,first+second);
    }

    /** HOW THE BODY PITCHES, positive nose-down, from the fore legs being loaded differently to the hind. What makes a
     *  bound read as a bound: the forehand takes the landing and the hindquarters take the drive. */
    public static float pitch(Cycle cycle,float pos,int legs,float legLength) {
        if(legs<4) return 0;
        // The same least-of-the-drops as {@link #sink}, and for the same reason: taken per end, it is the forehand's
        // own height against the hindquarters', and it is continuous across every footfall.
        float fore=Float.MAX_VALUE,hind=Float.MAX_VALUE,off=drop(legLength,cycle.reach()/2);
        for(int i=0;i<4;i++) {
            float p=cycle.phase(pos,i,legs);p-=Mth.floor(p);
            if(p>=cycle.duty()) continue;
            float back=cycle.reach()*(p/cycle.duty()-.5F);
            if(i<2) fore=Math.min(fore,drop(legLength,back)); else hind=Math.min(hind,drop(legLength,back));
        }
        if(fore==Float.MAX_VALUE) fore=off;
        if(hind==Float.MAX_VALUE) hind=off;
        return fore-hind;
    }

    /** HOW FAR A HIP IS FROM THE GROUND once the body carrying it has breathed, sunk, pitched and rolled -- which is
     *  what a leg has to be told before it can reach the floor rather than a fixed distance below itself.
     *
     *  This is the piece that makes the whole library hold together at the ankle. An animal whose body dips and rolls
     *  while its legs reach a CONSTANT distance below their hips has feet that go through the ground on one side and
     *  float on the other, and it is the fault that hides behind a good-looking side view and shows up the moment the
     *  animal is watched from the front. Asked here, each of the four hips gets its own answer, because each of them is
     *  in a different place on a body that is not level.
     *
     *  @param below how far under the ankle the sole is -- a hoof, a paw, a pad -- since the solver reaches the ANKLE */
    public static float toGround(float bodyY,float hipX,float hipY,float hipZ,float pitch,float roll,float below) {
        float y=bodyY+hipY*Mth.cos(pitch)*Mth.cos(roll)-hipZ*Mth.sin(pitch)+hipX*Mth.sin(roll);
        return GROUND-y-below;
    }

    /** A FOOT TARGET WRITTEN IN THE WORLD, TURNED INTO THE FRAME THE LEG ACTUALLY ROTATES IN -- and on an animal that
     *  does not stand level, this is the difference between a foot that plants and one that rises and falls a whole
     *  unit across its own stance.
     *
     *  {@link #toGround} and {@link #path} both speak WORLD: how far the ground is straight down, how far back the foot
     *  must travel along it. But a leg is a child of the body, so the angles {@link #solve} and {@link #solveOne} hand
     *  back are applied INSIDE the body's own rotation -- and a body pitched by {@code p} turns those six units of leg
     *  into {@code 6 cos p} of world depth, with the shortfall swinging fore and aft as the foot does. On the heron,
     *  which stands level, the residue is a hundredth of a unit and {@link #carriedBack} mops it up. On a gannet, which
     *  stands nose-up by a sixth of a radian, it was measured at 1.1 units of sole rising and falling through one
     *  stance -- twice the animal's whole foot clearance, in the state R334 says is judged first.
     *
     *  So the target is rotated into the hip's frame before the leg is asked to reach it, which is exact at any pitch
     *  and needs no small-angle apology. Call it after {@link #path} and before the solve; it replaces
     *  {@link #carriedBack} rather than joining it, since it is that correction done properly and in both axes. */
    public static Foot intoBody(Foot out,float bodyPitch) {
        float c=Mth.cos(bodyPitch),s=Mth.sin(bodyPitch),z=out.back,y=out.down;
        out.back=z*c-y*s;
        out.down=y*c+z*s;
        return out;
    }

    /** HOW FAR A FOOT HAS BEEN CARRIED FORE OR AFT because the body pitched, which a planted foot has to be given back
     *  if it is to stay where it was put. SUPERSEDED BY {@link #intoBody}, which is this correction done exactly and in
     *  both axes; what is written here is its small-angle half, and it is only still honest on an animal that stands
     *  within a few degrees of level, which the four quadrupeds and the heron all do.
     *
     *  The depth asked for is THE SOLE'S, not the hip's, and that is the whole of the trap. The instinct is to hand this
     *  the hip, because the hip is the thing hanging off the spine; but the leg turns with the body as rigidly as the
     *  hip does, so what swings is the foot fourteen units down, not the hip four units down, and a compensation
     *  written for the hip corrects a quarter of the error and leaves the rest. Measured on the reindeer: it moved the
     *  walk's wobble from .22 of a unit a frame to .19, and passing the sole's own depth took it to nothing. */
    public static float carriedBack(float soleY,float hipZ,float pitch) {
        return soleY*Mth.sin(pitch)+hipZ*(Mth.cos(pitch)-1);
    }
    /** THE SIDEWAYS LEAN a leg has to take while the body rolls over it, so the foot stays put instead of being swung
     *  out from under the animal. The hip itself swings out by its own depth times the roll, and the leg has to lean
     *  back under it by that much again -- so the answer is more than simply holding the leg upright, which is the
     *  version that looks right in a still and skates in a loop. */
    public static float againstRoll(float roll,float hipY,float legLength) {
        return -roll*(1+hipY/Math.max(.1F,legLength));
    }

    /** HOW A HEAD IS HELD LEVEL over a body that is moving under it: the angle to take back out of the neck so that
     *  the skull keeps the pitch it had. R334 asks for it of the heron in as many words -- "a head that stays level
     *  while the body moves under it" -- and every animal wants a share of it, because a head welded to a pitching
     *  spine is the thing that makes a walk read as a toy being pushed along.
     *
     *  @param share how much of the body's motion to cancel: 1 for a heron, whose head really does hang in space,
     *      about .6 for a mammal, which lets some of the step through. */
    public static float level(float bodyPitch,float share) {return -bodyPitch*share;}

    /** THE SAME FOR ROLL, and for a waddling animal it matters more than the pitch does, because the roll IS its walk.
     *
     *  Cancelling the angle is only half of it. A head sitting {@code up} units above the shoulder it is hung from is
     *  also CARRIED SIDEWAYS by {@code up sin(roll)} when the body leans, so a head merely held level to the world
     *  still swings through an arc a third of its own width wide -- which reads as a bird waving its head about rather
     *  than one keeping it still while its body works underneath. The second return closes that, and a caller that has
     *  an {@code x} on the part applies it there.
     *
     *  @param up how far the part rides above the joint that rolls, in model units
     *  @param share 1 to hold it dead still, about .6 to let some of the roll through
     *  @return the angle to take back out; {@link #heldOver} is the sideways half of the same correction */
    public static float levelRoll(float bodyRoll,float share) {return -bodyRoll*share;}
    /** How far sideways a part {@code up} units above a joint is carried when that joint rolls -- the translation half
     *  of {@link #levelRoll}, to be subtracted from the part's own x. */
    public static float heldOver(float up,float bodyRoll,float share) {return -up*Mth.sin(bodyRoll)*share;}
}
