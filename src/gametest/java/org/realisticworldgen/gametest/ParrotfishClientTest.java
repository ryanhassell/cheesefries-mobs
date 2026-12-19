package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ParrotfishRenderer;
import org.realisticworldgen.fabric.fauna.Parrotfish;
import org.realisticworldgen.fabric.fauna.ParrotfishContent;
/** Check the encounter and its client animation in open water. */
public final class ParrotfishClientTest implements FabricClientGameTest {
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
            var school=new java.util.ArrayList<Parrotfish>();
            for(int i=-1;i<=1;i++) {
                int bx=x+i*3;
                server.runCommand("setblock "+bx+" "+(y+2)+" "+z+" minecraft:brain_coral_block");
                server.runCommand("summon realistic_worldgen:midnight_parrotfish "+(bx+.5)+" "+(y+3.12)+" "+(z+.5)+" {UntilSand:0,PersistenceRequired:1b}");
            }
            var area=new net.minecraft.world.phys.AABB(pos).inflate(11);
            context.waitTicks(14);
            server.runOnServer(s->{
                school.addAll(s.overworld().getEntitiesOfClass(Parrotfish.class,area));
                if(school.size()!=3)throw new AssertionError("School "+school.size());
                for(var fish:school)if(fish.grazing()<5)throw new AssertionError("No bite "+fish.position());
            });
            context.runOnClient(c->{
                for(var fish:school) {
                    var f=(Parrotfish)c.level.getEntity(fish.getId());
                    var r=(ParrotfishRenderer)c.getEntityRenderDispatcher().getRenderer(f);
                    if(r.createRenderState(f,.5F).bite<.48F)throw new AssertionError("No dipping animation");
                }
            });
            context.waitTicks(23);
            server.runOnServer(s->{
                var level=s.overworld();
                int items=0;
                for(var piece:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,area)) {
                    if(!piece.getItem().is(org.realisticworldgen.fabric.WorldgenContent.CORAL_SAND.asItem()))
                        throw new AssertionError("Unexpected item "+piece);
                    items+=piece.getItem().getCount();
                }
                if(items!=3)throw new AssertionError("Sand "+items);
                for(int j=-1;j<=1;j++)if(!level.getBlockState(pos.offset(j*3,2,0)).is(net.minecraft.world.level.block.Blocks.BRAIN_CORAL_BLOCK))
                    throw new AssertionError("Coral changed");
            });
            server.runCommand("time set midnight");
            context.waitTicks(117);
            server.runOnServer(s->{
                for(var f:school)if(!f.asleep())throw new AssertionError("Awake "+f.position());
            });
            server.runCommand("fill "+(x-3)+" "+(y+2)+" "+z+" "+(x+3)+" "+(y+2)+" "+z+" minecraft:water");
            context.waitTicks(17);
            server.runOnServer(s->{
                for(var f:school)if(f.asleep()||f.grazing()!=0)throw new AssertionError("Bare rock");
            });
            server.runCommand("time set noon");
            var prey=server.computeOnServer(s->{
                var level=s.overworld();
                for(var fish:school) {
                    fish.setNoAi(true);
                    fish.snapTo(x+.5,y+5,z+.5,0,0);
                    fish.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                }
                var wild=ParrotfishContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                wild.snapTo(x+.65,y+5,z+.65,0,0);
                wild.setNoAi(true);
                if(!level.addFreshEntity(wild))throw new AssertionError("Wild fish");
                return wild;
            });
            var shark=server.computeOnServer(s->{
                var level=s.overworld();
                var hunter=org.realisticworldgen.fabric.fauna.ReefSharkContent.type().create(level,EntitySpawnReason.NATURAL);
                hunter.snapTo(x+.5,y+5,z+.6,0,0);
                if(!level.addFreshEntity(hunter))throw new AssertionError("Hunter");
                return hunter;
            });
            boolean tell=false;
            for(int turn=0;turn<80&&server.computeOnServer(s->prey.isAlive());turn++) {
                if(server.computeOnServer(s->shark.tellTicks()>0))tell=true;
                server.runOnServer(s->{
                    if(!shark.sated())shark.snapTo(x+.5,y+5,z+.56,0,0);
                });
                context.waitTicks(2);
            }
            if(!tell)throw new AssertionError("No warning");
            server.runOnServer(s->{
                if(prey.isAlive()||!shark.sated()||school.stream().anyMatch(f->!f.isAlive()))
                    throw new AssertionError("Wild take "+prey.isAlive()+" "+shark.sated());
            });
            System.out.println("REEF_FOOD wild=1 protected=3 warning=true");
            System.out.println("PARROTFISH_TRIP school=3 bite=true coral=intact sand=3 rest=true removed=true");
        }
        System.out.println("PARROTFISH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
