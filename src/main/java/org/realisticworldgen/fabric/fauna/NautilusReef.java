package org.realisticworldgen.fabric.fauna;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.nautilus.Nautilus;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** A night climb beside a reef for wild vanilla nautiluses. Never takes control of a mount. */
public final class NautilusReef {
    private NautilusReef() {}
    private static final Map<Nautilus,Drift> ACTIVE=new IdentityHashMap<>();
    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->{
            if(entity instanceof Nautilus n)ACTIVE.put(n,new Drift());
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            if(entity instanceof Nautilus n)ACTIVE.remove(n);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->ACTIVE.forEach((n,drift)->{
            if(n.level() instanceof ServerLevel level&&level.getServer()==server&&n.isAlive())drift.tick(n,level);
        }));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->ACTIVE.clear());
    }
    public static boolean wild(Nautilus n) {
        return !n.isTame()&&!n.hasCustomName()&&!n.isPassenger()&&!n.isVehicle()&&!n.isLeashed()
                &&!n.isPersistenceRequired()&&!n.isNoAi()&&!n.isBaby()&&!n.isDashing()&&n.isInWater();
    }
    static final class Drift {
        private int next,jet;
        private NautilusLedge climb;
        private Vec3 away=Vec3.ZERO;

        boolean due(int tick) {return tick>=next;}
        boolean active() {return climb!=null||jet>0;}
        private void release(int resume) {
            climb=null;
            jet=0;
            next=resume;
        }
        boolean available(int tick,long time,boolean calm) {
            if(!calm||time<13000||time>23000) release(tick+16);
            return due(tick);
        }
        boolean begin(LevelReader sea,BlockPos p,boolean warm,int tick) {
            climb=NautilusLedge.find(sea,p,warm,tick);
            if(climb==null) next=tick+32;
            return climb!=null;
        }

        /** A visible diver cancels the climb even if the shell cannot jet away safely. */
        Vec3 move(LevelReader sea,Vec3 feet,AABB box,Vec3 velocity,int tick,float yaw,Vec3 diver) {
            if(!due(tick)||!active()) return null;
            if(velocity.lengthSqr()>.25) {release(tick+(jet>0?180:65));return null;}
            if(diver!=null&&jet==0) {
                away=NautilusJet.choose(sea,box,feet.subtract(diver),yaw);
                climb=null;
                if(away==null) {release(tick+180);return null;}
                jet=NautilusJet.TICKS;
            }
            if(jet>0) {
                if(!NautilusLedge.clear(sea,box,away)) {release(tick+180);return null;}
                if(--jet==0) next=tick+180;
                return away;
            }
            var step=climb.step(sea,feet,box,velocity,tick,yaw);
            if(step==null) release(tick+65);
            return step;
        }

        void tick(Nautilus n,ServerLevel level) {
            int t=n.tickCount;
            if(!due(t))return;
            long time=Math.floorMod(level.getDefaultClockTime(),24000);
            if(!available(t,time,wild(n)&&n.hurtTime==0&&n.getTarget()==null&&!n.isInLove()))return;
            if(!active()) {
                BlockPos p=n.blockPosition();
                boolean warm=GardenEelContent.warm(MobSpawns.planet(level),p.getX(),p.getZ());
                if(!begin(level,p,warm,t)) return;
            }
            Vec3 diver=null;
            if(jet==0) {
                var player=level.getNearestPlayer(n.getX(),n.getY(),n.getZ(),4,entity->
                        entity instanceof net.minecraft.world.entity.player.Player p&&!p.isSpectator()&&!p.isCreative());
                if(player!=null&&n.hasLineOfSight(player)) diver=player.position();
            }
            Vec3 step=move(level,n.position(),n.getBoundingBox(),n.getDeltaMovement(),t,n.getYRot(),diver);
            if(step==null) return;
            boolean escaping=climb==null;
            if(!level.noCollision(n,n.getBoundingBox().move(step))) {
                release(t+(escaping?180:65));
                return;
            }
            n.getNavigation().stop();
            if(escaping||climb.gliding()) {
                float heading=PelagicFish.bearing(step.reverse());
                n.setYRot(escaping?heading:Mth.approachDegrees(n.getYRot(),heading,8F));
                n.setYBodyRot(n.getYRot());
                n.setYHeadRot(n.getYRot());
            }
            n.setDeltaMovement(step);
            if(escaping) level.sendParticles(ParticleTypes.BUBBLE,n.getX()-away.x,n.getY()+.35,n.getZ()-away.z,
                    3,.11,.09,.11,.02);
        }
    }
}
