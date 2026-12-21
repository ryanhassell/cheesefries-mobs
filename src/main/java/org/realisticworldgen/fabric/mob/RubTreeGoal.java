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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R304. REARING AGAINST A TRUNK AND RUBBING IT, OR RAKING IT WITH THE CLAWS -- AND LEAVING THE TREE AS IT WAS.
 *
 *  The bear's five paw strikes throw a few particles from the existing bark. No block is written.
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
    /** Horizontal limit in addition to a grounded stance at the chosen side of the trunk. */
    public static final double AGAINST=2.1;
    /** One visit in this many is a claw rake facing the trunk; the rest are a back rub. */
    public static final int RAKE_ONE_IN=2;

    private final PathfinderMob mob;
    private boolean companion() {
        return mob instanceof net.minecraft.world.entity.TamableAnimal pet&&pet.isTame();
    }
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    /** Whether the animal would rub a tree now: its own mood, gated by the animal. */
    private final BooleanSupplier willing;
    private BooleanSupplier safe=()->true;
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

    /** Check safety throughout the visit without rerolling the animal's chance to start one. */
    public RubTreeGoal whileSafe(BooleanSupplier safe) {this.safe=safe;return this;}

    /** Whether it is against the bark right now, rather than walking to it. */
    public boolean atTheTree() {return tree!=null&&stand!=null&&timer>0;}

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()) return false;
        if(mob.tickCount-last<rest) return false;
        if(!safe.getAsBoolean()||!willing.getAsBoolean()) {last=mob.tickCount-rest+100;return false;}
        var level=mob.level();
        tree=keeps.kept();
        if(tree==null||!tree.closerThan(mob.blockPosition(),companion()?4:FAR)||!trunk(level,tree)) {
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
        if(atStand(first)) return first;
        var path=mob.getNavigation().createPath(first,0);
        if(path!=null&&path.canReach()) return first;
        for(var side:Direction.Plane.HORIZONTAL) {
            var at=base.relative(side);
            if(at.equals(first)||!standable(at)) continue;
            path=mob.getNavigation().createPath(at,0);
            if(path!=null&&path.canReach()) return at;
        }
        return null;
    }
    private boolean standable(BlockPos feet) {
        var level=mob.level();
        if(!level.isLoaded(feet)) return false;
        var floor=level.getBlockState(feet.below());
        return floor.isFaceSturdy(level,feet.below(),Direction.UP)&&!floor.is(BlockTags.LOGS)
                &&!mob.getType().isBlockDangerous(floor)&&roomToRear(level,feet);
    }
    /** The standing rig reaches about 38 model pixels, well above the walking hitbox. */
    static boolean roomToRear(BlockGetter level,BlockPos feet) {
        for(int h=0;h<3;h++) {
            var pos=feet.above(h);
            var state=level.getBlockState(pos);
            if(!state.getFluidState().isEmpty()||!state.getCollisionShape(level,pos).isEmpty())return false;
        }
        return true;
    }
    private boolean atStand(BlockPos feet) {
        return mob.onGround()&&mob.blockPosition().equals(feet)&&!mob.isInWater()&&!mob.isPassenger()&&!mob.isVehicle();
    }
    @Override public boolean canContinueToUse() {
        return tree!=null&&stand!=null&&walking<400&&failed<3&&(timer==0||timer<length)
                &&!LandStock.stocked(mob)&&safe.getAsBoolean()&&trunk(mob.level(),tree)
                &&standable(stand)&&(timer==0||atStand(stand))&&mob.getLastHurtByMob()==null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;walking=0;failed=0;
        rake=mob.getRandom().nextInt(RAKE_ONE_IN)==0;
        // A rake is the claw-sharpening animation, 160 ticks with its five strikes on fixed ticks: it runs exactly that
        // long so the game's beats (scratch and chips) land on the paw. A rub keeps its own length.
        length=rake?BarkStrip.RAKE_LENGTH:SHORTEST+mob.getRandom().nextInt(LONGEST-SHORTEST+1);
        if(!atStand(stand)) mob.getNavigation().moveTo(stand.getX()+.5,stand.getY(),stand.getZ()+.5,0,speed);
    }
    @Override public void stop() {
        last=mob.tickCount;timer=0;tree=null;stand=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(tree==null||stand==null) return;
        if(!canContinueToUse()) {stop();return;}
        double cx=tree.getX()+.5,cz=tree.getZ()+.5;
        double dx=mob.getX()-cx,dz=mob.getZ()-cz;
        if(!atStand(stand)||dx*dx+dz*dz>AGAINST*AGAINST) {
            walking++;
            mob.getLookControl().setLookAt(cx,tree.getY()+1,cz);
            if(walking%10==0&&mob.getNavigation().isDone()&&!mob.getNavigation().moveTo(stand.getX()+.5,stand.getY(),stand.getZ()+.5,0,speed))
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
        if(rake) {
            int strike=BarkStrip.rakeBetween(timer-1,timer);
            if(strike>=0) {
                chips(strike);
                onRake.accept(strike);
            }
            return;
        }
        if(shoulderBeat(timer,length))chips(-1);
    }

    static boolean shoulderBeat(int tick,int length) {
        // Match BrownBearModel.rub's planted interval and the phase sent before timer++.
        if(tick%16!=0)return false;
        int phase=(int)((tick-1F)/length*100);
        return phase>=17&&phase<=80;
    }

    /** The renderer centres the shoulders on the chosen face. The legs are five pixels
     * either side of centre. Strike heights use the same whole-percent phases as the rig. */
    static Vec3 contact(BlockPos trunk,BlockPos feet,int strike,float scale) {
        int dx=feet.getX()-trunk.getX(),dz=feet.getZ()-trunk.getZ();
        double across=strike<0?0:(strike%2==0?5:-5)*scale/16;
        double height=strike<0?30.5:strike==4?26:24.625;
        return new Vec3(trunk.getX()+.5+dx*.54-dz*across,feet.getY()+height*scale/16,
                trunk.getZ()+.5+dz*.54+dx*across);
    }

    private void chips(int strike) {
        var level=(ServerLevel)mob.level();
        var point=contact(tree,stand,strike,mob.getScale());
        var log=tree.atY(net.minecraft.util.Mth.floor(point.y));
        var bark=level.getBlockState(log);
        if(!bark.is(BlockTags.LOGS))return;
        boolean rub=strike<0;
        if(rub)level.playSound(null,log,SoundEvents.WOOD.stepSound().orElseThrow().value(),SoundSource.NEUTRAL,
                .45F,.6F+mob.getRandom().nextFloat()*.1F);
        double spread=rub?.13:.06;
        boolean alongX=stand.getX()==tree.getX();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bark),point.x,point.y,point.z,
                rub?3:4,alongX?spread:.012,rub?.05:.08,alongX?.012:spread,.02);
    }

    /** Called with the strike number (0-4) on every strike of a claw sharpening: the animal supplies its scratch sound. */
    private java.util.function.IntConsumer onRake=strike->{};
    public RubTreeGoal onRake(java.util.function.IntConsumer onRake) {this.onRake=onRake;return this;}

    /** A standing trunk: logs, TRUNK tall, rooted in the ground rather than a log lying on it. */
    private static boolean trunk(net.minecraft.world.level.LevelReader level,BlockPos base) {
        if(!level.hasChunkAt(base)) return false;
        for(int up=0;up<TRUNK;up++) {
            var log=level.getBlockState(base.above(up));
            if(!log.is(BlockTags.LOGS)||log.getValueOrElse(BlockStateProperties.AXIS,Direction.Axis.Y)!=Direction.Axis.Y) return false;
        }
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
                if(!standable(feet)) continue;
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
        for(int r=1,range=companion()?3:RANGE;r<=range;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-3;dy<=3;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.hasChunk(cursor.getX()>>4,cursor.getZ()>>4)||!level.getBlockState(cursor).is(BlockTags.LOGS)) continue;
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
