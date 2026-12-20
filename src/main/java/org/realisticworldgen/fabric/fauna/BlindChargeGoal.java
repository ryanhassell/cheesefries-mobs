package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.EnumSet;
import java.util.UUID;

/** LARGE FAUNA 2, LF2-B2 (page 5). THE BLIND CHARGE: the white rhinoceros cannot see you, only your movement. It is the one honest charge of the
 *  program, and it has NO calf trigger, which separates it from the moose, boar and elephant guards.
 *
 *  <ul>
 *  <li><b>Trigger</b> ({@link Watch}): a survival or adventure player within {@link #NOTICE} whose motion has pointed within {@link #CONE} degrees of the
 *      rhinoceros for {@link #POINT_TICKS} ticks while walking or sprinting, or any hit by a player. Walking past, standing still and sneaking never are,
 *      with or without a calf near.</li>
 *  <li><b>Tell</b>: {@link Tell#STANDARD} (20) ticks (snort, head down, a foreleg paws; the model reads the synced counter).</li>
 *  <li><b>Heading</b> ({@link Round}): fixed when the tell BEGINS, at where the player then stood. It runs at most {@link #RUN_MAX} blocks dead straight
 *      to a FIXED point, stops at a solid wall, water or a drop over {@link #DROP_MAX} ({@link #blocked}), and hits only that player, through
 *      {@link Tell#strike()} and {@code doHurtTarget}. {@link #SIDE_MISS} blocks of sideways movement of the player, off that line, during the tell or the
 *      run is a MISS: the rhinoceros still charges the old spot and strikes nothing.</li>
 *  <li><b>After a miss</b> it stands "lost" for {@link #LOST_TICKS} ticks, ears turning, then walks off. Cooldown {@link #COOLDOWN} ticks.</li>
 *  <li>Never on Peaceful, never at a creative or spectator player, never at a boat (the only thing it strikes is the player entity).</li>
 *  </ul>
 *  The whole round is pure ({@link Round}); the goal only reads the world into it. One 20-tick box. */
public final class BlindChargeGoal extends Goal {
    /** A player within this many blocks is looked at. */
    public static final double NOTICE=6;
    /** The cone (degrees) round the line to the rhinoceros inside which a player's motion counts as coming at it. */
    public static final double CONE=30;
    /** Ticks of coming at it (walking or sprinting) before it charges. */
    public static final int POINT_TICKS=20;
    /** The slowest horizontal speed, blocks a tick, that counts as walking (a sneak is about .065, a walk about .22). */
    public static final double MOVE_MIN=.1;
    /** The longest the rush runs, how far a drop it will take, and how far sideways the player may move before it is a miss (blocks). */
    public static final double RUN_MAX=14,DROP_MAX=2,SIDE_MISS=2;
    /** The standing "lost" ticks after a miss, the cool-down after a round, how long a player's hit sends it, and the gap between looks. */
    public static final int LOST_TICKS=60,COOLDOWN=400,HIT_MEMORY=40,LOOK_EVERY=4;
    /** The speed factor of the rush. */
    public static final double RUSH_SPEED=1.9;

    public enum Step {NONE,TELL,RUN,STRIKE,LOST,END}

    // ---------------------------------------------------------------- the pure rules

    public static boolean counts(boolean spectator,boolean creative) {return !spectator&&!creative;}
    /** Walking or sprinting: not sneaking, and at least {@link #MOVE_MIN} blocks a tick along the ground. */
    public static boolean moving(double speed,boolean sneaking) {return !sneaking&&speed>=MOVE_MIN;}
    /** Whether the motion (mx,mz) points within {@link #CONE} degrees of the direction (tx,tz) from the player to the rhinoceros. A zero vector is no direction. */
    public static boolean pointing(double mx,double mz,double tx,double tz) {
        double m=Math.hypot(mx,mz),t=Math.hypot(tx,tz);
        if(m<1e-9||t<1e-9) return false;
        return (mx*tx+mz*tz)/(m*t)>=Math.cos(Math.toRadians(CONE));
    }
    /** Whether a hit at {@code hitAt} still sends it at {@code now}. */
    public static boolean hitCounts(long hitAt,long now) {return hitAt>=0&&now-hitAt<=HIT_MEMORY;}
    /** The run stops at a solid wall, water or a drop over {@link #DROP_MAX}. */
    public static boolean blocked(boolean wall,boolean water,int drop) {return wall||water||drop>DROP_MAX;}

    /** The count of ticks a player has been coming at the rhinoceros: it grows only while the player is inside {@link #NOTICE}, moving and pointing, and
     *  any look that is not drops it to nothing. */
    public static final class Watch {
        private int ticks;
        public int ticks() {return ticks;}
        public void reset() {ticks=0;}
        /** One look {@code dt} ticks after the last: true when the player has come at it for {@link #POINT_TICKS}. */
        public boolean look(boolean inside,boolean moving,boolean pointing,int dt) {
            if(!inside||!moving||!pointing) {ticks=0;return false;}
            ticks+=dt;
            return ticks>=POINT_TICKS;
        }
    }

    /** One round: the tell, the straight rush, then (a miss) the lost stand. */
    public static final class Round {
        private final Tell tell=new Tell(Tell.STANDARD);
        private double startX,startZ,aimX,aimZ,dirX,dirZ,endX,endZ;
        private boolean rushing,missed,begun,struck;
        private int lost;

        public Tell tell() {return tell;}
        public boolean rushing() {return rushing&&lost==0&&!struck;}
        public boolean missed() {return missed;}
        public boolean lost() {return lost>0;}
        public boolean struck() {return struck;}
        public double dirX() {return dirX;}
        public double dirZ() {return dirZ;}

        /** The tell begins: the heading is FIXED here, at the player's place now. Peaceful or a player who does not count: no round. */
        public Step begin(boolean peaceful,boolean counts,double rhinoX,double rhinoZ,double playerX,double playerZ) {
            if(peaceful||!counts) {lost=-1;return Step.NONE;}
            startX=rhinoX;startZ=rhinoZ;aimX=playerX;aimZ=playerZ;
            double dx=aimX-startX,dz=aimZ-startZ,d=Math.hypot(dx,dz);
            if(d<1e-6) {dx=0;dz=1;d=1;}
            dirX=dx/d;dirZ=dz/d;
            endX=startX+dirX*RUN_MAX;endZ=startZ+dirZ*RUN_MAX;
            begun=true;
            tell.begin();
            return Step.TELL;
        }
        /** How far, in blocks, the player is off the fixed line from where the rhinoceros began to the heading. */
        public double side(double playerX,double playerZ) {
            double px=playerX-startX,pz=playerZ-startZ;
            return Math.abs(dirX*pz-dirZ*px);
        }
        /** The point the rush is sent to each tick: fixed at the begin, whatever the player does (a steer would return the player's place). */
        public double[] wanted(double playerX,double playerZ) {return new double[]{endX,endZ};}

        /** One tick. {@code ran}: blocks run so far; {@code reach}: the gap at which a real charge connects; {@code blocked}: {@link BlindChargeGoal#blocked}. */
        public Step tick(boolean peaceful,boolean counts,double playerX,double playerZ,double ran,boolean blocked,boolean reach) {
            if(!begun||lost<0||struck) return Step.END;
            if(peaceful||!counts) {tell.cancel();lost=-1;return Step.END;}
            if(side(playerX,playerZ)>=SIDE_MISS) missed=true;
            if(lost>0) {
                if(++lost>LOST_TICKS) {lost=-1;return Step.END;}
                return Step.LOST;
            }
            if(!rushing) {
                tell.tick();
                if(tell.ready()) {rushing=true;return Step.RUN;}
                return Step.TELL;
            }
            if(!missed&&reach&&tell.strike()) {struck=true;return Step.STRIKE;}
            if(blocked||ran>=RUN_MAX) {tell.cancel();rushing=false;lost=1;return Step.LOST;}
            return Step.RUN;
        }
    }

    // ---------------------------------------------------------------- the goal

    private final WhiteRhinoceros rhino;
    private final Watch watch=new Watch();
    private Round round;
    private Player target;
    private UUID trackedId;
    private Vec3 lastAt;
    private long lastTime;
    private double startX,startZ;
    private int look,cooldown;
    private boolean over;

    public BlindChargeGoal(WhiteRhinoceros rhino) {
        this.rhino=rhino;
        look=rhino.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    private boolean peaceful() {return rhino.level().getDifficulty()==Difficulty.PEACEFUL;}
    private static boolean counts(Player player) {return BlindChargeGoal.counts(player.isSpectator(),player.isCreative());}

    @Override public boolean canUse() {
        if(rhino.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(peaceful()||rhino.isBaby()) return false;
        var level=(ServerLevel)rhino.level();
        long now=level.getGameTime();
        // any hit by a player that counts, from near enough to answer
        for(var player:level.players()) {
            if(player.distanceToSqr(rhino)>16*16||!GuardTarget.present(rhino,player)) continue;
            if(hitCounts(rhino.hitAt(player),now)) {target=player;return true;}
        }
        var player=level.getNearestPlayer(rhino.getX(),rhino.getY(),rhino.getZ(),NOTICE,p->p instanceof Player pl&&GuardTarget.present(rhino,pl));
        if(player==null) {watch.reset();trackedId=null;return false;}
        if(!player.getUUID().equals(trackedId)) {trackedId=player.getUUID();lastAt=player.position();lastTime=now;watch.reset();return false;}
        int dt=(int)Math.max(1,now-lastTime);
        double mx=player.getX()-lastAt.x,mz=player.getZ()-lastAt.z;
        double speed=Math.hypot(mx,mz)/dt;
        lastAt=player.position();lastTime=now;
        boolean coming=watch.look(true,moving(speed,player.isShiftKeyDown()),pointing(mx,mz,rhino.getX()-player.getX(),rhino.getZ()-player.getZ()),dt);
        if(!coming) return false;
        target=player;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return round!=null&&!over&&!peaceful()&&GuardTarget.present(rhino,target);
    }

    @Override public void start() {
        over=false;
        round=new Round();
        startX=rhino.getX();startZ=rhino.getZ();
        round.begin(peaceful(),counts(target),startX,startZ,target.getX(),target.getZ());
        rhino.setTell(round.tell());
        rhino.getNavigation().stop();
    }
    @Override public void stop() {
        if(round==null) return;
        round.tell().cancel();
        rhino.setTell(null);
        rhino.setCharging(false);
        rhino.setLost(false);
        round=null;target=null;watch.reset();trackedId=null;
        cooldown=COOLDOWN;
        rhino.getNavigation().stop();
    }
    @Override public void tick() {
        // Running goals can tick between selector checks, even after the player changed levels.
        if(!canContinueToUse()) {stop();return;}
        var r=round;var player=target;
        var level=(ServerLevel)rhino.level();
        double ran=Math.hypot(rhino.getX()-startX,rhino.getZ()-startZ);
        double reach=rhino.getBbWidth()*.5+player.getBbWidth()*.5+1.2;
        boolean touching=rhino.distanceTo(player)<=reach;
        boolean blocked=r.rushing()&&aheadBlocked(level,r);
        var step=r.tick(peaceful(),counts(player),player.getX(),player.getZ(),ran,blocked,touching);
        // The heading is the fixed point of the begin, never the player: the look and the rush both go there.
        double[] w=r.wanted(player.getX(),player.getZ());
        switch(step) {
            case TELL->{
                rhino.getNavigation().stop();rhino.setCharging(false);rhino.setLost(false);
                rhino.getLookControl().setLookAt(w[0],rhino.getEyeY(),w[1]);
            }
            case RUN->{
                rhino.setCharging(true);rhino.setLost(false);
                rhino.getMoveControl().setWantedPosition(w[0],rhino.getY(),w[1],RUSH_SPEED);
            }
            case STRIKE->{
                rhino.setCharging(false);
                rhino.getNavigation().stop();
                rhino.doHurtTarget(level,(LivingEntity)player);
                over=true;
            }
            case LOST->{
                rhino.setCharging(false);rhino.setLost(true);
                rhino.getNavigation().stop();
            }
            case END,NONE->over=true;
        }
        rhino.setTell(r.tell());
    }

    /** Reads the world a step ahead of the rush: a wall at head height or a body stopped against one, water, or a drop over {@link #DROP_MAX}. */
    private boolean aheadBlocked(ServerLevel level,Round r) {
        double reach=rhino.getBbWidth()*.5+.6;
        var at=BlockPos.containing(rhino.getX()+r.dirX()*reach,rhino.getY(),rhino.getZ()+r.dirZ()*reach);
        boolean wall=rhino.horizontalCollision||!level.getBlockState(at.above()).getCollisionShape(level,at.above()).isEmpty();
        boolean water=level.getFluidState(at).is(FluidTags.WATER)||level.getFluidState(at.below()).is(FluidTags.WATER);
        int drop=0;
        var below=at.below();
        while(drop<=DROP_MAX+1&&level.getBlockState(below).getCollisionShape(level,below).isEmpty()&&!level.getFluidState(below).is(FluidTags.WATER)) {
            drop++;below=below.below();
        }
        return blocked(wall,water,drop);
    }
}
