package org.realisticworldgen.gametest;

import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.BeaverRenderer;
import org.realisticworldgen.client.HeldMeat;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.StreamLife;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.fauna.RareCoat;

/** Two known UUIDs exercise both coats without waiting for a random rare birth. */
public final class BeaverClientTest implements FabricClientGameTest {
    private static final UUID RARE=UUID.fromString("05687c9f-ea70-4a86-8000-0000000003e8");
    private static final UUID COMMON=UUID.fromString("05687c9f-ea70-4a86-8000-0000000003e9");

    private void verify(ClientGameTestContext context,int id,boolean young,boolean rare,Doing action,boolean log,boolean wet) {
        context.runOnClient(c->{
            var adult=(Beaver)c.level.getEntity(id);
            if(adult==null)throw new AssertionError("Missing beaver");
            var renderer=(BeaverRenderer)c.getEntityRenderDispatcher().getRenderer(adult);
            var state=renderer.createRenderState(adult,.5F);
            String path=renderer.getTextureLocation(state).getPath();
            var item=((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState)state).getData(HeldMeat.KEY);
            boolean carried=item!=null&&!item.isEmpty();
            System.out.println("BEAVER_VIEW "+path+" young="+state.isBaby+" action="+state.doing+
                    " wood="+carried+" water="+state.swim+" work="+state.work);
            var pose=new com.mojang.blaze3d.vertex.PoseStack();
            renderer.scale(state,pose);
            if(Math.abs(pose.last().pose().m00()-(young?.5F:1F))>.001F)throw new AssertionError("Age scale");
            if(!path.equals("textures/entity/beaver"+(rare?"_piebald":"")+".png")||state.isBaby!=young
                    ||state.piebald!=rare||carried!=log||wet!=(state.swim>.5F))throw new AssertionError("Appearance");
            if(action!=null&&(state.doing!=action||state.work<.9F))throw new AssertionError("Work");
        });
    }
    @Override public void runTest(ClientGameTestContext context) {
        TestWorldSave save;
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
            save=world.getWorldSave();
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
            server.runCommand("tp @a "+(x+10)+" "+y+" "+z+" 90 0");
            var pair=server.computeOnServer(s->{
                var level=s.overworld();
                var adult=StreamLife.BEAVER.create(level,EntitySpawnReason.COMMAND);
                if(adult==null)throw new AssertionError("No adult");
                var kit=(Beaver)adult.getBreedOffspring(level,adult);
                if(kit==null)throw new AssertionError("No kit");
                adult.setUUID(COMMON);
                kit.setUUID(RARE);
                adult.setNoAi(true);
                kit.setNoAi(true);
                adult.setPersistenceRequired();
                kit.setPersistenceRequired();
                kit.setAge(-24000);
                adult.snapTo(x+.5,y,z+.5,0,0);
                kit.snapTo(x+.5,y,z+3.5,0,0);
                if(!level.addFreshEntity(adult)||!level.addFreshEntity(kit))throw new AssertionError("No family");
                adult.carry(true);
                return new Beaver[]{adult,kit};
            });
            context.waitTicks(28);
            verify(context,pair[0].getId(),false,false,null,true,false);
            verify(context,pair[1].getId(),true,true,null,false,false);
            for(Doing action:new Doing[]{Doing.GNAW,Doing.BUILD}) {
                server.computeOnServer(s->{
                    pair[0].carry(false);
                    pair[0].setDoing(action);
                    pair[0].setDoingPhase(.4F);
                    pair[1].setAge(0);
                    return true;
                });
                context.waitTicks(26);
                verify(context,pair[0].getId(),false,false,action,false,false);
                verify(context,pair[1].getId(),false,true,null,false,false);
            }
            // The second animal stands on the bank throughout the reload.
            for(int edge:new int[]{-2,2}) {
                server.runCommand("fill "+(x-2)+" "+y+" "+(z+edge)+" "+(x+2)+" "+y+" "+(z+edge)+" minecraft:stone");
                server.runCommand("fill "+(x+edge)+" "+y+" "+(z-2)+" "+(x+edge)+" "+y+" "+(z+2)+" minecraft:stone");
            }
            server.runCommand("fill "+(x-1)+" "+y+" "+(z-1)+" "+(x+1)+" "+y+" "+(z+1)+" minecraft:water");
            context.waitTicks(12);
            verify(context,pair[0].getId(),false,false,null,false,true);
            server.runCommand("tp @a "+(x+3.5)+" "+y+" "+(z+.5)+" 90 0");
            context.waitTicks(22);
            if(!server.computeOnServer(s->pair[0].slaps()!=0))throw new AssertionError("No warning");
            context.runOnClient(c->{
                var adult=(Beaver)c.level.getEntity(pair[0].getId());
                if(adult.slaps()==0||adult.slap>.01F)throw new AssertionError("Paddle failed to settle");
            });
            System.out.println("BEAVER_ALARM settled=true");
        }
        try(var reopened=save.open()) {
            context.waitTicks(50);
            int id=reopened.getServer().computeOnServer(s->{
                var animal=(Beaver)s.overworld().getEntity(RARE);
                if(animal==null||animal.isBaby()||!RareCoat.present(animal.getUUID()))
                    throw new AssertionError("Lost rare adult");
                return animal.getId();
            });
            verify(context,id,false,true,null,false,false);
            System.out.println("BEAVER_RELOAD piebald=true mature=true");
        }
        System.out.println("BEAVER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
