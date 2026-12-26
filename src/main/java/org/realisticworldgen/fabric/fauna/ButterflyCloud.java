package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/** The entity stays at the patch. The client draws the separate wingbeats and the short alarm flight. */
public final class ButterflyCloud extends BirdFlock {
    static final int RETURN=200,MEADOW_RETURN=60;
    private int settle,shadeTicks;
    private boolean started,leaving;
    private ButterflySites.Patch site;
    private final Flight flight=new Flight();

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

    // One reversible client animation per cloud. The tracked mode and yaw are enough,
    // including for a viewer who starts tracking while the butterflies are aloft.
    static final class Flight {
        private boolean tracked;
        private float rise,previous,yaw,previousYaw;

        void tick(boolean flying,float heading) {
            if(!tracked) {
                rise=flying?1:0;
                yaw=heading;
                tracked=true;
            }
            previous=rise;
            previousYaw=yaw;
            // atan2 can produce signed zero for a due-south alarm.
            yaw=rise==0?heading:yaw+Math.clamp(Mth.wrapDegrees(heading-yaw),-8F,8F);
            rise=Mth.approach(rise,flying?1:0,flying?1/14F:1/24F);
        }
        float height(float partial) {return Mth.lerp(partial,previous,rise);}
        float direction(float partial) {return Mth.rotLerp(partial,previousYaw,yaw);}
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide())flight.tick(mode()==Mode.WHEEL,getYRot());
    }
    // Client presentation only. The server already owns the central mineral site.
    // Sample the eight shoulders of the spread once a second per visible feeding cloud.
    private int edges,lastSample=-20;
    public int bankEdges() {
        if(count()==COUNT_MIN)return 0;
        if(tickCount-lastSample>=20) {
            edges=bankEdges(level(),blockPosition());
            lastSample=tickCount;
        }
        return edges;
    }

    static int bankEdges(LevelReader level,BlockPos at) {
        int blocked=0;
        for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++) {
            if(x==0&&z==0)continue;
            var p=at.offset(x,0,z);
            if(!level.hasChunkAt(p)||!level.getBlockState(p).isAir()||!level.getBlockState(p.below()).isSolidRender())
                blocked|=1<<(4+3*z+x);
        }
        return blocked;
    }

    public float flightHeight(float partial) {
        return flight.tracked?flight.height(partial):mode()==Mode.WHEEL?1:0;
    }
    public float flightHeading(float partial) {
        return flight.tracked?flight.direction(partial):getYRot();
    }

    private void init(ServerLevel level) {
        occupy(ButterflySites.patch(level,blockPosition()));
    }
    void occupy(boolean runoff) {
        occupy(runoff?ButterflySites.Patch.TRAIL:null);
    }
    private void occupy(ButterflySites.Patch patch) {
        started=true;
        leaving=false;
        shadeTicks=0;
        site=patch;
        setCount(site!=null?rollCount(random,12,30):COUNT_MIN);
        if(site!=null)land(position());
        else roost(blockPosition(),Direction.UP);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
    }

    @Override public void startWheel(double fromX,double fromZ) {
        if(!started)return;
        if(mode()!=Mode.WHEEL) {
            super.startWheel(fromX,fromZ);
            double dx=getX()-fromX,dz=getZ()-fromZ;
            if(dx*dx+dz*dz>.0001) {
                float away=yawOf(dx,dz);
                setYRot(away);
                setYBodyRot(away);
                setYHeadRot(away);
            }
        }
        setDeltaMovement(Vec3.ZERO);
        settle=tickCount+(site!=null?RETURN:MEADOW_RETURN);
    }

    @Override public void serverStep() {
        if(!(level() instanceof ServerLevel server))return;
        if(!started)init(server);
        if(tickCount%20!=0)return;
        var at=blockPosition();
        if(leaving||!ButterflySites.sunny(server,at)) {discard();return;}
        if(site!=null) {
            shadeTicks=ButterflySites.shadeTicks(server,at,shadeTicks);
            if(shadeTicks<0||!ButterflySites.mineral(server,at)) {discard();return;}
            if(!site.wet(server,at)) {
                // One last lift away from the drained pool. Never settle back on a dry rim.
                leaving=true;
                startWheel(site.bead().x()+.5,site.bead().z()+.5);
                return;
            }
            // A passing shadow lifts the patch once. Do not renew the alarm
            // every second or let visitors keep a permanently roofed patch alive.
            if(shadeTicks>0) {
                if(shadeTicks==20)startWheel(getX(),getZ());
                return;
            }
        } else if(stocked()&&tickCount%200==0&&!org.realisticworldgen.fabric.mob.MobSpawns.inBloom(server,at)) {
            discard();
            return;
        }
        checkVisitor(server.getNearestPlayer(this,3));
    }

    void checkVisitor(Entity visitor) {
        if(visitor!=null)startWheel(visitor.getX(),visitor.getZ());
        else if(mode()==Mode.WHEEL&&tickCount>=settle) {
            if(site!=null)land(position());
            else roost(blockPosition(),Direction.UP);
            setNoGravity(true);
        }
    }

    @Override protected boolean canForage() {return false;}
    @Override public boolean shouldBeSaved() {return false;}
}
