package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;

import org.realisticworldgen.client.KangarooRenderer;
import org.realisticworldgen.fabric.fauna.Kangaroo;
import org.realisticworldgen.fabric.fauna.KangarooContent;
/** Test the real mounted joey and a warned defensive kick. */
public final class KangarooClientTest implements FabricClientGameTest {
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
            server.runCommand("time set 1400");
            server.runCommand("gamemode survival @a");
            context.waitTicks(92);
            var mob=server.computeOnServer(s->{
                var level=s.overworld();
                var herd=new Kangaroo[12];
                net.minecraft.world.entity.SpawnGroupData group=null;
                for(int i=0;i<herd.length;i++) {
                    var k=herd[i]=KangarooContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    group=k.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,group);
                    k.snapTo(x+.5+(i==0?0:i<=2?3:(i-7)*1.35),y,z+(i==0?2.1:i<=2?3+i*.38:6.5),180,0);
                    level.addFreshEntity(k);
                }
                if(!herd[0].male()||herd[1].male()||!herd[2].isBaby()||!herd[1].getUUID().equals(herd[2].parent())
                        ||herd[1].willCarry(herd[2])||herd[1].willSpar())throw new AssertionError("Family");
                if(!herd[0].hurtServer(level,level.damageSources().playerAttack(actor),1)
                        ||!herd[1].willCarry(herd[2]))throw new AssertionError("Alarm");
                // Hold the attacker in range for this case, cancelling the initial hit recoil.
                herd[0].setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                return herd;
            });
            int warn=0;
            float lost=0;
            boolean kick=false,pouch=false,bound=false,render=false;
            for(int i=0;i<72;i++) {
                context.waitTicks(1);
                var action=server.computeOnServer(s->mob[0].action());
                if(action==Kangaroo.Action.BRACE)warn++;
                if(action==Kangaroo.Action.KICK) {
                    if(!kick)System.out.println("BOUND_STRIKE "+actor.position()+" "+mob[0].position()+" "+actor.getHealth());
                    kick=true;
                    lost=Math.max(lost,server.computeOnServer(s->actor.getMaxHealth()-actor.getHealth()));
                }
                if(server.computeOnServer(s->mob[2].getVehicle()==mob[1])) {
                    pouch=true;
                    if(!render)render=context.computeOnClient(c->{
                        var joey=(Kangaroo)c.level.getEntity(mob[2].getId());
                        if(joey==null)return false;
                        var renderer=(KangarooRenderer)c.getEntityRenderDispatcher().getRenderer(joey);
                        var view=renderer.createRenderState(joey,.5F);
                        return view.pouched&&view.isBaby&&view.blue;
                    });
                }
                if(server.computeOnServer(s->java.util.Arrays.stream(mob).anyMatch(k->!k.isBaby()&&!k.onGround()
                        &&k.getY()>y+.28)))bound=true;
            }
            long spread=server.computeOnServer(s->java.util.Arrays.stream(mob).map(k->k.blockPosition()).distinct().count());

            if(!render||!pouch||!bound||warn<10||!kick||lost<=0||lost>4||spread<8)
                throw new AssertionError("Mob "+render+" "+pouch+" "+bound+" "+warn+" "+kick+" "+lost+" "+spread);
            server.runCommand("gamemode creative @a");
            server.runCommand("effect give @a minecraft:instant_health 1 5 true");
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z-9.5));
            server.runCommand("gamemode survival @a");
            var second=server.computeOnServer(s->{
                var level=s.overworld();
                var k=KangarooContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                k.setMale(true);
                k.snapTo(x+.5,y,z-7.8,180,0);
                level.addFreshEntity(k);
                k.hurtServer(level,level.damageSources().playerAttack(actor),1);
                return k;
            });
            context.waitTicks(9);
            if(!server.computeOnServer(s->second.action()==Kangaroo.Action.BRACE))
                throw new AssertionError("No kick warning");
            server.runCommand("tp @a "+(x+6.5)+" "+y+" "+(z-9.5));
            context.waitTicks(20);
            if(!server.computeOnServer(s->actor.getHealth()==actor.getMaxHealth()))throw new AssertionError("Miss");
            server.runCommand("gamemode creative @a");
            System.out.println("BOUND_TRIP family=true scatter=true joey=true ridden=true hop=true brace=true kick=true miss=true");
        }
        System.out.println("BOUND_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
