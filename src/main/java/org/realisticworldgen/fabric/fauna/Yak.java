package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.SimpleContainer;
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
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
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
    public enum Action {
        IDLE,GRAZE,HUDDLE,SLEEP,SHAKE,SHELTER_LEFT,SHELTER_RIGHT;
        public int shelterSide() {return this==SHELTER_LEFT?1:this==SHELTER_RIGHT?-1:0;}
    }
    private FollowLeaderGoal follow;
    private UUID mother;
    private int bites,alarmUntil,shakeUntil;
    private long shornAt;
    private boolean pressed,snow;
    private ShelterPair shelter;
    private int nextShelter;
    private MobBehaviour.Doing work=MobBehaviour.Doing.IDLE;
    public float graze,grazeO,rest,restO,close,closeO,shake,shakeO;
    public float shelterSide,shelterSideO;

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
    /** A lead saved by UUID still protects the yak before its holder loads. A fence has no owner. */
    boolean leadAllows(Player player) {
        if(getLeashHolder() instanceof Player holder) return holder==player;
        var lead=getLeashData();
        return lead==null||lead.delayedLeashInfo==null
                ||lead.delayedLeashInfo.map(id->id.equals(player.getUUID()),knot->true);
    }
    private boolean canUsePack(Player player) {
        return isTamed()&&!isBaby()&&!ownedBySomeoneElse(player);
    }
    @Override protected void createInventory() {
        // Keep the horse's slot copy on resize. Its menu also calls stillValid before each click.
        var previous=inventory;
        inventory=new SimpleContainer(getInventorySize()) {
            @Override public boolean stillValid(Player player) {
                return hasChest()&&canUsePack(player);
            }
        };
        if(previous==null)return;
        int retained=Math.min(previous.getContainerSize(),inventory.getContainerSize());
        for(int i=0;i<retained;i++) {
            var stack=previous.getItem(i);
            if(!stack.isEmpty())inventory.setItem(i,stack.copy());
        }
    }
    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        // Vanilla can replace a saved lead before its holder loads, bypassing leadAllows on the next wheat offer.
        if(mayBeLeashed()&&!isLeashed()&&player.getItemInHand(hand).is(Items.LEAD)) return InteractionResult.PASS;
        // Vanilla unties a led yak before mobInteract. Keep the rope through a hay offer and repeat clicks.
        if(!player.isSecondaryUseActive()&&canUsePack(player)&&(level().isClientSide()||getOwnerReference()!=null)
                &&(shorn()||getLeashHolder()==player)) {
            var held=player.getItemInHand(hand);
            if(held.is(Items.HAY_BLOCK))return offerHay(player,held);
            if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&player.getOffhandItem().is(Items.HAY_BLOCK))
                return InteractionResult.PASS;
        }
        // Protect the carrier before vanilla can attach, transfer or cut its lead.
        if(ownedBySomeoneElse(player)) {
            var held=player.getItemInHand(hand);
            if(held.is(Items.LEAD)||isLeashed()&&held.is(Items.SHEARS)||player.isSecondaryUseActive())
                return InteractionResult.PASS;
        }
        return super.interact(player,hand,location);
    }
    private InteractionResult offerHay(Player player,ItemStack hay) {
        if(!isAlive()||!player.isAlive()||player.isRemoved()||player.isSpectator()||player.level()!=level()
                ||hay.getCount()>hay.getMaxStackSize())return InteractionResult.PASS;
        if(level().isClientSide()||!shorn())return InteractionResult.SUCCESS;
        if(!(level() instanceof ServerLevel server)||server.getEntity(player.getUUID())!=player
                ||!player.isWithinEntityInteractionRange(this,0)||!player.hasLineOfSight(this))return InteractionResult.PASS;
        var stage=Fleece.stage(shornAt,server.getGameTime(),bites);
        if(stage==Fleece.GROWING) {
            player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.yak.growing",
                    "Keep the hay. Fleece needs a full day after shearing."));
            return InteractionResult.SUCCESS;
        }
        // A bale replaces missing pasture on a long trip. Never charge for a coat already due naturally.
        if(stage==Fleece.NEEDS_HAY) {
            hay.consume(1,player);
            bites=Fleece.BITES;
        }
        entityData.set(SHORN,false);
        player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.yak.regrown",
                "Your yak’s fleece has grown back."));
        return InteractionResult.SUCCESS;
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
        // Keep vanilla's calf age lock, including its cooldown and item cost, without enabling horse mounting.
        if(isBaby()&&held.is(Items.GOLDEN_DANDELION)) {
            if(ownedBySomeoneElse(player)||!leadAllows(player))
                return InteractionResult.PASS;
            return super.mobInteract(player,hand);
        }
        if(isFood(held)) {
            if(!isTamed()) {
                if(!leadAllows(player)) return InteractionResult.PASS;
                if(level() instanceof ServerLevel) {
                    held.consume(1,player);
                    boolean tame=random.nextInt(3)==0;
                    if(tame)tameWithName(player);
                    level().broadcastEntityEvent(this,(byte)(tame?7:6));
                }
                return InteractionResult.SUCCESS;
            }
            if(canAgeUp()||availableToBreed()&&canFallInLove()) {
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
            // Load a mining haul directly. Sneaking still opens the normal pack menu.
            if(hasChest()&&!player.isSecondaryUseActive()&&(level().isClientSide()||getOwnerReference()!=null)) {
                if(held.is(ConventionalItemTags.RAW_MATERIALS))return loadOre(player,hand,held);
                if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&player.getOffhandItem().is(ConventionalItemTags.RAW_MATERIALS))
                    return InteractionResult.PASS;
            }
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
    private InteractionResult loadOre(Player player,InteractionHand hand,ItemStack held) {
        if(!isAlive()||!player.isAlive()||player.isSpectator()||player.level()!=level())return InteractionResult.PASS;
        if(level().isClientSide())return InteractionResult.SUCCESS;
        if(!(level() instanceof ServerLevel server)||server.getEntity(player.getUUID())!=player
                ||!player.isWithinEntityInteractionRange(this,0)||!player.hasLineOfSight(this)
                ||held.getCount()>inventory.getMaxStackSize(held))return InteractionResult.PASS;
        // SimpleContainer merges matching components first and returns a separate remainder.
        // Replace the hand like a slot move so creative mode cannot refill the transferred stack.
        var rest=inventory.addItem(held);
        int loaded=held.getCount()-rest.getCount();
        if(loaded>0) {
            player.setItemInHand(hand,rest);
            player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.yak.loaded",
                    "Packed %s × %s.",loaded,held.getHoverName()));
        } else player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.yak.full",
                "No room in your yak’s pack."));
        return InteractionResult.SUCCESS;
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
        goalSelector.addGoal(3,new Shelter());
        goalSelector.addGoal(4,new HuddleGoal(this,.86,15,1.7));
        goalSelector.addGoal(5,new FollowMotherGoal(this,this::motherNow,5,2.4,.95,1.27));
        goalSelector.addGoal(5,new ComeToLead());
        goalSelector.addGoal(6,new GrazeGoal(this,this,.6,()->!isLeashed()&&!level().isDarkOutside()
                &&random.nextInt(shorn()?6:24)==0,GrazeGoal::forage,this::bite));
        goalSelector.addGoal(7,new Nap());
        follow=new FollowLeaderGoal(this,.84,18,3.8,220).steady();
        goalSelector.addGoal(8,follow);
        goalSelector.addGoal(9,new WaterAvoidingRandomStrollGoal(this,.65,160));
        goalSelector.addGoal(10,new RandomLookAroundGoal(this));
    }

    /** Crouch and show a lead to one pack yak. Let it look back before it starts walking. */
    enum PackCall {
        STOP,LOOK,PATH,WALK;
        static final int RANGE=16,NOTICE=8;
        static final double ARRIVAL_SQR=2.5*2.5;
        static boolean aimed(Vec3 eye,Vec3 view,AABB body) {
            return body.inflate(.1).clip(eye,eye.add(view.scale(RANGE))).isPresent();
        }
        static PackCall step(int elapsed,double distanceSqr,boolean signal,boolean aimed) {
            if(!signal||elapsed<0||elapsed>=128||distanceSqr>RANGE*RANGE||distanceSqr<=ARRIVAL_SQR)return STOP;
            if(elapsed<NOTICE)return aimed&&distanceSqr>=16?LOOK:STOP;
            return (elapsed-NOTICE)%20==0?PATH:WALK;
        }
        static boolean arrived(int elapsed,double distanceSqr,Vec3 start,Vec3 here) {
            return start!=null&&elapsed>NOTICE&&elapsed<128&&distanceSqr<=ARRIVAL_SQR
                    &&here.subtract(start).horizontalDistanceSqr()>=1;
        }
    }
    private final class ComeToLead extends Goal {
        private Player caller;
        private Vec3 walkFrom;
        private int next,began;
        ComeToLead() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private Player signal() {
            if(!isTamed()||!hasChest()||isBaby()||!isAlive()||isNoAi()||mayBeLeashed()||isPassenger()||isVehicle()
                    ||isInLove()||isInWater()||isInLava()||isOnFire()||hurtTime>0||tickCount<alarmUntil
                    ||getTarget()!=null||!(level() instanceof ServerLevel server))return null;
            var owner=getOwnerReference();
            if(owner==null||!(server.getEntity(owner.getUUID()) instanceof Player p)||p.level()!=server
                    ||!p.isAlive()||p.isSpectator()||p.isPassenger()||!p.onGround()||!p.isShiftKeyDown()
                    ||p.isUsingItem()||!p.isHolding(Items.LEAD)||distanceToSqr(p)>PackCall.RANGE*PackCall.RANGE
                    ||!hasLineOfSight(p))return null;
            return p;
        }
        private PackCall instruction(Player player,int elapsed) {
            if(player==null)return PackCall.STOP;
            return PackCall.step(elapsed,distanceToSqr(player),caller==null||player==caller,
                    elapsed<PackCall.NOTICE&&PackCall.aimed(player.getEyePosition(),player.getViewVector(1),getBoundingBox()));
        }
        @Override public boolean canUse() {
            if(tickCount<next||!onGround())return false;
            next=tickCount+8;
            var player=signal();
            if(instruction(player,0)!=PackCall.LOOK)return false;
            caller=player;
            return true;
        }
        @Override public void start() {began=tickCount;navigation.stop();}
        @Override public boolean canContinueToUse() {return caller!=null;}
        @Override public void tick() {
            if(caller==null)return;
            var player=signal();
            int elapsed=tickCount-began;
            var step=instruction(player,elapsed);
            if(step==PackCall.STOP) {
                // A lost signal or the owner walking up to a stationary yak is not a completed recall.
                if(player==caller&&onGround()&&PackCall.arrived(elapsed,distanceToSqr(player),walkFrom,position())) {
                    getLookControl().setLookAt(player,25,20);
                    int size=inventory.getContainerSize(),free=0;
                    for(int i=0;i<size;i++)if(inventory.getItem(i).isEmpty())free++;
                    player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.yak.arrival",
                            "Your yak has %s of %s pack slots free.",free,size));
                    if(!isSilent())playSound(BigFaunaCall.YAK_GRUNT.event(),.13F,1F);
                }
                stop();
                return;
            }
            getLookControl().setLookAt(caller,25,20);
            if(step==PackCall.PATH) {
                var path=navigation.createPath(caller,1);
                if(path==null||!path.canReach()||!navigation.moveTo(path,1.05))stop();
                else if(walkFrom==null)walkFrom=position();
            }
        }
        @Override public void stop() {
            caller=null;
            walkFrom=null;
            next=tickCount+30;
            navigation.stop();
        }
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

    /** A calf already beside its dam turns parallel and folds down against her skirt. */
    record Flank(float yaw,int side) {
        static Flank beside(Vec3 offset,float cowYaw) {
            double d=offset.horizontalDistance();
            if(d<1.35||d>1.85||Math.abs(offset.y)>.13)return null;
            float yaw=(float)(Mth.atan2(offset.z,offset.x)*Mth.RAD_TO_DEG);
            int side=Math.abs(Mth.wrapDegrees(yaw-cowYaw))>90?-1:1;
            if(side<0)yaw+=180;
            return Math.abs(Mth.wrapDegrees(yaw-cowYaw))<=35?new Flank(yaw,side):null;
        }
        Action action(boolean calf) {
            int inward=calf?-side:side;
            return inward>0?Action.SHELTER_LEFT:Action.SHELTER_RIGHT;
        }
    }
    private boolean shelterReady() {
        return snow&&canHuddle()&&isAlive()&&!isNoAi()&&onGround()&&!isPassenger()&&!isVehicle()
                &&!isOnFire()&&!isInLava()&&hurtTime==0&&getTarget()==null&&!isInLove()&&!isStanding()&&!isEating()
                &&!hasChest()&&!shorn()&&work==MobBehaviour.Doing.IDLE&&tickCount>=shakeUntil
                &&navigation.isDone()&&getDeltaMovement().horizontalDistanceSqr()<.025*.025;
    }
    static boolean snowClears(int layers,double aboveBlock) {
        return (layers-1)*.125<=aboveBlock;
    }
    private boolean roomToTurn() {
        var level=level();
        double r=isBaby()?.83:1.7;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(getX()-r,getY(),getZ()-r),
                BlockPos.containing(getX()+r,getY()+r,getZ()+r))) {
            if(!level.isLoaded(p))return false;
            var state=level.getBlockState(p);
            if(state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS))continue;
            if(!state.is(Blocks.SNOW)||!snowClears(state.getValue(SnowLayerBlock.LAYERS),getY()-p.getY()))return false;
        }
        return true;
    }
    private static final class ShelterPair {
        final Yak calf,cow;
        final Flank flank;
        final Vec3 calfStart,cowStart;
        long until;
        int joined;
        boolean tucked;
        ShelterPair(Yak calf,Yak cow,Flank flank) {
            this.calf=calf; this.cow=cow; this.flank=flank;
            calfStart=calf.position(); cowStart=cow.position();
            // The two selectors can start on different ticks. Let an unanswered invitation expire.
            until=calf.level().getGameTime()+38;
        }
        boolean valid() {
            return calf.shelter==this&&cow.shelter==this&&calf.level()==cow.level()
                    &&calf.level().getGameTime()<until&&calf.isBaby()&&!cow.isBaby()&&!cow.bull()
                    &&cow.getUUID().equals(calf.mother)&&calf.shelterReady()&&cow.shelterReady()
                    &&calf.distanceToSqr(calfStart)<.0025&&cow.distanceToSqr(cowStart)<.0025;
        }
        void release() {
            for(var yak:new Yak[]{cow,calf})if(yak.shelter==this) {
                yak.shelter=null;
                yak.nextShelter=yak.tickCount+(tucked?240:60)+yak.random.nextInt(60);
                if(tucked)yak.huddling(false);
            }
        }
    }
    final class Shelter extends Goal {
        private ShelterPair current;
        Shelter() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(shelter!=null) {
                if(shelter.valid())return true;
                shelter.release();
                return false;
            }
            if(!isBaby()||tickCount<nextShelter||!shelterReady())return false;
            nextShelter=tickCount+24+random.nextInt(16);
            // Never replace a remembered dam just because her chunk is out of range.
            var parent=mother==null?motherNow():level().getEntity(mother);
            if(!(parent instanceof Yak cow)||cow.isBaby()||cow.bull()||cow.shelter!=null
                    ||cow.tickCount<cow.nextShelter||!cow.shelterReady())return false;
            var flank=Flank.beside(position().subtract(cow.position()),cow.getYRot());
            if(flank==null||cow.getBoundingBox().intersects(getBoundingBox())||!cow.roomToTurn()||!roomToTurn())return false;
            shelter=cow.shelter=new ShelterPair(Yak.this,cow,flank);
            return true;
        }
        @Override public void start() {
            current=shelter;
            current.joined++;
            navigation.stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return current!=null&&current.valid();}
        @Override public void tick() {
            if(!canContinueToUse()||tickCount%8==0&&!roomToTurn()) {stop();return;}
            if(current.joined<2)return;
            float yaw=Mth.approachDegrees(getYRot(),current.flank.yaw,8);
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
            if(!isBaby()||current.tucked||Math.abs(Mth.wrapDegrees(yaw-current.flank.yaw))>.5F
                    ||Math.abs(Mth.wrapDegrees(current.cow.getYRot()-current.flank.yaw))>.5F)return;
            current.tucked=true;
            current.until=level().getGameTime()+100+random.nextInt(41);
            huddling(true);
            current.cow.huddling(true);
            playSound(BigFaunaCall.YAK_CALF_GRUNT.event(),.14F,1.04F);
        }
        @Override public void stop() {
            if(current!=null)current.release();
            current=null;
        }
    }
    enum Fleece {
        GROWING,NEEDS_HAY,READY;
        static final int BITES=6;
        static Fleece stage(long shornAt,long now,int bites) {
            if(now-shornAt<24000L)return GROWING;
            return bites<BITES?NEEDS_HAY:READY;
        }
    }
    private void bite(int worth) {if(shorn())bites=Math.min(Fleece.BITES,bites+1);}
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
        return action()==Action.SLEEP||shelter!=null?null:(isBaby()?BigFaunaCall.YAK_CALF_GRUNT:BigFaunaCall.YAK_GRUNT).event();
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
    Action currentAction() {
        if(shelter!=null&&shelter.tucked)return shelter.flank.action(this==shelter.calf);
        if(pressed)return Action.HUDDLE;
        if(tickCount<shakeUntil)return Action.SHAKE;
        return work==MobBehaviour.Doing.SLEEP?Action.SLEEP:work==MobBehaviour.Doing.GRAZE?Action.GRAZE:Action.IDLE;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level() instanceof ServerLevel server) {
            if((tickCount+getId())%40==0) {
                snow=server.isRaining()&&server.canSeeSky(blockPosition())&&MobSpawns.planet(server)!=null
                        &&FaunaClimate.at(server,blockPosition()).surfaceAirC()<=.5;
                if(shorn()&&Fleece.stage(shornAt,server.getGameTime(),bites)==Fleece.READY)entityData.set(SHORN,false);
            }
            entityData.set(ACTION,currentAction().ordinal());
        } else {
            grazeO=graze; restO=rest; closeO=close; shakeO=shake; shelterSideO=shelterSide;
            var act=action();
            graze=Mth.approach(graze,act==Action.GRAZE?1:0,.065F);
            close=Mth.approach(close,act==Action.HUDDLE?1:0,.05F);
            rest=Mth.approach(rest,act==Action.SLEEP?1:0,.032F);
            shake=Mth.approach(shake,act==Action.SHAKE?1:0,.19F);
            shelterSide=Mth.approach(shelterSide,act.shelterSide(),.065F);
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
        // The horse rebuild copies slots for resizing. A saved pack replaces them, including empty slots.
        inventory.clearContent();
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
