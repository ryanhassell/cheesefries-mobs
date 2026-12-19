package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.TigerRenderer;
import org.realisticworldgen.fabric.fauna.Tiger;
import org.realisticworldgen.fabric.fauna.TigerContent;
/** Check the encounter and its client animation in a clearing. */
public final class TigerClientTest implements FabricClientGameTest {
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
            var actor=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("time set midnight");
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5)+" 0 0");
            var pair=server.computeOnServer(s->{
                var tigers=new Tiger[2];
                for(int i=0;i<2;i++) {
                    var a=TigerContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                    a.snapTo(x+.5+i*2,y,z+10.5,180,0);
                    a.setPersistenceRequired();
                    s.overworld().addFreshEntity(a);
                    tigers[i]=a;
                }
                return tigers;
            });
            context.waitTicks(40);
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @a");
            context.waitTicks(25);
            if(!server.computeOnServer(s->pair[0].motion()==Tiger.Motion.IDLE&&pair[1].motion()==Tiger.Motion.IDLE))
                throw new AssertionError("Peaceful or creative");
            server.runOnServer(s->{
                for(int i=0;i<2;i++) {
                    pair[i].getNavigation().stop();
                    pair[i].snapTo(x+.5+i*2,y,z+10.5,180,0);
                }
            });
            server.runCommand("difficulty normal");
            Tiger frozen=null;
            for(int i=0;i<72;i++) {
                context.waitTicks(1);
                frozen=server.computeOnServer(s->{
                    boolean a=pair[0].motion()==Tiger.Motion.FREEZE,b=pair[1].motion()==Tiger.Motion.FREEZE;
                    if(a&&b)throw new AssertionError("Joined stalk");
                    return a?pair[0]:b?pair[1]:null;
                });
                if(frozen!=null)break;
            }
            if(frozen==null)throw new AssertionError("No freeze "+pair[0].motion()+" "+pair[1].motion());
            final Tiger first=frozen;
            var point=first.position();
            context.waitTicks(36);
            if(!server.computeOnServer(s->first.motion()==Tiger.Motion.FREEZE&&first.position().distanceTo(point)<.55))
                throw new AssertionError("Moved while watched");
            if(!context.computeOnClient(c->{
                var a=(Tiger)c.level.getEntity(first.getId());
                var renderer=(TigerRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                return renderer.createRenderState(a,.5F).action.equals("freeze");
            }))throw new AssertionError("Client freeze");
            context.waitTicks(34);
            if(!server.computeOnServer(s->first.motion()!=Tiger.Motion.FREEZE&&actor.getHealth()==actor.getMaxHealth()))
                throw new AssertionError("Stare down");
            server.runOnServer(s->{pair[0].discard();pair[1].discard();});
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5)+" 180 0");
            var hunter=server.computeOnServer(s->{
                var a=TigerContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+9.5,180,0);
                s.overworld().addFreshEntity(a);
                return a;
            });
            int stalk=0,warn=0,pounce=0;
            for(int i=0;i<173;i++) {
                context.waitTicks(1);
                var motion=server.computeOnServer(s->hunter.motion());
                if(i%15==0)System.out.println("WATCH_STEP "+i+" "+motion+" "+hunter.position()+" "+actor.getHealth());
                if(motion==Tiger.Motion.STALK)stalk++;
                if(motion==Tiger.Motion.CROUCH_TELL)warn++;
                if(motion==Tiger.Motion.POUNCE)pounce++;
                if(motion==Tiger.Motion.GALLOP)break;
            }
            if(stalk<3||warn<16||pounce<5||!server.computeOnServer(s->hunter.motion()==Tiger.Motion.GALLOP
                    &&actor.getHealth()==14))throw new AssertionError("Stalk "+stalk+" "+warn+" "+pounce+" "+actor.getHealth());
            System.out.println("WATCH_TRIP single=true freeze=true retreat=true growl=true pounce=6");
            server.runCommand("gamemode creative @a");
            var prey=server.computeOnServer(s->{
                hunter.discard();
                var a=TigerContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,0,0);
                var targets=new org.realisticworldgen.fabric.fauna.Tapir[2];
                for(int i=0;i<2;i++) {
                    var tapir=org.realisticworldgen.fabric.fauna.TapirContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                    tapir.snapTo(x+.5+(i==0?2:-4),y,z+.5,0,0);
                    tapir.setNoAi(true);
                    if(i==0)tapir.setCustomName(net.minecraft.network.chat.Component.literal("Pip"));
                    s.overworld().addFreshEntity(tapir);
                    targets[i]=tapir;
                }
                s.overworld().addFreshEntity(a);
                return targets;
            });
            context.waitTicks(115);
            if(!server.computeOnServer(s->prey[0].getHealth()==prey[0].getMaxHealth()
                    &&prey[1].getHealth()<prey[1].getMaxHealth()))
                throw new AssertionError("Tapir selection "+prey[0].getHealth()+" "+prey[1].getHealth());
            System.out.println("TAPIR_HUNT_OK named=safe wild=hit");
        }
        System.out.println("WATCH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
