package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R304. REARING AGAINST A TRUNK AND RUBBING IT, OR RAKING IT WITH THE CLAWS -- AND LEAVING THE TREE AS IT WAS.
 *
 *  Asked for from play of the brown bear: "let it scratch trees (dont change the block and dont have it only do this)".
 *  A back rub changes NOTHING in the world. A claw RAKE (the claw-sharpening animation) now strips the log: on its third
 *  strike the log the animal is raking becomes its stripped form, once a sharpening and only while {@code mob_griefing}
 *  is on ({@link BarkStrip}); every strike throws bark chips and plays the animal's scratch. It is ONE behaviour in a
 *  set: it runs at most once every {@code rest} ticks, for a few seconds, and only when the animal has nothing better to
 *  do.
 *
 *  <h2>The same tree</h2>
 *  R304: "it returns to the same tree". The tree is the animal's, through {@link MobBehaviour.Keeps}, saved with it, so a
 *  player who watches a bear rub a trunk once knows where to wait. A kept tree is only given up when it is gone or the
 *  animal has wandered past {@link #FAR} of it, and a new one is looked for as expanding shells: a standing trunk at
 *  least {@link #TRUNK} logs tall, with room beside it for the animal to stand.
 *
 *  <h2>Two ways of doing it</h2>
 *  {@link MobBehaviour.Doing#RUB}: the animal turns its BACK to the trunk and rears onto it, so its shoulders and back
 *  work up and down the bark -- the thing bears are filmed doing. {@link MobBehaviour.Doing#MARK}: it faces the trunk,
 *  rears, and rakes it with its forepaws. A visit is one or the other, chosen as it arrives, so the same tree is not
 *  worked the same way every time.
 *
 *  <h2>Cheap</h2>
 *  A search only when the animal wants to rub and has no tree, as shells out to {@link #RANGE}; nothing at all between
 *  visits except a clock comparison. */
public final class RubTreeGoal extends Goal {
    /** How far it looks for a tree, how far from its kept tree it will walk back to it, and how tall a trunk must be. */
    public static final int RANGE=20,FAR=40,TRUNK=3;
    /** How long a visit takes at the bark, shortest and longest, in ticks. */
    public static final int SHORTEST=120,LONGEST=200;
    /** How close to the trunk counts as against it, in blocks from the trunk's centre: the model's rear closes the
     *  last of it. At 1.45 a bear stopping half a block short of the stand -- which navigation does -- walked at the
     *  tree until it gave up, and rubbed a tree one visit in ten. */
    public static final double AGAINST=2.1;
    /** One visit in this many is a claw rake facing the trunk; the rest are a back rub. */
    public static final int RAKE_ONE_IN=3;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    /** Whether the animal would rub a tree now: its own mood, gated by the animal. */
    private final BooleanSupplier willing;
    /** Ticks between visits, measured from the end of the last one. */
    private final int rest;
    private BlockPos tree,stand;
    private boolean rake;
    private int timer,length,walking,failed;
    private long last=Long.MIN_VALUE/2;

    public RubTreeGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                       BooleanSupplier willing,int rest) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.willing=willing;this.rest=rest;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    /** Whether it is against the bark right now, rather than walking to it. */
    public boolean atTheTree() {return tree!=null&&stand!=null&&timer>0;}

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()) return false;
        if(mob.tickCount-last<rest) return false;
        if(!willing.getAsBoolean()) {last=mob.tickCount-rest+100;return false;}
        var level=mob.level();
        tree=keeps.kept();
        if(tree==null||!trunk(level,tree)||!tree.closerThan(mob.blockPosition(),FAR)) {
            tree=find();
            if(tree==null) {last=mob.tickCount-rest/2;return false;}
            keeps.keep(tree);
        }
        stand=reachableStand(tree);
        if(stand==null) {
            // A kept tree the animal cannot get to any more is given up, so the next visit looks for another.
            keeps.keep(null);
            last=mob.tickCount-rest/2;
            return false;
        }
        return true;
    }
    /** The side of the trunk the animal can actually walk to, trying the nearest first: a path is asked for once a
     *  visit, which is what stops a bear walking at a tree across a gap it cannot pass. */
    private BlockPos reachableStand(BlockPos base) {
        var first=standBeside(base);
        if(first==null) return null;
        var path=mob.getNavigation().createPath(first,1);
        if(path!=null&&path.canReach()) return first;
        for(var side:Direction.Plane.HORIZONTAL) {
            var at=base.relative(side);
            if(at.equals(first)||!standable(at)) continue;
            path=mob.getNavigation().createPath(at,1);
            if(path!=null&&path.canReach()) return at;
        }
        return null;
    }
    private boolean standable(BlockPos feet) {
        var level=mob.level();
        var floor=level.getBlockState(feet.below());
        return floor.isSolid()&&!floor.is(BlockTags.LOGS)&&level.getFluidState(feet).isEmpty()
                &&level.getBlockState(feet).getCollisionShape(level,feet).isEmpty()
                &&level.getBlockState(feet.above()).getCollisionShape(level,feet.above()).isEmpty();
    }
    @Override public boolean canContinueToUse() {
        return tree!=null&&stand!=null&&walking<400&&failed<3&&(timer==0||timer<length)&&trunk(mob.level(),tree)
                &&mob.getLastHurtByMob()==null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;walking=0;failed=0;
        rake=mob.getRandom().nextInt(RAKE_ONE_IN)==0;
        // A rake is the claw-sharpening animation, 160 ticks with its five strikes on fixed ticks: it runs exactly that
        // long so the game's beats (sound, chips, the bark coming off) land on the paw. A rub keeps its own length.
        length=rake?BarkStrip.RAKE_LENGTH:SHORTEST+mob.getRandom().nextInt(LONGEST-SHORTEST+1);
        mob.getNavigation().moveTo(stand.getX()+.5,stand.getY(),stand.getZ()+.5,speed);
    }
    @Override public void stop() {
        last=mob.tickCount;timer=0;tree=null;stand=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(tree==null||stand==null) return;
        double cx=tree.getX()+.5,cz=tree.getZ()+.5;
        double dx=mob.getX()-cx,dz=mob.getZ()-cz;
        if(timer==0&&dx*dx+dz*dz>AGAINST*AGAINST) {
            walking++;
            mob.getLookControl().setLookAt(cx,tree.getY()+1,cz);
            if(mob.getNavigation().isDone()&&!mob.getNavigation().moveTo(stand.getX()+.5,stand.getY(),stand.getZ()+.5,speed))
                failed++;
            return;
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
        // FACING: to the trunk for a rake, away from it for a rub, so the back is what goes on the bark.
        float toTree=(float)(Math.atan2(cz-mob.getZ(),cx-mob.getX())*(180/Math.PI))-90;
        float yaw=rake?toTree:toTree+180;
        mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
        busy.setDoing(rake?MobBehaviour.Doing.MARK:MobBehaviour.Doing.RUB);
        busy.setDoingPhase(timer/(float)length);
        timer++;
        var level=(ServerLevel)mob.level();
        double hx=cx+dx*.45,hz=cz+dz*.45;
        if(rake) {
            // CLAW SHARPENING: on each of the five strikes the animal's scratch plays and chips fly; on the third the
            // bark comes off the log it is raking (BarkStrip: mob_griefing permitting, once a sharpening).
            int strike=BarkStrip.rakeBetween(timer-1,timer);
            if(strike>=0) {
                BarkStrip.rake(level,tree,strike,hx,hz);
                onRake.accept(strike);
            }
            return;
        }
        // A back rub: the knock on the beat the animation works the bark at, and a few flakes of the bark's own texture
        // where the animal is against it. The tree is not changed.
        var bark=level.getBlockState(tree.above());
        if(timer%16==0) {
            level.playSound(null,tree,SoundEvents.WOOD.stepSound().orElseThrow().value(),SoundSource.NEUTRAL,.45F,.6F+mob.getRandom().nextFloat()*.1F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bark),hx,tree.getY()+1.2,hz,
                    3,.15,.35,.15,.02);
        }
    }

    /** Called with the strike number (0-4) on every strike of a claw sharpening: the animal supplies its scratch sound. */
    private java.util.function.IntConsumer onRake=strike->{};
    public RubTreeGoal onRake(java.util.function.IntConsumer onRake) {this.onRake=onRake;return this;}

    /** A standing trunk: logs, TRUNK tall, rooted in the ground rather than a log lying on it. */
    private static boolean trunk(net.minecraft.world.level.LevelReader level,BlockPos base) {
        for(int up=0;up<TRUNK;up++) if(!level.getBlockState(base.above(up)).is(BlockTags.LOGS)) return false;
        var under=level.getBlockState(base.below());
        return !under.is(BlockTags.LOGS)&&under.isSolid();
    }

    /** Where to stand against the trunk: the open side nearest the animal, with ground under it and room to rear. */
    private BlockPos standBeside(BlockPos base) {
        var level=mob.level();
        BlockPos best=null;double closest=Double.MAX_VALUE;
        for(var side:Direction.Plane.HORIZONTAL) {
            var at=base.relative(side);
            // Up or down a step to the ground beside the trunk.
            for(int dy=-1;dy<=1;dy++) {
                var feet=at.above(dy);
                BlockState floor=level.getBlockState(feet.below());
                if(!floor.isSolid()||floor.is(BlockTags.LOGS)) continue;
                if(!level.getBlockState(feet).getCollisionShape(level,feet).isEmpty()) continue;
                if(!level.getBlockState(feet.above()).getCollisionShape(level,feet.above()).isEmpty()) continue;
                if(!level.getFluidState(feet).isEmpty()) continue;
                double d=feet.distToCenterSqr(mob.position());
                if(d<closest) {closest=d;best=feet;}
                break;
            }
        }
        return best;
    }

    /** The nearest standing trunk, as expanding shells out from the animal. Found once and then kept. */
    private BlockPos find() {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=2;r<=RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-3;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.getBlockState(cursor).is(BlockTags.LOGS)) continue;
                    // Down to the root of the trunk, so the kept position is its foot.
                    var base=cursor.immutable();
                    for(int down=0;down<4&&level.getBlockState(base.below()).is(BlockTags.LOGS);down++) base=base.below();
                    if(trunk(level,base)&&standBeside(base)!=null) return base;
                }
            }
        }
        return null;
    }
}
