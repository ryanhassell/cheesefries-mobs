package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.WorldgenContent;

/** A small school breaks ranks to scrape algae from separate coral heads. */
public final class Parrotfish extends PelagicFish {
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Parrotfish.class,EntityDataSerializers.INT);
    static final int GRAZE=30,SAND_INTERVAL=12000;
    private BlockPos station;
    private Parrotfish leader;
    private int rest,search,alert;
    private int untilSand;
    public float tilt,tiltO;

    public Parrotfish(EntityType<? extends Parrotfish> type,Level level) {
        super(type,level);
        untilSand=random.nextInt(SAND_INTERVAL);
    }
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(8);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,0);
    }
    public int grazing() {return Math.max(0,entityData.get(ACTION));}
    public boolean asleep() {return entityData.get(ACTION)<0;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            tiltO=tilt;
            tilt=Mth.approach(tilt,grazing()>0?1:0,.12F);
        } else if(untilSand>0)untilSand--;
    }

    static boolean live(LevelAccessor level,BlockPos p) {
        return level.hasChunkAt(p)&&SeaSlug.isCoral(level.getBlockState(p))
                &&level.getFluidState(p.above()).is(FluidTags.WATER);
    }

    static boolean reef(LevelAccessor level,BlockPos pos) {
        if(!open(level,pos))return false;
        for(BlockPos site:BlockPos.withinManhattan(pos,5))
            if(pos.distSqr(site)<=9&&live(level,site))return true;
        return false;
    }

    private void choose(ServerLevel level) {
        search=tickCount+35+random.nextInt(18);
        var school=level.getEntitiesOfClass(Parrotfish.class,getBoundingBox().inflate(9),p->p.isAlive()&&p!=this);
        leader=this;
        for(var fish:school)if(fish.getId()<leader.getId())leader=fish;
        if(rest>0)return;
        var at=blockPosition();
        outer:for(BlockPos p:BlockPos.withinManhattan(at,5)) {
            if(at.distSqr(p)>9||!live(level,p)||!open(level,p.above()))continue;
            for(var peer:school)if(p.equals(peer.station))continue outer;
            station=p.immutable();
            return;
        }
    }
    private void finish(ServerLevel level) {
        if(!live(level,station))return;
        var plume=position().subtract(forward(getYRot()).scale(.37)).add(0,.29,0);
        var sand=WorldgenContent.CORAL_SAND;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,sand.defaultBlockState()),
                plume.x,plume.y,plume.z,9,.10,.065,.10,.015);
        if(untilSand==0) {
            spawnAtLocation(level,sand);
            untilSand=SAND_INTERVAL;
        }
        rest=160+random.nextInt(280);
    }

    @Override void swimTick(ServerLevel level) {
        boolean night=SmallFaunaStock.Rules.night(level);
        if(rest>0)rest--;
        if(night)rest=0;
        if(hurtTime>0||disturbed(2))alert=35;
        if(alert>0) {
            alert--;
            station=null;
            entityData.set(ACTION,0);
            swim(cruise(),.15,.025,.62);
            return;
        }
        if(station!=null&&(!live(level,station)||!open(level,station.above())||station.distSqr(blockPosition())>25))
            station=null;
        if(station==null&&tickCount>=search)choose(level);
        if(station!=null) {
            Vec3 to=Vec3.atBottomCenterOf(station.above()).add(0,.13,0).subtract(position());
            if(to.lengthSqr()<.15) {
                setDeltaMovement(to.scale(.08));
                if(night)entityData.set(ACTION,-1);
                else if(grazing()<GRAZE)entityData.set(ACTION,grazing()+1);
                else {
                    finish(level);
                    station=null;
                    entityData.set(ACTION,0);
                    steer(getYRot()+random.nextInt(100)-50);
                }
                return;
            }
            entityData.set(ACTION,0);
            swim(bearing(to),Math.min(.085,to.horizontalDistance()*.19),Math.clamp(to.y*.16,-.062,.062),.41);
            return;
        }
        entityData.set(ACTION,0);
        float yaw=cruise();
        double rise=Math.sin(.07*tickCount)*.007;
        if(leader!=null&&leader!=this&&leader.isAlive()&&distanceToSqr(leader)<100) {
            var to=leader.position().subtract(position());
            yaw=to.horizontalDistanceSqr()>3?bearing(to):leader.getYRot();
            rise=Math.clamp(to.y*.055,-.036,.036);
        }
        if(!open(level,blockPosition().below()))rise=.03;
        else if(!open(level,blockPosition().above()))rise=-.036;
        swim(yaw,.053,rise,.59);
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("UntilSand",untilSand);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        untilSand=Math.clamp(in.getIntOr("UntilSand",untilSand),0,SAND_INTERVAL);
    }
}
