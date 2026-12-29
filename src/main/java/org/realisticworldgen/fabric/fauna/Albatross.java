package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.fabric.RegionalWeatherService;
import org.realisticworldgen.planet.PlanetModel;

/** Windward climbs and low downwind glides. A passing boat becomes the centre of a wide circuit. */
public final class Albatross extends PathfinderMob implements SmallFauna, ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        freshCoat=false;
        super.readAdditionalSaveData(in);
    }

    private static final EntityDataAccessor<Integer> STROKE=SynchedEntityData.defineId(Albatross.class,EntityDataSerializers.INT);
    private int flight,rest,side,surfacing;
    private Vec3 centre,wind=Vec3.ZERO;
    private AbstractBoat boat;
    private AlbatrossLaunch launch;
    private boolean stocked;
    public float paddle,paddleO;
    public float spread,spreadO,flap,flapO,bank,bankO;
    public Albatross(EntityType<? extends Albatross> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return ForestBird.birdAttributes(17,.17);}
    static boolean range(PlanetModel p,int x,int z) {return PelagicFish.offshore(p,x,z,15);}
    static boolean water(LevelAccessor level,BlockPos p) {
        return PelagicFish.column(level,p,0,3)&&level.getBlockState(p.above()).isAir()
                &&level.getBlockState(p.above(2)).isAir()&&level.canSeeSky(p.above());
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STROKE,0);
    }
    public int stroke() {return entityData.get(STROKE);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.WANDERING_ALBATROSS_CROON.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.WANDERING_ALBATROSS_CLATTER.event();}
    @Override public int getAmbientSoundInterval() {return 535;}
    @Override protected float getSoundVolume() {return .19F;}
    private void findBoat() {
        double best=32*32;
        boolean piloted=false;
        boat=null;
        for(var b:level().getEntitiesOfClass(AbstractBoat.class,getBoundingBox().inflate(32,15,32))) {
            if(!b.isAlive()||!b.isInWater())continue;
            double d=distanceToSqr(b);
            boolean pilot=crewed(b);
            if(!preferBoat(d,pilot,best,piloted))continue;
            boat=b;
            best=d;
            piloted=pilot;
        }
    }
    // A moored dinghy should not mask a passing rower. Keep the nearest hull
    // as the ordinary circuit fallback when no live player is steering.
    static boolean preferBoat(double d,boolean pilot,double best,boolean piloted) {
        return d<32*32&&(pilot==piloted?d<best:pilot);
    }
    private static boolean crewed(AbstractBoat boat) {
        return boat!=null&&boat.isAlive()&&boat.isInWater()&&!boat.isUnderWater()
                &&boat.getControllingPassenger() instanceof net.minecraft.world.entity.player.Player p
                &&p.isAlive()&&!p.isSpectator();
    }
    private boolean canRun() {
        if(boat==null)return false;
        boolean calm=isInWater()&&isAlive()&&!isVehicle()&&!horizontalCollision&&!verticalCollision
                &&hurtTime==0&&!isOnFire()&&getTarget()==null&&getScale()==1;
        return AlbatrossLaunch.ready(crewed(boat),calm,position().subtract(boat.position()).horizontalDistanceSqr());
    }
    static final class Flight {
        static boolean needsStroke(double windSpeed,double height,int age) {
            return age<25||height<2.8||(windSpeed<2.5&&height<6.4&&age%65<23);
        }
    }
    @Override public void aiStep() {
        super.aiStep();
        if(!(level() instanceof ServerLevel server)) {
            spreadO=spread;
            flapO=flap;
            bankO=bank;
            spread=Mth.approach(spread,stroke()==0?0:1,.09F);
            boolean running=stroke()==AlbatrossLaunch.STROKE;
            paddleO=paddle;
            paddle=Mth.approach(paddle,running?1:0,.16F);
            flap=Mth.approach(flap,running||Math.abs(stroke())==2?1:0,.13F);
            bank=Mth.approach(bank,running?0:Integer.signum(stroke()),.055F);
            return;
        }
        // A restored leash can still be waiting for its holder to load.
        if(isNoAi()||isPassenger()||mayBeLeashed()) {
            entityData.set(STROKE,0);
            flight=surfacing=0;
            launch=null;
            boat=null;
            return;
        }
        if(tickCount%24==1)findBoat();
        if(boat!=null&&(boat.isRemoved()||boat.level()!=server))boat=null;
        if(flight==0) {
            if(rest>0)rest--;
            if(isInWater())setDeltaMovement(0,level().getFluidState(blockPosition().above()).is(FluidTags.WATER)?.12:.054,0);
            if(rest>0||boat==null&&tickCount%180!=0&&hurtTime==0)return;
            if(!level().noCollision(this,getBoundingBox().expandTowards(0,2,0)))return;
            // Finish floating up before spreading the wings. Bound the wait in case
            // the current holds the bird under. An alarm still launches immediately.
            if(canRun()&&AlbatrossLaunch.rising(getFluidHeight(FluidTags.WATER),surfacing)) {
                surfacing++;
                return;
            }
            surfacing=0;
            side=random.nextBoolean()?1:-1;
            centre=position();
            flight=1;
            playSound(BigFaunaCall.WANDERING_ALBATROSS_WIND.event(),.19F,1);
        }
        if(boat!=null)centre=boat.position();
        if(flight%60==1) {
            var sample=RegionalWeatherService.sampleAt(server,getX(),getZ());
            wind=sample==null?Vec3.ZERO:new Vec3(sample.windXMps(),0,sample.windZMps());
        }
        Vec3 radial=position().subtract(centre).multiply(1,0,1);
        double radius=radial.length();
        Vec3 outward=radius<.1?PelagicFish.forward(getYRot()):radial.normalize();
        if(flight==1||launch!=null) {
            if(!canRun())launch=null;
            else if(flight==1) {
                launch=new AlbatrossLaunch(boat.getId(),Mth.floor(getY()+.06),server.getGameTime());
            }
            if(launch!=null) {
                int turn=flight==1?AlbatrossLaunch.side(outward,wind,side):side;
                Vec3 course=course(outward,radius,turn);
                Vec3 stride=launch.step(server,position(),course,boat.getId(),flight,server.getGameTime());
                if(stride!=null&&server.noCollision(this,AlbatrossLaunch.sweep(getBoundingBox(),course))) {
                    side=turn;
                    point(course);
                    setDeltaMovement(stride);
                    resetFallDistance();
                    entityData.set(STROKE,AlbatrossLaunch.STROKE);
                    if(++flight>AlbatrossLaunch.RUN)launch=null;
                    return;
                }
                launch=null;
            }
        }
        double speed=wind.length();
        Vec3 path=course(outward,radius,side);
        double headwind=-path.dot(wind.normalize());
        double height=getY()-centre.y;
        boolean landing=flight>445&&boat==null||flight>1250;
        if(landing&&(isInWater()||onGround())) {
            flight=0;
            rest=boat==null?180:76;
            entityData.set(STROKE,0);
            return;
        }
        boolean power=!landing&&Flight.needsStroke(speed,height,flight);
        double target=landing?-.6:5.6+headwind*Math.min(3,speed*.58);
        double rise=Math.clamp((target-height)*.13,-.16,power?.23:.12);
        if(!landing&&!power&&speed<2.5)rise=-.047;
        Vec3 travel=path.scale(.34+Math.clamp(-headwind*speed*.013,-.06,.095)).add(0,rise,0);
        if(!level().hasChunkAt(BlockPos.containing(position().add(path.scale(3))))||
                !level().noCollision(this,getBoundingBox().expandTowards(path.scale(1.8)))) {
            travel=path.scale(-.12).add(0,.17,0);
            if(horizontalCollision)side=-side;
            power=true;
        }
        point(path);
        setDeltaMovement(getDeltaMovement().lerp(travel,.65).add(0,.033,0));
        resetFallDistance();
        entityData.set(STROKE,side*(power?2:1));
        flight++;
    }

    static Vec3 course(Vec3 outward,double radius,int side) {
        Vec3 along=new Vec3(-outward.z*side,0,outward.x*side);
        return along.add(outward.scale(Math.clamp((13-radius)*.26,-1.9,1.9))).normalize();
    }
    private void point(Vec3 path) {
        setYRot(PelagicFish.bearing(path));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
}
