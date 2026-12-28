package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** The lizard settles into loose sand without disturbing the floor block. */
public final class HornedLizard extends PathfinderMob implements ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() { return restoredLocalCoat; }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat = true;
        super.readAdditionalSaveData(input);
    }

    private static final Identifier GYPSUM_SAND=Identifier.fromNamespaceAndPath("realistic_worldgen","gypsum_sand");
    private static final EntityDataAccessor<Integer> DEPTH=SynchedEntityData.defineId(HornedLizard.class,EntityDataSerializers.INT);
    private static final int COVER=24,HIDE_TICKS=152;
    public float buried,buriedO;
    public HornedLizard(EntityType<? extends HornedLizard> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.22);
    }
    public static boolean range(PlanetModel p,int x,int z) {
        return DesertTortoiseContent.scrubColumn(p,x,z)||MobSpawns.fennecColumn(p,x,z);
    }
    static boolean loose(LevelAccessor level,BlockPos floor) {
        if(!level.hasChunkAt(floor))return false;
        var b=level.getBlockState(floor);
        return b.is(Blocks.SAND)||b.is(Blocks.RED_SAND)||GYPSUM_SAND.equals(BuiltInRegistries.BLOCK.getKey(b.getBlock()));
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&range(p,pos.getX(),pos.getZ())&&Scree.step(level,pos)&&loose(level,pos.below());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DEPTH,0);
    }
    public float depth() {return entityData.get(DEPTH)/(float)COVER;}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.4));
        goalSelector.addGoal(2,new Hide());
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.78,100));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .13F;}
    @Override public int getAmbientSoundInterval() {return 435;}
    @Override protected SoundEvent getAmbientSound() {
        return depth()>0?null:BigFaunaCall.TEXAS_HORNED_LIZARD_RUSTLE.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.TEXAS_HORNED_LIZARD_HISS.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            buriedO=buried;
            buried=Mth.approach(buried,depth(),.12F);
        }
    }
    // Two brief looks between the normal shuffle under the sand and the final emergence.
    static int sandDepth(int age,boolean watching) {
        int depth=Math.clamp(Math.min(age,(HIDE_TICKS-age)*2),0,COVER);
        if(!watching)return depth;
        int beat=Math.min(Math.abs(age-54),Math.abs(age-106));
        return Math.min(depth,6+2*Math.max(0,beat-4));
    }
    private final class Hide extends Goal {
        private int ready,age,nextSearch;
        private BlockPos patch;
        private AntTrail trail;
        Hide() {setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP,Flag.LOOK));}
        private boolean exposed() {
            return level().getNearestPlayer(getX(),getY(),getZ(),5,e->e instanceof Player p&&p.isAlive()
                    &&!p.isSpectator()&&!p.isCreative()&&!p.isShiftKeyDown())!=null;
        }
        private boolean visible(AntTrail ants,double distanceSqr) {
            if(distanceSqr<.25||distanceSqr>9||ants.level()!=level()||!ants.isAlive()||ants.leaving()||ants.isInvisible()
                    ||Math.abs(ants.getY()-getY())>.4)return false;
            // Trails can be centred exactly on a chunk edge. Include the ray's end margin.
            return level().hasChunksAt(Mth.floor(Math.min(getX(),ants.getX())-1e-5),Mth.floor(Math.min(getZ(),ants.getZ())-1e-5),
                    Mth.floor(Math.max(getX(),ants.getX())+1e-5),Mth.floor(Math.max(getZ(),ants.getZ())+1e-5))
                    &&hasLineOfSight(ants);
        }
        private void watchTrail() {
            if(tickCount<nextSearch||level().isRaining())return;
            nextSearch=tickCount+80;
            double nearest=Double.MAX_VALUE;
            for(var ants:level().getEntitiesOfClass(AntTrail.class,getBoundingBox().inflate(3,.4,3))) {
                double distance=distanceToSqr(ants);
                if(distance>=nearest||!visible(ants,distance))continue;
                trail=ants;
                nearest=distance;
            }
        }
        private void track() {
            // A lost trail sends the lizard back under cover for the rest of this hide.
            if(!trail.isAlive()||trail.leaving()||age>=120||age%5==0&&(exposed()||level().isRaining()
                    ||!Lion.daylight(level().getDefaultClockTime())||!visible(trail,distanceToSqr(trail)))) {
                trail=null;
                return;
            }
            if(age<=COVER) {
                float yaw=(float)(Mth.atan2(trail.getZ()-getZ(),trail.getX()-getX())*Mth.RAD_TO_DEG)-90;
                setYRot(Mth.approachDegrees(getYRot(),yaw,10));
                yBodyRot=yHeadRot=getYRot();
            }
        }
        private boolean free() {return isAlive()&&hurtTime==0&&onGround()&&!isInWater()&&!isPassenger()&&!isLeashed();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!free())return false;
            ready=tickCount+12;
            patch=getOnPos().immutable();
            trail=null;
            if(!loose(level(),patch))return false;
            if(exposed()||!Lion.daylight(level().getDefaultClockTime()))return true;
            watchTrail();
            return trail!=null||random.nextInt(14)==0;
        }
        @Override public void start() {
            navigation.stop();
            age=0;
            playSound(BigFaunaCall.TEXAS_HORNED_LIZARD_SHUFFLE.event(),.15F,1);
        }
        @Override public boolean canContinueToUse() {
            return patch!=null&&age<HIDE_TICKS&&free()&&patch.equals(getOnPos())&&loose(level(),patch);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            age++;
            if(trail!=null)track();
            entityData.set(DEPTH,sandDepth(age,trail!=null));
        }
        @Override public void stop() {
            if(patch==null)return;
            trail=null;
            patch=null;
            entityData.set(DEPTH,0);
            ready=tickCount+145;
        }
    }
}
