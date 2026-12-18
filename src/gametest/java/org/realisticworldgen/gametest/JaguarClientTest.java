package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.JaguarRenderer;
import org.realisticworldgen.fabric.fauna.Jaguar;
import org.realisticworldgen.fabric.fauna.JaguarContent;
/** Check the encounter and its client animation in a small forest clearing. */
public final class JaguarClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-2)+" "+(y+2)+" "+z+" "+x+" "+(y+2)+" "+z+" minecraft:oak_log");
            server.runCommand("fill "+(x+2)+" "+(y-1)+" "+(z-2)+" "+(x+6)+" "+(y-1)+" "+(z+2)+" minecraft:water");
            server.runCommand("fill "+(x+2)+" "+(y-2)+" "+(z-2)+" "+(x+6)+" "+(y-2)+" "+(z+2)+" minecraft:dirt");
            var fish=server.computeOnServer(s->{
                var level=s.overworld();
                var a=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+4.5,y-.71,z+.5,0,0);
                a.setNoAi(true);
                a.setNoGravity(true);
                a.setFromBucket(true);
                if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            var jag=server.computeOnServer(s->{
                var level=s.overworld();
                var cat=JaguarContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                cat.setUUID(new java.util.UUID(789,Long.MIN_VALUE+1000));
                cat.snapTo(x+.5,y+3,z+.5,-90,0);
                // Keep this cat on its branch during the two protected-fish observations.
                // The ambush uses a separate dive impulse. The second cat still moves freely.
                cat.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                cat.setHealth(12);
                cat.setPersistenceRequired();
                if(!level.addFreshEntity(cat))throw new AssertionError("Cat");
                var other=JaguarContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                other.setUUID(new java.util.UUID(791,Long.MIN_VALUE+1001));
                other.snapTo(x-3.5,y,z+.5,0,0);
                other.setNoAi(true);
                if(!level.addFreshEntity(other))throw new AssertionError("Coat");
                return new Jaguar[]{cat,other};
            });
            context.waitTicks(22);
            server.runOnServer(s->{
                if(jag[0].work()!=Jaguar.WALK)throw new AssertionError("Bucket");
                fish.setFromBucket(false);
                fish.setCustomName(net.minecraft.network.chat.Component.literal("Guppy"));
            });
            context.waitTicks(29);
            server.runOnServer(s->{
                if(jag[0].work()!=Jaguar.WALK)throw new AssertionError("Name");
                fish.setCustomName(null);
                jag[0].snapTo(x+.5,y+3,z+.5,-90,0);
                jag[0].getNavigation().stop();
            });
            context.runOnClient(c->{
                for(int k=0;k<2;k++) {
                    var a=(Jaguar)c.level.getEntity(jag[k].getId());
                    var renderer=(JaguarRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    if(renderer.getTextureLocation(state).getPath().endsWith("_black.png")!=(k==0))throw new AssertionError("Coat");
                }
            });
            int seen=0;
            var cat=jag[0];
            for(int t=0;t<176;t++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(Jaguar)c.level.getEntity(cat.getId());
                    var renderer=(JaguarRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return (state.crouch>.89F?1:0)|(state.stretch>.81F?2:0)|(state.paddle>.66F?4:0);
                });
                if(seen==7)break;
            }
            if(seen!=7||!server.computeOnServer(s->!fish.isAlive()&&cat.getHealth()==15))
                throw new AssertionError("Dive "+seen+" "+server.computeOnServer(s->cat.position()+" fish "+fish.position()+" "+fish.isAlive()+" "+cat.getHealth()));
            var second=server.computeOnServer(s->{
                var level=s.overworld();
                cat.discard();
                var cod=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                cod.snapTo(x+4.5,y-.71,z+.5,0,0);
                cod.setNoAi(true);
                cod.setNoGravity(true);
                if(!level.addFreshEntity(cod))throw new AssertionError("Add second fish");
                var ambush=JaguarContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                ambush.snapTo(x+1.5,y,z+.5,90,0);
                ambush.setHealth(13);
                ambush.setPersistenceRequired();
                if(!level.addFreshEntity(ambush))throw new AssertionError("Add second cat");
                return new net.minecraft.world.entity.LivingEntity[]{cod,ambush};
            });
            var pouncer=(Jaguar)second[1];
            int stages=0;
            for(int t=0;t<142;t++) {
                context.waitTicks(1);
                int phase=server.computeOnServer(s->pouncer.work());
                if(phase==Jaguar.SPRING)stages|=1;
                if(phase==Jaguar.WATCH)stages|=2;
                if(phase==Jaguar.DIVE) {
                    stages|=4;
                    server.runOnServer(s->second[0].snapTo(x+6.5,y-.71,z+2.5,0,0));
                    break;
                }
            }
            context.waitTicks(19);
            if(stages!=7||!server.computeOnServer(s->second[0].getHealth()==second[0].getMaxHealth()
                    &&pouncer.getHealth()==13&&pouncer.getX()<x+6))
                throw new AssertionError("Evasion "+stages+" "+server.computeOnServer(s->pouncer.position()+" health="+pouncer.getHealth()));
            System.out.println("JAGUAR_BANK watch=true drop=true swim=true caught=true coats=2 spring=true dodged=true");
        }
        System.out.println("JAGUAR_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
