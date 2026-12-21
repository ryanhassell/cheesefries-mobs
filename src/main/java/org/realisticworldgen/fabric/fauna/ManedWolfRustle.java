package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.EntityPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A footstep in mouse cover catches the ears. Remember the sound's location, never the walker. */
final class ManedWolfRustle extends Goal implements GameEventListener {
    private static final int RANGE=8,LISTEN=30,REST=120;
    private final ManedWolf wolf;
    private final PositionSource source;
    private Vec3 sound;
    private int pendingUntil,until,next;

    ManedWolfRustle(ManedWolf wolf) {
        this.wolf=wolf;
        source=new EntityPositionSource(wolf,0);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public PositionSource getListenerSource() {return source;}
    @Override public int getListenerRadius() {return RANGE;}
    @Override public boolean handleGameEvent(ServerLevel level,Holder<GameEvent> event,GameEvent.Context context,Vec3 at) {
        return level==wolf.level()&&hear(event,context,at);
    }
    boolean hear(Holder<GameEvent> event,GameEvent.Context context,Vec3 at) {
        if(!event.is(GameEvent.STEP)||wolf.tickCount<next||wolf.tickCount<pendingUntil
                ||wolf.work()!=ManedWolf.Work.ROAM||!(context.sourceEntity() instanceof Player p)
                ||p.level()!=wolf.level()||!p.isAlive()||p.isSpectator()||p.isInvisible()||p.isSilent()
                ||p.isShiftKeyDown()||p.isPassenger()||!p.onGround()||p.isInWater()
                ||!calm()||!inCover(at)) return false;
        sound=at;
        pendingUntil=wolf.tickCount+6;
        return true;
    }
    private boolean calm() {
        return !wolf.level().isClientSide()&&wolf.isAlive()&&!wolf.isNoAi()&&wolf.onGround()
                &&!wolf.isInWater()&&!wolf.isInLava()&&!wolf.isOnFire()&&!wolf.isInPowderSnow
                &&!wolf.isPassenger()&&!wolf.isVehicle()&&!wolf.mayBeLeashed()
                &&wolf.getTarget()==null&&wolf.hurtTime==0;
    }
    private boolean inCover(Vec3 at) {
        var level=wolf.level();
        return wolf.distanceToSqr(at)<=RANGE*RANGE&&Math.abs(wolf.getY()-at.y)<=1.5
                &&GrassMouseForage.grass(level,BlockPos.containing(at));
    }
    @Override public boolean canUse() {
        if(sound==null||wolf.tickCount>=pendingUntil||wolf.work()!=ManedWolf.Work.ROAM||!calm()||!inCover(sound))return false;
        var level=wolf.level();
        return level.hasChunksAt(wolf.blockPosition(),BlockPos.containing(sound))
                &&level.clip(new ClipContext(wolf.getEyePosition(),sound.add(0,.35,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,wolf)).getType()==HitResult.Type.MISS;
    }
    @Override public void start() {
        until=wolf.tickCount+LISTEN;
        next=until+REST;
        wolf.getNavigation().stop();
        wolf.show(ManedWolf.Work.LISTEN);
    }
    @Override public boolean canContinueToUse() {
        return sound!=null&&wolf.tickCount<until&&wolf.work()==ManedWolf.Work.LISTEN&&calm()&&inCover(sound);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        float yaw=(float)Math.toDegrees(Math.atan2(wolf.getX()-sound.x,sound.z-wolf.getZ()));
        wolf.setYRot(Mth.approachDegrees(wolf.getYRot(),yaw,16));
        wolf.yBodyRot=wolf.getYRot();
        wolf.getLookControl().setLookAt(sound.x,sound.y+.35,sound.z,30,16);
    }
    @Override public void stop() {
        if(sound!=null&&wolf.work()==ManedWolf.Work.LISTEN)wolf.show(ManedWolf.Work.ROAM);
        sound=null;
    }
}
