package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.LeafcutterRenderer;
import org.realisticworldgen.fabric.fauna.Leafcutter;
import org.realisticworldgen.fabric.fauna.LeafcutterContent;
/** Check the encounter and its client animation in a small forest clearing. */
public final class LeafcutterClientTest implements FabricClientGameTest {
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
            server.runCommand("difficulty normal");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a "+(x-8.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-4)+" "+(y-4)+" "+(z-4)+" "+(x+5)+" "+(y-2)+" "+(z+4)+" minecraft:dirt");
            server.runCommand("setblock "+(x+8)+" "+y+" "+z+" minecraft:oak_leaves[persistent=true]");
            var ants=server.computeOnServer(s->{
                var level=s.overworld();
                level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING,false,s);
                net.minecraft.world.entity.SpawnGroupData data=null;
                var line=new Leafcutter[4];
                for(int i=0;i<line.length;i++) {
                    var a=LeafcutterContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+.5,y,z+.5+(i%2==0?1:-1)*i*.41,-90,0);
                    data=a.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,data);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Worker");
                    line[i]=a;
                }
                return line;
            });
            int max=0;
            boolean cut=false;
            for(int t=0;t<630;t+=3) {
                context.waitTicks(3);
                int display=context.computeOnClient(c->{
                    int loads=0;
                    boolean cutting=false;
                    for(var ant:ants) {
                        var a=(Leafcutter)c.level.getEntity(ant.getId());
                        if(a==null)continue;
                        var renderer=(LeafcutterRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        var state=renderer.createRenderState(a,.5F);
                        if(state.loaded)loads++;
                        if(state.snip>.76F)cutting=true;
                    }
                    return loads+(cutting?16:0);
                });
                max=Math.max(max,display%16);
                cut|=display>=16;
                if(max>=2&&cut&&server.computeOnServer(s->ants[0].deliveries()>=3))break;
            }
            if(max<2||!cut)throw new AssertionError("Trail "+max+" "+cut);
            var top=pos.below();
            var core=pos.below(2);
            server.runOnServer(s->{
                var level=s.overworld();
                if(ants[0].deliveries()<3||!level.getBlockState(core).is(net.minecraft.world.level.block.Blocks.DIRT)
                        ||!level.getBlockState(top).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))
                    throw new AssertionError("Griefing off "+ants[0].deliveries()+" "+ants[0].entrance());
                level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING,true,s);
            });
            for(int t=0;t<360;t+=4) {
                context.waitTicks(4);
                if(server.computeOnServer(s->s.overworld().getBlockState(top).is(net.minecraft.world.level.block.Blocks.ROOTED_DIRT)))break;
            }
            int visits=server.computeOnServer(s->{
                var level=s.overworld();
                if(!level.getBlockState(top).is(net.minecraft.world.level.block.Blocks.ROOTED_DIRT)
                        ||!level.getBlockState(core).is(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM_BLOCK))
                    throw new AssertionError("Fungus "+ants[0].deliveries()+" "+ants[0].entrance()+" "+level.getBlockState(core));
                level.setBlock(top,net.minecraft.world.level.block.Blocks.BRICKS.defaultBlockState(),3);
                var ledger=org.realisticworldgen.fabric.mob.SiteLedger.of(level);
                ledger.tickDue(level,level.getGameTime()+48005);
                if(!level.getBlockState(top).is(net.minecraft.world.level.block.Blocks.BRICKS)
                        ||!level.getBlockState(core).is(net.minecraft.world.level.block.Blocks.DIRT))
                    throw new AssertionError("Restoration");
                return ants[0].deliveries();
            });
            System.out.println("LEAF_TRAIL fungus=true griefing=true edits=true carriers="+max+" deliveries="+visits);
        }
        System.out.println("LEAFCUTTER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
