package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.HostOreTable;
import org.realisticworldgen.planet.HostOres;

/** A colour in the last push of spoil. The particle blocks supply only the chip textures. */
enum GopherChips {
    RUST(Blocks.RED_SAND,"rust","Rusty chips in gopher spoil. Check for shallow iron or redstone.",
            "Rusty chips suggest iron, redstone, cinnabar, zinc, ruby or garnet."),
    GREEN(Blocks.COPPER_BLOCK.weathering().oxidized(),"green","Green chips in gopher spoil. Check for shallow copper or emerald.",
            "Green chips suggest shallow copper, emerald or jade."),
    DARK(Blocks.COAL_BLOCK,"dark","Black chips in gopher spoil. Check for shallow coal.",
            "Black chips suggest shallow coal, tin or uranium."),
    BRIGHT(Blocks.QUARTZ_BLOCK,"bright","Bright chips in gopher spoil. Check for shallow gold, diamond or lapis.",
            "Bright chips suggest shallow gems or metal ores, including gold and silver.");

    /** The opening shows the first host and the closing stroke shows ore, both within this column. */
    static final int LAST_DEPTH=8;
    private final TagKey<Block> ores;
    final Block texture;
    private final String key,hint,pairedHint;

    GopherChips(Block texture,String name,String hint,String pairedHint) {
        this.ores=TagKey.create(Registries.BLOCK,Identifier.fromNamespaceAndPath("realistic_worldgen","gopher_chips/"+name));
        this.pairedHint=pairedHint;
        this.texture=texture;
        this.key="message.realistic_worldgen.pocket_gopher."+name;
        this.hint=hint;
    }

    static GopherChips family(String id) {
        return colour(HostOres.oreOf(id));
    }

    private static GopherChips colour(Deposits.Ore ore) {
        return switch(ore) {
            case IRON,REDSTONE,ZINC,RUBY,GARNET -> RUST;
            case COPPER,EMERALD,JADE -> GREEN;
            case COAL,TIN,URANIUM -> DARK;
            case GOLD,DIAMOND,LAPIS,LEAD,SILVER,FLUORITE,SAPPHIRE,PLATINUM,OPAL -> BRIGHT;
            case null,default -> null;
        };
    }

    /** A pack can put an ore in two tags or tag ordinary soil. Require the actual
     *  mineral's group for extensions and preserve the original Wildlife clues. */
    static GopherChips of(BlockState state) {
        if(state.is(Blocks.CINNABAR))return state.is(RUST.ores)?RUST:null;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var ore=HostOres.oreOf(id==null?null:id.toString());
        var group=colour(ore);
        return group!=null&&(ore.isOriginal()||state.is(group.ores))?group:null;
    }

    Component clue() {
        // A pack can also define the tag in Wildlife alone. Look for a real extension
        // at this stroke, only for an aimed spyglass, bounded by the host table.
        if(BuiltInRegistries.BLOCK.get(ores).isPresent()) {
            for(var row:HostOreTable.MOD_ROWS) {
                if(family(row.blockId())!=this)continue;
                var block=BuiltInRegistries.BLOCK.get(Identifier.parse(row.blockId()));
                if(block.isPresent()&&block.get().is(ores))
                    return Component.translatableWithFallback(key+".minerals",pairedHint);
            }
        }
        return Component.translatableWithFallback(key,hint);
    }

    /** stillAtOpening has just checked the grass or dirt at depth one. Count it in the eight. */
    static GopherChips read(LevelReader level,BlockPos opening,boolean allowed) {
        if(!allowed||!level.hasChunkAt(opening)||!level.canSeeSky(opening))return null;
        int bottom=level.getMinY();
        for(int depth=2;depth<=LAST_DEPTH;depth++) {
            BlockPos pos=opening.below(depth);
            if(pos.getY()<bottom)break;
            var state=level.getBlockState(pos);
            if(state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty())break;
            var ore=of(state);
            if(ore!=null)return ore;
            if(!state.is(Blocks.DIRT)&&!DigBurrowGoal.earth(state)&&!BurrowSpoil.host(state))break;
        }
        return null;
    }

    static boolean aimed(Vec3 eye,Vec3 look,Vec3 centre) {
        Vec3 delta=centre.subtract(eye);
        double along=delta.dot(look),distance=delta.lengthSqr();
        return distance<=24*24&&along>0&&along*along>=.9975*distance&&distance-along*along<=.5*.5;
    }

    void show(ServerLevel server,PocketGopher gopher) {
        Component message=null;
        for(var player:server.players()) {
            if(!player.isScoping()||!player.isAlive()||player.isSpectator()||gopher.isInvisibleTo(player)
                    ||!aimed(player.getEyePosition(),player.getViewVector(1),gopher.getBoundingBox().getCenter()))continue;
            var from=player.blockPosition();
            var to=gopher.blockPosition();
            if(server.hasChunksAt(BlockPos.min(from,to),BlockPos.max(from,to))&&player.hasLineOfSight(gopher)) {
                if(message==null)message=clue();
                player.sendOverlayMessage(message);
            }
        }
    }
}
