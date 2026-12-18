package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ManedWolfRenderer;
import org.realisticworldgen.fabric.fauna.ManedWolf;
import org.realisticworldgen.fabric.fauna.ManedWolfContent;
import org.realisticworldgen.fabric.fauna.GrassMouseContent;

/** A tap flushes a grass mouse. A low ceiling blocks the spring until the way clears. */
public final class ManedWolfClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-3)+" "+(y+2)+" "+(z-3)+" "+(x+3)+" "+(y+2)+" "+(z+6)+" minecraft:stone");
            server.runCommand("setblock "+x+" "+y+" "+z+" minecraft:short_grass");
            var mouse=server.computeOnServer(s->{
                var level=s.overworld();
                var animal=GrassMouseContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                animal.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(animal))throw new AssertionError("Mouse");
                return animal;
            });
            var wolf=server.computeOnServer(s->{
                var level=s.overworld();
                var hunter=ManedWolfContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                hunter.setUUID(new java.util.UUID(8173826,1000));
                hunter.setHealth(12);
                hunter.snapTo(x+.5,y,z+3.5,180,0);
                if(!level.addFreshEntity(hunter))throw new AssertionError("Wolf");
                return hunter;
            });
            context.waitTicks(19);
            context.runOnClient(c->{
                var w=(ManedWolf)c.level.getEntity(wolf.getId());
                var renderer=(ManedWolfRenderer)c.getEntityRenderDispatcher().getRenderer(w);
                var state=renderer.createRenderState(w,.5F);
                if(!renderer.getTextureLocation(state).getPath().endsWith("/maned_wolf_black.png")||state.crouch<.8F)
                    throw new AssertionError("Listen "+w.work()+" "+state.crouch);
            });
            context.waitTicks(27);
            server.runOnServer(s->{
                if(!mouse.isAlive()||wolf.getY()>y+.1||wolf.work()==ManedWolf.Work.LEAP)
                    throw new AssertionError("Obstruction "+wolf.work()+" "+wolf.position());
            });
            server.runCommand("fill "+(x-3)+" "+(y+2)+" "+(z-3)+" "+(x+3)+" "+(y+2)+" "+(z+6)+" air");
            context.waitTicks(55);
            server.runOnServer(s->{
                mouse.snapTo(x+.5,y,z+.5,0,0);
                wolf.snapTo(x+.5,y,z+3.5,180,0);
                mouse.getNavigation().stop();
                wolf.getNavigation().stop();
                mouse.setDeltaMovement(0,0,0);
                wolf.setDeltaMovement(0,0,0);
            });
            boolean tapped=false,landed=false;
            double high=0;
            for(int i=0;i<113;i++) {
                context.waitTicks(1);
                var step=server.computeOnServer(s->new double[]{wolf.getY()-y,wolf.work().ordinal()});
                if(step[1]==ManedWolf.Work.TAP.ordinal())tapped=true;
                high=Math.max(high,step[0]);
                if(step[1]==ManedWolf.Work.LAND.ordinal()) {landed=true;break;}
            }
            String outcome=server.computeOnServer(s->"predator="+wolf.position()+" mouse="+mouse.position()+" alive="+mouse.isAlive()+" health="+wolf.getHealth());
            System.out.println("MANE_LEAP covered=true black=true tapped="+tapped+" height="+high+" landed="+landed+" "+outcome);
            if(!tapped||!landed||high<1.7||high>2.5||server.computeOnServer(s->mouse.isAlive()||wolf.getHealth()!=15))
                throw new AssertionError("Pounce "+outcome);
        }
        System.out.println("MANE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
