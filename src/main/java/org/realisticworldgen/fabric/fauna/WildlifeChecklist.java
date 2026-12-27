package org.realisticworldgen.fabric.fauna;

import net.minecraft.commands.arguments.IntegerArgument;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** A read-only view of the requesting player's vanilla advancement criteria. */
final class WildlifeChecklist {
    private static final int PAGE=8;
    private WildlifeChecklist() {}

    static void install(Identifier ordinary,Identifier rare) {
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)-> {
            var guide=Commands.literal("wildlife").executes(ctx->{
                var player=ctx.getSource().getPlayerOrException();
                show(player,ordinary,"missing",0);
                show(player,rare,"rare",0);
                return 1;
            });
            for(var sub:List.of("missing","rare")) {
                var id=sub.equals("rare")?rare:ordinary;
                guide.then(Commands.literal(sub)
                        .executes(ctx->show(ctx.getSource().getPlayerOrException(),id,sub,1))
                        .then(Commands.argument("page",IntegerArgument.integer(1))
                                .executes(ctx->show(ctx.getSource().getPlayerOrException(),id,sub,
                                        IntegerArgument.getInteger(ctx,"page")))));
            }
            dispatcher.register(guide);
        });
    }

    static List<String> missing(ServerPlayer player,Identifier id) {
        var entry=player.level().getServer().getAdvancements().get(id);
        if(entry==null) return List.of();
        var progress=player.getAdvancements().getOrStartProgress(entry);
        return entry.value().criteria().keySet().stream().filter(key->{
            var criterion=progress.getCriterion(key);
            return criterion!=null&&!criterion.isDone();
        }).sorted().toList();
    }

    private static int show(ServerPlayer player,Identifier id,String sub,int page) {
        var entry=player.level().getServer().getAdvancements().get(id);
        if(entry==null) {
            player.sendSystemMessage(Component.literal("Wildlife collection unavailable.").withStyle(ChatFormatting.RED));
            return 0;
        }
        int total=entry.value().criteria().size();
        var todo=missing(player,id);
        int pages=(todo.size()+PAGE-1)/PAGE;
        var title=Component.literal(sub.equals("rare")?"Rare sightings":"Ordinary forms").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("  "+(total-todo.size())+" / "+total).withStyle(ChatFormatting.WHITE));
        if(!todo.isEmpty()) {
            String hint=page==0?"  /wildlife "+sub:"  Page "+page+" of "+pages;
            if(page>pages) hint="  Choose a page from 1 to "+pages;
            title.append(Component.literal(hint).withStyle(ChatFormatting.GRAY));
        }
        player.sendSystemMessage(title);
        if(page<=0 || page>pages) return 1;
        for(String key:todo.subList((page-1)*PAGE,Math.min(todo.size(),page*PAGE))) {
            int dot=key.indexOf('.');
            String path=dot<0?key:key.substring(0,dot);
            var line=FaunaMinecraftia.animalName(path);
            String name=label(key);
            if(!name.isEmpty()) line.append(Component.literal("  "+name).withStyle(ChatFormatting.AQUA));
            player.sendSystemMessage(line);
        }
        if(page<pages) player.sendSystemMessage(Component.literal("Next page  /wildlife "+sub+" "+(page+1)).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    static String label(String key) {
        int split=key.indexOf('.');
        if(split<0) return "";
        String named=WildlifeMorphs.label(key.substring(0,split),key.substring(split+1));
        if(named!=null) return named;
        return switch(key) {
            case "manta_ray.chevron_b" -> "chevron B";
            case "squirrel.shiny" -> "white cream";
            case "sea_otter.shiny" -> "silver charcoal";
            case "capybara.shiny" -> "flax blond";
            case "black_bear.shiny" -> "spirit";
            case "brown_bear.shiny" -> "silvertip";
            case "beaver.shiny","tapir.shiny" -> "piebald";
            case "american_pika.shiny","jaguar.shiny","maned_wolf.shiny","springbok.shiny" -> "black";
            case "plains_zebra.shiny" -> "spotted";
            case "yak.shiny","gemsbok.shiny" -> "golden";
            case "wolverine.shiny" -> "blond";
            case "opossum.shiny" -> "cinnamon";
            case "stoat.shiny" -> "chestnut";
            case "atlantic_puffin.shiny" -> "brown";
            case "cave_cricket.shiny" -> "mahogany";
            case "frostling.shiny" -> "blue";
            case "pyre_wisp.shiny","furnace_maw.shiny","geode_mimic.shiny","soul_lantern.shiny",
                    "basalt_sentinel.shiny" -> "violet";
            case "veilwing.shiny","astral_bell.shiny","chorus_oracle.shiny","rift_bound.shiny",
                    "star_weaver.shiny" -> "rose";
            case "black_bear.coat_0" -> "charcoal";
            case "black_bear.coat_1" -> "cinnamon";
            case "black_bear.coat_2" -> "slate";
            case "brown_bear.coat_0" -> "chestnut";
            case "brown_bear.coat_1" -> "oat blond";
            case "brown_bear.coat_2" -> "dark chocolate";
            case "squirrel.warm" -> "dark walnut";
            case "squirrel.pale" -> "wheat buff";
            case "sea_otter.warm" -> "chestnut";
            case "sea_otter.pale" -> "fawn";
            case "capybara.warm" -> "mahogany";
            case "capybara.pale" -> "ash brown";
            case "sea_otter.base","capybara.base","squirrel.base" -> "standard";
            case "garden_snail.shell_0" -> "brown";
            case "garden_snail.shell_1" -> "pale";
            case "pond_snail.shell_0" -> "lymnaea";
            case "pond_snail.shell_1" -> "ramshorn";
            case "sea_slug.skin_0" -> "Spanish shawl";
            case "sea_slug.skin_1" -> "lemon";
            case "sea_slug.skin_2" -> "opalescent";
            case "sea_slug.skin_3" -> "rose";
            default -> key.endsWith(".base")?"":key.substring(split+1).replace('_',' ');
        };
    }
}
