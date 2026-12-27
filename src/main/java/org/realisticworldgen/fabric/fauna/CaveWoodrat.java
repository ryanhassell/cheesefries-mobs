package org.realisticworldgen.fabric.fauna;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.DrumFleeGoal;
import org.realisticworldgen.fabric.mob.HomeRestGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.TradeRatGoal;
import org.realisticworldgen.planet.Year;

/** VU-F2 (D2 F-B). THE CAVE WOODRAT: the bushy-tailed woodrat, the packrat that dens in lava tubes, about a rabbit's length.
 *
 *  <ul>
 *  <li>BY DAY it rests at its home spot ({@link HomeRestGoal}: the place it first stood, a spot of its own beside it); AT NIGHT it
 *      roams ({@link RoamGoal}, each rat with its own stride, range and rest, so a den does not move as one).</li>
 *  <li>TRADE RAT ({@link TradeRatGoal}): awake, every 40 ticks it may take one item of the tag
 *      {@code realistic_worldgen:woodrat_trinkets} within 6 blocks, dropping what it already carries for it, and carries the newest
 *      home. What it carries is its main-hand slot (saved with it) and falls where it dies.</li>
 *  <li>ALARM ({@link DrumFleeGoal}): a player within 8 blocks (4 if sneaking; never a creative or spectating one) or one of the
 *      two volcanic undead makes it DRUM its hind feet for a second and a half, then run home.</li>
 *  </ul>
 *  Nothing here scans an area outside a countdown; at rest it costs one decrement a tick.
 *
 *  <h2>The render contract</h2>
 *  Public client-eased fields {@code alert} (0..1), {@code carry} (0..1) and {@code drum} (a phase, 0..1 repeating), each with
 *  its {@code O} for the last tick, and {@link #individual()}. */
public final class CaveWoodrat extends PathfinderMob implements TradeRatGoal.Trader,DrumFleeGoal.Alarmed {
    private static final EntityDataAccessor<Boolean> ALERT=SynchedEntityData.defineId(CaveWoodrat.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRYING=SynchedEntityData.defineId(CaveWoodrat.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(CaveWoodrat.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> DEN_TAP=SynchedEntityData.defineId(CaveWoodrat.class,EntityDataSerializers.LONG);

    /** Rabbit-sized. */
    public static final float WIDTH=.4F,HEIGHT=.45F;
    private static final EntityDataAccessor<Optional<BlockPos>> MIDDEN=SynchedEntityData.defineId(CaveWoodrat.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    final WoodratMidden midden=new WoodratMidden();
    /** The drum loop in ticks (six beats a loop, the model's own count). */
    public static final int DRUM_LOOP=30;
    /** Spawn: no lava within this many blocks, and at most this many of its kind within {@link #HALL} blocks. */
    public static final int LAVA_CLEAR=4,MOST_PER_HALL=3,HALL=16;
    /** Types the rat fears besides a player: the volcanic undead, named by type id so this compiles without them. */
    public static final String NAMESPACE="realistic_worldgen";
    public static final java.util.Set<String> FEARED_UNDEAD=java.util.Set.of("smoldered","embered");
    public static final double ALARM=DrumFleeGoal.REACH,ALARM_SNEAKING=4;

    private BlockPos home;
    private long tradedAt=-1;
    private ItemStack delivery;
    /** Client only, eased. */
    public float alert,alertO,carry,carryO,drum,drumO;

    public CaveWoodrat(EntityType<? extends CaveWoodrat> type,Level level) {
        super(type,level);
        // Courtship creates young without finalizeSpawn. A saved coat overrides this initial roll on load.
        if(!level.isClientSide()) rollVariant();
        // It never walks into lava or fire (vanilla's animals' own malus).
        setPathfindingMalus(PathType.LAVA,-1);
        setPathfindingMalus(PathType.FIRE,-1);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR,8);
        setPathfindingMalus(PathType.WATER,8);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6.0)
                .add(Attributes.MOVEMENT_SPEED,.26)
                .add(Attributes.FOLLOW_RANGE,16)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new DrumFleeGoal(this,this,this::fears,ALARM,1.5));
        goalSelector.addGoal(2,new TradeRatGoal(this,this,stack->stack.is(CaveWoodratContent.TRINKETS),1.0));
        // By day it is at home; at night it goes about, with a stride, a range and a rest of its own.
        goalSelector.addGoal(3,new HomeRestGoal(this,this::home,()->!awake(),this::individualD,.9));
        goalSelector.addGoal(3,new WoodratDenTap(this));
        goalSelector.addGoal(3,new WoodratGlintGoal(this));
        float own=individual();
        goalSelector.addGoal(4,new RoamGoal(this,.85+.2*own,4+(int)(own*4),10+(int)(own*8),24+(int)(own*16),this::home,
                60+(int)(own*140),this::awake));
        goalSelector.addGoal(5,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MIDDEN,Optional.empty());
        data.define(ALERT,false);
        data.define(CARRYING,false);
        data.define(VARIANT,CaveWoodratVariant.BUFF_GREY.id());
        data.define(DEN_TAP,-1L);
    }

    // ---------------------------------------------------------------- the hours, what it fears

    /** A night rat: awake when it is not daylight (the otter's own day, pure on the share of the day). */
    public static boolean nocturnal(float withinDay) {return !RiverOtter.daylit(withinDay);}
    @Override public boolean awake() {return nocturnal(Year.withinDay(level().getDefaultClockTime()));}
    /** Whether a thing is one the rat drums at: a player who is not creative or spectating and within the alarm radius (sneaking
     *  halves it), or one of the volcanic undead. */
    public boolean fears(Entity entity) {
        if(entity instanceof Player player) {
            if(player.isSpectator()||player.isCreative()) return false;
            return entity.distanceToSqr(this)<=Mth.square(alarmRadius(player));
        }
        return isFearedType(entity.getType());
    }
    public static boolean isFearedType(EntityType<?> type) {return isFearedId(BuiltInRegistries.ENTITY_TYPE.getKey(type));}
    /** By type id, so this compiles (and works) without the undead's classes: {@code realistic_worldgen:smoldered} and {@code embered}. */
    public static boolean isFearedId(net.minecraft.resources.Identifier key) {
        return key.getNamespace().equals(NAMESPACE)&&FEARED_UNDEAD.contains(key.getPath());
    }
    public static double alarmRadius(Player player) {return player.isShiftKeyDown()?ALARM_SNEAKING:ALARM;}

    // ---------------------------------------------------------------- what the goals set and the model reads

    public boolean isAlert() {return entityData.get(ALERT);}
    @Override public void alert(boolean on) {if(entityData.get(ALERT)!=on) entityData.set(ALERT,on);}
    @Override public void beat() {
        playSound(CaveWoodratContent.DRUM,.5F,1.3F+random.nextFloat()*.3F);
    }
    @Override public BlockPos home() {return home;}
    @Override public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    private double individualD() {return individual();}
    @Override public ItemStack carried() {return getItemBySlot(EquipmentSlot.MAINHAND);}
    @Override public void carry(ItemStack stack) {
        setItemSlot(EquipmentSlot.MAINHAND,stack);
        entityData.set(CARRYING,!stack.isEmpty());
        if(!level().isClientSide()) {
            denTap(-1);
            tradedAt=stack.isEmpty()?-1:level().getGameTime();
            delivery=stack.isEmpty()?null:carried();
        }
    }
    long tradedAt() {
        // An equipment change during the trip must not pass off a replacement as the find.
        if(delivery!=null&&(delivery!=carried()||level().getGameTime()-tradedAt>TradeRatGoal.HOME_GIVE_UP))
            clearDelivery();
        return tradedAt;
    }
    private void clearDelivery() {
        delivery=null;
        tradedAt=-1;
    }
    void denTap(long start) {
        if(start>=0)clearDelivery();
        entityData.set(DEN_TAP,start);
    }
    public float denTapTicks(float partial) {
        long start=entityData.get(DEN_TAP);
        if(start<0)return -1;
        long elapsed=level().getGameTime()-start;
        return elapsed>=WoodratDenTap.DURATION?-1:Math.max(0,elapsed+partial);
    }
    // A traded trinket could come from anywhere. Never identify it or imply a local deposit.
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND||!carrying()||!isAlive()||isInvisible()||player.isSpectator()
                ||!FaunaLens.held(player.getMainHandItem())
                ||!carried().is(CaveWoodratContent.TRINKETS))return super.mobInteract(player,hand);
        if(player.level()!=level()||!player.isAlive()||player.distanceToSqr(this)>25
                ||!player.isWithinEntityInteractionRange(this,0)||player.isUsingItem()
                ||player.getCooldowns().isOnCooldown(player.getMainHandItem())
                ||!level().hasChunksAt(BlockPos.min(player.blockPosition(),blockPosition()),
                        BlockPos.max(player.blockPosition(),blockPosition())))return InteractionResult.PASS;
        if(level().isClientSide())return InteractionResult.SUCCESS;
        return player instanceof ServerPlayer server&&FaunaLens.trinket(server,this)
                ?InteractionResult.SUCCESS:InteractionResult.PASS;
    }

    public boolean carrying() {return entityData.get(CARRYING);}
    /** Its colour form (synced; saved by name). */
    public CaveWoodratVariant variant() {return CaveWoodratVariant.byId(entityData.get(VARIANT));}
    public void setVariant(CaveWoodratVariant variant) {entityData.set(VARIANT,variant.id());}
    /** One uniform roll of the colour from the entity's own random. */
    void rollVariant() {setVariant(CaveWoodratVariant.pick(random));}
    /** Test seam and spawn egg: where it calls home. */
    public void setHome(BlockPos pos) {home=pos;}
    public BlockPos middenFloor() {return entityData.get(MIDDEN).orElse(null);}
    void showMidden(BlockPos floor) {entityData.set(MIDDEN,Optional.ofNullable(floor));}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var group=super.finalizeSpawn(level,difficulty,reason,data);
        midden.spawned(reason);
        return group;
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(home==null) home=blockPosition();
        if(level() instanceof ServerLevel server)midden.tick(this,server);
    }
    private void ease() {
        alertO=alert;carryO=carry;drumO=drum;
        alert+=Math.clamp((isAlert()?1:0)-alert,-.15F,.15F);
        carry+=Math.clamp((carrying()?1:0)-carry,-.1F,.1F);
        if(isAlert()) drum=(drum+1F/DRUM_LOOP)%1F;
    }

    // ---------------------------------------------------------------- hurting, voices, death

    @Override protected SoundEvent getHurtSound(DamageSource source) {return CaveWoodratContent.HURT;}
    @Override protected SoundEvent getDeathSound() {return CaveWoodratContent.DEATH;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected float getSoundVolume() {return .5F;}
    /** What it carries falls where it dies (and is not left to the equipment's own drop chance). */
    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean killedByPlayer) {
        super.dropCustomDeathLoot(level,source,killedByPlayer);
        if(!carried().isEmpty()) {spawnAtLocation(level,carried().copy());setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);}
    }
    // Discarding the carrier skips its death drops. Protect the trinket only while it is held.
    @Override public boolean removeWhenFarAway(double distance) {return carried().isEmpty();}

    // ---------------------------------------------------------------- where it lives

    /** The spawn rule on its parts, pure: a solid floor, room to stand, no sky light, no lava within {@link #LAVA_CLEAR}, and fewer
     *  than {@link #MOST_PER_HALL} of its kind in the hall. */
    public static boolean spawnAllowed(boolean floor,boolean room,int skyLight,boolean lavaNear,int kin) {
        return floor&&room&&skyLight==0&&!lavaNear&&kin<MOST_PER_HALL;
    }
    public static boolean checkSpawnRules(EntityType<CaveWoodrat> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        boolean floor=level.getBlockState(pos.below()).isSolid();
        boolean room=level.getBlockState(pos).isAir()&&level.getBlockState(pos.above()).isAir();
        int sky=level.getBrightness(LightLayer.SKY,pos);
        // Only the cheap reads first; the lava scan and the kin count only for a cell that passed them.
        // VU-F4: inside a Volcanic Depths hall only its WARM and OUTER zones (never the HOT floor by the lake, never the FAR rock beyond)
        if(!floor||!room||sky!=0||!MobSpawns.depthsAllows(level,pos,MobSpawns.DepthsAnimal.CAVE_WOODRAT)) return false;
        int x=pos.getX(),z=pos.getZ();
        if(!level.hasChunksAt(x-LAVA_CLEAR,z-LAVA_CLEAR,x+LAVA_CLEAR,z+LAVA_CLEAR)) return false;
        int kin=level instanceof net.minecraft.server.level.WorldGenRegion?0
                :level.getEntitiesOfClass(CaveWoodrat.class,new AABB(pos).inflate(HALL)).size();
        return spawnAllowed(true,true,sky,false,kin)&&!lavaWithin(level,pos,LAVA_CLEAR);
    }
    /** Whether lava lies within {@code reach} blocks (a box of fluid reads, stopping at the first). */
    public static boolean lavaWithin(LevelAccessor level,BlockPos pos,int reach) {
        for(var at:BlockPos.betweenClosed(pos.offset(-reach,-2,-reach),pos.offset(reach,2,reach)))
            {var fluid=level.getFluidState(at);if(fluid.is(net.minecraft.world.level.material.Fluids.LAVA)) return true;}
        return false;
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        midden.save(output);
        output.putString("Variant",variant().name());
        if(home!=null) {output.putInt("HomeX",home.getX());output.putInt("HomeY",home.getY());output.putInt("HomeZ",home.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        clearDelivery();
        denTap(-1);
        home=input.getInt("HomeY").isPresent()?new BlockPos(input.getIntOr("HomeX",0),input.getIntOr("HomeY",0),input.getIntOr("HomeZ",0)):null;
        entityData.set(CARRYING,!carried().isEmpty());
        setVariant(CaveWoodratVariant.byName(input.getStringOr("Variant","BUFF_GREY")));
        midden.load(input);
        showMidden(null);
    }
}
