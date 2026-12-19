package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.AnacondaRenderer;
import org.realisticworldgen.fabric.fauna.Anaconda;
import org.realisticworldgen.fabric.fauna.AnacondaContent;
/** Check the encounter and its client animation in a two-block-deep channel. */
public final class AnacondaClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-1)+" "+(y-4)+" "+(z-5)+" "+(x+13)+" "+(y-2)+" "+(z+5)+" minecraft:dirt");
            server.runCommand("fill "+(x+1)+" "+(y-2)+" "+(z-4)+" "+(x+6)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            var actor=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runCommand("tp @a "+(x+4.5)+" "+(y-1)+" "+(z+.5));
            var guard=server.computeOnServer(s->{
                var named=org.realisticworldgen.fabric.fauna.CapybaraContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                named.snapTo(x+2.5,y-1,z+.5,0,0);
                named.setCustomName(net.minecraft.network.chat.Component.literal("Reed"));
                named.setNoAi(true);
                named.setNoGravity(true);
                s.overworld().addFreshEntity(named);
                var a=AnacondaContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+3.5,y-.32,z+.5,0,0);
                a.setPersistenceRequired();
                s.overworld().addFreshEntity(a);
                return a;
            });
            context.waitTicks(33);
            if(!server.computeOnServer(s->guard.mode()==0&&actor.isCreative()))throw new AssertionError("Protected");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @a");
            server.runCommand("effect give @a minecraft:water_breathing 40 0 true");
            server.runCommand("tp @a "+(x+4.5)+" "+(y-.6)+" "+(z+.5));
            server.runCommand("fill "+(x+4)+" "+(y-2)+" "+z+" "+(x+4)+" "+(y-2)+" "+z+" minecraft:dirt");
            server.runOnServer(s->guard.snapTo(x+3.5,y-.32,z+.5,0,0));
            context.waitTicks(26);
            if(!server.computeOnServer(s->guard.mode()==0))throw new AssertionError("Peaceful");
            server.runCommand("fill "+(x+4)+" "+(y-1)+" "+z+" "+(x+4)+" "+(y-1)+" "+z+" minecraft:dirt");
            server.runCommand("tp @a "+(x+4.5)+" "+y+" "+(z+.5));
            server.runCommand("difficulty normal");
            server.runOnServer(s->guard.snapTo(x+3.5,y-.32,z+.5,0,0));
            context.waitTicks(35);
            if(!server.computeOnServer(s->guard.mode()==0&&!actor.isInWater()))throw new AssertionError("Dry bank");
            server.runCommand("fill "+(x+4)+" "+(y-1)+" "+z+" "+(x+4)+" "+(y-1)+" "+z+" minecraft:water");
            server.runCommand("tp @a "+(x+4.5)+" "+(y-.8)+" "+(z+.5));
            server.runOnServer(s->guard.snapTo(x+3.5,y-.32,z+.5,0,0));
            int seen=0;
            for(int i=0;i<99;i++) {
                context.waitTicks(1);
                int render=context.computeOnClient(c->{
                    var a=(Anaconda)c.level.getEntity(guard.getId());
                    if(a==null)return 0;
                    var renderer=(AnacondaRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return state.lift>.7?1:state.ring>.72?2:0;
                });
                if(render==2&&(seen&1)==0)throw new AssertionError("No warning");
                seen|=render;
                if(i%16==0)System.out.println("COIL_STEP "+i+" "+seen+" "+guard.mode()+" "+guard.position()+" "+actor.position());
                if(seen==3)break;
            }
            if(seen!=3)throw new AssertionError("No squeeze "+seen+" "+guard.position()+" "+actor.position());
            if(!server.computeOnServer(s->guard.hurtServer(s.overworld(),s.overworld().damageSources().magic(),2)&&guard.mode()==0))
                throw new AssertionError("Hit did not release");
            context.waitTicks(28);
            if(!server.computeOnServer(s->guard.mode()==0&&actor.getHealth()==actor.getMaxHealth()))throw new AssertionError("Still caught");
            server.runCommand("gamemode creative @a");
            var fed=server.computeOnServer(s->{
                guard.discard();
                var prey=org.realisticworldgen.fabric.fauna.CapybaraContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                prey.snapTo(x+3.5,y-.61,z+3.5,0,0);
                prey.setHealth(1);
                prey.setNoAi(true);
                prey.setNoGravity(true);
                s.overworld().addFreshEntity(prey);
                var a=AnacondaContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+2.5,y-.32,z+3.5,0,0);
                s.overworld().addFreshEntity(a);
                return a;
            });
            context.waitTicks(74);
            if(!server.computeOnServer(s->fed.mode()==3))throw new AssertionError("No meal "+fed.mode()+" "+fed.position());
            System.out.println("COIL_TRIP protected=true peaceful=true warning=true release=true fed=true bank=true");
        }
        System.out.println("COIL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
