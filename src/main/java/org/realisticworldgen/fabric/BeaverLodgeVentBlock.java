package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;

/** R301, R302, from play: "beaver dams should behave like beehives". THE LODGE'S VENT: the crown of loose sticks over
 *  the chamber -- the one part of a lodge left without mud, so the air in the chamber can change -- which is where the
 *  colony lives ({@link BeaverLodgeBlockEntity}) and what a player takes from.
 *
 *  <h2>The store, and the harvest</h2>
 *  {@link #STORE} is the beehive's honey level. A beaver that has been out working comes home with wood, eats the bark
 *  in the chamber and pushes the peeled sticks up into the vent, and marks the lodge with castoreum -- so every time one
 *  comes out again the store goes up a step. At {@link #FULL} the vent is heaped with pale peeled sticks and dark with
 *  the scent, and SHEARS cut it back: castoreum and the peeled sticks ({@code harvest/beaver_lodge}), the only place a
 *  player gets castoreum without killing anything, and the thing that tells a colony where to build
 *  ({@link CastoreumItem}).
 *
 *  Cutting it over the colony's heads by day flushes them: every beaver in the lodge bolts into the water beside it,
 *  slapping its tail, and dives back in when it can. Cut at night, when they are out working, the lodge is empty and
 *  nobody minds -- the hive's campfire, for an animal whose day is the other way round.
 *
 *  A comparator reads the store, as it reads a hive. */
public final class BeaverLodgeVentBlock extends BaseEntityBlock {
    /** How much the colony has pushed up into the vent: peeled sticks and scent. */
    public static final IntegerProperty STORE=IntegerProperty.create("store",0,5);
    /** Whether any beaver is in: set by the lodge as they come and go. */
    public static final BooleanProperty HOME=BooleanProperty.create("home");
    public static final int FULL=5;
    /** What shears take from a full vent. */
    public static final ResourceKey<LootTable> HARVEST=ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"harvest/beaver_lodge"));

    public BeaverLodgeVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STORE,0).setValue(HOME,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(STORE,HOME);}

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new BeaverLodgeBlockEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide()?null:createTickerHelper(type,StreamLife.LODGE_ENTITY,org.realisticworldgen.fabric.mob.Lodging::serverTick);
    }

    /** RL-10: a silk-touch break keeps the residents in the item, so the flush on removal must know before the block goes. */
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        org.realisticworldgen.fabric.mob.Lodging.willBreak(level,pos,player);
        return super.playerWillDestroy(level,pos,state,player);
    }
    /** RL-10: a lodge put down from an item is player-placed and shows whether its residents came with it. */
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity by,ItemStack stack) {
        super.setPlacedBy(level,pos,state,by,stack);
        if(!level.isClientSide()&&level.getBlockEntity(pos) instanceof org.realisticworldgen.fabric.mob.Lodging house) house.placedFromItem();
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) {return true;}
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos,Direction direction) {return state.getValue(STORE);}

    /** THE HARVEST: shears on a full vent. */
    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,
                                                    InteractionHand hand,BlockHitResult hit) {
        if(state.getValue(STORE)<FULL||!stack.is(Items.SHEARS)) return super.useItemOn(stack,state,level,pos,player,hand,hit);
        if(level instanceof ServerLevel server) {
            if(harvestIfFull(server,pos,state,player,stack,hit.getDirection())<0) return InteractionResult.PASS;
            stack.hurtAndBreak(1,player,hand.asEquipmentSlot());
        }
        return InteractionResult.SUCCESS;
    }
    /** Cuts the store back and gives it to whoever cut it, from the face they cut. Public for the smoke, which harvests a
     *  generated lodge with nobody's shears. Returns how many beavers it flushed. */
    public static int harvest(ServerLevel level,BlockPos pos,BlockState state,Player player,ItemStack tool,Direction face) {
        return Math.max(0,harvestIfFull(level,pos,state,player,tool,face));
    }
    /** A failed harvest is distinct from a successful harvest that flushed zero residents. */
    private static int harvestIfFull(ServerLevel level,BlockPos pos,BlockState state,Player player,ItemStack tool,Direction face) {
        if(!(state.getBlock() instanceof BeaverLodgeVentBlock)||state.getValue(STORE)<FULL
                ||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state) return -1;
        var entity=level.getBlockEntity(pos);
        if(!level.setBlock(pos,state.setValue(STORE,0),3)) return -1;
        dropFromBlockInteractLootTable(level,HARVEST,pos,state,entity,tool,player,(l,drop)->popResourceFromFace(l,pos,face,drop));
        level.playSound(null,pos,SoundEvents.BEEHIVE_SHEAR,SoundSource.BLOCKS,1F,.9F);
        level.gameEvent(player,GameEvent.SHEAR,pos);
        if(!(entity instanceof BeaverLodgeBlockEntity lodge)||lodge.count()==0||Beaver.outHours(level)) return 0;
        var out=lodge.flush(level);
        for(var e:out) if(e instanceof Beaver beaver) beaver.alarm();
        return out.size();
    }

    /** A lodge with the colony in it breathes: in cold country the warm air of the chamber comes out of the vent as a
     *  wisp, which is how a trapper knew a lodge was lived in through the winter. */
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
        if(state.getValue(HOME)&&random.nextInt(6)==0&&level.getBiome(pos).value().coldEnoughToSnow(pos,level.getSeaLevel()))
            level.addParticle(ParticleTypes.WHITE_SMOKE,pos.getX()+.3+random.nextDouble()*.4,pos.getY()+1.02,
                    pos.getZ()+.3+random.nextDouble()*.4,0,.015,0);
    }
}
