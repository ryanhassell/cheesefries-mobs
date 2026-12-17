package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** R435. PRESSED TOGETHER AGAINST THE COLD: a penguin colony at night or in a blizzard, and anything after it that
 *  keeps warm by its own kind.
 *
 *  A huddle is not a herd drifting together. Every bird in it walks IN toward the middle of the group until it is
 *  shoulder to shoulder with the ones round it, and then stands, head down, flippers tight; the ones on the outside,
 *  which are the coldest, keep working their way in, so a huddle slowly turns over while it stands. That is the whole
 *  behaviour and it falls out of one rule: go for the middle, stop when you are pressed. The middle is recomputed as the
 *  birds move, so the group settles into one packed knot rather than a ring.
 *
 *  It is gated on the animal's own reading of the cold ({@link Huddler#chill}), with hysteresis -- it starts past
 *  {@link #START} and holds to {@link #HOLD} -- so a bird does not go in and out of it at dusk. The group is read every
 *  {@link #THINK_EVERY} ticks in one box query; cheap. */
public class HuddleGoal extends Goal {
    /** An animal that huddles: how cold it is (R433's needs will say this), whether it is free to, and told when it is. */
    public interface Huddler {
        float chill();
        boolean canHuddle();
        void huddling(boolean on);
    }
    /** How cold it must be to start, and to keep on. */
    public static final float START=.62F,HOLD=.45F;
    public static final int THINK_EVERY=10;

    private final PathfinderMob mob;
    private final Huddler huddler;
    private final double speed,look,spacing,swirl;
    private final float start,hold;
    private int think,shuffle,waited;
    private double closest=Double.MAX_VALUE;
    private Vec3 middle;
    private int group;
    /** BIRDS-NESTS 2.7. The walk to its own slot in the huddle (or round its rim): a point, not the middle. */
    private Spots.Approach approach;
    /** How long a bird that is getting no nearer the middle stands where it is before it tries again: the birds in a
     *  packed huddle are not pushed aside, so one on the rim that walks at them only presses, and pressing is standing. */
    public static final int NO_NEARER=20,STAND_AWHILE=60;

    /** @param look how far it counts its own kind as part of the huddle.
     *  @param spacing how close to its neighbours it presses, in blocks. */
    public HuddleGoal(PathfinderMob mob,double speed,double look,double spacing) {this(mob,speed,look,spacing,START,HOLD,0);}
    /** pkg/penguin2. A huddle with its own cold to start and hold at, and a SWIRL: the emperor's. An emperor huddle is not
     *  a knot that stands; it is a slowly TURNING MASS, because the birds on the windward edge, which are the coldest,
     *  walk round its flank to the lee and press in there, and the whole of it creeps round and downwind over an hour.
     *  So a bird on the outside of a swirling huddle does not walk straight for the middle: it walks for the point a
     *  {@code swirl} of a radian further round the huddle from where it stands, and a little in -- which, done by every
     *  bird on the rim at once, is the rotation.
     *  @param swirl how far round the huddle an outside bird aims, radians; 0 for a huddle that simply packs. */
    public HuddleGoal(PathfinderMob mob,double speed,double look,double spacing,float start,float hold,double swirl) {
        if(!(mob instanceof Huddler h)) throw new IllegalArgumentException(mob+" does not huddle");
        this.mob=mob;this.huddler=h;this.speed=speed;this.look=look;this.spacing=spacing;
        this.start=start;this.hold=hold;this.swirl=swirl;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(think>0) {think--;return false;}
        think=MobBehaviour.SEARCH_EVERY+mob.getRandom().nextInt(10);
        if(!huddler.canHuddle()||huddler.chill()<start) return false;
        read();
        return group>=2;
    }
    @Override public boolean canContinueToUse() {
        return huddler.canHuddle()&&huddler.chill()>=hold&&group>=2;
    }
    @Override public void start() {huddler.huddling(true);shuffle=0;}
    @Override public void stop() {huddler.huddling(false);approach=null;mob.getNavigation().stop();middle=null;}

    /** Where one huddling bird goes, pure: its golden-angle slot in the packed knot round {@code middle}, by its rank in
     *  UUID order (a spiral, so the first birds are in the middle and the rest ring them), pushed off any bird on it.
     *  Was the middle itself, which stacked every bird on one point. {@code others} excludes {@code self}. */
    static Vec3 huddleSlot(UUID self,Vec3 middle,List<Spots.Kin> others,double spacing) {
        return Spots.slot(self,middle,others,spacing);
    }
    @Override public void tick() {
        if(++shuffle%THINK_EVERY==0) read();
        if(middle==null) return;
        mob.getLookControl().setLookAt(middle.x,mob.getEyeY(),middle.z,10,mob.getMaxHeadXRot());
        double toMiddle=Math.sqrt(mob.distanceToSqr(middle.x,mob.getY(),middle.z));
        // PRESSED AGAINST THE RIM: no nearer the middle in a second of trying, it stands and waits its turn.
        if(waited>0) {waited--;approach=null;mob.getNavigation().stop();return;}
        if(shuffle%NO_NEARER==0) {
            if((mob.getNavigation().isInProgress()||approach!=null&&approach.state()==Spots.State.MOVING)&&toMiddle>closest-.2) {waited=STAND_AWHILE;closest=Double.MAX_VALUE;approach=null;mob.getNavigation().stop();return;}
            closest=toMiddle;
        }
        // How big a knot this many birds make when they are packed, and whether this one is pressed already.
        double packed=spacing*Math.sqrt(group+1)*.55;
        if(toMiddle>packed&&nearest()>spacing) {
            if(shuffle%8==0) {
                var others=new ArrayList<Spots.Kin>();
                for(var e:nearestKin) others.add(new Spots.Kin(e.getUUID(),e.position()));
                approach=Spots.approach(mob,huddleSlot(mob.getUUID(),middle,others,spacing),speed);
            }
        } else if(swirl>0&&group>=3&&toMiddle>packed*.5) {
            // ON THE RIM OF A TURNING HUDDLE: round the flank and a little in, slowly, every second or so.
            if(shuffle%20==0) {
                double dx=mob.getX()-middle.x,dz=mob.getZ()-middle.z,c=Math.cos(swirl),s=Math.sin(swirl),in=.9;
                approach=Spots.approach(mob,new Vec3(middle.x+(dx*c-dz*s)*in,mob.getY(),middle.z+(dx*s+dz*c)*in),speed*.6);
            }
        } else {approach=null;mob.getNavigation().stop();}
        if(approach!=null) approach.tick();
    }
    /** The group round it, and its middle. */
    private void read() {
        List<Entity> kin=mob.level().getEntities(mob,mob.getBoundingBox().inflate(look),
                e->e.getType()==mob.getType()&&e.isAlive()&&!e.isInWater());
        group=kin.size();
        if(group==0) {middle=null;return;}
        double x=mob.getX(),z=mob.getZ();
        for(var e:kin) {x+=e.getX();z+=e.getZ();}
        middle=new Vec3(x/(group+1),mob.getY(),z/(group+1));
        nearestKin=kin;
    }
    private List<Entity> nearestKin=List.of();
    private double nearest() {
        double best=Double.MAX_VALUE;
        for(var e:nearestKin) best=Math.min(best,e.distanceTo(mob));
        return best;
    }
}
