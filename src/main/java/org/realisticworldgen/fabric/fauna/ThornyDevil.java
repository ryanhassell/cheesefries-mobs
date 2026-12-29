package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Morning dew or damp sand at the water's edge starts a slow capillary drink. */
public final class ThornyDevil extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Integer> FLOW=SynchedEntityData.defineId(ThornyDevil.class,EntityDataSerializers.INT);
    private static final int SIP=66;
    public float flow,flowO;
    public ThornyDevil(EntityType<? extends ThornyDevil> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.17);
    }
    public static boolean range(PlanetModel p,int x,int z) {
        return HornedLizard.range(p,x,z)&&MobSpawns.thermal(p,x,z)>.38;
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&range(p,pos.getX(),pos.getZ())&&Scree.step(level,pos)&&level.canSeeSky(pos)
                &&HornedLizard.loose(level,pos.below());
    }
    private static boolean dawn(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=23300||t<1800;
    }
    public static boolean coolMorning(long clock,double airC) {
        return dawn(clock)&&airC>0&&airC<=19;
    }
    // Vanilla biome temperatures have no overnight cooling. Use exposed desert dawn as the cue.
    static boolean vanillaDew(long clock,ResourceKey<Level> dimension,String biome) {
        return dawn(clock)&&dimension==Level.OVERWORLD&&VanillaHabitats.accepts("thorny_devil",biome);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLOW,0);
    }
    public int progress() {return entityData.get(FLOW);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.45));
        goalSelector.addGoal(2,new Drink());
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.86,73));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .12F;}
    @Override public int getAmbientSoundInterval() {return 430;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.THORNY_DEVIL_SCUFF.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.THORNY_DEVIL_HUFF.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            flowO=flow;
            flow=progress()==0?0:progress()/(float)SIP;
        }
    }
    private final class Drink extends Goal {
        private int ready,age;
        private BlockPos patch,water;
        Drink() {setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP,Flag.LOOK));}
        private boolean dew() {
            if(!(level() instanceof ServerLevel server))return false;
            long clock=server.getDefaultClockTime();
            if(!dawn(clock))return false;
            if(MobSpawns.planet(server)!=null)
                return coolMorning(clock,FaunaClimate.at(server,blockPosition()).surfaceAirC());
            return vanillaDew(clock,server.dimension(),VanillaWildlife.biome(server,blockPosition()));
        }
        private boolean still() {
            return patch!=null&&isAlive()&&!isNoAi()&&hurtTime==0&&onGround()&&!isInWater()&&!isOnFire()
                    &&!isPassenger()&&!isVehicle()&&!mayBeLeashed()
                    &&getOnPos().equals(patch)&&level().hasChunkAt(blockPosition())
                    &&HornedLizard.loose(level(),patch)&&level().canSeeSky(blockPosition());
        }
        // The source must touch the sand under the lizard. Never take water or walk into it.
        private boolean quietSource(BlockPos pos) {
            if(!level().hasChunkAt(pos))return false;
            var state=level().getBlockState(pos);
            return state.is(Blocks.WATER)&&state.getFluidState().isSource()
                    &&level().getBlockState(pos.above()).isAir()
                    &&level().getEntitiesOfClass(Player.class,new AABB(pos),
                            p->p.isAlive()&&!p.isSpectator()&&!p.isPassenger()).isEmpty();
        }
        private boolean available() {
            return water==null?dew():quietSource(water);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||level().isClientSide())return false;
            ready=tickCount+28;
            patch=getOnPos().immutable();
            water=null;
            if(!still())return false;
            if(level().dimension()==Level.OVERWORLD) {
                for(var dir:Direction.Plane.HORIZONTAL) {
                    var side=patch.relative(dir);
                    if(quietSource(side)) {
                        water=side;
                        return true;
                    }
                }
            }
            return dew();
        }
        @Override public void start() {navigation.stop();age=0;}
        @Override public boolean canContinueToUse() {
            return age<SIP+12&&still()&&(age%5!=0||available());
        }
        @Override public void tick() {
            // The selector can tick a running goal between continuation checks.
            if(patch==null)return;
            if(age==SIP-1&&(!still()||!available())) {stop();return;}
            if(water!=null) {
                double x=water.getX()+.5,z=water.getZ()+.5;
                float yaw=(float)Math.toDegrees(Math.atan2(getX()-x,z-getZ()));
                setYRot(Mth.approachDegrees(getYRot(),yaw,12));
                yBodyRot=yHeadRot=getYRot();
            }
            age++;
            entityData.set(FLOW,age);
            if(age==SIP) {
                heal(1);
                playSound(BigFaunaCall.THORNY_DEVIL_SIP.event(),.13F,1);
            }
        }
        @Override public void stop() {
            patch=water=null;
            entityData.set(FLOW,0);
            ready=tickCount+(age>=SIP?3100:50);
        }
    }
}
