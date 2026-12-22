package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.planet.HostOres;

/** A colour in the last push of spoil. The particle blocks supply only the chip textures. */
enum GopherChips {
    RUST(Blocks.RED_SAND,"rust","Rusty chips in gopher spoil. Check for shallow iron or redstone."),
    GREEN(Blocks.COPPER_BLOCK.weathering().oxidized(),"green","Green chips in gopher spoil. Check for shallow copper or emerald."),
    DARK(Blocks.COAL_BLOCK,"dark","Black chips in gopher spoil. Check for shallow coal."),
    BRIGHT(Blocks.QUARTZ_BLOCK,"bright","Bright chips in gopher spoil. Check for shallow gold, diamond or lapis.");

    final Block texture;
    private final String key,hint;

    GopherChips(Block texture,String name,String hint) {
        this.texture=texture;
        this.key="message.realistic_worldgen.pocket_gopher."+name;
        this.hint=hint;
    }

    static GopherChips family(String id) {
        return switch(HostOres.oreOf(id)) {
            case IRON,REDSTONE -> RUST;
            case COPPER,EMERALD -> GREEN;
            case COAL -> DARK;
            case GOLD,DIAMOND,LAPIS -> BRIGHT;
            case null,default -> null;
        };
    }

    /** stillAtOpening has just checked the grass or dirt at depth one. Count it in the eight. */
    static GopherChips read(LevelReader level,BlockPos opening,boolean allowed) {
        if(!allowed||!level.hasChunkAt(opening)||!level.canSeeSky(opening))return null;
        int bottom=level.getMinY();
        for(int depth=2;depth<=8;depth++) {
            BlockPos pos=opening.below(depth);
            if(pos.getY()<bottom)break;
            var state=level.getBlockState(pos);
            if(state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty())break;
            var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
            var ore=family(id==null?null:id.toString());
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
        for(var player:server.players()) {
            if(!player.isScoping()||!player.isAlive()||player.isSpectator()||gopher.isInvisibleTo(player)
                    ||!aimed(player.getEyePosition(),player.getViewVector(1),gopher.getBoundingBox().getCenter()))continue;
            var from=player.blockPosition();
            var to=gopher.blockPosition();
            if(server.hasChunksAt(BlockPos.min(from,to),BlockPos.max(from,to))&&player.hasLineOfSight(gopher))
                player.sendOverlayMessage(Component.translatableWithFallback(key,hint));
        }
    }
}
