package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** BIRDS-NESTS 2.5 (BN-11). CHICKS THAT STAY OR FOLLOW.
 *
 *  <ul>
 *  <li><b>NESTLING</b> (altricial): until it can fly (age above {@link #FLIES_AT}) the chick is PINNED at its pin point
 *      ({@link #pin}): inside the cavity just behind the mouth for a hollow or a burrow, on the lip of a wall cup, on the top
 *      of a platform, scrape, ledge or mound. Pinned there is no gravity ({@link #gravity}), no navigation, it is not pushable
 *      and not in a wall, and its position is set back to the pin whenever it has drifted more than {@link #TOLERANCE}
 *      ({@link #hold}). It begs when a parent is within 8 and crouches 60 ticks when an intruder is within 6. This is the
 *      woodpecker's {@code inHole} generalised to every nest kind.</li>
 *  <li><b>FOLLOW</b> (precocial): chicks follow the mother at a SLOT behind her ({@link #followPoint}: spacing .6, the rank
 *      from UUID order) so ducklings string out in a line on water and land and never stack on her block; flamingo chicks
 *      walk to a creche ({@link #creche}).</li>
 *  <li><b>{@link #fallSafe}</b>: no chick takes fall damage.</li>
 *  </ul>
 *  The deciding parts are pure so they are tested without a world; the goals only apply them. */
public final class Brood {
    private Brood() {}

    /** A chick can fly (and the pin releases) above this age: -36000 at hatching, 1.5 days of growing, the last third free. */
    public static final int FLIES_AT=-12000;
    /** How far a pinned chick may drift before it is set back. */
    public static final double TOLERANCE=.05;
    public static final int CROUCH_TICKS=60;
    public static final double ALARM_RADIUS=6,BEG_RADIUS=8;
    /** The follow spacing along the mother's trail. */
    public static final double FOLLOW_SPACING=.6;
    /** The hen's freeze, as an act code (ptarmigan): chicks crouch with her. */
    public static final byte HEN_FREEZE=120;

    // ---------------------------------------------------------------- fall damage, pins and gravity

    /** True for every baby and false for adults. */
    public static boolean fallSafe(boolean baby) {return baby;}
    public static boolean fallSafe(Mob mob) {return fallSafe(mob instanceof AgeableMob a&&a.isBaby());}

    /** Whether a chick of this age is still pinned to its nest. */
    public static boolean pinned(int age) {return age<=FLIES_AT;}
    /** Pinned chicks fall and float not at all. */
    public static double gravity(boolean pinned,double base) {return pinned?0:base;}

    /** Where a pinned chick is held, and the way it faces (out of the nest). */
    public record Pin(Vec3 point,float yaw) {}

    /** The pin of the chick of rank {@code rank} at a nest of kind {@code kind} at {@code pos}. {@code facing} is the mouth or
     *  wall direction where the kind has one; for a hollow {@code mouth} and {@code floor} (blocks above the block's bottom)
     *  come from {@link TreeHollowBlock#mouth} and {@link TreeHollowBlock#floor}. Several chicks of one nest share it by a
     *  small spiral offset so they do not stack. */
    public static Pin pin(BirdNestBlock.Kind kind,BlockPos pos,Direction facing,Vec3 mouth,double floor,int rank) {
        double ang=rank*2.399963,rad=rank==0?0:.07+.06*Math.sqrt(rank);
        double ox=Math.cos(ang)*rad,oz=Math.sin(ang)*rad;
        double cx=pos.getX()+.5,cz=pos.getZ()+.5;
        Direction f=facing==null?Direction.NORTH:facing;
        switch(kind) {
            case HOLLOW->{
                // Inside the cavity just behind the mouth, facing out (the woodpecker's rule).
                double mx=mouth!=null?mouth.x:cx+f.getStepX()*.5,mz=mouth!=null?mouth.z:cz+f.getStepZ()*.5;
                double lat=(rank%2==0?1:-1)*Math.min(.12,rank*.04);
                return new Pin(new Vec3(mx-f.getStepX()*.30+(f.getStepZ()!=0?lat:0),pos.getY()+floor,mz-f.getStepZ()*.30+(f.getStepX()!=0?lat:0)),f.toYRot());
            }
            case BURROW->{
                if(facing==Direction.UP||facing==null) return new Pin(new Vec3(cx+ox,pos.getY()+1.0,cz+oz),f.toYRot());
                return new Pin(new Vec3(cx+f.getStepX()*.30+ox*(f.getStepX()!=0?0:1),pos.getY()+.19,cz+f.getStepZ()*.30+oz*(f.getStepZ()!=0?0:1)),f.toYRot());
            }
            case WALL->{
                // The wall the cup is glued to is FACING; the lip is the open half, away from it.
                return new Pin(new Vec3(cx-f.getStepX()*.30+ox*(f.getStepX()!=0?0:1),pos.getY()+.3,cz-f.getStepZ()*.30+oz*(f.getStepZ()!=0?0:1)),f.getOpposite().toYRot());
            }
            default->{
                double top=switch(kind) {case CUP,MOUND->5.0/16;case SCRAPE->2.0/16;case PLATFORM->4.0/16;default->3.0/16;};
                return new Pin(new Vec3(cx+ox,pos.getY()+top,cz+oz),f.toYRot());
            }
        }
    }

    /** The pin of a chick at the nest block {@code nest} in the live level, or null when there is no nest block there. */
    public static Pin pinAt(LevelReader level,BlockPos nest,int rank) {
        return pinFor(level.getBlockState(nest),nest,rank);
    }
    private static Pin pinFor(BlockState state,BlockPos nest,int rank) {
        if(state.getBlock() instanceof TreeHollowBlock) {
            return pin(BirdNestBlock.Kind.HOLLOW,nest,state.getValue(TreeHollowBlock.FACING),TreeHollowBlock.mouth(nest,state),TreeHollowBlock.floor(state),rank);
        }
        if(state.getBlock() instanceof BirdBurrowBlock) {
            return pin(BirdNestBlock.Kind.BURROW,nest,state.getValue(BirdBurrowBlock.FACING),null,0,rank);
        }
        if(state.getBlock() instanceof WallNestBlock) {
            return pin(BirdNestBlock.Kind.WALL,nest,state.getValue(WallNestBlock.FACING),null,0,rank);
        }
        if(state.getBlock() instanceof BirdNestBlock) {
            return pin(state.getValue(BirdNestBlock.KIND),nest,null,null,0,rank);
        }
        return null;
    }

    /** One tick of holding a pin: the position it ends the tick on. Within the tolerance it is left alone; past it, it is the
     *  pin. */
    public static Vec3 hold(Vec3 position,Vec3 pin) {
        return position.distanceTo(pin)>TOLERANCE?pin:position;
    }

    // ---------------------------------------------------------------- the chick's side of the contract

    /** What a chick entity gives the goals. Every field is a transient render flag; nothing here is saved. */
    public interface Chick {
        /** The pinned point, or null when it is free. */
        Vec3 pinPoint();
        void setPin(Pin pin);
        /** Whether it is begging (a parent within 8). */
        void beg(boolean begging);
        /** Crouch ticks left; the model reads it. */
        int crouch();
        void setCrouch(int ticks);
        /** A little hop in place (a visual bob; no move). */
        default void bob() {}
        /** Whether its kind is raised by FOLLOW (precocial). */
        default boolean precocial() {return false;}
    }

    /** Crouch ticks to set when something that is an intruder comes within {@link #ALARM_RADIUS}. */
    public static int alarm(boolean intruderNear) {return intruderNear?CROUCH_TICKS:0;}

    // ---------------------------------------------------------------- precocial: the line behind the mother

    /** Where a duckling aims: behind the mother (against {@code heading}) by .8 plus one {@link #FOLLOW_SPACING} per rank, with
     *  a small alternating sideways stagger, so the brood strings out in a line and no two sit within .5 of each other.
     *  {@code brood} are the other chicks (their ids order the ranks). */
    public static Vec3 followPoint(UUID self,List<UUID> brood,Vec3 mother,Vec3 heading) {
        int rank=0;
        for(var b:brood) if(!b.equals(self)&&b.compareTo(self)<0) rank++;
        double hx=heading.x,hz=heading.z,len=Math.sqrt(hx*hx+hz*hz);
        if(len<1e-6) {hx=1;hz=0;len=1;}
        hx/=len;hz/=len;
        double back=.8+FOLLOW_SPACING*rank;
        double side=(rank%2==0?1:-1)*.18;
        return new Vec3(mother.x-hx*back-hz*side,mother.y,mother.z-hz*back+hx*side);
    }

    /** A creche centre for the flamingo colony: the colony's centroid, jittered a little per chick so the group is not a
     *  point, held for an epoch of 400 ticks. */
    public static Vec3 creche(List<Vec3> colony,UUID self,long gameTime) {
        if(colony.isEmpty()) return null;
        double x=0,y=0,z=0;
        for(var c:colony) {x+=c.x;y+=c.y;z+=c.z;}
        int n=colony.size();
        long h=BirdRoutine.mix(self.getLeastSignificantBits()+gameTime/400);
        double a=(h&0xFFFF)/65535.0*Math.PI*2,d=1.0+((h>>>16)&0xFFFF)/65535.0*1.5;
        return new Vec3(x/n+Math.cos(a)*d,y/n,z/n+Math.sin(a)*d);
    }

    // ---------------------------------------------------------------- the goals

    private static boolean dangerNear(PathfinderMob mob) {
        var pred=BirdBehaviour.intruder(mob);
        var near=mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(ALARM_RADIUS),e->e!=mob&&pred.test(e)&&e.distanceTo(mob)<=ALARM_RADIUS);
        return !near.isEmpty();
    }

    /** NESTLING: pins the chick on its nest until it can fly. Run on the server only. */
    public static final class NestlingGoal extends Goal {
        private final PathfinderMob mob;
        private final Chick chick;
        private Pin pin;
        private BlockPos nest;
        private BlockState support;
        private int beat;

        public <T extends PathfinderMob&Chick> NestlingGoal(T mob) {
            this(mob,mob);
        }
        /** For a chick whose class cannot itself be a {@link Chick} (the {@code PerchBird} birds have their own {@code crouch()}): the mob
         *  and the view of it the goal drives. */
        public NestlingGoal(PathfinderMob mob,Chick chick) {
            this.mob=mob;this.chick=chick;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
        }
        private int age() {return mob instanceof AgeableMob a?a.getAge():0;}
        private int rank() {return (int)Math.floorMod(mob.getUUID().getLeastSignificantBits(),4L);}
        private boolean validHollow(BlockState state,BlockPos pos) {
            if(!(state.getBlock() instanceof TreeHollowBlock)) return true;
            // Hollow chicks hatch inside, never above the solid roof. A spent clutch keeps its bed and species.
            // A player deposit can reuse the species property, so the lining must still be present too.
            return pos.getY()==mob.getBlockY()&&Nests.finished(state)&&mob instanceof BirdBehaviour.Nester bird
                    &&state.getValue(TreeHollowBlock.SPECIES)==bird.kind().species();
        }
        @Override public boolean canUse() {
            if(!(mob instanceof AgeableMob a)||!a.isBaby()||!pinned(age())||chick.precocial()) return false;
            if(--beat>0) return false;
            beat=10;
            if(!free()||!mob.level().hasChunkAt(mob.blockPosition())) return false;
            for(var p:new BlockPos[]{mob.blockPosition(),mob.blockPosition().below(),mob.blockPosition().above()}) {
                var state=mob.level().getBlockState(p);
                if(!validHollow(state,p)) continue;
                var found=pinFor(state,p,rank());
                if(found!=null) {nest=p;support=state;pin=found;return true;}
            }
            return false;
        }
        private boolean free() {return mob.isAlive()&&!mob.isPassenger()&&!mob.isLeashed();}
        @Override public boolean canContinueToUse() {
            // Allow local drift and the one-block vertical search, never transport back to a distant nest.
            if(pin==null||!pinned(age())||!free()||mob.position().distanceToSqr(pin.point())>4
                    ||!mob.level().hasChunkAt(nest)) return false;
            // The pin can be above a burrow. Check its actual support and tolerate clutch changes.
            var state=mob.level().getBlockState(nest);
            if(!validHollow(state,nest)) return false;
            if(state!=support) {
                if(state.getBlock()!=support.getBlock()||!pin.equals(pinFor(state,nest,rank()))) return false;
                support=state;
            }
            return true;
        }
        @Override public void start() {chick.setPin(pin);mob.getNavigation().stop();}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            mob.getNavigation().stop();
            mob.setDeltaMovement(Vec3.ZERO);
            var at=hold(mob.position(),pin.point());
            if(at!=mob.position()) mob.setPos(at.x,at.y,at.z);
            mob.setYRot(pin.yaw());mob.yBodyRot=pin.yaw();mob.yHeadRot=pin.yaw();
            if(mob.tickCount%10==0) {
                var parents=mob.level().getEntitiesOfClass(mob.getClass(),mob.getBoundingBox().inflate(BEG_RADIUS),m->m!=mob&&m.isAlive()&&!(m instanceof AgeableMob a&&a.isBaby()));
                chick.beg(!parents.isEmpty());
                int c=alarm(dangerNear(mob));
                if(c>0) chick.setCrouch(c);
                if(mob.getRandom().nextInt(8)==0) chick.bob();
            }
            if(chick.crouch()>0) chick.setCrouch(chick.crouch()-1);
        }
        @Override public void stop() {
            if(chick.pinPoint()!=null) chick.setCrouch(0);
            chick.setPin(null);chick.beg(false);
            pin=null;nest=null;support=null;
        }
    }

    /** FOLLOW: the chick keeps its slot behind the mother (or walks to the creche). */
    public static final class FollowGoal extends Goal {
        private final PathfinderMob mob;
        private final Chick chick;
        private final boolean creche;
        private PathfinderMob mother;
        private Spots.Approach walk;
        private int beat;

        public <T extends PathfinderMob&Chick> FollowGoal(T mob,boolean creche) {
            this.mob=mob;this.chick=mob;this.creche=creche;
            setFlags(EnumSet.of(Flag.MOVE));
        }
        private List<PathfinderMob> adults() {
            return mob.level().getEntitiesOfClass(mob.getClass(),mob.getBoundingBox().inflate(16,6,16),
                    m->m!=mob&&m.isAlive()&&!(m instanceof AgeableMob a&&a.isBaby())).stream().map(m->(PathfinderMob)m).toList();
        }
        @Override public boolean canUse() {
            if(!(mob instanceof AgeableMob a)||!a.isBaby()||!chick.precocial()) return false;
            if(--beat>0) return false;
            beat=10;
            var adults=adults();
            if(adults.isEmpty()) return false;
            mother=null;double bd=Double.MAX_VALUE;
            for(var m:adults) {
                // A hen (the other sex of the male) is the mother; any adult will do when none is.
                double d=m.distanceToSqr(mob)-(m instanceof BirdBehaviour.Nester n&&!n.male()?64:0);
                if(d<bd) {bd=d;mother=m;}
            }
            return mother!=null;
        }
        @Override public boolean canContinueToUse() {return mother!=null&&mother.isAlive()&&mob.distanceToSqr(mother)<24*24;}
        @Override public void start() {walk=null;beat=0;}
        @Override public void tick() {
            if(chick.crouch()>0) {
                chick.setCrouch(chick.crouch()-1);
                mob.getNavigation().stop();
                return;
            }
            if(mob.tickCount%10==0) {
                if(mother instanceof BirdBehaviour.Nester n&&n.act()==HEN_FREEZE||alarm(dangerNear(mob))>0) {chick.setCrouch(CROUCH_TICKS);return;}
            }
            if(walk!=null&&walk.tick()==Spots.State.MOVING&&mob.tickCount%20!=0) return;
            Vec3 target;
            if(creche) {
                var colony=new ArrayList<Vec3>();
                for(var m:adults()) colony.add(m.position());
                target=creche(colony,mob.getUUID(),mob.level().getGameTime());
                if(target==null) return;
            } else {
                var brood=new ArrayList<UUID>();
                for(var m:mob.level().getEntitiesOfClass(mob.getClass(),mother.getBoundingBox().inflate(10,4,10),m->m.isAlive()&&m instanceof AgeableMob a&&a.isBaby())) brood.add(m.getUUID());
                var heading=mother.getDeltaMovement();
                if(heading.horizontalDistanceSqr()<1e-4) heading=Vec3.directionFromRotation(0,mother.getYRot());
                target=followPoint(mob.getUUID(),brood,mother.position(),heading);
            }
            if(mob.position().distanceTo(target)<.35) {mob.getNavigation().stop();return;}
            walk=Spots.approach(mob,target,1.15);
        }
        @Override public void stop() {mother=null;walk=null;mob.getNavigation().stop();}
    }
}
