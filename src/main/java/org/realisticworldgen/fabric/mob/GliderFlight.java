package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.Vec3;

/** R401. A GLIDE, which is not a flight and is not a fall.
 *
 *  {@link org.realisticworldgen.fabric.bird.BirdFlight} is the model for how this is driven -- by velocity, a handful of
 *  adds a tick, never by handing a target to a path -- and it is the wrong SHAPE for this animal, which is why this is
 *  its own class rather than a fourth phase on that one. A bird climbs, holds a height and comes down. A glider cannot
 *  climb at all. Everything it does in the air it pays for with height it earned by running up a tree, and the whole
 *  behaviour is therefore:
 *
 *  <ol>
 *  <li>LAUNCH -- a hard push OUT and very slightly up, two or three ticks of it, with the membrane snapping open. A
 *      glider does not step off; it jumps, and the jump is what gets it clear of the trunk it was clinging to.</li>
 *  <li>GLIDE -- a long shallow line at a fixed SINK RATE. This is the whole of it and it is nearly straight: the animal
 *      trades {@link #ratio} blocks along for one block down, and steers with its tail, which is a yaw rate and nothing
 *      more. It does not flap, it does not hold height, and it never gains any.</li>
 *  <li>FLARE -- the last block and a half. The nose comes UP, the sink is arrested and the forward speed is thrown
 *      away, so the animal arrives at a trunk slowly and upright, all four feet forward. A glide that ended by simply
 *      reaching the target would read as a small brown thing hitting a tree.</li>
 *  </ol>
 *
 *  <h2>{@link #wouldReach} is the requirement's teeth</h2>
 *  R401: "it will not launch where it would land short." A glide ratio is a promise about arithmetic, so the check is
 *  arithmetic: the drop available has to cover the distance at the animal's own ratio, with {@link #MARGIN} in hand for
 *  the flare, which itself costs height. A goal asks this BEFORE it commits, so a glider on a low stump never launches
 *  at a tree forty blocks off and pancakes in the leaf litter halfway there.
 *
 *  Nothing here searches, allocates or scans. */
public final class GliderFlight {
    /** Where it is in the glide. GROUNDED is "not gliding", which is most of an animal's night. */
    public enum Phase {GROUNDED,LAUNCH,GLIDE,FLARE}

    /** Blocks of height kept in hand over the pure geometry, to pay for the flare and for a canopy in the way. */
    public static final double MARGIN=1.6;
    /** How long the launch push lasts, in ticks. Short: it is a jump, not a take-off run. */
    private static final int LAUNCH_TICKS=3;
    /** How far out the flare begins, flat, in blocks. */
    private static final double FLARE_AT=2.2;
    /** A glide that has gone on this long has failed at something and comes down where it is. */
    private static final int GIVE_UP=200;

    private final PathfinderMob glider;
    /** Blocks along for one block down. A sugar glider does about two; a big one does three. */
    private final double ratio;
    /** Blocks a tick it travels along its line, and how hard it shoves off the trunk. */
    private final double speed,shove;

    private Phase phase=Phase.GROUNDED;
    private BlockPos to;
    private int timer;
    private boolean arrived;
    /** How hard it is turning, -1 hard left to 1 hard right: what the tail is doing, read by the model. */
    private float steer;
    /** 0 to 1 through the flare, for the model to spread the feet and throw the membrane up. */
    private float flare;

    public GliderFlight(PathfinderMob glider,double ratio,double speed,double shove) {
        this.glider=glider;this.ratio=ratio;this.speed=speed;this.shove=shove;
    }

    /** R401. Whether a glide from here to there is one this animal can actually finish.
     *
     *  The margin is not decoration. Without it a glider that cleared the arithmetic by a hand's breadth would arrive
     *  at the trunk at zero height with nothing left to flare with, hit it flat, and fall the last two blocks -- which
     *  is exactly the "lands short" the requirement forbids, in a form that looks like a bug rather than a decision. */
    public boolean wouldReach(Vec3 from,BlockPos target) {
        double dx=target.getX()+.5-from.x,dz=target.getZ()+.5-from.z;
        double flat=Math.sqrt(dx*dx+dz*dz);
        double drop=from.y-(target.getY()+.5);
        return flat>2&&drop>=flat/ratio+MARGIN;
    }

    /** Push off for a place. The caller has already asked {@link #wouldReach}. */
    public void launch(BlockPos target) {
        to=target;arrived=false;timer=0;steer=0;flare=0;
        phase=Phase.LAUNCH;
        glider.setNoGravity(false);
    }
    /** Fold up and stop being in the air: what a landing, a scare or a despawn does. */
    public void stop() {phase=Phase.GROUNDED;to=null;arrived=false;steer=0;flare=0;}

    public Phase phase() {return phase;}
    public boolean gliding() {return phase!=Phase.GROUNDED;}
    boolean canFly() {
        // Stay can arrive after launch. The sitting goal waits for ground, but steering must stop now.
        return glider.isAlive()&&!glider.isPassenger()&&!glider.isInWater()
                &&!(glider instanceof TamableAnimal pet&&pet.isOrderedToSit());
    }
    /** True for the one tick the glide finished on. */
    public boolean arrived() {return arrived;}
    public BlockPos target() {return to;}
    /** How hard the tail is steering, -1 to 1: the model's whole story about how a glider turns. */
    public float steer() {return steer;}
    /** 0 to 1 through the flare. */
    public float flare() {return flare;}
    /** 1 while the membrane should be open: from the launch push to the moment the feet touch. */
    public float spread() {return phase==Phase.GROUNDED?0:phase==Phase.LAUNCH?Math.min(1,(timer+1)/2F):1;}

    public void tick() {
        arrived=false;
        if(phase==Phase.GROUNDED) return;
        // The entity drives flight after its AI step, including ticks between selector checks.
        if(to==null||!canFly()) {stop();return;}
        if(++timer>GIVE_UP) {stop();return;}
        var at=glider.position();
        double dx=to.getX()+.5-at.x,dz=to.getZ()+.5-at.z,dy=to.getY()+.5-at.y;
        double flat=Math.sqrt(dx*dx+dz*dz);
        var v=glider.getDeltaMovement();
        // THE STEER IS READ BEFORE THE VELOCITY IS CHANGED: it is the angle between where the animal is already going
        // and where it wants to be, which is what its tail has to work against. Read after, it would always be zero.
        steer=turn(v,dx,dz,flat);
        switch(phase) {
            case LAUNCH->{
                // OUT, and barely up. The shove is along the line to the target with a little lift on it, so the animal
                // clears the trunk it was on rather than sliding down the far side of it.
                glider.setDeltaMovement(v.x+sign(dx,flat)*shove,Math.max(v.y,0)+shove*.30,v.z+sign(dz,flat)*shove);
                if(timer>=LAUNCH_TICKS) phase=Phase.GLIDE;
            }
            case GLIDE->{
                // The line: forward at a held speed, down at the sink the ratio implies. Both are SETTLED toward
                // rather than set, so the launch's own speed bleeds into the glide instead of stepping down to it.
                double sink=-speed/ratio;
                double wantX=sign(dx,flat)*speed,wantZ=sign(dz,flat)*speed;
                glider.setDeltaMovement(v.x+(wantX-v.x)*.22,v.y+(sink-v.y)*.30,v.z+(wantZ-v.z)*.22);
                if(flat<FLARE_AT||dy>-.4&&flat<FLARE_AT*2) phase=Phase.FLARE;
            }
            case FLARE->{
                // THE ARRIVAL. The forward speed is thrown away fast and the sink is arrested, so the last thing the
                // animal does is rise slightly and stop. Anything else reads as a collision.
                flare=Math.min(1,flare+.22F);
                glider.setDeltaMovement(v.x*.66,Math.clamp(v.y*.55+.035,-.12,.09),v.z*.66);
                if(flat<1.0&&Math.abs(dy)<1.2||glider.horizontalCollision||glider.onGround()) {
                    phase=Phase.GROUNDED;arrived=true;to=null;
                }
            }
            default->{}
        }
        glider.move(MoverType.SELF,glider.getDeltaMovement());
        // A glider hitting a trunk head on IS the landing, so a wall in the air is an arrival and not a failure.
        if(phase==Phase.GLIDE&&glider.horizontalCollision&&flat<6) phase=Phase.FLARE;
        face(dx,dz,flat);
    }

    /** A gliding animal faces along its line: the body is the wing and it cannot fly sideways. The pitch is the sink
     *  rate, so a launched animal is nose down and a flaring one is nose up, which is the read from a distance. */
    private void face(double dx,double dz,double flat) {
        if(flat<.01) return;
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        // It TURNS toward its line rather than snapping to it, because the turn is the thing the tail is doing.
        glider.setYRot(glider.getYRot()+Mth.degreesDifference(glider.getYRot(),yaw)*.35F);
        glider.yBodyRot=glider.getYRot();glider.yHeadRot=glider.getYRot();
        glider.setXRot((float)Math.clamp(-glider.getDeltaMovement().y*70,-30,40));
    }
    /** How far off its line it is, as a signed share of a half turn: the tail's own job. */
    private float turn(Vec3 v,double dx,double dz,double flat) {
        if(flat<.01||v.horizontalDistanceSqr()<1e-4) return 0;
        float want=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        float going=(float)(Mth.atan2(v.z,v.x)*Mth.RAD_TO_DEG)-90;
        return Math.clamp(Mth.degreesDifference(going,want)/45F,-1,1);
    }
    private static double sign(double part,double whole) {return whole<.01?0:part/whole;}
}
