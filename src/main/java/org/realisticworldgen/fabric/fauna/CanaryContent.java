package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.CanaryAir;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** PROSPECTING FAUNA 16 (PF-CAN-B). The canary's registration: the wild bird ({@link Canary}, MISC like every stocked type), its spawn egg, the
 *  two cage items and the one data component that tells the caged item's sprite which of the four air states to draw.
 *
 *  <p>HOW THE ITEM SWITCHES SPRITE (26.3 item model definitions): {@code items/caged_canary.json} is a {@code minecraft:select} on the
 *  {@code minecraft:component} property {@link #STATE} ({@code realistic_worldgen:canary_state}), the same shape as {@code items/bird_egg.json}
 *  on the egg's species; each case is a flat generated model with its own 16 x 16 sprite. The server writes the component only when the state
 *  changes ({@link org.realisticworldgen.fabric.CanaryService#setState}); a persistent component syncs to the client with the stack.
 *
 *  <p>THE CAGE IS A HELD ITEM (no 3D block model): {@code canary_cage} (copper and sticks) used on a wild canary catches it; the
 *  {@code caged_canary} used on a block lets it go, and the cage comes back. The bird in the item never dies: the DOWN state is a sprite. */
public final class CanaryContent {
    private CanaryContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** The caged bird's air state, as the sprite chooses it. Persistent (and so network synchronised, as the egg's species is). */
    public static final DataComponentType<CanaryAir.State> STATE=DataComponentType.<CanaryAir.State>builder()
            .persistent(StringRepresentable.fromEnum(CanaryAir.State::values)).cacheEncoding().build();

    /** Hitbox .3 by .3 (page: small-body rules). MISC like every stocked type: the stock puts it down, never vanilla's spawner. */
    public static final EntityType<Canary> CANARY=EntityType.Builder.<Canary>of(Canary::new,MobCategory.MISC)
            .sized(.3F,.3F).eyeHeight(.22F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("canary")));
    public static final Item CANARY_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("canary_spawn_egg"))).spawns(CANARY).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The empty cage: copper and sticks. Used on a wild canary it catches the bird. */
    public static final Item CANARY_CAGE=new CageItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("canary_cage"))).stacksTo(1));
    /** The cage with the bird in it; the held item whose sprite shows the air. */
    public static final Item CAGED_CANARY=new CagedItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("caged_canary")))
            .stacksTo(1).component(STATE,CanaryAir.State.SINGING));

    /** Catches a wild canary (an adult) when used on it. */
    public static final class CageItem extends Item {
        public CageItem(Properties properties) {super(properties);}
        @Override public InteractionResult interactLivingEntity(ItemStack stack,Player player,LivingEntity target,InteractionHand hand) {
            if(!(target instanceof Canary canary)||canary.isBaby()||!canary.isAlive()) return InteractionResult.PASS;
            // A saved lead can be waiting for its holder. Caging now would discard that link.
            var holder=canary.getLeashHolder();
            if(holder==null&&canary.mayBeLeashed()) return InteractionResult.PASS;
            if(holder instanceof Player&&holder!=player) return InteractionResult.PASS;
            // Creative invokes the callback on a copy. Survival must still hold this exact cage.
            var held=player.getItemInHand(hand);
            if(!held.is(this)||held!=stack&&!(player.hasInfiniteMaterials()&&ItemStack.matches(held,stack)))
                return InteractionResult.PASS;
            if(player.level() instanceof ServerLevel level) {
                var caged=new ItemStack(CAGED_CANARY);
                Bucketable.saveDefaultDataToBucketTag(canary,caged);
                // Like bucket pickup, return a fence lead before its carrier stops ticking.
                if(holder!=null) canary.dropLeash();
                canary.discard();
                level.playSound(null,canary.getX(),canary.getY(),canary.getZ(),SoundEvents.PARROT_IMITATE_PHANTOM,SoundSource.NEUTRAL,.6F,1.8F);
                // Player.interactOn clears the hand if the original stack becomes empty.
                if(stack.getCount()==1) player.setItemInHand(hand,caged);
                else {
                    stack.shrink(1);
                    if(!player.getInventory().add(caged)) player.drop(caged,false,net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
            return InteractionResult.SUCCESS;
        }
    }
    /** Lets the bird go when used on a block: it flies out at the clicked face and the empty cage comes back. */
    public static final class CagedItem extends Item {
        public CagedItem(Properties properties) {super(properties);}
        // Crouch and hold use for the next scheduled air check, even when aiming at a block.
        @Override public int getUseDuration(ItemStack stack,LivingEntity user) {return 72000;}
        @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
            if(!player.isSecondaryUseActive()||player.isSpectator()||!player.isAlive()
                    ||player.level()!=level||!player.getItemInHand(hand).is(this))return InteractionResult.PASS;
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        @Override public InteractionResult useOn(UseOnContext context) {
            var player=context.getPlayer();
            if(!(context.getLevel() instanceof ServerLevel level))
                return player!=null&&player.isSecondaryUseActive()?use(context.getLevel(),player,context.getHand()):InteractionResult.SUCCESS;
            var stack=context.getItemInHand();
            if(!stack.is(this)||player!=null&&player.getItemInHand(context.getHand())!=stack) return InteractionResult.FAIL;
            if(player!=null&&player.isSecondaryUseActive())return use(level,player,context.getHand());
            var at=context.getClickedPos().relative(context.getClickedFace());
            if(!level.isInWorldBounds(at)||!level.getWorldBorder().isWithinBounds(at)||!level.hasChunkAt(at)
                    ||!level.getFluidState(at).isEmpty()||!level.noCollision(CANARY.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(at))))
                return InteractionResult.FAIL;
            var bird=CANARY.create(level,null,at,EntitySpawnReason.SPAWN_ITEM_USE,false,false);
            if(bird==null) return InteractionResult.FAIL;
            var name=stack.get(DataComponents.CUSTOM_NAME);
            if(name!=null) bird.setCustomName(name);
            var saved=stack.get(DataComponents.BUCKET_ENTITY_DATA);
            if(saved!=null) Bucketable.loadDefaultDataFromBucketTag(bird,saved.copyTag());
            else bird.claimFreshCoat(); // A tagless cage also releases an existing yellow bird.
            if(!bird.isAlive()||!level.addFreshEntity(bird)) return InteractionResult.FAIL;
            var empty=new ItemStack(CANARY_CAGE);
            stack.shrink(1);
            if(player!=null) {
                if(stack.isEmpty()) player.setItemInHand(context.getHand(),empty);
                else if(!player.getInventory().add(empty)) player.drop(empty,false,net.minecraft.util.Prediction.SERVER_ONLY);
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** Called from the end of {@code SmallFaunaContent.register()}, before the stock that puts it down. Idempotent (some tests register twice). */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("canary"))) return;
        Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,id("canary_state"),STATE);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("canary"),CANARY);
        Registry.register(BuiltInRegistries.ITEM,id("canary_spawn_egg"),CANARY_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("canary_cage"),CANARY_CAGE);
        Registry.register(BuiltInRegistries.ITEM,id("caged_canary"),CAGED_CANARY);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CANARY_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            entries.accept(CANARY_CAGE);
            entries.accept(CAGED_CANARY);
        });
        SpawnPlacements.register(CANARY,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Canary::checkSpawnRules);
        SmallFaunaStock.bind("canary",CANARY);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CANARY,Canary.createAttributes());
    }
}
