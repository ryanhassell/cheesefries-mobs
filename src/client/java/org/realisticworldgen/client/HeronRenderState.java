package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Heron;

/** R314. What the heron model needs of one bird this frame. */
public final class HeronRenderState extends LivingEntityRenderState {
    /** The bill is occupied even on the first frame, before the eased strike or gape has moved. */
    boolean fishing;

    void activity(Heron.Work action,float phase) {
        fishing=switch(action) {
            case STRIKE,HOLD,TURN,SWALLOW -> true;
            default -> false;
        };
        roost=action==Heron.Work.ROOST?1:0;
        swallow=action==Heron.Work.SWALLOW?phase:0;
    }

    /** How far the neck is out of its fold: 0 the coiled S a heron stands and flies in, 1 the straight spear of a
     *  strike. Everything a heron does is somewhere on this one number. */
    public float neck;
    /** How far into one strike it is, 1 at the instant the beak enters the water and falling away after: the impulse,
     *  on top of {@link #neck}, that snaps the head down rather than sliding it. */
    public float strike;
    /** How far the beak is open, 0 shut to 1 gaping. */
    public float gape;
    /** Where the lump is as it goes down, 0 at the beak to 1 at the crop. The bulge travels; it does not swell in
     *  place, because a fish going down a heron is a thing you watch move. */
    public float swallow;
    /** How far it is working a fish round head-first: the head cants over and the beak chews it along. */
    public float work;
    /** How far it has frozen, 0 easy to 1 rigid with the neck fully drawn in and the head high: a heron that has seen
     *  a player and has not yet decided to go. */
    public float alert;
    /** How far it is into flight, and the wingbeat's own phase, which is not the walk's. */
    public float fly,beat;
    /** How hard it is working: 1 while it is climbing away, falling to 0 once it is up and cruising. A climbing heron
     *  beats continuously; a cruising one beats a few times and then glides, and the difference between those two is
     *  most of what makes a big bird read as a big bird. */
    public float climb;
    /** How far into a landing it is: the wings cup forward to brake, the legs swing down and reach, and the body pitches
     *  up. Without it a bird arrives at its perch still in cruise and simply stops, which is the half of flight that is
     *  usually missing. */
    public float land;
    /** R430. How far through a take-off it is, 0 to 1: the crouch, the spring off the legs and the first heavy strokes.
     *  0 when it is not taking off. */
    public float launch;
    /** How far it is roosting: settled on one leg in a treetop with the head drawn down onto the shoulders. */
    public float roost;
    /** How far it is settled onto a clutch, 0 standing to 1 right down on the eggs with the legs folded under it and
     *  the neck drawn onto the shoulders. R336's sitting: the shape a player looks for in a treetop. */
    public float brood;
    /** Whether this one is a chick: a heron's young is not a small heron, it is a different set of proportions --
     *  almost no neck, a stub of a beak and legs it has not grown into. */
    public float chick;
    /** A number of its own, 0 to 1, so a colony never shifts as one body. */
    public float individual;
}
