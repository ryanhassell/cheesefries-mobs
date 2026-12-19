package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.HatchetfishRenderer;
import org.realisticworldgen.fabric.fauna.Hatchetfish;
import org.realisticworldgen.fabric.fauna.HatchetfishContent;
/** Check the encounter and its client animation in open water. */
public final class HatchetfishClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-11)+" "+(y-2)+" "+(z-11)+" "+(x+11)+" "+(y+18)+" "+(z+11)+" minecraft:glass");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y+18)+" "+(z+10)+" minecraft:water");
            server.runCommand("tp @a "+(x+.5)+" "+(y+6)+" "+(z-4.5));
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            context.waitTicks(12);
            var school=server.computeOnServer(s->{
                var all=new java.util.ArrayList<Hatchetfish>();
                for(int i=0;i<5;i++) {
                    var a=HatchetfishContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                    a.snapTo(x+i*.89,y+5,z+.5,90,0);
                    a.setPersistenceRequired();
                    if(!s.overworld().addFreshEntity(a))throw new AssertionError("Fish");
                    all.add(a);
                }
                return all;
            });
            context.waitTicks(63);
            float noon=context.computeOnClient(c->{
                float dimmest=1;
                for(var fish:school) {
                    var f=(Hatchetfish)c.level.getEntity(fish.getId());
                    if(f==null)return -1F;
                    var renderer=(HatchetfishRenderer)c.getEntityRenderDispatcher().getRenderer(f);
                    dimmest=Math.min(dimmest,renderer.createRenderState(f,.5F).glow);
                }
                return dimmest;
            });
            server.runCommand("time set midnight");
            context.waitTicks(50);
            float night=context.computeOnClient(c->{
                float brightest=0;
                for(var fish:school)brightest=Math.max(brightest,((Hatchetfish)c.level.getEntity(fish.getId())).glow);
                return brightest;
            });
            double width=server.computeOnServer(s->school.stream().mapToDouble(f->f.distanceTo(school.getFirst())).max().orElseThrow());
            if(noon<.47||night>.18||width>6||width<.44)throw new AssertionError("Lights "+noon+" "+night+" "+width);
            System.out.println("LAMP_SHOAL count=5 dim=true noon="+noon+" night="+night+" spread="+width);
        }
        System.out.println("LAMP_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
