package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.PlainsZebraRenderer;
import org.realisticworldgen.fabric.fauna.PlainsZebra;
import org.realisticworldgen.fabric.fauna.PlainsZebraContent;

/** Check natural group ages, coats, posture and the change when an observer stands up. */
public final class ZebraClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x-5.5)+" "+y+" "+(z+.5));
            var observer=server.computeOnServer(s->world.getConnection().getServerPlayer());
            var herd=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new PlainsZebra[3];
                net.minecraft.world.entity.SpawnGroupData data=null;
                for(int i=0;i<3;i++) {
                    var zebra=PlainsZebraContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    if(zebra==null)throw new AssertionError("No zebra");
                    zebra.snapTo(i==2?x-3.5:x+.5,y,i==2?z+.5:z+(i==0?-1.5:2.5),90,0);
                    data=zebra.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,data);
                    if(zebra.isBaby()!=(i==2))throw new AssertionError("Age "+i);
                    zebra.setUUID(new java.util.UUID(1001+i,Long.MIN_VALUE+1000+i));
                    if(i==0) {
                        zebra.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
                        if(zebra.shouldBeSaved())throw new AssertionError("Unclaimed animal");
                        zebra.setCustomName(net.minecraft.network.chat.Component.literal("Juniper"));
                        if(!zebra.shouldBeSaved())throw new AssertionError("Named animal");
                    }
                    zebra.setPersistenceRequired();
                    if(!level.addFreshEntity(zebra))throw new AssertionError("Herd");
                    group[i]=zebra;
                }
                return group;
            });
            server.runOnServer(s->observer.setShiftKeyDown(true));
            server.runCommand("gamemode survival @a");
            for(int i=0;i<13;i++) {
                server.runOnServer(s->observer.setShiftKeyDown(true));
                context.waitTicks(1);
                if(server.computeOnServer(s->herd[0].guarding()||herd[1].guarding()||herd[2].sheltering()))
                    throw new AssertionError("Crouch");
            }
            server.runOnServer(s->observer.setShiftKeyDown(false));
            context.waitTicks(38);
            double gap=server.computeOnServer(s->{
                for(int i=0;i<2;i++) {
                    var a=herd[i];
                    var to=a.position().vectorTo(observer.position()).normalize();
                    if(!a.guarding()||a.getLookAngle().dot(to)>-.83)
                        throw new AssertionError("Turn "+a.guarding()+" "+a.getYRot()+" "+a.getLookAngle().dot(to));
                }
                if(!herd[2].sheltering())throw new AssertionError("No shelter");
                return herd[2].position().distanceTo(herd[0].position().lerp(herd[1].position(),.5));
            });
            if(gap>=1.6)throw new AssertionError("Foal gap "+gap);
            context.runOnClient(c->{
                for(int i=0;i<3;i++) {
                    var zebra=(PlainsZebra)c.level.getEntity(herd[i].getId());
                    var renderer=(PlainsZebraRenderer)c.getEntityRenderDispatcher().getRenderer(zebra);
                    var state=renderer.createRenderState(zebra,.5F);
                    String coat=i==0?"/plains_zebra_spotted.png":"/plains_zebra.png";
                    if(!renderer.getTextureLocation(state).getPath().endsWith(coat)
                            ||(i==2?(!state.isBaby||Math.abs(state.ageScale-.62F)>.01F):state.guard<.99F))
                        throw new AssertionError("Coat or posture "+i+" "+state.ageScale+" "+state.guard);
                }
            });
            server.runCommand("tp @a "+(x-13.5)+" "+y+" "+(z+.5));
            context.waitTicks(19);
            if(server.computeOnServer(s->herd[0].guarding()||herd[1].guarding()||herd[2].sheltering()))
                throw new AssertionError("Failed to relax");
            System.out.println("ZEBRA_GUARD crouch=true coats=2 turn=true relaxed=true gap="+gap);
        }
        System.out.println("ZEBRA_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
