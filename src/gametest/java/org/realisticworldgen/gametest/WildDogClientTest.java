package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.WildDogRenderer;
import org.realisticworldgen.fabric.fauna.WildDog;
import org.realisticworldgen.fabric.fauna.WildDogContent;
import org.realisticworldgen.fabric.fauna.SpringbokContent;

/** Approach from both sides and spare the quarry when it receives a name. */
public final class WildDogClientTest implements FabricClientGameTest {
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
            var prey=server.computeOnServer(s->{
                var level=s.overworld();
                var animal=SpringbokContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                animal.setNoAi(true);
                animal.setBaby(false);
                animal.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(animal))throw new AssertionError("Prey");
                return animal;
            });
            var pack=server.computeOnServer(s->{
                var level=s.overworld();
                var animals=new java.util.ArrayList<WildDog>();
                for(int i:new int[]{-1,1}) {
                    var dog=WildDogContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    dog.snapTo(x+.5+i,y,z+8.5,0,0);
                    if(!level.addFreshEntity(dog))throw new AssertionError("Add dog");
                    animals.add(dog);
                }
                return animals;
            });
            context.waitTicks(30);
            double spread=server.computeOnServer(s->{
                var left=pack.getFirst();
                var right=pack.getLast();
                double gap=right.getX()-left.getX();
                if(gap<4||left.getX()>=prey.getX()||right.getX()<=prey.getX())
                    throw new AssertionError("Split "+left.position()+" "+right.position()+" "+left.work()+" "+right.work());
                return gap;
            });
            int ticks=0;
            while(ticks<80&&!server.computeOnServer(s->pack.stream().allMatch(d->d.work()==WildDog.Work.CHASE))) {
                context.waitTicks(1);
                ticks++;
            }
            server.runOnServer(s->{
                if(pack.stream().anyMatch(d->d.work()!=WildDog.Work.CHASE))throw new AssertionError("No chase");
                prey.setCustomName(net.minecraft.network.chat.Component.literal("Refuge"));
            });
            context.waitTicks(78);
            server.runOnServer(s->{
                if(!prey.isAlive()||prey.getHealth()!=prey.getMaxHealth())throw new AssertionError("Named prey");
                for(var dog:pack)if(dog.work()!=WildDog.Work.GREET||dog.distanceToSqr(pack.getFirst())>10)
                    throw new AssertionError("Rally "+dog.work()+" "+dog.position());
            });
            context.runOnClient(c->{
                var dog=(WildDog)c.level.getEntity(pack.getFirst().getId());
                var renderer=(WildDogRenderer)c.getEntityRenderDispatcher().getRenderer(dog);
                var state=renderer.createRenderState(dog,.5F);
                if(!renderer.getTextureLocation(state).getPath().endsWith("/african_wild_dog.png")||state.greet<.9F)
                    throw new AssertionError("Greeting "+state.greet);
            });
            context.waitTicks(75);
            server.runOnServer(s->{
                for(var dog:pack)if(dog.work()!=WildDog.Work.ROAM)throw new AssertionError("Did not disperse");
            });
            System.out.println("DOG_PACK size=2 separation="+spread+" namedSafe=true reunited=true dispersed=true");
        }
        System.out.println("PACK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
