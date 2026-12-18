package org.realisticworldgen.gametest;

import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.realisticworldgen.client.WhaleSharkRenderer;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.KrillContent;
import org.realisticworldgen.fabric.fauna.KrillSwarm;
import org.realisticworldgen.fabric.fauna.WhaleShark;
import org.realisticworldgen.fabric.fauna.WhaleSharkContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Surface patrol, filter feeding and a retreat on the same animal. A second shark feeds on plankton. */
public final class WhaleSharkClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-16)+" "+(y-25)+" "+(z-16)+" "+(x+16)+" "+y+" "+(z+16)+" minecraft:clay hollow");
            server.runCommand("fill "+(x-15)+" "+(y-24)+" "+(z-15)+" "+(x+15)+" "+y+" "+(z+15)+" minecraft:air");
            server.runCommand("fill "+(x-15)+" "+(y-24)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:water");
            server.runCommand("time set noon");
            server.runCommand("tp @a "+(x+2.1)+" "+(y-1.65)+" "+(z+.5));
            var ids=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("whale_shark");
                if(row==null||row.type()!=WhaleSharkContent.TYPE||!row.accepts.accepts(level,pos.below(10)))
                    throw new AssertionError("Stock table or open water");
                if(!FoodWeb.eats(FoodWeb.WHALE_SHARK,FoodWeb.KRILL)||FoodWeb.eats(FoodWeb.WHALE_SHARK,FoodWeb.HERRING))
                    throw new AssertionError("Wrong diet");
                var adult=Objects.requireNonNull(WhaleSharkContent.TYPE.create(level,EntitySpawnReason.COMMAND));
                adult.snapTo(x+.5,y-1.71,z+.5,0,0);
                if(adult.getAttribute(Attributes.ATTACK_DAMAGE)!=null)throw new AssertionError("Attack attribute");
                if(!level.addFreshEntity(adult))throw new AssertionError("No shark");
                return adult.getUUID();
            });
            boolean grace=false;
            for(int i=0;i<15&&!grace;i++){
                context.waitTicks(2);
                grace=server.computeOnServer(s->world.getConnection().getServerPlayer().hasEffect(MobEffects.DOLPHINS_GRACE));
            }
            if(!grace)throw new AssertionError("No slipstream");
            context.waitTicks(65);
            var moved=server.computeOnServer(s->{
                var animal=(WhaleShark)Objects.requireNonNull(s.overworld().getEntity(ids));
                return new double[]{Math.hypot(animal.getX()-x-.5,animal.getZ()-z-.5),y-animal.getY(),animal.feedingTicks()};
            });
            System.out.println("SHARK_PATROL grace="+grace+" travel="+moved[0]+" depth="+moved[1]);
            if(moved[0]<.8||moved[1]<1.45||moved[1]>2||moved[2]!=0)throw new AssertionError("Cruise");
            server.runCommand("tp @a "+x+" "+(y+2)+" "+(z-9));
            server.runCommand("summon realistic_worldgen:whale_shark "+(x-9.5)+" "+(y-.9)+" "+(z+.5)+" {Pup:1b}");
            server.runCommand("time set 11500");
            var krillId=server.computeOnServer(s->{
                var level=s.overworld();
                var animal=(WhaleShark)Objects.requireNonNull(level.getEntity(ids));
                animal.snapTo(x+.5,y-1.71,z+.5,0,0);
                animal.setDeltaMovement(Vec3.ZERO);
                var krill=Objects.requireNonNull(KrillContent.KRILL_SWARM.create(level,EntitySpawnReason.COMMAND));
                krill.setNoAi(true);
                krill.setPos(x+10.5,y-1,z+2.5);
                krill.setCount(40);
                if(!level.addFreshEntity(krill))throw new AssertionError("No swarm");
                return krill.getUUID();
            });
            boolean took=false,complete=false,youngFed=false;
            for(int i=0;i<210;i++){
                context.waitTicks(4);
                var q=server.computeOnServer(s->{
                    var level=s.overworld();
                    var animal=(WhaleShark)Objects.requireNonNull(level.getEntity(ids));
                    var young=level.getEntitiesOfClass(WhaleShark.class,new AABB(pos).inflate(22),WhaleShark::pup)
                            .stream().findFirst().orElseThrow();
                    var krill=(KrillSwarm)level.getEntity(krillId);
                    // A patrol can finish facing any direction. Offer the swarm at the mouth
                    // once the tail is down, just before the first gulp at tick 100.
                    if(krill!=null&&animal.feedingTicks()>=78&&animal.feedingTicks()<=94) {
                        Vec3 forward=Vec3.directionFromRotation(0,animal.getYRot());
                        krill.setPos(animal.getX()+2*forward.x,y-1,animal.getZ()+2*forward.z);
                        krill.setDeltaMovement(Vec3.ZERO);
                    }
                    return new double[]{animal.feedingTicks(),y-animal.getY(),krill==null?0:krill.count(),
                            animal.full()?1:0,young.full()?1:0,young.feedingTicks(),animal.getHealth()};
                });
                if(i%20==0)System.out.println("SHARK_CYCLE "+java.util.Arrays.toString(q));
                if(q[6]!=60)throw new AssertionError("Shark hurt");
                if(!took&&q[2]<40) {
                    if(q[2]<36||q[2]>38||q[1]<3.6)throw new AssertionError("Gulp amount or pitch");
                    System.out.println("SHARK_GULP first="+(40-q[2])+" depth="+q[1]);
                    took=true;
                    server.runOnServer(s->Objects.requireNonNull(s.overworld().getEntity(krillId)).discard());
                    context.runOnClient(client->{
                        int coats=0;
                        for(var e:client.level.entitiesForRendering())if(e instanceof WhaleShark shark) {
                            var renderer=(WhaleSharkRenderer)client.getEntityRenderDispatcher().getRenderer(shark);
                            var st=renderer.createRenderState(shark,.5F);
                            String path=renderer.getTextureLocation(st).getPath();
                            if(!path.endsWith(st.isBaby?"whale_shark_pup.png":"whale_shark.png")||st.feeding<40)
                                throw new AssertionError("Missing feeding state or coat "+path);
                            coats|=st.isBaby?1:2;
                        }
                        if(coats!=3)throw new AssertionError("Both ages must be tracked");
                    });
                }
                if(q[4]==1)youngFed=true;
                if(q[0]==0&&q[3]==1&&youngFed) {complete=true;break;}
            }
            if(!complete||!took)throw new AssertionError("Incomplete feeding");
            server.runOnServer(s->{
                var level=s.overworld();
                var animal=(WhaleShark)Objects.requireNonNull(level.getEntity(ids));
                if(!animal.hurtServer(level,level.damageSources().playerAttack(world.getConnection().getServerPlayer()),1))
                    throw new AssertionError("No hit");
            });
            context.waitTicks(30);
            double depth=server.computeOnServer(s->{
                var animal=(WhaleShark)Objects.requireNonNull(s.overworld().getEntity(ids));
                if(!animal.diving()||animal.getTarget()!=null||animal.feedingTicks()!=0)throw new AssertionError("Retreat");
                return y-animal.getY();
            });
            if(depth<3.5)throw new AssertionError("Did not descend "+depth);
            System.out.println("SHARK_RETREAT depth="+depth+" plankton="+youngFed+" full="+complete);
        }
        System.out.println("SHARK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
