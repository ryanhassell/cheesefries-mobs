package org.realisticworldgen.gametest;

import java.util.EnumSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.RedPandaRenderer;
import org.realisticworldgen.fabric.fauna.RedPanda;
import org.realisticworldgen.fabric.fauna.RedPandaContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Watch two pandas climb. Remove a branch under one, then offer bamboo to the other. */
public final class RedPandaClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(4);
            c.options.simulationDistance().set(5);
        });
        try (var world = context.worldBuilder().adjustSettings(state -> {
            state.setSeed("847");
            state.setWorldType(state.getNormalPresetList().stream().filter(e -> e.preset() != null
                    && e.preset().unwrapKey().orElseThrow().identifier().toString().equals("realistic_worldgen:small"))
                    .findFirst().orElseThrow());
        }).create()) {
            var server = world.getServer();
            context.waitFor(c -> c.gui.screen() instanceof org.realisticworldgen.client.PlanetSpawnScreen);
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(15);
            server.runCommand("difficulty normal");
            server.runCommand("gamemode creative @a");
            var pos=server.computeOnServer(s->world.getConnection().getServerPlayer().blockPosition().above(44));
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-15)+" "+(y-1)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:grass_block");
            server.runCommand("tp @a "+(x+7)+" "+y+" "+z);
            server.runCommand("time set noon");
            var animals=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("red_panda");
                if(row==null||row.type()!=RedPandaContent.TYPE)throw new AssertionError("Registration");
                var pair=new RedPanda[2];
                for(int i=0;i<2;i++) {
                    var tree=pos.north(10*i);
                    for(int h=0;h<6;h++)level.setBlockAndUpdate(tree.above(h),
                            net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState());
                    level.setBlockAndUpdate(tree.east().above(2),net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState());
                    var panda=RedPandaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    if(panda==null)throw new AssertionError("No panda");
                    panda.snapTo(x+.5,y,z+1.5-10*i,180,0);
                    if(!level.addFreshEntity(panda))throw new AssertionError("Not added");
                    pair[i]=panda;
                }
                return pair;
            });
            var modes=EnumSet.noneOf(RedPanda.Activity.class);
            var first=animals[0];
            var second=animals[1];
            boolean broken=false;
            for(int tick=0;tick<440;tick+=2) {
                context.waitTicks(2);
                var phase=server.computeOnServer(s->first.activity());
                if(modes.add(phase))System.out.println("PANDA_POSE "+phase+" tick="+tick+" height="+
                        server.computeOnServer(s->first.getY()-y));
                if(!broken&&server.computeOnServer(s->second.activity()==RedPanda.Activity.REST)) {
                    broken=server.computeOnServer(s->s.overworld().removeBlock(pos.north(10).east().above(2),false));
                }
                if(phase==RedPanda.Activity.REST&&server.computeOnServer(s->Math.abs(first.getY()-y-3)>.01
                        ||first.getBlockX()!=x+1))throw new AssertionError("Off the branch");
                if(phase==RedPanda.Activity.WALK&&modes.contains(RedPanda.Activity.DESCEND))break;
            }
            context.waitTicks(7);
            if(!broken||!modes.containsAll(EnumSet.of(RedPanda.Activity.CLIMB,RedPanda.Activity.REST,
                    RedPanda.Activity.DESCEND))||!server.computeOnServer(s->first.onGround()&&second.onGround()
                    &&second.activity()==RedPanda.Activity.WALK&&first.getHealth()==first.getMaxHealth()))
                throw new AssertionError("Tree "+modes+" broken="+broken);
            server.runCommand("gamemode survival @a");
            if(!server.computeOnServer(s->{
                var player=world.getConnection().getServerPlayer();
                var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
                var stack=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BAMBOO,2);
                player.setItemInHand(hand,stack);
                first.setHealth(first.getMaxHealth()-3);
                first.mobInteract(player,hand);
                first.mobInteract(player,hand);
                return first.activity()==RedPanda.Activity.EAT&&stack.getCount()==1;
            }))throw new AssertionError("Bamboo");
            context.waitTicks(20);
            context.runOnClient(c->{
                var panda=(RedPanda)c.level.getEntity(first.getId());
                var renderer=(RedPandaRenderer)c.getEntityRenderDispatcher().getRenderer(panda);
                var state=renderer.createRenderState(panda,.5F);
                if(state.meal<.99F||!renderer.getTextureLocation(state).getPath().endsWith("red_panda.png")
                        ||((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState)state)
                                .getData(org.realisticworldgen.client.HeldMeat.KEY)==null)
                    throw new AssertionError("Feeding pose");
            });
            context.waitTicks(74);
            if(!server.computeOnServer(s->first.activity()==RedPanda.Activity.WALK&&first.getHealth()==first.getMaxHealth()))
                throw new AssertionError("No recovery");
            System.out.println("PANDA_TREE broken=true grounded=true bamboo=1 healed=3");
        }
        System.out.println("PANDA_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
