package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** A pocket gopher surfaces briefly on soft ground. */
public final class GopherContent {
    private GopherContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<PocketGopher> POCKET_GOPHER=EntityType.Builder.of(PocketGopher::new,MobCategory.MISC)
            .sized(.25F,.2F).eyeHeight(.12F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("pocket_gopher")));

    public static boolean digSite(Level level,BlockPos cell) {
        if(!level.isLoaded(cell)||!level.getBlockState(cell).isAir()||!level.getBlockState(cell.above()).isAir()) return false;
        var under=level.getBlockState(cell.below());
        return (under.is(Blocks.GRASS_BLOCK)||under.is(Blocks.DIRT))&&level.canSeeSky(cell);
    }

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pocket_gopher"),POCKET_GOPHER);
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(POCKET_GOPHER,PocketGopher.createAttributes());}
}
