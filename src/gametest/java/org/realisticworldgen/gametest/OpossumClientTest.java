package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.OpossumRenderer;
import org.realisticworldgen.fabric.fauna.Opossum;
import org.realisticworldgen.fabric.fauna.OpossumContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** A lone adult rolls over and recovers. The young can ride until they grow up. */
public final class OpossumClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x+5)+" "+y+" "+z);
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("opossum");
                if(row==null||row.type()!=OpossumContent.TYPE)throw new AssertionError("Registration");
                var adult=OpossumContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(adult==null)throw new AssertionError("No opossum");
                adult.setUUID(java.util.UUID.fromString("40183788-c313-441f-8000-0000000003e8"));
                adult.setPersistenceRequired();
                adult.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(adult))throw new AssertionError("No adult");
                return adult;
            });
            context.waitTicks(18);
            server.runOnServer(s->{
                var level=s.overworld();
                var player=world.getConnection().getServerPlayer();
                if(!animal.hurtServer(level,level.damageSources().playerAttack(player),1)||!animal.playingDead())
                    throw new AssertionError("No response");
            });
            context.waitTicks(22);
            context.runOnClient(c->{
                var entity=(Opossum)c.level.getEntity(animal.getId());
                var renderer=(OpossumRenderer)c.getEntityRenderDispatcher().getRenderer(entity);
                var state=renderer.createRenderState(entity,.5F);
                if(state.roll<.99F||!renderer.getTextureLocation(state).getPath().endsWith("opossum_cinnamon.png"))
                    throw new AssertionError("Coat and roll "+state.roll);
            });
            context.waitTicks(142);
            var baby=server.computeOnServer(s->{
                if(animal.playingDead())throw new AssertionError("No recovery");
                var pup=(Opossum)animal.getBreedOffspring(s.overworld(),animal);
                if(pup==null||!animal.getUUID().equals(pup.parent()))throw new AssertionError("Parent");
                pup.setBaby(true);
                pup.snapTo(animal.getX()+.8,y,animal.getZ(),0,0);
                if(!s.overworld().addFreshEntity(pup))throw new AssertionError("No young");
                return pup;
            });
            context.waitTicks(44);
            if(!server.computeOnServer(s->baby.getVehicle()==animal&&baby.getY()>animal.getY()+.45))
                throw new AssertionError("Riding");
            context.runOnClient(c->{
                var entity=(Opossum)c.level.getEntity(baby.getId());
                var renderer=(OpossumRenderer)c.getEntityRenderDispatcher().getRenderer(entity);
                var state=renderer.createRenderState(entity,.5F);
                var pose=new com.mojang.blaze3d.vertex.PoseStack();
                renderer.scale(state,pose);
                if(Math.abs(pose.last().pose().m00()-.5F)>.001F)throw new AssertionError("Age scale");
                if(!state.riding||!state.isBaby)throw new AssertionError("Passenger pose");
            });
            server.runOnServer(s->baby.setAge(0));
            context.waitTicks(10);
            if(!server.computeOnServer(s->!baby.isBaby()&&!baby.isPassenger()&&!animal.isVehicle()))
                throw new AssertionError("Dismount");
            System.out.println("OPOSSUM_FAMILY cinnamon=true roll=true recovery=true riding=true dismount=true");
        }
        System.out.println("OPOSSUM_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
