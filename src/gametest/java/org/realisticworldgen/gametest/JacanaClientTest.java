package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.JacanaRenderer;
import org.realisticworldgen.fabric.fauna.Jacana;
import org.realisticworldgen.fabric.fauna.JacanaContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class JacanaClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x+1)+" "+(y-2)+" "+(z-4)+" "+(x+12)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            server.runCommand("setblock "+(x+2)+" "+y+" "+z+" minecraft:lily_pad");
            var brood=server.computeOnServer(s->{
                var level=s.overworld();
                Jacana[] birds=new Jacana[4];
                for(int i=0;i<4;i++) {
                    var a=JacanaContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    if(i==1||i==2)a.setBaby(true);
                    a.snapTo(i==3?x+.5:x-7.5,y,i==3?z+.5:z-4+(i==1?1:i==2?-1:0),0,0);
                    a.setPersistenceRequired();
                    if(i!=3)a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    if(!level.addFreshEntity(a))throw new AssertionError("Bird");
                    birds[i]=a;
                }
                return birds;
            });
            context.waitTicks(22);
            if(!server.computeOnServer(s->brood[3].onGround()&&brood[3].getX()>x+2&&brood[3].getX()<x+3&&!brood[3].isInWater()))
                throw new AssertionError("Pad "+brood[3].position());
            server.runCommand("tp @a "+(x-6.5)+" "+y+" "+(z-4));
            server.runCommand("gamemode survival @a");
            context.waitTicks(32);
            var adult=brood[0];
            if(!server.computeOnServer(s->adult.hasPassenger(brood[1])&&adult.hasPassenger(brood[2])&&!adult.flying()
                    &&brood[1].distanceToSqr(brood[2])>.06&&brood[1].getY()>adult.getY()&&brood[1].getY()<adult.getY()+.25))
                throw new AssertionError("Carry "+adult.getPassengers()+" "+adult.position()+" "+brood[1].position()+" "+brood[2].position());
            if(!context.computeOnClient(c->{
                var a=(Jacana)c.level.getEntity(adult.getId());
                var chick=(Jacana)c.level.getEntity(brood[1].getId());
                if(a==null||chick==null)return false;
                var model=(JacanaRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                return model.createRenderState(a,.5F).shelter>.7F&&model.createRenderState(chick,.5F).carried;
            }))throw new AssertionError("Underwing");
            server.runCommand("tp @a "+(x-13.5)+" "+y+" "+(z+10));
            context.waitTicks(91);
            if(server.computeOnServer(s->adult.isVehicle()||brood[1].isPassenger()||brood[2].isPassenger()))
                throw new AssertionError("Did not set down");
            server.computeOnServer(s->{
                brood[3].snapTo(x-5.5,y,z+7.5,0,0);
                brood[3].setDeltaMovement(0,0,0);
                return true;
            });
            server.runCommand("tp @a "+(x-4.5)+" "+y+" "+(z+7.5));
            boolean flight=false;
            for(int i=0;i<60&&!flight;i++) {
                context.waitTicks(1);
                flight=context.computeOnClient(c->{
                    var a=(Jacana)c.level.getEntity(brood[3].getId());
                    return a!=null&&a.spread>.72F&&!a.onGround();
                });
            }
            if(!flight)throw new AssertionError("Solo flight");
            System.out.println("BROOD_CARRY pad=true passengers=2 shelter=true dismount=true soloFlight=true");
        }
        System.out.println("BROOD_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
