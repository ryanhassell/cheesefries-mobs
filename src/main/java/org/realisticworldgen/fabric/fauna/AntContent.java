package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.realisticworldgen.fabric.RealisticWorldgen;

public final class AntContent {
    private AntContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<AntTrail> TRAIL=EntityType.Builder.<AntTrail>of(AntTrail::new,MobCategory.MISC)
            .sized(1F,.04F).clientTrackingRange(2).updateInterval(100).noSave().noSummon()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("harvester_ant")));
    public static final AntMoundBlock MOUND=new AntMoundBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("ant_mound"))).mapColor(MapColor.DIRT).strength(.15F)
            .sound(BlockSoundSets.GRAVEL).noOcclusion().pushReaction(PushReaction.POPPED));

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("ant_mound"),MOUND);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("harvester_ant"),TRAIL);
    }
}
