package org.realisticworldgen.fabric.mob;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A HOUSE THAT KEEPS ITS ANIMALS, the way a beehive keeps its bees -- shared by every animal in this mod that lives
 *  in a block rather than merely beside one.
 *
 *  Asked for from play twice: "beaver dams should behave like beehives" (R301), and then "the river otters should do
 *  the same beehive like behavior" (R365). Both are the same machine and it is written once here: an animal that goes
 *  in is SAVED and taken out of the world, kept as exactly the animal it was, and put back beside the house when it
 *  comes out again. Nothing about it is a beaver or an otter; what differs between them is six short methods.
 *
 *  <h2>What a house has to get right, and what it costs to get wrong</h2>
 *  <ul>
 *  <li>THE ANIMAL MUST NOT BE LOST. An animal in a house is a tag and not an entity, so anything that takes the block
 *      out of the world has to put them back first ({@link #preRemoveSideEffects}), and a house that cannot find a
 *      door refuses to let go rather than dropping somebody inside the bank.</li>
 *  <li>THEY MUST NOT ALL COME OUT AT ONCE. A family coming out on one tick is a spray of animals; each one whose stay
 *      is up takes its chance on {@link #stagger}, so they come out over a few seconds.</li>
 *  <li>IT MUST BE CHEAP. The house looks at the hour and the bank once every {@link #lookEvery} ticks and not per
 *      animal, and an empty house does no work at all ({@link #serverTick} returns on the first line).</li>
 *  </ul>
 *
 *  The going-home half belongs to the animal and is {@link HomeGoal}, which is why this implements
 *  {@link HomeGoal.Housing}: a goal asks the house for its door, walks to it, and hands the animal over. */
public abstract class Lodging extends BlockEntity implements HomeGoal.Housing {
    /** What an animal's saved self does not keep while it is in: where it was, how it was moving, its UUID (a new one
     *  is given it coming out, as a bee's is). */
    private static final List<String> IGNORED=Arrays.asList("Air","drop_chances","equipment","Brain","CanPickUpLoot",
            "DeathTime","fall_distance","FallFlying","Fire","HurtTime","LeftHanded","Motion","NoGravity","OnGround",
            "PortalCooldown","Pos","Rotation","sleeping_pos","Passengers","leash","UUID");

    /** One animal in the house: itself, how long it has been in, the least it stays, and whether it brought something
     *  home -- which is what a house with a store (a lodge's peeled sticks) counts. */
    public record Stay(TypedEntityData<EntityType<?>> data,int ticks,int least,boolean brought) {
        public static final Codec<Stay> CODEC=RecordCodecBuilder.create(i->i.group(
                TypedEntityData.codec(EntityType.CODEC).fieldOf("entity_data").forGetter(Stay::data),
                Codec.INT.fieldOf("ticks").forGetter(Stay::ticks),
                Codec.INT.fieldOf("least").forGetter(Stay::least),
                Codec.BOOL.optionalFieldOf("brought",false).forGetter(Stay::brought)).apply(i,Stay::new));
        public static final Codec<List<Stay>> LIST=CODEC.listOf();
        Stay tick() {return new Stay(data,ticks+1,least,brought);}
    }

    /** WHAT A SILK-TOUCHED HOUSE KEEPS (RL-10): the residents, as the item's own component, the way a bee nest keeps its
     *  bees ({@code minecraft:bees}). Written by {@link #collectImplicitComponents} when the block is picked up with a
     *  silk touch tool, read by {@link #applyImplicitComponents} when the item is placed, and copied into the drop by
     *  the loot table's {@code copy_components}. Javap'd hooks of {@code BeehiveBlockEntity}: applyImplicitComponents,
     *  collectImplicitComponents and removeComponentsFromTag. */
    public static final DataComponentType<List<Stay>> RESIDENTS=DataComponentType.<List<Stay>>builder()
            .persistent(Stay.LIST).cacheEncoding().build();
    /** The component's registry name. */
    public static final String RESIDENTS_NAME="lodge_residents";

    /** Registers the component. Called once from the mod's registration. */
    public static void register() {
        Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
                Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,RESIDENTS_NAME),RESIDENTS);
    }

    /** RL-19b. How long an animal that has come out stays out of THIS house, in ticks: a bee's re-entry cooldown, so a
     *  beaver that has just surfaced does not turn round and dive back in the same minute. An ALARMED animal ignores it
     *  (frightened animals go home at once). */
    public static final int STAY_OUT=400;

    protected final List<Stay> stays=new ArrayList<>();
    /** Who came out and until what game time they may not go back in. Transient: a reload forgets it, which only means
     *  a beaver may go in at once after a restart. Keyed by the UUID the animal was given on coming out. */
    private final Map<UUID,Long> outUntil=new HashMap<>();
    /** Whether a player put this house down from an item: its residents come out, rest and go home to it, but a house
     *  planted by a player never starts a colony, a dam or a pond ({@link #playerPlaced}). Saved with the block. */
    private boolean placed;
    /** The tick on which a silk-touch break promised to keep the residents, so the removal does not flush them. */
    private long keepTick=-1;
    /** Set while a house hands its animals to another block: the old one coming out must not put them outside. */
    protected boolean handing;
    private boolean open;
    private int look;
    /** BV-7 (BEAVER-FAM part 1). Whether this house has already put its one greeting resident out for a player who came
     *  near. Saved with the block, so a reload never repeats it. */
    private boolean greeted;

    protected Lodging(BlockEntityType<?> type,BlockPos pos,BlockState state) {super(type,pos,state);}

    // ---------------------------------------------------------------- what each house says for itself

    /** How many it holds. */
    protected abstract int capacity();
    /** Whether this animal lives here at all. */
    protected abstract boolean accepts(Mob mob);
    /** The animal is going in NOW: does whatever the animal itself has to be told, and says how long it stays at least
     *  and whether it brought anything home. Called before the animal leaves the world. */
    protected abstract Stay arriving(Mob mob);
    /** Whether anybody may come out at this moment: the hour, the weather, a player standing over the house. */
    protected abstract boolean open(ServerLevel level,BlockPos pos);
    /** Where an animal stands to go in and comes out at, or null if there is nowhere. In an emergency a house may give
     *  somewhere it would not otherwise -- its own roof -- because the alternative is losing the animal. */
    public abstract BlockPos door(Level level,BlockPos at,boolean emergency);
    /** One animal is out and in the world again: the house's own bookkeeping (a store going up) and the animal's. */
    protected void cameOut(ServerLevel level,BlockPos pos,Entity entity,Stay stay,boolean emergency) {}
    /** The block says whether anybody is home, so a player can tell from outside. */
    protected abstract void occupancy(boolean in);
    /** The sound of a house with somebody in it, now and then. */
    protected void murmur(ServerLevel level,BlockPos pos) {}
    /** RL-19b. How near a player has to be to keep the house shut, per type: a lodge's colony only minds somebody standing
     *  on it, an otters' holt has its own figure. */
    protected double wary() {return 12;}
    /** Whether this animal is frightened, and so goes in at once whatever the cooldown says. */
    protected boolean alarmed(Mob mob) {return false;}
    /** RL-19b. The hook after an animal is out in the world at {@code door}: the lodge places it in its mouth and starts
     *  its push. {@code cameOut} is the bookkeeping, this is the placing. */
    protected void exited(ServerLevel level,BlockPos door,Entity entity,Stay stay,boolean emergency) {}
    /** RL-19b. Called on every look (the house reads the hour and the bank) that left somebody in: the place a house
     *  decides to send one out on an errand. */
    protected void looked(ServerLevel level,BlockPos pos) {}
    /** How often the house looks at the hour and the bank. */
    protected int lookEvery() {return 20;}
    /** The chance, on a tick it may, that an animal whose stay is up comes out: one in this. */
    protected int stagger() {return 30;}

    // ---------------------------------------------------------------- going in

    public int count() {return stays.size();}
    /** A copy of who is in, in order. */
    public List<Stay> residents() {return List.copyOf(stays);}
    /** BV-7. Whether this house has already greeted a visitor (see {@link #greeted(boolean)}). */
    public boolean greeted() {return greeted;}
    /** BV-7. Marks the greeting done (or not): saved with the block. */
    public void greeted(boolean greeted) {this.greeted=greeted;}
    /** Whether this house was put down by a player from an item. */
    public boolean playerPlaced() {return placed;}
    /** A house that came from the world's own making or a colony's building is not player-placed. */
    public void playerPlaced(boolean placed) {this.placed=placed;}
    @Override public boolean room() {return stays.size()<capacity();}
    @Override public BlockPos door(Level level) {return door(level,getBlockPos(),false);}

    /** Whether the re-entry cooldown lets this animal in at this game time (pure: the lodge and its tests both ask). */
    public boolean admitsAt(UUID id,long gameTime,boolean alarmed) {
        if(alarmed) return true;
        var until=outUntil.get(id);
        return until==null||gameTime>=until;
    }
    /** Notes that this animal came out at this game time. */
    public void cameOutAt(UUID id,long gameTime) {
        outUntil.put(id,gameTime+STAY_OUT);
        if(outUntil.size()>16) outUntil.values().removeIf(until->until<=gameTime);
    }
    @Override public boolean admits(Mob mob) {
        // A saved lead can still be waiting for its holder after load. Residents cannot store
        // that link, and vanilla drops no lead item while the holder is unresolved.
        if(mob.mayBeLeashed()) return false;
        return level==null||admitsAt(mob.getUUID(),level.getGameTime(),alarmed(mob));
    }

    @Override public boolean take(Mob mob) {
        if(!room()||level==null||!accepts(mob)||!admits(mob)) return false;
        mob.stopRiding();mob.ejectPassengers();
        stays.add(arriving(mob));
        level.gameEvent(GameEvent.BLOCK_CHANGE,getBlockPos(),GameEvent.Context.of(mob,getBlockState()));
        mob.discard();
        occupancy(!stays.isEmpty());
        setChanged();
        return true;
    }
    /** An animal saved as itself, minus the fields a house does not keep. */
    protected static TypedEntityData<EntityType<?>> save(Entity entity,org.slf4j.Logger logger) {
        try(var reporter=new ProblemReporter.ScopedCollector(entity.problemPath(),logger)) {
            var out=TagValueOutput.createWithContext(reporter,entity.registryAccess());
            entity.save(out);
            IGNORED.forEach(out::discard);
            return TypedEntityData.of(entity.getType(),out.buildResult());
        }
    }

    // ---------------------------------------------------------------- coming out

    /** The ticker every house's block hands to the game. An empty house costs one comparison. */
    public static void serverTick(Level level,BlockPos pos,BlockState state,BlockEntity entity) {
        if(!(level instanceof ServerLevel server)||!(entity instanceof Lodging house)||house.stays.isEmpty()) return;
        house.tick(server,pos);
    }
    private void tick(ServerLevel level,BlockPos pos) {
        boolean looking=false;
        if(--look<=0) {look=lookEvery();open=open(level,pos);looking=true;}
        boolean changed=false;
        for(int i=0;i<stays.size();i++) {
            var stay=stays.get(i).tick();
            stays.set(i,stay);
            if(!open||stay.ticks()<stay.least()||level.getRandom().nextInt(stagger())!=0) continue;
            if(release(level,pos,stay,false)!=null) {stays.remove(i--);changed=true;}
        }
        if(!stays.isEmpty()) murmur(level,pos);
        if(changed) {occupancy(!stays.isEmpty());setChanged();}
        if(looking&&!stays.isEmpty()) looked(level,pos);
    }

    /** Puts the resident at this index out now, on an errand and not a shift (a peek, a greeting), by the same door and the
     *  same bookkeeping as any exit. Returns it, or null if nobody was there or there was no door.
     *
     *  BV-7. The stay is taken off the list BEFORE the animal is added to the world and put back if it could not come out,
     *  so nothing between the two steps can leave a resident both in the house and outside it: the worst a failure there
     *  does is lose a stay, never double one. */
    protected final Entity letOut(ServerLevel level,BlockPos pos,int index) {
        var stay=detach(index);
        if(stay==null) return null;
        var entity=release(level,pos,stay,false);
        if(entity==null) {reattach(index,stay);return null;}
        occupancy(!stays.isEmpty());setChanged();
        return entity;
    }
    /** Takes the stay at this index off the list and returns it, or null if there is none (BV-7: the write that comes
     *  before the animal exists in the world). */
    public final Stay detach(int index) {
        if(index<0||index>=stays.size()) return null;
        return stays.remove(index);
    }
    /** Puts a detached stay back where it was (clamped to the end). */
    public final void reattach(int index,Stay stay) {stays.add(Math.min(Math.max(index,0),stays.size()),stay);}

    /** Puts one animal back beside the house. Returns it, or null if it could not come out. */
    private Entity release(ServerLevel level,BlockPos pos,Stay stay,boolean emergency) {
        var door=door(level,pos,emergency);
        if(door==null) return null;
        var tag=stay.data().copyTagWithoutId();
        IGNORED.forEach(tag::remove);
        var entity=EntityType.loadEntityRecursive(stay.data().type(),tag,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
        if(entity==null) return null;
        entity.snapTo(door.getX()+.5,door.getY()+.05,door.getZ()+.5,level.getRandom().nextFloat()*360,0);
        // Old, occupied lodges predate saved coats. Their release is not a new spawn.
        if(tag.contains(org.realisticworldgen.fabric.BeaverLodgeBlockEntity.LODGED_PIEBALD))
            org.realisticworldgen.fabric.fauna.ShinyCharm.preserve(entity);
        if(!level.addFreshEntity(entity)) return null;
        cameOut(level,pos,entity,stay,emergency);
        cameOutAt(entity.getUUID(),level.getGameTime());
        exited(level,door,entity,stay,emergency);
        level.gameEvent(GameEvent.BLOCK_CHANGE,pos,GameEvent.Context.of(entity,level.getBlockState(pos)));
        return entity;
    }

    /** Everybody out, now: the house harvested over their heads, or coming apart. Returns who came out. */
    public List<Entity> flush(ServerLevel level) {
        var out=new ArrayList<Entity>();
        var pos=getBlockPos();
        for(var it=stays.iterator();it.hasNext();) {
            var entity=release(level,pos,it.next(),true);
            if(entity!=null) {out.add(entity);it.remove();}
        }
        if(!out.isEmpty()) {occupancy(!stays.isEmpty());setChanged();}
        return out;
    }
    /** What a house does to the animals it has just had to turn out. */
    protected void turnedOut(List<Entity> out) {}

    /** Anything taking the house out of the world puts its animals out first. */
    @Override public void preRemoveSideEffects(BlockPos pos,BlockState state) {
        super.preRemoveSideEffects(pos,state);
        if(handing||!(level instanceof ServerLevel server)||stays.isEmpty()) return;
        // A silk-touch break has already promised the residents to the drop (the item carries them); putting them
        // outside as well would be duplicating them.
        if(skipsFlush(keepTick,server.getGameTime())) return;
        turnedOut(flush(server));
    }
    /** Whether the removal at this game time is the silk-touch break that willBreak stamped at the same tick (the drop
     *  carries the residents, so they must not also be put outside). -1 means no break kept them. */
    public static boolean skipsFlush(long keepTick,long gameTime) {return keepTick>=0&&keepTick==gameTime;}

    /** Called by the block's playerWillDestroy, BEFORE the block is removed: decides whether this break keeps the
     *  residents in the item. They are kept when the tool has silk touch and would drop the block at all (survival and
     *  the right tool), which is exactly what the loot table's silk-touch entry asks for, so the flush is skipped only
     *  when the drop will carry them. */
    public static void willBreak(Level level,BlockPos pos,Player player) {
        if(level.isClientSide()||!(level.getBlockEntity(pos) instanceof Lodging house)) return;
        house.keepTick=keeps(level,player,level.getBlockState(pos))?level.getGameTime():-1;
    }
    /** Whether breaking this house with this player's tool keeps the residents. */
    public static boolean keeps(Level level,Player player,BlockState state) {
        return !player.isCreative()&&player.hasCorrectToolForDrops(state)&&silkTouch(level,player.getMainHandItem());
    }
    /** Whether a tool has silk touch. */
    public static boolean silkTouch(Level level,ItemStack tool) {
        Holder<net.minecraft.world.item.enchantment.Enchantment> silk=
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        return tool.getEnchantments().getLevel(silk)>0;
    }
    /** Called by the block's setPlacedBy: an item put this house down. Marks it player-placed and makes the block say
     *  whether anybody came with it. */
    public void placedFromItem() {
        placed=true;
        occupancy(!stays.isEmpty());
        setChanged();
    }

    // ---------------------------------------------------------------- the item's component

    @Override protected void applyImplicitComponents(DataComponentGetter getter) {
        super.applyImplicitComponents(getter);
        var in=getter.get(RESIDENTS);
        if(in==null) return;
        stays.clear();
        stays.addAll(in);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if(!stays.isEmpty()) builder.set(RESIDENTS,List.copyOf(stays));
    }
    /** The residents are in the component; they must not be in the item's block-entity data as well. */
    @Override public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard("residents");
    }

    // ---------------------------------------------------------------- the ring a door is looked for on

    /** The columns a given distance out from a house's middle, in a fixed order, which a door search walks from a
     *  random start so a family does not always surface at the same corner. */
    protected static int[][] ring(int out) {
        var ring=new ArrayList<int[]>();
        for(int dx=-out;dx<=out;dx++) for(int dz=-out;dz<=out;dz++)
            if(Math.max(Math.abs(dx),Math.abs(dz))==out) ring.add(new int[]{dx,dz});
        return ring.toArray(new int[0][]);
    }
    /** Whether an animal can stand here: nothing solid in the block and something to stand on under it. */
    protected static boolean standable(Level level,BlockPos at) {
        var below=at.below();
        return level.getBlockState(at).getCollisionShape(level,at).isEmpty()&&level.getFluidState(at).isEmpty()
                &&level.getBlockState(below).isFaceSturdy(level,below,Direction.UP);
    }

    // ---------------------------------------------------------------- saved

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        stays.clear();
        stays.addAll(input.read("residents",Stay.LIST).orElse(List.of()));
        placed=input.getBooleanOr("player_placed",false);
        greeted=input.getBooleanOr("greeted",false);
    }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("residents",Stay.LIST,List.copyOf(stays));
        if(placed) output.putBoolean("player_placed",true);
        if(greeted) output.putBoolean("greeted",true);
    }
}
