package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/** The entity stays at the patch. The client draws the separate wingbeats and the short alarm flight. */
public final class ButterflyCloud extends BirdFlock {
    static final int RETURN=200;
    private int settle;
    private boolean patch,started;

    public ButterflyCloud(EntityType<? extends BirdFlock> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(level,difficulty,reason,group);
        if(level() instanceof ServerLevel server) init(server);
        return data;
    }

    public static boolean atRunoff(ServerLevel level,net.minecraft.core.BlockPos at) {
        return ButterflySites.puddle(level,at);
    }

    private void init(ServerLevel level) {
        started=true;
        patch=ButterflySites.puddle(level,blockPosition());
        setCount(patch?rollCount(random,12,30):6);
        if(patch)land(position());
        else roost(blockPosition(),Direction.UP);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
    }

    @Override public void startWheel(double fromX,double fromZ) {
        if(!patch)return;
        if(mode()!=Mode.WHEEL)super.startWheel(fromX,fromZ);
        setDeltaMovement(Vec3.ZERO);
        settle=tickCount+RETURN;
    }

    @Override public void serverStep() {
        if(!(level() instanceof ServerLevel server))return;
        if(!started)init(server);
        if(tickCount%20!=0)return;
        var at=blockPosition();
        if(!ButterflySites.sunny(server,at)) {discard();return;}
        if(!patch) {
            if(stocked()&&tickCount%200==0&&!org.realisticworldgen.fabric.mob.MobSpawns.inBloom(server,at))discard();
            return;
        }
        if(!ButterflySites.crust(server,at)) {discard();return;}
        var player=server.getNearestPlayer(this,3);
        if(player!=null)startWheel(player.getX(),player.getZ());
        else if(mode()==Mode.WHEEL&&tickCount>=settle) {
            land(position());
            setNoGravity(true);
        }
    }

    @Override protected boolean canForage() {return false;}
    @Override public boolean shouldBeSaved() {return false;}
}
