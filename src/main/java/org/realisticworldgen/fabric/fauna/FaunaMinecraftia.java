package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import java.util.function.Consumer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Bound pages travel with this copy. Sightings and coordinates stay with the reader. */
public final class FaunaMinecraftia extends Item {
    public static Consumer<ItemStack> open = book -> {};

    private FaunaMinecraftia(Properties properties) { super(properties); }

    public static void register() {
        var id = Identifier.fromNamespaceAndPath("realistic_worldgen", "fauna_minecraftia");
        var properties = new Properties().setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(1);
        var book = Registry.register(BuiltInRegistries.ITEM, id, new FaunaMinecraftia(properties));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(book));
    }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() && player.isLocalPlayer()) open.accept(player.getItemInHand(hand));
        return InteractionResult.SUCCESS;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        return player == null ? InteractionResult.PASS : use(context.getLevel(), player, context.getHand());
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,
                                           Consumer<Component> out,TooltipFlag flag) {
        int count=NaturalistTable.pages(stack).size();
        out.accept(Component.translatable("gui.realistic_worldgen.fauna.bound",count)
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        if (count==0) out.accept(Component.translatable("gui.realistic_worldgen.fauna.bind_hint")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    public static MutableComponent animalName(String species) {
        Identifier id = WildlifeMorphs.speciesId(species);
        return Component.translatableWithFallback("entity." + id.getNamespace() + "." + id.getPath(),
                id.getPath().replace('_', ' '));
    }

    public static String variantName(String animal, String form) {
        var entry = FieldMarks.describe(animal,form);
        return entry != null ? entry.label() : WildlifeChecklist.label(animal + "." + form);
    }
}
