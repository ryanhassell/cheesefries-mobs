package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.BioBays;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Shores;

import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public class Starfish extends FlatSprite implements FlatSpriteVariant {
    /** Ticks a starfish lasts at the very most while someone watches: 30 minutes. */
    public static final int MAX_AGE=36000;
    /** A starfish past {@link #MAX_AGE} goes only when no player is this close, blocks. */
    public static final double WATCH=24;
    /** Thermal at and above which the warm water pair (red, blue) is chosen. */
    public static final double WARM=.25;
    /** One starfish in this many stands on a wall when a rock wall is beside it. */
    public static final int WALL_ONE_IN=4;
    /** Width of the picture and of the type's pick box, blocks (2.1: 10 texels across at a .6 block quad). */
    public static final float SIZE=.6F;

    /** The four colours, one strip each, in the strip order the renderer uses. {@link #warm()} is the thermal split. */
    public enum Variant {
        OCHRE_ORANGE(false),OCHRE_PURPLE(false),RED(true),BLUE(true);
        private final boolean warm;
        Variant(boolean warm) {this.warm=warm;}
        public boolean warm() {return warm;}
        /** The strip file, {@code textures/entity/starfish/starfish_<name>.png}. */
        public String texture() {return "starfish_"+name().toLowerCase(java.util.Locale.ROOT)+".png";}
    }

    private static final EntityDataAccessor<Integer> VARIANT=SynchedEntityData.defineId(Starfish.class,EntityDataSerializers.INT);
    /** The blocks a wall starfish stands on (rock, by identity so a bare test registry knows them; the tag adds the rest in the game). */
    private static final Set<Block> ROCK=Set.of(Blocks.STONE,Blocks.GRANITE,Blocks.DIORITE,Blocks.ANDESITE,Blocks.DEEPSLATE,Blocks.TUFF,
            Blocks.CALCITE,Blocks.COBBLESTONE,Blocks.MOSSY_COBBLESTONE,Blocks.BASALT,Blocks.SMOOTH_BASALT,Blocks.BLACKSTONE,
            Blocks.DRIPSTONE_BLOCK,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.COBBLED_DEEPSLATE);

    private boolean settled;
    private boolean freshAppearance=true;
    private StarfishExposure exposure=StarfishExposure.UNSEEN;

    public Starfish(EntityType<? extends Starfish> type,Level level) {
        super(type,level);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(VARIANT,0);
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** The baseline colour: below {@link #WARM} ochre orange or ochre purple, at or above it red or blue, the UUID choosing within the pair.
     *  A NaN thermal (no planet model: a vanilla world, a bare test level) takes any of the four by the UUID. Pure. */
    public static Variant variantOf(double thermal,UUID id) {
        int bits=(int)((id.getLeastSignificantBits()>>>16)&3);
        if(Double.isNaN(thermal)) return Variant.values()[bits];
        boolean second=(bits&1)==1;
        if(thermal>=WARM) return second?Variant.BLUE:Variant.RED;
        return second?Variant.OCHRE_PURPLE:Variant.OCHRE_ORANGE;
    }

    /** Protected shores in the Salish Sea have more purple ochre stars. Use shelter as a regional clue.
     *  Only one eighth of cool orange draws need a lookup. Bits 8..10 are separate from colour, face, yaw and phase. */
    static Variant settlementVariant(double thermal,UUID id,BooleanSupplier sheltered) {
        Variant ordinary=variantOf(thermal,id);
        if(ordinary==Variant.OCHRE_ORANGE&&Double.isFinite(thermal)
                &&((id.getMostSignificantBits()>>>8)&7)==7&&sheltered.getAsBoolean()) return Variant.OCHRE_PURPLE;
        return ordinary;
    }

    /** The face it lies on: {@link Direction#UP} (the bed) unless the UUID is one of the one in {@link #WALL_ONE_IN} that
     *  prefers a wall AND a rock block stands in at least one horizontal direction ({@code rockBeside} says, for the direction
     *  from the water cell toward the neighbour); then the face is the horizontal direction it looks OUT along, the opposite of
     *  the direction toward the rock it lies on, the rock chosen by the UUID. Pure. */
    public static Direction faceFor(UUID id,Predicate<Direction> rockBeside) {
        long h=id.getMostSignificantBits()^id.getLeastSignificantBits();
        if(Math.floorMod(h>>>20,(long)WALL_ONE_IN)!=0) return Direction.UP;
        var rocks=new java.util.ArrayList<Direction>(4);
        for(var d:Direction.Plane.HORIZONTAL) if(rockBeside.test(d)) rocks.add(d);
        if(rocks.isEmpty()) return Direction.UP;
        return rocks.get((int)Math.floorMod(h>>>32,(long)rocks.size())).getOpposite();
    }

    /** Where a wall starfish's picture is centred: on the wall plane, half a block toward the rock from the cell's centre, a half
     *  quad above the cell's floor so it stands on the bed it climbs from. {@code face} is the direction it looks out. Pure. */
    public static Vec3 wallCentre(BlockPos cell,Direction face) {
        // Adding in float puts the wall box just inside the solid bed at sea level.
        return new Vec3(cell.getX()+.5-face.getStepX()*.5,cell.getY()+SIZE/2.0,cell.getZ()+.5-face.getStepZ()*.5);
    }

    /** The check: it stays while wet (including the brief ebb allowance), what it lies on is still there, and (past {@link #MAX_AGE}) someone is near. */
    public static boolean stays(boolean wet,boolean held,int age,boolean playerNear) {
        return wet&&held&&(age<MAX_AGE||playerNear);
    }

    // ---------------------------------------------------------------- the variant

    public Variant variant() {
        int i=entityData.get(VARIANT);
        return Variant.values()[Math.clamp(i,0,Variant.values().length-1)];
    }
    public void setVariant(Variant variant) {entityData.set(VARIANT,variant.ordinal());}
    @Override public int spriteVariant() {return variant().ordinal();}

    // ---------------------------------------------------------------- put-down

    /** The water cell the picture is in. A wall picture sits ON the plane between the water and the rock, so the cell is found a
     *  quarter block out from the wall, on the water's side; a ground one is read from just above its floor. */
    private BlockPos cell() {
        Direction face=face();
        if(face==Direction.UP) return BlockPos.containing(getX(),getY()+.001,getZ());
        return BlockPos.containing(getX()+face.getStepX()*.25,getY(),getZ()+face.getStepZ()*.25);
    }

    /** Whether the block of {@code state} is rock a wall starfish may stand on. A seam: a test overrides it. */
    protected boolean rock(BlockState state) {return ROCK.contains(state.getBlock())||state.is(BlockTags.BASE_STONE_OVERWORLD);}
    /** Whether the cell {@code pos} holds water. A seam (fluid identity, so a bare test registry answers). */
    protected boolean wetAt(BlockPos pos) {return level().getFluidState(pos).is(Fluids.WATER);}
    /** The sampled bed must carry the picture even when the UUID chooses no wall. */
    static boolean bedHolds(LevelReader level,BlockPos pos) {
        var on=pos.below();
        return level.getBlockState(on).isFaceSturdy(level,on,Direction.UP);
    }
    /** Whether the block under {@code pos} still carries a ground starfish, or the rock beside it still carries a wall one. */
    protected boolean heldAt(BlockPos pos) {
        var level=level();
        Direction face=face();
        if(face==Direction.UP)return bedHolds(level,pos);
        var wall=pos.relative(face.getOpposite());
        // A neighbouring chunk unloading is not evidence that the wall was removed.
        return !level.hasChunkAt(wall)||rock(level.getBlockState(wall));
    }
    /** The thermal of the column it is put down in, or NaN where there is no planet model. A seam. */
    protected double thermalHere(ServerLevel level) {
        var planet=MobSpawns.planet(level);
        return planet==null?Double.NaN:MobSpawns.thermal(planet,Mth.floor(getX()),Mth.floor(getZ()));
    }

    /** The planet's tide-pool shore and interpolated wave fetch. Inland cells can have zero fetch too. */
    static boolean shelteredCoast(PlanetModel planet,BlockPos cell) {
        if(planet==null) return false;
        int depth=planet.config.seaLevel()-cell.getY()+1;
        if(depth<1||depth>Shores.SHALLOW) return false;
        int x=cell.getX(),z=cell.getZ();
        var at=planet.grid.facePoint(x,z);
        double fetch=planet.grid.interpolate(planet.coasts.exposureField(),at.face(),at.u(),at.v());
        return fetch>0&&fetch<=BioBays.SHELTERED&&MobSpawns.tidePoolColumn(planet,x,z);
    }
    protected boolean shelteredHere(BlockPos cell) {
        return shelteredCoast(MobSpawns.planet(level()),cell);
    }
    private boolean shallowWater(BlockPos cell) {
        if(!level().hasChunkAt(cell)||!wetAt(cell)) return false;
        int depth=MobSpawns.waterDepth(level(),cell,(int)Shores.SHALLOW+1);
        return depth>=1&&depth<=Shores.SHALLOW;
    }

    /** Decides the colour and the face, once, from the column's {@code thermal} (NaN where unknown) and {@code rockAt}, whether the block
     *  at a position is rock. The cell is the one the stock handed in (the water cell over the bed); the neighbours asked are its four
     *  horizontal ones. */
    public final void settle(double thermal,Predicate<BlockPos> rockAt) {
        if(settled) return;
        settled=true;
        var cell=cell();
        setVariant(settlementVariant(thermal,getUUID(),()->shelteredHere(cell)&&shallowWater(cell)));
        Direction face=faceFor(getUUID(),d->rockAt.test(cell.relative(d)));
        if(face==Direction.UP) {
            setPos(getX(),cell.getY(),getZ());
        } else {
            setFace(face);
            setPos(wallCentre(cell,face));
        }
    }
    private void settleIn(ServerLevel level) {
        settle(thermalHere(level),at->level.hasChunkAt(at)&&rock(level.getBlockState(at)));
    }
    /** Whether {@link #settle} has run. */
    public boolean settled() {return settled;}

    // A direct insertion can bypass snapTo. Settle the native colour before looking for
    // a charm and close the draw for every colour, including ordinary misses.
    boolean claimFreshAppearance(ServerLevel level) {
        if(!freshAppearance) return false;
        freshAppearance=false;
        if(!settled) settleIn(level);
        return true;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // Stock sprites are transient. A restored or copied payload is never a new draw.
        freshAppearance=false;
    }

    /** The stock (and a spawn egg) places an entity with {@code snapTo} before it is added: the moment to settle, so no client
     *  ever sees the unsettled colour. A client level never settles. */
    @Override public void snapTo(double x,double y,double z,float yaw,float pitch) {
        super.snapTo(x,y,z,yaw,pitch);
        if(!settled&&level() instanceof ServerLevel server) settleIn(server);
    }
    /** Fallback for a starfish that was placed some other way: the first server tick. */
    @Override public void tick() {
        if(!settled&&level() instanceof ServerLevel server) settleIn(server);
        super.tick();
    }

    // ---------------------------------------------------------------- the server's check

    @Override protected void periodic() {
        var level=level();
        BlockPos cell=cell();
        exposure=exposure.sample(level,cell,onWall(),this::wetAt);
        boolean near=age()>=MAX_AGE&&level.getNearestPlayer(getX(),getY(),getZ(),WATCH,false)!=null;
        if(!stays(exposure!=StarfishExposure.LOST,heldAt(cell),age(),near)) {
            leave();
            return;
        }
        if(alt()!=exposure.curled()) setAlt(exposure.curled());
    }

    /** SF2-26 has no alternate strip. The synced alternate bit holds its third frame
     *  (one arm drawn in) until water returns, even for a client that just arrived. */
    public static int armPhase(boolean curled,int age,int normalPhase) {
        return curled?2*8-age:normalPhase;
    }

    @Override public int phase() {return armPhase(alt(),age(),super.phase());}

    /** No leaving frames: a starfish that must go is simply gone. */
    @Override protected int leaveTicks() {return 0;}

    // ---------------------------------------------------------------- food, the player

    /** The hunters in {@code #realistic_worldgen:eats/starfish} take it (SF2-40 lists the sea otter), while it is alive and not curled on the exposed shore. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return !alt()&&super.takeableBy(hunter)&&FaunaTags.eats(FoodWeb.STARFISH,hunter);}
    /** The food web's worth of a starfish to a hunter (the table's .20). */
    @Override public float worth() {return .20F;}

    /** A hit from a player discards it (no item); nothing else can hurt a picture. */
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if(attacker instanceof Player) {
            if(!level().isClientSide()) {
                playSound(WildlifeSounds.STARFISH_RELEASE,.34F,1F);
                discard();
            }
            return true;
        }
        return false;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {return false;}

    // A thin pick box so it can be hit; a flat picture is still no obstacle and no target.
    @Override public boolean isPickable() {return isAlive()&&!leaving();}
    @Override public boolean isAttackable() {return true;}
    @Override public boolean canBeHitByProjectile() {return false;}
}
