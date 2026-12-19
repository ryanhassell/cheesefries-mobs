package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.PikaRenderer;
import org.realisticworldgen.fabric.fauna.Pika;
import org.realisticworldgen.fabric.fauna.PikaContent;
/** Check the encounter and its client animation among the rocks. */
public final class PikaClientTest implements FabricClientGameTest {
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
            server.runCommand("setblock "+x+" "+y+" "+z+" minecraft:stone");
            server.runCommand("setblock "+(x+5)+" "+y+" "+z+" minecraft:dandelion");
            for(int pass=0;pass<2;pass++) {
                boolean enabled=pass==1;
                var pika=server.computeOnServer(s->{
                    var level=s.overworld();
                    level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING,enabled,s);
                    var a=PikaContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+1.5,y,z+.5,0,0);
                    a.setUUID(java.util.UUID.fromString(enabled?"40183788-c313-441f-8000-0000000003e8":"40183788-c313-441f-8000-0000000003e9"));
                    a.setHealth(3);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Pika");
                    return a;
                });
                int seen=0;
                for(int t=0;t<222;t+=2) {
                    context.waitTicks(2);
                    seen|=server.computeOnServer(s->(pika.clipping()?1:0)
                            |(pika.sprig().is(net.minecraft.world.level.block.Blocks.DANDELION)?2:0)
                            |(pika.getHealth()==4?4:0));
                    if((seen&8)==0&&(seen&2)!=0&&context.computeOnClient(c->{
                        var p=(Pika)c.level.getEntity(pika.getId());
                        if(p==null||p.sprig().isAir())return false;
                        var r=(PikaRenderer)c.getEntityRenderDispatcher().getRenderer(p);
                        return r.getTextureLocation(r.createRenderState(p,.5F)).getPath().endsWith("pika_black.png")==enabled;
                    }))seen|=8;
                    if(seen==15)break;
                }
                if(seen!=15)throw new AssertionError("Harvest "+enabled+" "+seen+" "+pika.position()+" "+pika.sprig()+" "+pika.getHealth());
                context.waitTicks(5);
                server.runOnServer(s->{
                    if(pika.getHealth()!=4||!pika.sprig().isAir())throw new AssertionError("Duplicate delivery");
                    var level=s.overworld();
                    pika.discard();
                    var pile=pos.east();
                    if(!level.getBlockState(pos.east(5)).is(net.minecraft.world.level.block.Blocks.DANDELION)
                            ||level.getBlockState(pile).is(net.minecraft.world.level.block.Blocks.LEAF_LITTER)!=enabled)
                        throw new AssertionError("Pile "+level.getBlockState(pile)+" "+enabled);
                    var ledger=org.realisticworldgen.fabric.mob.SiteLedger.of(level);
                    ledger.tickDue(level,level.getGameTime()+72005);
                    if(!level.getBlockState(pile).isAir())throw new AssertionError("Restoration");
                });
            }
            System.out.println("PIKA_HAY sprig=true coats=2 griefing=true restored=true");
        }
        System.out.println("PIKA_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
