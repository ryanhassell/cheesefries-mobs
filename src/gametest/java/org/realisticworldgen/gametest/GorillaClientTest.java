package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GorillaRenderer;
import org.realisticworldgen.fabric.fauna.Gorilla;
import org.realisticworldgen.fabric.fauna.GorillaContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** A calm troop tolerates an observer, bluffs an approaching visitor, and defends a hurt infant. */
public final class GorillaClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x+10.5)+" "+y+" "+(z+.5));
            var group=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("gorilla");
                for(String id:new String[]{"gorilla","opossum","sea_otter","hippo"}) {
                    var key=net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen",id);
                    var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(key).orElseThrow();
                    if(!type.is(net.minecraft.tags.EntityTypeTags.NON_CONTROLLING_RIDER))
                        throw new AssertionError("Young can take control "+id);
                }
                if(row==null||row.type()!=GorillaContent.TYPE)throw new AssertionError("Registration");
                var male=GorillaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                var female=GorillaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(male==null||female==null)throw new AssertionError("No adults");
                male.setSilverback(true);
                var infant=(Gorilla)female.getBreedOffspring(level,male);
                if(infant==null)throw new AssertionError("No infant");
                infant.setBaby(true);
                int j=0;
                for(var ape:new Gorilla[]{male,female,infant}) {
                    ape.setPersistenceRequired();
                    ape.snapTo(x+.5-j,y,z+.5,0,0);
                    j+=j==0?3:1;
                    if(!level.addFreshEntity(ape))throw new AssertionError("Troop");
                }
                return new Gorilla[]{male,female,infant};
            });
            server.runCommand("gamemode survival @a");
            context.waitTicks(62);
            var male=group[0];
            if(!server.computeOnServer(s->group[2].getVehicle()==group[1]&&group[1].getControllingPassenger()==null&&male.action()==Gorilla.Action.REST))
                throw new AssertionError("No rest or ride");
            context.runOnClient(c->{
                int j=0;
                String[] files={"gorilla_silverback","gorilla","gorilla_infant"};
                for(var ape:group) {
                    var entity=(Gorilla)c.level.getEntity(ape.getId());
                    var renderer=(GorillaRenderer)c.getEntityRenderDispatcher().getRenderer(entity);
                    var state=renderer.createRenderState(entity,.5F);
                    if(!renderer.getTextureLocation(state).getPath().endsWith(files[j]+".png")
                            ||j==2&&!state.riding||j==0&&state.rest<.99F)
                        throw new AssertionError("Troop pose "+j);
                    j++;
                }
            });
            var observer=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runOnServer(s->observer.setShiftKeyDown(true));
            server.runCommand("tp @a "+(x-7.5)+" "+y+" "+(z+.5));
            boolean investigated=false;
            for(int i=0;i<52;i++) {
                server.runOnServer(s->observer.setShiftKeyDown(true));
                context.waitTicks(1);
                if(server.computeOnServer(s->male.action()==Gorilla.Action.BEAT))throw new AssertionError("Warned a crouching visitor");
                if(server.computeOnServer(s->!group[2].isPassenger()&&group[2].distanceToSqr(observer)<8))investigated=true;
            }
            server.runCommand("tp @a "+(x+10.5)+" "+y+" "+(z+.5));
            server.runOnServer(s->observer.setShiftKeyDown(false));
            context.waitTicks(56);
            if(!investigated||!server.computeOnServer(s->group[2].getVehicle()==group[1]))
                throw new AssertionError("Infant visit and return "+investigated);
            System.out.println("GORILLA_VISIT returned=true");
            server.runCommand("tp @a "+(x+6.5)+" "+y+" "+(z+.5));
            var seen=java.util.EnumSet.noneOf(Gorilla.Action.class);
            for(int i=0;i<75;i++) {
                context.waitTicks(1);
                var phase=server.computeOnServer(s->male.action());
                if(seen.add(phase))System.out.println("GORILLA_BLUFF "+phase+" tick="+i);
                if(phase==Gorilla.Action.STRIKE)throw new AssertionError("Struck on approach");
            }
            var player=server.computeOnServer(s->world.getConnection().getServerPlayer());
            if(!seen.contains(Gorilla.Action.BEAT)||!seen.contains(Gorilla.Action.CHARGE)
                    ||!server.computeOnServer(s->player.getHealth()==player.getMaxHealth()&&male.distanceTo(player)>1.55))
                throw new AssertionError("Bluff "+seen);
            server.runOnServer(s->{
                var infant=group[2];
                if(!infant.hurtServer(s.overworld(),s.overworld().damageSources().playerAttack(player),1))
                    throw new AssertionError("Infant hurt");
            });
            int beat=-1,blow=-1;
            for(int i=0;i<110;i++) {
                context.waitTicks(1);
                var phase=server.computeOnServer(s->male.action());
                if(phase==Gorilla.Action.BEAT&&beat<0)beat=i;
                if(phase==Gorilla.Action.STRIKE&&blow<0)blow=i;
            }
            if(beat<0||blow-beat<16||!server.computeOnServer(s->player.getHealth()<player.getMaxHealth()
                    &&player.getHealth()>=player.getMaxHealth()-5))
                throw new AssertionError("Defence beat="+beat+" hit="+blow+" health="+server.computeOnServer(s->player.getHealth()));
            System.out.println("GORILLA_TROOP ride=true rest=true bluff=true defended=true warning="+(blow-beat));
        }
        System.out.println("GORILLA_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
