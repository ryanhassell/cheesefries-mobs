package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** The lizard settles into loose sand without disturbing the floor block. */
public final class HornedLizard extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DEPTH=SynchedEntityData.defineId(HornedLizard.class,EntityDataSerializers.INT);
    private static final int COVER=24;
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
        return b.is(Blocks.SAND)||b.is(Blocks.RED_SAND)||b.is(org.realisticworldgen.fabric.WorldgenContent.GYPSUM_SAND);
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
    private final class Hide extends Goal {
        private int ready,age;
        private BlockPos patch;
        Hide() {setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP,Flag.LOOK));}
        private boolean exposed() {
            var watcher=level().getNearestPlayer(HornedLizard.this,5);
            return watcher instanceof Player player&&!player.isSpectator()&&!player.isCreative()&&!player.isShiftKeyDown();
        }
        private boolean free() {return onGround()&&!isInWater()&&!isPassenger()&&!isLeashed();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!free())return false;
            ready=tickCount+12;
            patch=getOnPos().immutable();
            return loose(level(),patch)&&(exposed()||!Lion.daylight(level().getDefaultClockTime())||random.nextInt(14)==0);
        }
        @Override public void start() {
            navigation.stop();
            age=0;
            playSound(BigFaunaCall.TEXAS_HORNED_LIZARD_SHUFFLE.event(),.15F,1);
        }
        @Override public boolean canContinueToUse() {
            return age<152&&free()&&patch.equals(getOnPos())&&loose(level(),patch);
        }
        @Override public void tick() {
            age++;
            entityData.set(DEPTH,Math.min(COVER,Math.min(age,(152-age)*2)));
        }
        @Override public void stop() {entityData.set(DEPTH,0);ready=tickCount+145;}
    }
}
