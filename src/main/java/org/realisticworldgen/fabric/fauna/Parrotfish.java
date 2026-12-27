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
    private ParrotfishShelter shelter;
    private Parrotfish leader;
    private ParrotfishDodge dodge;
    private int rest,search,alert;
    private int untilSand;
    public float tilt,tiltO,glide,glideO;
    private float press,pressO;
    public float scrape(float partial) {return Mth.lerp(partial,pressO,press);}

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
    public boolean asleep() {return entityData.get(ACTION)==ParrotfishShelter.REST;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            pressO=press;
            press=Mth.approach(press,ParrotfishScrape.press(grazing()),1F/3);
            tiltO=tilt;
            tilt=Mth.approach(tilt,grazing()>0?1:0,.12F);
            glideO=glide;
            int action=entityData.get(ACTION);
            glide=Mth.approach(glide,action==ParrotfishShelter.DOWN?1:action==ParrotfishShelter.UP?-1:0,.18F);
        } else {
            if(untilSand>0)untilSand--;
            // PelagicFish does not run swimTick while carried, out of water or without AI.
            if((station!=null||shelter!=null||dodge!=null)&&(!isAlive()||!isInWater()||isPassenger()||isNoAi())) {
                if(dodge!=null)alert=0;
                dodge=null;
                release();
            }
        }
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

    private static boolean underLip(net.minecraft.world.phys.AABB body,BlockPos head) {
        return Math.abs(body.maxY-head.getY())<1e-6
                &&body.maxX>head.getX()&&body.minX<head.getX()+1
                &&body.maxZ>head.getZ()&&body.minZ<head.getZ()+1;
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
            for(var peer:school)if(p.equals(peer.station)||peer.shelter!=null&&peer.shelter.claims(p.above()))continue outer;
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

    private void release() {
        station=null;
        shelter=null;
        entityData.set(ACTION,0);
    }

    private void findShelter(ServerLevel level) {
        if(getBbWidth()>.81||getBbHeight()>.51)return;
        var peers=level.getEntitiesOfClass(Parrotfish.class,getBoundingBox().inflate(3),p->p!=this&&p.isAlive());
        shelter=ParrotfishShelter.choose(level,station,getYRot(),bed->{
            var lane=new net.minecraft.world.phys.AABB(bed).expandTowards(0,1,0);
            for(var fish:peers) {
                if(lane.intersects(fish.getBoundingBox())||fish.shelter!=null&&fish.shelter.overlaps(bed)
                        ||fish.station!=null&&fish.station.above().equals(bed))return true;
            }
            return false;
        });
    }

    /** The strike goal already selected one visible wild fish. Remember a direction, never the shark. */
    public void evadeStrike(ReefShark shark) {
        if(!(level() instanceof ServerLevel level)||shark.level()!=level||!shark.isAlive()||shark.isBaby()
                ||!shark.isInWater()||shark.isNoAi()||shark.sated()||shark.isPassenger()
                ||alert>0||dodge!=null||!isAlive()||!isInWater()||isNoAi()||isPassenger()
                ||busy(level)||getBbWidth()>.81||getBbHeight()>.51||ParrotfishShelter.shoved(getDeltaMovement()))return;
        dodge=ParrotfishDodge.begin(position(),shark.position(),getYRot(),tickCount);
        if(dodge==null)return;
        release();
        alert=ParrotfishShelter.alert(0,true,false,Vec3.ZERO);
        steer(dodge.heading());
    }

    private boolean busy(ServerLevel level) {
        return isVehicle()||getTarget()!=null||hurtTime>0||getAirSupply()<getMaxAirSupply()
                ||WildlifeCourtship.seeking(this,level.getGameTime());
    }

    @Override void swimTick(ServerLevel level) {
        boolean night=SmallFaunaStock.Rules.night(level);
        if(rest>0)rest--;
        if(night&&rest>0) {rest=0;search=0;}
        boolean committed=shelter!=null||asleep()||grazing()>0;
        boolean alarm=disturbed(2);
        alert=ParrotfishShelter.alert(alert,alarm,committed,getDeltaMovement());
        if(dodge!=null) {
            if(busy(level)||getDeltaMovement().lengthSqr()>.21*.21) {
                dodge=null;
                alert=0;
                release();
                return;
            }
            if(alarm||alert==0)dodge=null;
            else if(tickCount<dodge.until()) {
                var step=dodge.step(level,getBoundingBox(),getYRot(),tickCount);
                if(step==null) {
                    dodge=null;
                    release();
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
                setYRot(step.yaw());
                setYBodyRot(step.yaw());
                setYHeadRot(step.yaw());
                setDeltaMovement(step.motion());
                entityData.set(ACTION,step.motion().y>0?ParrotfishShelter.UP:0);
                return;
            }
        }
        if(alert==0&&(night||committed)&&(getTarget()!=null||isVehicle()||getAirSupply()<getMaxAirSupply()
                ||WildlifeCourtship.seeking(this,level.getGameTime()))) {
            release();
            return;
        }
        if(alert>0) {
            release();
            if(committed&&ParrotfishShelter.shoved(getDeltaMovement()))return;
            swim(cruise(),.15,.025,.62);
            return;
        }
        if(station!=null&&(!live(level,station)||!open(level,station.above())||station.distSqr(blockPosition())>25))
            release();
        if(shelter!=null) {
            var step=shelter.step(level,position(),getYRot(),night);
            if(step==null||horizontalCollision||verticalCollision||getBbWidth()>.81||getBbHeight()>.51) {
                release();
                search=tickCount+35;
            } else {
                setYRot(step.yaw());
                setYBodyRot(step.yaw());
                setYHeadRot(step.yaw());
                setDeltaMovement(step.motion());
                entityData.set(ACTION,step.action());
                if(step.done())shelter=null;
                return;
            }
        }
        if(station==null&&tickCount>=search)choose(level);
        if(station!=null) {
            Vec3 to=Vec3.atBottomCenterOf(station.above()).add(0,.13,0).subtract(position());
            if(to.lengthSqr()<.15) {
                if(night) {
                    setDeltaMovement(to.scale(.08));
                    if(asleep())return;
                    entityData.set(ACTION,0);
                    if(to.lengthSqr()>.005) {
                        setDeltaMovement(to.scale(.23));
                        return;
                    }
                    findShelter(level);
                    if(shelter==null)entityData.set(ACTION,ParrotfishShelter.REST);
                } else if(!committed&&(busy(level)||ParrotfishShelter.shoved(getDeltaMovement()))) {
                    release();
                    search=tickCount+35;
                } else if(grazing()<GRAZE) {
                    int age=grazing()+1;
                    setDeltaMovement(getBbWidth()<=.81&&getBbHeight()<=.51
                            ?ParrotfishScrape.stroke(to,getYRot(),age):to.scale(.08));
                    entityData.set(ACTION,age);
                } else {
                    setDeltaMovement(to.scale(.08));
                    finish(level);
                    station=null;
                    entityData.set(ACTION,0);
                    steer(getYRot()+random.nextInt(100)-50);
                }
                return;
            }
            entityData.set(ACTION,0);
            // Directly under the chosen ledge the horizontal bearing vanishes.
            // Keep swimming out along the last heading until the back clears the lip.
            // Check only chunk availability for the turn, without searching for new heads.
            if(verticalCollision&&!onGround()&&underLip(getBoundingBox(),station)
                    &&level.hasChunksAt(station.getX()-3,station.getZ()-3,station.getX()+3,station.getZ()+3))
                swim(getYRot(),.085,.062,.59);
            else swim(bearing(to),Math.min(.085,to.horizontalDistance()*.19),Math.clamp(to.y*.16,-.062,.062),.41);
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
