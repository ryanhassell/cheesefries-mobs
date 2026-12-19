package org.realisticworldgen.fabric.fauna;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.nautilus.Nautilus;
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
    private static boolean wall(ServerLevel level,BlockPos p) {
        var planet=MobSpawns.planet(level);
        boolean reef=GardenEelContent.warm(planet,p.getX(),p.getZ());
        for(var dir:Direction.Plane.HORIZONTAL) {
            for(int d=1;d<=4;d++) {
                var side=p.relative(dir,d);
                if(!level.hasChunkAt(side))break;
                var block=level.getBlockState(side);
                if(block.is(BlockTags.CORAL_BLOCKS)||block.is(BlockTags.CORALS))return true;
                if(reef&&block.isFaceSturdy(level,side,dir.getOpposite()))return true;
            }
        }
        return false;
    }
    private static boolean clear(Nautilus n,ServerLevel level,Vec3 step) {
        var p=BlockPos.containing(n.position().add(step));
        return level.hasChunkAt(p)&&level.getFluidState(p).is(FluidTags.WATER)
                &&level.getFluidState(p.above()).is(FluidTags.WATER)
                &&level.noCollision(n,n.getBoundingBox().move(step));
    }
    private static final class Drift {
        private int next,until,jet;
        private Vec3 away=Vec3.ZERO;
        void tick(Nautilus n,ServerLevel level) {
            int t=n.tickCount;
            if(t<next)return;
            long time=Math.floorMod(level.getDefaultClockTime(),24000);
            if(!wild(n)||time<13000||time>23000) {
                jet=until=0;
                next=t+16;
                return;
            }
            if(t>=until) {
                if(!wall(level,n.blockPosition())) {next=t+32;return;}
                until=t+92;
            }
            if(jet==0) {
                var player=level.getNearestPlayer(n.getX(),n.getY(),n.getZ(),4,entity->
                        entity instanceof net.minecraft.world.entity.player.Player p&&!p.isSpectator()&&!p.isCreative());
                if(player!=null&&n.hasLineOfSight(player)) {
                    Vec3 delta=n.position().subtract(player.position());
                    away=new Vec3(delta.x,0,delta.z).normalize().scale(.43).add(0,-.105,0);
                    if(away.horizontalDistance()>.3&&clear(n,level,away))jet=11;
                }
            }
            if(jet>0) {
                if(clear(n,level,away)) {
                    n.getNavigation().stop();
                    n.setYRot(PelagicFish.bearing(away.reverse()));
                    n.setYBodyRot(n.getYRot());
                    n.setYHeadRot(n.getYRot());
                    n.setDeltaMovement(away);
                    level.sendParticles(ParticleTypes.BUBBLE,n.getX()-away.x,n.getY()+.35,n.getZ()-away.z,
                            3,.11,.09,.11,.02);
                } else jet=1;
                if(--jet==0) {until=0;next=t+180;}
                return;
            }
            if(clear(n,level,new Vec3(0,.32,0))) {
                n.getNavigation().stop();
                var v=n.getDeltaMovement();
                n.setDeltaMovement(v.x*.3,.079,v.z*.3);
            } else {until=0;next=t+65;}
        }
    }
}
