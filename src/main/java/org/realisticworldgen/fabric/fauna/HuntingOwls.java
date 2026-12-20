package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import org.realisticworldgen.fabric.RealisticWorldgen;

public final class HuntingOwls {
    private HuntingOwls() {}

    public static final EntityType<HuntingOwl> BARN=type("barn_owl",false);
    public static final EntityType<HuntingOwl> SNOWY=type("snowy_owl",true);

    private static EntityType<HuntingOwl> type(String path,boolean snowy) {
        return EntityType.Builder.<HuntingOwl>of((type,level)->new HuntingOwl(type,level,snowy),MobCategory.MISC)
                .sized(snowy?.57F:.45F,snowy?.93F:.76F).eyeHeight(snowy?.73F:.60F).clientTrackingRange(8)
                .build(ResourceKey.create(Registries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path)));
    }

    private static void bind(String path,EntityType<HuntingOwl> type) {
        var id=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id,type);
        var eggId=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path+"_spawn_egg");
        var egg=Registry.register(BuiltInRegistries.ITEM,eggId,new SpawnEggItem(
                new Item.Properties().setId(ResourceKey.create(Registries.ITEM,eggId)).spawns(type).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG)));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(egg));
        SmallFaunaStock.bind(path,type);
    }

    static void register() {
        bind("barn_owl",BARN);
        bind("snowy_owl",SNOWY);
    }
    static void attributes() {
        FabricDefaultAttributeRegistry.register(BARN,PerchBird.createAttributes(8,.21));
        FabricDefaultAttributeRegistry.register(SNOWY,PerchBird.createAttributes(12,.23));
    }
}
