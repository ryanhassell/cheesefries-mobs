package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.KomodoRenderer;
import org.realisticworldgen.fabric.fauna.Komodo;
import org.realisticworldgen.fabric.fauna.KomodoContent;
/** Check the encounter and its client animation in a clearing. */
public final class KomodoClientTest implements FabricClientGameTest {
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
            var dragon=server.computeOnServer(s->{
                var a=KomodoContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+1.75,y,z+.5,90,0);
                a.setPersistenceRequired();
                s.overworld().addFreshEntity(a);
                return a;
            });
            context.waitTicks(32);
            if(!server.computeOnServer(s->dragon.act()==0&&actor.isCreative()))throw new AssertionError("Creative");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode survival @a");
            context.waitTicks(25);
            if(!server.computeOnServer(s->dragon.act()==0))throw new AssertionError("Peaceful");
            server.runOnServer(s->dragon.snapTo(x+1.75,y,z+.5,90,0));
            server.runCommand("difficulty normal");
            context.waitTicks(42);
            if(!server.computeOnServer(s->dragon.act()==0&&actor.getHealth()==actor.getMaxHealth()))
                throw new AssertionError("Unprovoked");
            server.runOnServer(s->{
                // Test contact, not the separate miss path. Clear the recoil of the initiating hit.
                dragon.snapTo(actor.getX()+1.33,y,actor.getZ(),90,0);
                if(!dragon.hurtServer(s.overworld(),s.overworld().damageSources().playerAttack(actor),1))
                    throw new AssertionError("Provocation");
                dragon.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            });
            int seen=0;
            for(int i=0;i<107;i++) {
                context.waitTicks(1);
                int render=context.computeOnClient(c->{
                    var a=(Komodo)c.level.getEntity(dragon.getId());
                    if(a==null)return 0;
                    var renderer=(KomodoRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return state.gape>.8?1:state.snap>.6?2:state.trail>.7?4:0;
                });
                if(render==2&&(seen&1)==0)throw new AssertionError("Bite without warning");
                seen|=render;
                if(i%16==0)System.out.println("VENOM_STEP "+i+" "+seen+" "+dragon.act()+" "+dragon.position()+" "+actor.position());
                if(seen==3)break;
            }
            if(seen!=3)throw new AssertionError("Sequence "+seen);
            if(!server.computeOnServer(s->{
                var poison=actor.getEffect(net.minecraft.world.effect.MobEffects.POISON);
                System.out.println("BITE_RESULT distance="+actor.distanceTo(dragon)+" poison="+poison+" health="+actor.getHealth());
                if(poison==null||poison.getAmplifier()!=0||poison.getDuration()>200||poison.getDuration()<160)return false;
                if(actor.getHealth()>=actor.getMaxHealth())return false;
                return dragon.hurtServer(s.overworld(),s.overworld().damageSources().magic(),2)
                        &&dragon.act()==0&&!actor.hasEffect(net.minecraft.world.effect.MobEffects.POISON);
            }))throw new AssertionError("Bite or antidote");
            server.runCommand("gamemode creative @a");
            context.waitTicks(31);
            if(!server.computeOnServer(s->dragon.act()==0))throw new AssertionError("No cooldown");
            var rabbit=server.computeOnServer(s->{
                dragon.discard();
                var a=KomodoContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+4.5,y,z+.5,90,0);
                s.overworld().addFreshEntity(a);
                var target=net.minecraft.world.entity.EntityTypes.RABBIT.create(s.overworld(),EntitySpawnReason.NATURAL);
                target.snapTo(x+3.25,y,z+.5,0,0);
                target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(30);
                target.setHealth(30);
                target.setNoAi(true);
                s.overworld().addFreshEntity(target);
                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON,600,1));
                return new net.minecraft.world.entity.Mob[]{a,target};
            });
            context.waitTicks(34);
            if(!server.computeOnServer(s->{
                var a=(Komodo)rabbit[0];
                if(a.act()!=Komodo.BITE)return false;
                a.hurtServer(s.overworld(),s.overworld().damageSources().magic(),2);
                var original=rabbit[1].getEffect(net.minecraft.world.effect.MobEffects.POISON);
                return original!=null&&original.getAmplifier()==1&&original.getDuration()>500;
            }))throw new AssertionError("Prior poison");
            var pair=server.computeOnServer(s->{
                rabbit[0].discard();
                rabbit[1].discard();
                var a=KomodoContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+6.5,y,z+.5,90,0);
                s.overworld().addFreshEntity(a);
                var pig=net.minecraft.world.entity.EntityTypes.PIG.create(s.overworld(),EntitySpawnReason.NATURAL);
                pig.snapTo(x+6.5,y,z+2,0,0);
                pig.setNoAi(true);
                s.overworld().addFreshEntity(pig);
                return new net.minecraft.world.entity.Mob[]{a,pig};
            });
            context.waitTicks(37);
            if(!server.computeOnServer(s->((Komodo)pair[0]).act()==0&&pair[1].getHealth()==pair[1].getMaxHealth()))
                throw new AssertionError("Farm animal");
            var wild=server.computeOnServer(s->{
                var a=pair[0];
                a.snapTo(x+6.5,y,z+.5,90,0);
                var target=net.minecraft.world.entity.EntityTypes.RABBIT.create(s.overworld(),EntitySpawnReason.NATURAL);
                target.snapTo(x+5.25,y,z+.5,0,0);
                target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(30);
                target.setHealth(30);
                target.setNoAi(true);
                s.overworld().addFreshEntity(target);
                return target;
            });
            context.waitTicks(60);
            if(!server.computeOnServer(s->{
                var effect=wild.getEffect(net.minecraft.world.effect.MobEffects.POISON);
                return ((Komodo)pair[0]).act()==Komodo.TRACK&&effect!=null&&effect.getAmplifier()==1
                    &&wild.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
            }))throw new AssertionError("Wild trail");
            System.out.println("VENOM_TRIP peaceful=true warning=true poison=1 track=true freed=true prior=true farm=true provoked=true");
        }
        System.out.println("VENOM_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
