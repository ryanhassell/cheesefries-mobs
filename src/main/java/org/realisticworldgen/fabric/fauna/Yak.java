package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.*;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.GaleSteppe;
import org.realisticworldgen.planet.PlanetModel;

/** The horse inventory handles packing, synchronisation, save data and drops.
 * Wheat replaces mounting. A tamed yak must never be culled by LandStock. */
public final class Yak extends AbstractChestedHorse implements Shearable, FollowLeaderGoal.Follower,
        HuddleGoal.Huddler, MobBehaviour.Busy {
    private static final EntityDataAccessor<Boolean> SHORN=SynchedEntityData.defineId(Yak.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BULL=SynchedEntityData.defineId(Yak.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Yak.class,EntityDataSerializers.INT);
    private static final ResourceKey<LootTable> FLEECE=ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath("realistic_worldgen","shearing/yak"));
    public enum Action { IDLE,GRAZE,HUDDLE,SLEEP,SHAKE }
    private FollowLeaderGoal follow;
    private UUID mother;
    private int bites,alarmUntil,shakeUntil;
    private long shornAt;
    private boolean pressed,snow;
    private MobBehaviour.Doing work=MobBehaviour.Doing.IDLE;
    public float graze,grazeO,rest,restO,close,closeO,shake,shakeO;

    public Yak(EntityType<? extends Yak> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createBaseChestedHorseAttributes().add(Attributes.MAX_HEALTH,38)
                .add(Attributes.MOVEMENT_SPEED,.202).add(Attributes.STEP_HEIGHT,1.15);
    }
    @Override protected void randomizeAttributes(net.minecraft.util.RandomSource random) {}
    public static boolean habitat(PlanetModel world,int x,int z) {
        return VicunaContent.coldPunaColumn(world,x,z)
                ||GaleSteppe.of(world).claims(x,Mth.floor(world.column(x,z).height()),z);
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        if(p==null||!level.canSeeSky(pos)||!level.getBlockState(pos.above()).isAir())return false;
        var floor=level.getBlockState(pos.below());
        return (level.getBlockState(pos).isAir()||level.getBlockState(pos).is(Blocks.SNOW))
                &&(VicunaContent.floor(floor)||floor.is(Blocks.SNOW_BLOCK)||floor.is(Blocks.POWDER_SNOW))
                &&habitat(p,pos.getX(),pos.getZ());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SHORN,false);
        data.define(BULL,false);
        data.define(ACTION,0);
    }
    public boolean bull() {return entityData.get(BULL);}
    public boolean shorn() {return entityData.get(SHORN);}
    public Action action() {return Action.values()[entityData.get(ACTION)];}
    public boolean golden() {return RareCoat.present(getUUID());}
    @Override public float getAgeScale() {return isBaby()?.45F:bull()?1.07F:1;}
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return getType().getDimensions().scale(getAgeScale());}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        boolean first=data==null;
        if(first)data=new AgeableMob.AgeableMobGroupData(true,.27F);
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        entityData.set(BULL,first&&!isBaby());
        refreshDimensions();
        return out;
    }
    @Override public boolean canUseSlot(EquipmentSlot slot) {
        return slot!=EquipmentSlot.SADDLE&&slot!=EquipmentSlot.BODY&&super.canUseSlot(slot);
    }
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    @Override protected void doPlayerRide(Player player) {}
    @Override public void setTamed(boolean tamed) {
        super.setTamed(tamed);
        if(tamed) {
            removeTag(LandStock.TAG);
            setPersistenceRequired();
        }
    }
    @Override public boolean isFood(ItemStack held) {return held.is(Items.WHEAT);}
    private boolean availableToBreed() {
        return isAlive()&&isTamed()&&getAge()==0&&!isPassenger()&&!isVehicle();
    }
    @Override public boolean canMate(Animal other) {
        return other instanceof Yak yak&&yak!=this&&availableToBreed()&&yak.availableToBreed()&&isInLove()&&yak.isInLove();
    }
    @Override public Yak getBreedOffspring(ServerLevel level,AgeableMob other) {
        var calf=YakContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(calf!=null) {
            calf.mother=other instanceof Yak partner&&bull()?partner.getUUID():getUUID();
            calf.setPersistenceRequired();
        }
        return calf;
    }
    @Override public boolean readyForShearing() {return isAlive()&&!shorn()&&!isBaby();}
    private boolean ownedBySomeoneElse(Player player) {
        // Older tamed yaks may lack a recorded owner. Keep their existing cargo accessible.
        var owner=getOwnerReference();
        return isTamed()&&owner!=null&&!owner.matches(player);
    }
    private boolean canUsePack(Player player) {
        return isTamed()&&!isBaby()&&!ownedBySomeoneElse(player);
    }
    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        // Protect the carrier before vanilla can attach, transfer or cut its lead.
        if(ownedBySomeoneElse(player)) {
            var held=player.getItemInHand(hand);
            if(held.is(Items.LEAD)||isLeashed()&&held.is(Items.SHEARS)||player.isSecondaryUseActive())
                return InteractionResult.PASS;
        }
        return super.interact(player,hand,location);
    }
    @Override public void openCustomInventoryScreen(Player player) {
        if(hasChest()&&canUsePack(player)) super.openCustomInventoryScreen(player);
    }
    @Override public void shear(ServerLevel level,SoundSource source,ItemStack tool) {
        if(!readyForShearing())return;
        level.playSound(null,this,SoundEvents.SHEEP_SHEAR,source,.4F,.85F);
        dropFromShearingLootTable(level,FLEECE,tool,(world,wool)->spawnAtLocation(world,wool,1));
        entityData.set(SHORN,true);
        shornAt=level.getGameTime();
        bites=0;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(isFood(held)) {
            if(!isTamed()) {
                if(getLeashHolder() instanceof Player holder&&holder!=player) return InteractionResult.PASS;
                if(level() instanceof ServerLevel) {
                    held.consume(1,player);
                    boolean tame=random.nextInt(3)==0;
                    if(tame)tameWithName(player);
                    level().broadcastEntityEvent(this,(byte)(tame?7:6));
                }
                return InteractionResult.SUCCESS;
            }
            if(isBaby()||availableToBreed()&&canFallInLove()) {
                if(level() instanceof ServerLevel) {
                    held.consume(1,player);
                    if(isBaby())ageUp(60);
                    else setInLove(player);
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        if(held.is(Items.SHEARS)&&readyForShearing()) {
            if(level() instanceof ServerLevel server) {
                shear(server,SoundSource.PLAYERS,held);
                held.hurtAndBreak(1,player,hand.asEquipmentSlot());
                gameEvent(GameEvent.SHEAR,player);
            }
            return InteractionResult.SUCCESS;
        }
        if(!isBaby()&&!bull()&&held.is(Items.BUCKET)) {
            if(!level().isClientSide()) {
                player.setItemInHand(hand,ItemUtils.createFilledResult(held,player,new ItemStack(Items.MILK_BUCKET)));
                playSound(SoundEvents.COW_MILK,.35F,.86F);
            }
            return InteractionResult.SUCCESS;
        }
        if(canUsePack(player)) {
            if(!hasChest()&&held.is(Items.CHEST)&&!player.isSecondaryUseActive())return super.mobInteract(player,hand);
            if(hasChest()&&(held.isEmpty()||player.isSecondaryUseActive())) {
                // Let the second hand perform an available action before opening the pack.
                if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()) {
                    var off=player.getOffhandItem();
                    if(isFood(off)&&availableToBreed()&&canFallInLove()
                            ||off.is(Items.LEAD)&&canBeLeashed()||off.is(Items.NAME_TAG)&&off.has(DataComponents.CUSTOM_NAME)
                            ||off.is(Items.SHEARS)&&readyForShearing()||off.is(Items.BUCKET)&&!bull())
                        return InteractionResult.PASS;
                }
                if(!level().isClientSide())openCustomInventoryScreen(player);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Flee());
        goalSelector.addGoal(2,new BreedGoal(this,.9) {
            @Override public boolean canContinueToUse() {
                return partner!=null&&canMate(partner)&&super.canContinueToUse();
            }
            @Override protected void breed() {
                // The selector can skip its continuation check on the final courtship tick.
                if(partner!=null&&canMate(partner)&&hasLineOfSight(partner)) super.breed();
            }
        });
        goalSelector.addGoal(3,new HuddleGoal(this,.86,15,1.7));
        goalSelector.addGoal(4,new FollowMotherGoal(this,this::motherNow,5,2.4,.95,1.27));
        goalSelector.addGoal(5,new GrazeGoal(this,this,.6,()->!isLeashed()&&!level().isDarkOutside()
                &&random.nextInt(shorn()?6:24)==0,GrazeGoal::forage,this::bite));
        goalSelector.addGoal(6,new Nap());
        follow=new FollowLeaderGoal(this,.84,18,3.8,220).steady();
        goalSelector.addGoal(7,follow);
        goalSelector.addGoal(8,new WaterAvoidingRandomStrollGoal(this,.65,160));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    private LivingEntity motherNow() {
        if(!isBaby()||!(level() instanceof ServerLevel level))return null;
        if(mother!=null&&level.getEntity(mother) instanceof Yak cow&&cow.isAlive())return cow;
        var cow=level.getEntitiesOfClass(Yak.class,getBoundingBox().inflate(16,6,16),
                y->!y.isBaby()&&!y.bull()&&y.isAlive()).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if(cow!=null)mother=cow.getUUID();
        return cow;
    }
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}
    private void bite(int worth) {if(shorn())bites=Math.min(6,bites+1);}
    @Override public float chill() {return snow?1:0;}
    @Override public boolean canHuddle() {return !isLeashed()&&!isInWater()&&alarmUntil<=tickCount;}
    @Override public void huddling(boolean on) {
        if(pressed&&!on&&!snow) {
            shakeUntil=tickCount+24;
            playSound(BigFaunaCall.YAK_SHAKE.event(),.19F,1);
        }
        pressed=on;
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {work=doing;}
    @Override public MobBehaviour.Doing doing() {return work;}
    @Override public void setDoingPhase(float phase) {}
    @Override protected float getSoundVolume() {return .16F;}
    @Override public int getAmbientSoundInterval() {return 540;}
    @Override protected SoundEvent getAmbientSound() {
        return action()==Action.SLEEP?null:(isBaby()?BigFaunaCall.YAK_CALF_GRUNT:BigFaunaCall.YAK_GRUNT).event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.YAK_SNORT.event();}
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(!super.hurtServer(level,source,amount))return false;
        for(var kin:level.getEntitiesOfClass(Yak.class,getBoundingBox().inflate(16,6,16),Yak::isAlive)) {
            kin.alarmUntil=kin.tickCount+120;
        }
        return true;
    }
    private final class Flee extends PanicGoal {
        Flee(){super(Yak.this,1.5);}
        @Override protected boolean shouldPanic() {return tickCount<alarmUntil||super.shouldPanic();}
    }
    private final class Nap extends Goal {
        int until;
        Nap(){setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return level().isDarkOutside()&&!snow&&canHuddle()&&onGround()&&random.nextInt(30)==0;}
        @Override public void start() {navigation.stop();until=tickCount+900;work=MobBehaviour.Doing.SLEEP;}
        @Override public boolean canContinueToUse() {return tickCount<until&&canHuddle()&&!snow&&level().isDarkOutside();}
        @Override public void stop() {work=MobBehaviour.Doing.IDLE;}
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level() instanceof ServerLevel server) {
            if((tickCount+getId())%40==0) {
                snow=server.isRaining()&&server.canSeeSky(blockPosition())&&MobSpawns.planet(server)!=null
                        &&FaunaClimate.at(server,blockPosition()).surfaceAirC()<=.5;
                if(shorn()&&bites>=6&&server.getGameTime()-shornAt>=24000)entityData.set(SHORN,false);
            }
            var act=pressed?Action.HUDDLE:tickCount<shakeUntil?Action.SHAKE:
                    work==MobBehaviour.Doing.SLEEP?Action.SLEEP:work==MobBehaviour.Doing.GRAZE?Action.GRAZE:Action.IDLE;
            entityData.set(ACTION,act.ordinal());
        } else {
            grazeO=graze; restO=rest; closeO=close; shakeO=shake;
            graze=Mth.approach(graze,action()==Action.GRAZE?1:0,.065F);
            close=Mth.approach(close,action()==Action.HUDDLE?1:0,.05F);
            rest=Mth.approach(rest,action()==Action.SLEEP?1:0,.032F);
            shake=Mth.approach(shake,action()==Action.SHAKE?1:0,.19F);
        }
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Bull",bull());
        out.putBoolean("Shorn",shorn());
        out.putLong("ShornAt",shornAt);
        out.putInt("FleeceBites",bites);
        if(mother!=null)out.putString("Dam",mother.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(BULL,in.getBooleanOr("Bull",false));
        entityData.set(SHORN,in.getBooleanOr("Shorn",false));
        shornAt=in.getLongOr("ShornAt",0);
        bites=in.getIntOr("FleeceBites",0);
        mother=null;
        try {mother=in.getString("Dam").map(UUID::fromString).orElse(null);}
        catch(IllegalArgumentException malformed) {mother=null;}
        refreshDimensions();
    }
}
