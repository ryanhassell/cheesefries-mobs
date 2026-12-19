package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SailfishRenderer;
import org.realisticworldgen.fabric.fauna.Sailfish;
import org.realisticworldgen.fabric.fauna.SailfishContent;
/** Check the encounter and its client animation in open water. */
public final class SailfishClientTest implements FabricClientGameTest {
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
            var group=server.computeOnServer(s->{
                var list=new java.util.ArrayList<org.realisticworldgen.fabric.fauna.Herring>();
                for(int i=0;i<12;i++) {
                    var h=org.realisticworldgen.fabric.fauna.HerringContent.HERRING.create(s.overworld(),EntitySpawnReason.NATURAL);
                    double angle=.2*Math.PI*i;
                    h.snapTo(x+.5+Math.sin(angle)*4.6,y+10,z+.5+Math.cos(angle)*4.6,0,0);
                    if(i==10)h.setFromBucket(true);
                    if(i==11)h.setCustomName(net.minecraft.network.chat.Component.literal("Silver"));
                    if(!s.overworld().addFreshEntity(h))throw new AssertionError("Herring");
                    list.add(h);
                }
                return list;
            });
            var fish=server.computeOnServer(s->{
                var a=SailfishContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y+10,z-4.1,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            boolean raised=false,folded=false,ball=false;
            double tightest=20;
            for(int i=0;i<250;i++) {
                context.waitTicks(1);
                var radius=server.computeOnServer(s->{
                    if(group.get(10).inShoal()||group.get(11).inShoal())throw new AssertionError("Protected");
                    for(var member:group) {
                        var shoal=member.realisticWorldgen$shoal();
                        if(shoal!=null&&shoal.balled()>.92&&shoal.fish().size()>=7) {
                            return Math.sqrt(shoal.fish().stream().mapToDouble(h->h.position()
                                    .distanceToSqr(shoal.centre())).average().orElseThrow());
                        }
                    }
                    return 20.0;
                });
                tightest=Math.min(tightest,radius);
                if(radius<2.8)ball=true;
                float state=context.computeOnClient(c->{
                    var f=(Sailfish)c.level.getEntity(fish.getId());
                    if(f==null)return -1F;
                    return ((SailfishRenderer)c.getEntityRenderDispatcher().getRenderer(f)).createRenderState(f,.5F).fan;
                });
                if(state>.95F)raised=true;
                if(raised&&ball&&state>=0&&state<.04F&&server.computeOnServer(s->group.stream().noneMatch(h->h.inShoal()))) {
                    folded=true;
                    break;
                }
            }
            if(!folded||!server.computeOnServer(s->group.stream().allMatch(h->h.isAlive())))
                throw new AssertionError("School "+raised+" "+folded+" "+tightest+" "+fish.position());
            System.out.println("SAIL_DRIVE raised=true folded=true protected=2 alive=12 radius="+tightest);
        }
        System.out.println("SAIL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
