package org.realisticworldgen.client.mob;

import net.minecraft.util.Mth;

/** R430, R402, R336, R334. HOW A BIRD MOVES, second edition: the curves of R402, which were right, and ONE call that poses
 *  a whole wing from its fold, how far open it is and where in its beat it is -- because every bird was retyping those
 *  four joints and every one of them got a sign wrong somewhere.
 *
 *  <h2>A wingbeat is two different motions</h2>
 *  The DOWNSTROKE is the wing at full stretch, wrist locked, driven down and forward: the power stroke, and the quick
 *  one. The UPSTROKE is the recovery, and the wing SHORTENS for it: the wrist flexes, the hand sweeps back, and the
 *  smaller wing is lifted. A recovery that mirrors the downstroke is a paddle, and every bird in this mod once flew on
 *  one. {@link #beat} returns both halves as one record so a caller cannot take the elevation and forget the fold.
 *
 *  <h2>Weight</h2>
 *  A bird that leaves the ground does not open its wings and rise. It CROUCHES, throws itself up with its legs, and only
 *  then does the wing do anything, and its first strokes are the biggest and the slowest ({@link #takeOff}). It arrives
 *  the other way round: the wings CUP forward and the body pitches up to brake, the tail spreads, and the legs come
 *  forward LAST and reach ({@link #flare}). Those two, and a head that leads every turn, are most of what makes a model
 *  read as heavy rather than as a toy on a string. */
public final class BirdAnimations {
    private BirdAnimations() {}

    /** Interpolate a forward phase clock, including the fractional frame straddling 1 -> 0. */
    public static float phase(float before,float after,float partial) {
        return Mth.frac(Mth.lerp(partial,before,after<before?after+1:after));
    }

    // ================================================================ the wingbeat

    /** ONE INSTANT OF A WINGBEAT.
     *
     *  @param elevation the wing's angle below the shoulder's level, radians: negative is UP
     *  @param sweep how far forward the shoulder has thrown it -- a downstroke is down AND forward
     *  @param flex how far the hand is swept back at the wrist: near nothing through the downstroke, most of a radian at
     *      the top of the upstroke
     *  @param fan how spread the tip is, 1 through the power stroke
     *  @param twist the wing's angle of attack about its own span, negative NOSE-DOWN (the power stroke)
     *  @param power 1 in the middle of the downstroke, 0 through the recovery: for whatever happens only when the bird
     *      is pushing on the air -- a body that lifts, a head that bobs */
    public record Beat(float elevation,float sweep,float flex,float fan,float twist,float power) {
        /** A wing held still at level: what a glide and a folded wing are made from. */
        public static final Beat HELD=new Beat(0,0,0,1,0,0);
    }

    /** How much of a cycle is the DOWNSTROKE. Under a half: the power stroke is the quick one. */
    public static final float DOWN_SHARE=.42F;

    /** THE WINGBEAT at phase {@code p}, swinging through {@code swing} radians and flexing the wrist {@code foldAt} at
     *  the top of the upstroke. A big soaring wing folds little; a small quick one folds most of the way. */
    public static Beat beat(float p,float swing,float foldAt) {
        float x=p-Mth.floor(p);
        if(x<DOWN_SHARE) {
            float u=x/DOWN_SHARE;
            return new Beat(-swing*.5F+swing*MobAnimations.ease(u),.30F*Mth.sin(u*Mth.PI),.04F*(1-u),1,
                    -.26F*Mth.sin(u*Mth.PI),Mth.sin(u*Mth.PI));
        }
        float u=(x-DOWN_SHARE)/(1-DOWN_SHARE);
        float shut=Mth.sin(u*Mth.PI);
        return new Beat(swing*.5F-swing*MobAnimations.ease(u),-.16F*shut,foldAt*shut,1-.6F*shut,.20F*shut,0);
    }

    /** A GLIDE: held out flat and STILL, with a little dihedral and the slowest stir. What makes a big bird read as big
     *  is that it stops flapping. */
    public static Beat glide(float ticks,float own) {
        float stir=MobAnimations.breathe(ticks,.07F,own);
        return new Beat(-.08F+.025F*stir,0,.03F,1,.03F*stir,0);
    }

    /** Whether the bird is in the beating part of a flap-and-glide cycle, and where in it: -1 while gliding, 0 to 1
     *  through the beats. {@code share} is how much of the cycle is beating at all. */
    public static float beating(float cycle,float share) {
        float c=cycle-Mth.floor(cycle);
        return c<share?c/Math.max(.02F,share):-1;
    }
    /** The beat for a flap-and-glide bird: {@code beats} strokes through the first {@code share} of the cycle, then a
     *  glide -- and the change between them eased, so the wing settles INTO the glide from wherever the last stroke left
     *  it rather than snapping flat. */
    public static Beat flapGlide(float cycle,float share,int beats,float swing,float foldAt,float ticks,float own) {
        float at=beating(cycle,share);
        var held=glide(ticks,own);
        if(at<0) {
            // Ease into the glide and raise the arm again before the first power stroke.
            float c=cycle-Mth.floor(cycle);
            float into=Math.clamp(Math.min(c-share,1-c)/Math.max(.02F,(1-share)*.24F),0,1);
            return mix(beat(0,swing,foldAt),held,MobAnimations.ease(into));
        }
        return beat(at*beats,swing,foldAt);
    }
    /** Two instants of a wing blended. */
    public static Beat mix(Beat a,Beat b,float t) {
        return new Beat(Mth.lerp(t,a.elevation(),b.elevation()),Mth.lerp(t,a.sweep(),b.sweep()),
                Mth.lerp(t,a.flex(),b.flex()),Mth.lerp(t,a.fan(),b.fan()),Mth.lerp(t,a.twist(),b.twist()),
                Mth.lerp(t,a.power(),b.power()));
    }

    // ================================================================ one whole wing

    /** POSES ONE WING. Everything a wing does is here, in the frame {@link BirdBody#wing} built it in, and the model
     *  hands over numbers.
     *
     *  @param side +1 for the wing on +x, -1 for the other
     *  @param fold the species' folded pose
     *  @param open 0 folded to 1 spread; eased here, so a caller blends a raw number
     *  @param arm the beat at the shoulder
     *  @param hand the beat a little EARLIER in the cycle, for the hand: the hand trails the arm through every stroke,
     *      and that lag is the whip that makes a flap read as a wing and not a board
     *  @param cup a landing's flare, 0 to 1: the wing swept forward, raised, and turned nose-up to brake
     *  @param mantle a standing bird's shrug: a little drop of the folded wing off the back, for the ruffle and the
     *      settle, 0 to 1 */
    public static void wing(BirdBody.Feathers w,int side,BirdBody.Fold fold,float open,Beat arm,Beat hand,
                            float cup,float mantle) {
        // A WING OPENS IN A Z: the arm lifts off the flank first with the hand still swept back along it, and only then
        // does the hand swing out. Opened all at once, the whole extended wing swings DOWN and out through a half-open
        // pose -- which on a short-legged bird put the tips through the ground it was taking off from. Shutting runs the
        // same road back: the hand folds in, then the arm comes down onto the flank.
        float o=MobAnimations.ease(Math.clamp(open*1.6F,0,1)),shut=1-o;
        float oh=MobAnimations.ease(Math.clamp((open-.35F)/.65F,0,1));
        // THE SHOULDER'S YAW: swept forward on the downstroke and forward again to cup a landing. Never tucked: a yaw
        // at the shoulder swings the whole back half of a folded wing INTO the body, and the primaries vanish into it.
        w.root().yRot=side*(arm.sweep()*oh+.55F*cup);
        // THE ARM: swung down onto the flank when folded, and the beat's elevation when open. A shrug lifts the folded
        // wing a hair off the back; a landing raises it and turns it nose-up.
        w.arm().zRot=side*(fold.drop()*shut+arm.elevation()*o-.12F*mantle*shut-.12F*cup);
        w.arm().xRot=-arm.twist()*oh-.45F*cup;
        float pack=Mth.lerp(o,fold.pack(),1);
        w.arm().xScale=pack;
        // THE WRIST: swept back along the flank when folded, and the upstroke's own shortening when open.
        float flex=fold.flex()*(1-oh)+hand.flex()*oh;
        w.hand().yRot=-side*flex;
        // The hand trails: its bend is how far behind the arm it is.
        w.hand().zRot=side*oh*(hand.elevation()-arm.elevation())*.9F;
        w.hand().xRot=-hand.twist()*oh*.6F-.25F*cup;
        w.hand().y=fold.under()*(1-oh);
        // The arm's pack squeezes whatever lies along its span; give the hand its own length back.
        float c=Mth.cos(flex),s=Mth.sin(flex);
        w.hand().xScale=1/Mth.sqrt(pack*pack*c*c+s*s);
        // And folded, the primaries STACK: the hand keeps only part of its chord, so it lies along the foot of the wing.
        w.hand().zScale=Mth.lerp(oh,fold.stack(),1)/Mth.sqrt(pack*pack*s*s+c*c);
        // THE TIP flexes with the hand and opens on the power stroke and on a landing.
        w.tip().yRot=-side*oh*(.35F*(1-hand.fan())-.12F*cup);
        // Folded, the TIPS are turned in over the rump, so they cross over the tail as a folded wing's do.
        w.tip().zRot=side*(fold.tuck()*(1-oh)+oh*(hand.elevation()-arm.elevation())*.5F);
    }

    // ================================================================ take-off and landing

    /** A TAKE-OFF, 0 to 1: {@code {crouch, spring, stroke}} -- the legs gathered, the push off them, and the first and
     *  biggest downstroke. A bird does not open its wings and rise; it sinks, throws itself up, and then beats. */
    public static float[] takeOff(float p) {
        float x=Math.clamp(p,0,1);
        float crouch=x<.30F?MobAnimations.ease(x/.30F):Math.max(0,1-(x-.30F)/.22F);
        float spring=x<.30F?0:MobAnimations.easeOut(Math.clamp((x-.30F)/.34F,0,1));
        float stroke=x<.38F?0:MobAnimations.ease(Math.clamp((x-.38F)/.46F,0,1));
        return new float[]{crouch,spring,stroke};
    }

    /** A LANDING, 0 to 1: {@code {cup, brake, reach}} -- the wings cupped forward, the tail spread and the body pitched
     *  up, and the feet brought forward LAST and fast, which is the order a bird arrives in. */
    public static float[] flare(float p) {
        float x=Math.clamp(p,0,1);
        return new float[]{MobAnimations.ease(Math.clamp(x/.55F,0,1)),
                MobAnimations.ease(Math.clamp((x-.12F)/.5F,0,1)),
                MobAnimations.easeIn(Math.clamp((x-.42F)/.42F,0,1))};
    }

    /** THE SPEED A WING OPENS AND SHUTS AT, a share a tick: thrown out, gathered back. Feed to {@link #blend}. */
    public static final float OPEN_RATE=.34F,CLOSE_RATE=.12F;
    /** Ease toward a target at a rate that depends on which way it is going. */
    public static float blend(float value,float target,float up,float down) {
        return MobAnimations.approach(value,target,target>value?up:down);
    }

    // ================================================================ the idle

    /** A BLINK: shut and open inside a twentieth of the cycle and nothing the rest of it. A bird's membrane is quick. */
    public static float blink(float phase) {
        float p=phase-Mth.floor(phase);
        return p>.96F?Mth.sin((p-.96F)/.04F*Mth.PI):0;
    }

    /** A HEAD TURN: a staircase with eased risers, never a sine. A bird HOLDS a direction, snaps to another, holds that. */
    public static float headTurn(float phase,float reach) {
        float p=phase-Mth.floor(phase);
        int step=(int)(p*4);
        float within=p*4-step;
        float from=ModelShapes.jitter(step,17),to=ModelShapes.jitter(step+1,17);
        return Mth.lerp(MobAnimations.ease(Math.clamp((within-.72F)/.28F,0,1)),from,to)*reach;
    }

    /** A PREEN, 0 to 1 over one bout: {@code {reach, side, work}} -- the head brought down and back to the body, which
     *  shoulder (it changes partway, passing through the front), and the quick worrying of the bill once it is there. */
    public static float[] preen(float p) {
        float x=Math.clamp(p,0,1);
        float reach=MobAnimations.ease(Math.clamp(x/.18F,0,1))*MobAnimations.ease(Math.clamp((1-x)/.16F,0,1));
        float side=x<.5F?1:-1;
        float cross=Math.clamp(Math.abs(x-.5F)/.08F,0,1);
        float work=reach*cross*(.5F+.5F*Mth.sin(x*Mth.TWO_PI*11));
        // The side is scaled by the reach: the head only goes round to a shoulder as far as it has come down to it.
        return new float[]{reach,side*cross*reach,work};
    }
    /** A BOUT: mostly nothing, then one run 0 to 1 through whatever it drives, over the last {@code share} of the cycle.
     *  A preen that ran all the time would be a bird that never stops fidgeting. */
    public static float bout(float phase,float share) {
        float p=phase-Mth.floor(phase);
        return p>1-share?(p-(1-share))/share:0;
    }
    /** A RUFFLE: nothing, then a quick shudder. A settling wing sits still and then snaps; a sine waves like a fan. */
    public static float ruffle(float phase) {
        float p=phase-Mth.floor(phase);
        return p>.88F?Mth.sin((p-.88F)/.12F*Mth.PI):0;
    }

    /** A WEIGHT SHIFT from one foot to the other, slow and never on a beat. */
    public static float shift(float ticks,float own) {
        return Mth.sin(ticks*.019F+own)*.6F+Mth.sin(ticks*.0073F+own*2.3F)*.4F;
    }

    /** THE HEAD LEADS A TURN. The game turns a mob's head toward where it is going before its body follows, and hands
     *  the model that lead as the head's yaw relative to the body, in degrees. A bird's neck takes it: most in the head,
     *  the rest spread down the links, so a turn starts at the bill and runs back into the body. Clamped to what a neck
     *  can turn. */
    public static float look(float yRotDegrees,float most) {
        return Math.clamp(yRotDegrees,-most,most)*Mth.DEG_TO_RAD;
    }

    // ================================================================ the walk

    /** THE HEAD-BOB: the head HELD STILL in the world while the body walks under it, then darting forward to catch up.
     *  A sawtooth, never a sine. {@code gait} is one unit a stride cycle; {@code hold} how far back the neck holds it. */
    public static float bob(float gait,float hold) {return (MobAnimations.saw(gait)-.5F)*hold*2;}

    // ================================================================ the neck

    /** A NECK LEAVING ITS FOLD FROM THE BOTTOM UP: the shoulders go first and the head arrives last, a beat apart,
     *  which makes a strike a whip rather than a hinge. The run is stretched by the longest lag so every link has
     *  arrived at full extension. */
    public static float foldNeck(float out,int link,int links,float lag) {
        float late=out*(1+lag*(links-1))-lag*(links-1-link);
        return Math.clamp(late,0,1);
    }
}
