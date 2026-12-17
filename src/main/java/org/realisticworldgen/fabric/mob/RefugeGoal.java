package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R296 and anything in the water that a bigger thing in the water eats: RUN FOR THE SHALLOWS. A sea otter from an
 *  orca, a seal or a penguin from a leopard seal, a fish shoal from a porpoise.
 *
 *  An orca can go anywhere an otter can in open water and is far faster, so open water is not an escape. What an orca
 *  cannot do is follow into water shallower than itself or up onto a rock -- so a raft that sees one heads inshore, into
 *  water a block or two deep or out onto the nearest haul-out, and waits there, alert, until the thing has gone. That is
 *  this goal: the refuge is the nearest shallow or dry column, searched in rings out from the animal and weighted AWAY
 *  from the threat, and the animal stays at it, alarmed, for as long as the threat is near and a while after.
 *
 *  THE ALARM SPREADS. The first of a raft to see the thing warns every one of its kind in reach ({@link Warned}), so the
 *  raft goes together -- which is what actually happens, and what makes a player watching from a boat notice the orca
 *  before they see it.
 *
 *  Cheap: one box query every ten ticks while nothing is near; the block search runs once, when the goal starts. */
public class RefugeGoal extends Goal {
    /** An animal that can be told by its own kind that something is coming. */
    public interface Warned {
        void warn(Entity threat);
        /** The threat it has been told of, if it is still fresh; null otherwise. */
        Entity warnedOf();
    }

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed,radius;
    private final int shallow,reach,calm;
    private final Predicate<Entity> feared;
    private Entity threat;
    private BlockPos refuge;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a jittered point of the refuge cell. */
    private Spots.Approach approach;
    private int look,quiet,repath;
    /** MORE FAUNA MF-B11: ticks between two looks for the thing to flee (10 for the sea otter and every older user; the beluga asks 20). */
    private int every=10;
    /** Looks made so far (a test reads it; the world never does). */
    private int looks;

    /** @param radius how near the thing has to come, blocks.
     *  @param shallow the deepest water that counts as refuge, blocks.
     *  @param reach how far it will look for refuge, blocks.
     *  @param calm how many ticks it stays alert once the thing has gone. */
    public RefugeGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,double radius,int shallow,int reach,int calm,
            Predicate<Entity> feared) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.radius=radius;this.shallow=shallow;this.reach=reach;this.calm=calm;
        this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    /** MORE FAUNA MF-B11: look for the threat once in this many ticks (default 10, so the sea otter is unchanged; every MF Mind animal
     *  asks at most once in 20). */
    public RefugeGoal every(int ticks) {this.every=Math.max(1,ticks);return this;}
    /** How many times it has looked for a threat. */
    public int looks() {return looks;}

    @Override public boolean canUse() {
        if(look>0) {look--;return false;}
        look=every;looks++;
        threat=MobBehaviour.nearest(mob,radius,feared);
        if(threat==null&&mob instanceof Warned warned) {
            var told=warned.warnedOf();
            if(told!=null&&told.isAlive()&&told.distanceToSqr(mob)<radius*radius*2.25) threat=told;
        }
        if(threat==null) return false;
        refuge=findRefuge();
        return true;
    }
    /** A shallow or dry column near, away from the threat, chosen LOOSELY ({@link LooseSpots#shallowRefuge}): the columns of the
     *  nearest rings (random start), one by softmax over how near and how far from the thing it is, three to a cell. Was the
     *  single best of the first ring that had one: a whole raft went to one block. */
    private BlockPos findRefuge() {
        var level=mob.level();
        var at=mob.blockPosition();
        double ax=mob.getX()-threat.getX(),az=mob.getZ()-threat.getZ(),a=Math.max(.01,Math.sqrt(ax*ax+az*az));
        ax/=a;az/=a;
        var cursor=new BlockPos.MutableBlockPos();
        return LooseSpots.shallowRefuge(at,reach,ax,az,mob.getRandom(),c->{
            int depth=depthAt(level,cursor,c.getX(),c.getY(),c.getZ());
            return depth>=0&&depth<=shallow;
        },Spots.Claims.of(level),mob.getUUID(),level.getGameTime());
    }
    /** Blocks of water standing in a column at the animal's own level (0 for dry ground beside the water), or -1 for a
     *  column that is neither -- a cliff, or water too deep to count. */
    private int depthAt(net.minecraft.world.level.LevelReader level,BlockPos.MutableBlockPos cursor,int x,int y,int z) {
        cursor.set(x,y+1,z);
        if(level.getFluidState(cursor).is(FluidTags.WATER)) cursor.move(0,1,0);
        // Find the top of the water or the ground at this column, within a block or two of the animal.
        for(int up=0;up<2&&!level.getBlockState(cursor).isAir();up++) cursor.move(0,1,0);
        if(!level.getBlockState(cursor).isAir()) return -1;
        int depth=0;
        cursor.move(0,-1,0);
        while(depth<=shallow+1&&level.getFluidState(cursor).is(FluidTags.WATER)) {depth++;cursor.move(0,-1,0);}
        if(depth>shallow) return -1;
        return level.getBlockState(cursor).isFaceSturdy(level,cursor,net.minecraft.core.Direction.UP)?depth:-1;
    }

    @Override public boolean canContinueToUse() {return threat!=null&&quiet<calm;}
    @Override public void start() {
        quiet=0;repath=0;
        approach=refuge==null?null:Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(mob.level()),refuge,mob.getRandom(),LooseSpots.POINT_R,p->true),speed);
        busy.setDoing(MobBehaviour.Doing.ALARM);
        // The first to see it tells the rest.
        for(var e:mob.level().getEntities(mob,mob.getBoundingBox().inflate(radius),
                e->e instanceof Warned&&e instanceof PathfinderMob m&&MobBehaviour.sameKind(mob,m)))
            ((Warned)e).warn(threat);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(threat==null) return;
        boolean near=threat.isAlive()&&threat.distanceToSqr(mob)<radius*radius*1.7;
        quiet=near?0:quiet+1;
        mob.getLookControl().setLookAt(threat,20,20);
        if(refuge==null) {
            // Nowhere shallow in reach: at least put water between it and the thing.
            if(--repath<=0) {
                repath=20;
                double ax=mob.getX()-threat.getX(),az=mob.getZ()-threat.getZ(),a=Math.max(.01,Math.sqrt(ax*ax+az*az));
                Spots.approach(mob,new net.minecraft.world.phys.Vec3(mob.getX()+ax/a*8,mob.getY(),mob.getZ()+az/a*8),speed).tick();
            }
            return;
        }
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(refuge,LooseSpots.REFUGE,mob.getUUID(),mob.level().getGameTime());
        if(approach==null||approach.state()!=Spots.State.MOVING) {mob.getNavigation().stop();return;}
        approach.tick();
    }
    @Override public void stop() {
        busy.setDoing(MobBehaviour.Doing.IDLE);
        mob.getNavigation().stop();
        if(refuge!=null) Spots.Claims.of(mob.level()).release(refuge,LooseSpots.REFUGE,mob.getUUID());
        threat=null;refuge=null;approach=null;
    }
    /** What it is hiding from, or null. */
    public Entity threat() {return threat;}
}
