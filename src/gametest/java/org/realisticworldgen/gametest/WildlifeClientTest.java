package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.client.BrownBearRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import org.realisticworldgen.fabric.PlanetChunkGenerator;
import org.realisticworldgen.fabric.PlanetBiomeSource;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.realisticworldgen.fabric.fauna.HollowLogBlock;
import org.realisticworldgen.fabric.fauna.Sable;
import org.realisticworldgen.fabric.fauna.SableGoals;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.bird.Brood;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.fauna.FaunaTags;
import net.minecraft.server.level.ServerLevel;
import org.realisticworldgen.fabric.fauna.SnowLeopard;

public final class WildlifeClientTest implements FabricClientGameTest {
    /** Place the actual vanilla features in a patch of sable country, on controlled ground. */
    private static void fallenLogs(ServerLevel level) {
        var gen=(PlanetChunkGenerator)level.getChunkSource().getGenerator();
        var planet=gen.model();
        var rng=new java.util.Random(847);
        BlockPos base=null;
        int half=planet.config.side()/2-32;
        search: for(int n=0;n<50000;n++) {
            int x=rng.nextInt(2*half)-half,z=rng.nextInt(2*half)-half;
            if(!MobSpawns.sableColumn(planet,x,z)) continue;
            for(var dir:Direction.Plane.HORIZONTAL) for(int gap=2;gap<=3;gap++)
                if(!MobSpawns.sableColumn(planet,x+dir.getStepX()*gap,z+dir.getStepZ()*gap)) continue search;
            base=new BlockPos(x,level.getMaxY()-8,z);
            break;
        }
        if(base==null) throw new AssertionError("No sable habitat");
        System.out.println("LIVE_LOG site="+base);
        for(int x=-10;x<=10;x++) for(int z=-10;z<=10;z++)
            level.setBlock(base.offset(x,-1,z),Blocks.DIRT.defaultBlockState(),2);
        var features=level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.FEATURE);
        for(String wood:List.of("spruce","oak","birch","jungle","poplar")) {
            var feature=Objects.requireNonNull(features.getValue(Identifier.withDefaultNamespace("fallen_"+wood+"_tree")));
            var normal=BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(wood+"_log"));
            var ring=BuiltInRegistries.BLOCK.getValue(Identifier.parse("realistic_worldgen:hollow_"+wood+"_log"));
            if(!(ring instanceof HollowLogBlock)||ring.asItem()==net.minecraft.world.item.Items.AIR)
                throw new AssertionError(wood+" missing ring or item");
            for(var axis:Direction.Axis.values()) {
                var state=ring.defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis);
                if(!state.is(BlockTags.LOGS)||!state.is(BlockTags.MINEABLE_WITH_AXE)) throw new AssertionError(wood+" tags");
                var gap=switch(axis) {
                    case X -> Block.box(0,3,3,16,13,13);
                    case Y -> Block.box(3,0,3,13,16,13);
                    case Z -> Block.box(3,3,0,13,13,16);
                };
                var solid=Shapes.join(Shapes.block(),gap,BooleanOp.ONLY_FIRST);
                if(Shapes.joinIsNotEmpty(state.getCollisionShape(level,base),solid,BooleanOp.NOT_SAME))
                    throw new AssertionError(wood+" plugged "+axis);
            }
            int hollow=0,plain=0;
            for(int attempt=0;attempt<40;attempt++) {
                if(attempt>0&&attempt%8==0) {
                    base=base.below(4);
                    for(int x=-10;x<=10;x++) for(int z=-10;z<=10;z++)
                        level.setBlock(base.offset(x,-1,z),Blocks.DIRT.defaultBlockState(),2);
                }
                for(int i=-10;i<=10;i++)for(int j=-10;j<=10;j++)for(int dy=2;dy>=0;dy--) {
                    var p=base.offset(i,dy,j);
                    if(!level.getBlockState(p).isAir())level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                }
                feature.place(level,gen,net.minecraft.util.RandomSource.create(91457L+attempt),base);
                if(!level.getBlockState(base).is(normal)) throw new AssertionError(wood+" stump");
                int count=0,hollows=0;
                for(var dir:Direction.Plane.HORIZONTAL) for(int step=1;step<=10;step++) {
                    var state=level.getBlockState(base.relative(dir,step));
                    if(!state.is(normal)&&!state.is(ring))continue;
                    if(state.getValue(RotatedPillarBlock.AXIS)!=dir.getAxis()) throw new AssertionError("axis");
                    count++;
                    if(state.is(ring))hollows++;
                }
                if(count==0||hollows>0&&hollows!=count) throw new AssertionError(wood+" partial "+hollows+"/"+count);
                if(hollows>0)hollow++;else plain++;
                if(hollow>0&&plain>0)break;
            }
            System.out.println("LIVE_LOG "+wood+" ordinary="+plain+" hollow="+hollow);
            if(hollow==0||plain==0)throw new AssertionError(wood+" draw");
        }
    }

    @Override public void runTest(ClientGameTestContext context) {
        var loader=FabricLoader.getInstance();
        boolean biomes=loader.isModLoaded("cheesefries_biomes");
        boolean mobs=loader.isModLoaded("cheesefries_mobs");
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.fromNamespaceAndPath("realistic_worldgen","sea_otter"))!=mobs)
            throw new AssertionError("Unexpected otter availability");
        context.runOnClient(client -> {client.options.renderDistance().set(4); client.options.simulationDistance().set(5);});
        TestWorldSave save;
        long fingerprint;
        try(var world=context.worldBuilder().adjustSettings(state->{
            state.setSeed("847");
            var choices=state.getNormalPresetList().stream().filter(e->e.preset()!=null && e.preset().unwrapKey().orElseThrow().identifier().getNamespace().equals("realistic_worldgen")).toList();
            if(choices.size()!=4) throw new AssertionError("expected 4 presets, found "+choices.size());
            state.setWorldType(choices.stream().filter(e->e.preset().unwrapKey().orElseThrow().identifier().getPath().equals("small")).findFirst().orElseThrow());
        }).create()) {
            save=world.getWorldSave();
            context.waitTicks(75);
            fingerprint=world.getServer().computeOnServer(server->{
                var level=server.overworld();
                org.realisticworldgen.fabric.PenguinVoiceProbe.check(level);
                var gen=(PlanetChunkGenerator) level.getChunkSource().getGenerator();
                if(level.getWorldBorder().getSize()!=16384) throw new AssertionError("missing border");
                if(((PlanetBiomeSource)gen.getBiomeSource()).hasKelpForests()!=biomes) throw new AssertionError("biome pack selection");
                if(!level.getFluidState(world.getConnection().getServerPlayer().blockPosition()).isEmpty()) throw new AssertionError("spawn underwater");
                return gen.model().fingerprint();
            });
            context.waitFor(client->client.gui.screen() instanceof org.realisticworldgen.client.PlanetSpawnScreen);
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
            context.waitFor(client->client.gui.screen()==null);
            context.waitTicks(12);
            var pos=world.getServer().computeOnServer(server->world.getConnection().getServerPlayer().blockPosition());
            int x=pos.getX(),y=pos.getY()+18,z=pos.getZ();
            var server=world.getServer();
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("difficulty normal");
            server.runCommand("gamemode spectator @a");
            server.runCommand("fill "+(x-20)+" "+(y-1)+" "+(z-20)+" "+(x+20)+" "+(y-1)+" "+(z+20)+" minecraft:grass_block");
            server.runCommand("tp @a "+(x+.5)+" "+(y+5)+" "+(z-4.5)+" 0 39");
            context.waitTicks(10);
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z-3.5)+" 0 0");
            server.runCommand("gamemode survival @a");
            context.waitTicks(5);
            // Exercise the encounter AI on flat, empty ground before the other wildlife fixtures.
            for(String scenario:List.of("still","crouch","hit","rush","counter")){
                server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z-3.5)+" 0 0");
                context.waitTicks(6);
                boolean dark=scenario.equals("hit")||scenario.equals("rush");
                var bearId=server.computeOnServer(s->{
                    var level=s.overworld();
                    var player=world.getConnection().getServerPlayer();
                    var type=dark?org.realisticworldgen.fabric.BrownBearContent.BLACK_BEAR:
                            org.realisticworldgen.fabric.BrownBearContent.BROWN_BEAR;
                    var bear=java.util.Objects.requireNonNull(type.create(level,net.minecraft.world.entity.EntitySpawnReason.COMMAND));
                    bear.setPos(x+.5,y,z+(scenario.equals("rush")?5.5:-.5));
                    if(!level.addFreshEntity(bear))throw new AssertionError("No encounter");
                    var cub=bear.getBreedOffspring(level,bear);
                    if(cub==null||cub.getType()!=type)throw new AssertionError("Wrong cub type");
                    cub.discard();
                    if(scenario.equals("hit")||scenario.equals("counter")){
                        if(!bear.hurtServer(level,level.damageSources().playerAttack(player),2))throw new AssertionError("Hit rejected");
                    }
                    return bear.getUUID();
                });
                if(scenario.equals("rush")){
                    context.getInput().holdKey(o->o.keyUp);
                    context.getInput().holdKey(o->o.keySprint);
                }
                if(scenario.equals("crouch"))context.getInput().holdKey(o->o.keyShift);
                boolean warned=false,fled=false;
                // Measure separation from the closest approach during the rush. The player covers
                // several blocks before releasing sprint. Count only distance gained while fleeing.
                double closest=scenario.equals("rush")?9:3;
                double gain=0;
                try {
                    for(int step=0;step<24;step++) {
                        context.waitTicks(2);
                        if(scenario.equals("rush")&&step==6){
                            context.getInput().releaseKey(o->o.keyUp);
                            context.getInput().releaseKey(o->o.keySprint);
                        }
                        var readout=server.computeOnServer(s->{
                            var bear=(BrownBear)java.util.Objects.requireNonNull(s.overworld().getEntity(bearId));
                            var player=world.getConnection().getServerPlayer();
                            return new double[]{bear.angry()?1:0,bear.getTarget()==player?1:0,bear.retreating()?1:0,
                                    bear.distanceTo(player),player.getHealth(),bear.getZ(),player.getZ()};
                        });
                        warned|=readout[0]>0;
                        fled|=readout[2]>0;
                        if(scenario.equals("rush")&&step<=6)closest=Math.min(closest,readout[3]);
                        if(readout[2]>0&&(!scenario.equals("rush")||step>=6))
                            gain=Math.max(gain,readout[3]-closest);
                        if(step==5||step==23)System.out.println("BEAR_OBS "+scenario+" "+step+" "+java.util.Arrays.toString(readout));
                        if(step==23){
                            if(dark&&(!fled||readout[1]>0||gain<1))throw new AssertionError("No retreat "+scenario);
                            if(!dark&&!scenario.equals("counter")&&((!warned&&scenario.equals("still"))||readout[0]>0||readout[1]>0||readout[4]<20))
                                throw new AssertionError("Failed to settle "+scenario);
                            if(scenario.equals("counter")&&(!warned||readout[1]==0))throw new AssertionError("Brown ignored attack");
                        }
                    }
                } finally {
                    context.getInput().releaseKey(o->o.keyUp);
                    context.getInput().releaseKey(o->o.keySprint);
                    context.getInput().releaseKey(o->o.keyShift);
                    server.computeOnServer(s->{
                        var bear=s.overworld().getEntity(bearId);
                        if(bear!=null)bear.discard();
                        world.getConnection().getServerPlayer().setHealth(20);
                        return true;
                    });
                }
                System.out.println("BEAR_ENCOUNTER_OK "+scenario+" warned="+warned+" fled="+fled+" gain="+gain);
            }
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z-3.5)+" 0 0");
            context.waitTicks(5);
            var heard=new java.util.concurrent.ConcurrentHashMap<String,Integer>();
            net.minecraft.client.sounds.SoundEventListener monitor=(sound,event,range,engineLoaded)->{
                // 26.4.1 also sends callbacks before the engine can actually start playback.
                if(!engineLoaded)return;
                var id=sound.getIdentifier();
                if(id.getNamespace().equals("realistic_worldgen"))heard.merge(id.getPath(),1,Integer::sum);
            };
            context.runOnClient(client->{
                var manager=client.getSoundManager();
                for(var call:org.realisticworldgen.fabric.fauna.BigFaunaCall.values()) {
                    var id=call.event().location();
                    var event=manager.getSoundEvent(id);
                    if(BuiltInRegistries.SOUND_EVENT.getValue(id)!=call.event()||event==null||event.getWeight()!=1
                            ||event.getSubtitle()==null||event.getSubtitle().getString().startsWith("subtitles."))
                        throw new AssertionError("Missing voice or subtitle "+id);
                }
                manager.addListener(monitor);
            });
            server.computeOnServer(s->{
                org.realisticworldgen.fabric.fauna.FishPickupProbe.check(world.getConnection().getServerPlayer());
                return true;
            });
            var warnings=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.WarningProbe(
                    s.overworld(),world.getConnection().getServerPlayer(),new BlockPos(x,y,z)));
            for(int n=0;!server.computeOnServer(s->warnings.observe());n++) {
                if(n>450)throw new AssertionError("Warning probe timeout");
                context.waitTicks(1);
            }
            var savanna=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.SavannaProbe(
                    s.overworld(),new BlockPos(x,y,z)));
            context.waitTicks(65);
            server.computeOnServer(s->{savanna.close();return true;});
            context.runOnClient(client->client.getSoundManager().removeListener(monitor));
            if(heard.getOrDefault("mob.catfish.grunt",0)!=1)throw new AssertionError("Catfish pickup "+heard);
            System.out.println("LIVE_FISH_PICKUP water=3 invalid=0 oversized=0 grunts=1");
            for(String key:java.util.List.of("giraffe.snort","ostrich.hiss","ostrich.chick.peep",
                    "white_rhinoceros.snort","white_rhinoceros.wallow","white_rhinoceros.calf.squeal","white_rhinoceros.pant"))
                if(heard.getOrDefault("mob."+key,0)!=1)throw new AssertionError("Savanna cue "+key+" "+heard);
            if(heard.getOrDefault("mob.wildebeest.gnu",0)!=2)throw new AssertionError("Herd answer "+heard);
            System.out.println("LIVE_SAVANNA "+heard);
            if(heard.getOrDefault("mob.crocodile.hiss",0)!=1||heard.getOrDefault("mob.hippo.yawn",0)!=1)
                throw new AssertionError("Wildlife warning audio "+heard);
            System.out.println("LIVE_VOICES registered=57 hiss=1 yawn=1");
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a "+(x+.5)+" "+(y+5)+" "+(z-4.5)+" 0 39");
            context.waitTicks(10);
            server.runCommand("time set midnight");
            var home=new BlockPos(x+6,y,z-10);
            var sable=server.computeOnServer(s->{
                var level=s.overworld();
                FishCatchCheck.verify(level);
                fallenLogs(level);
                var hollow=BuiltInRegistries.BLOCK.getValue(Identifier.parse("realistic_worldgen:hollow_spruce_log"))
                        .defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
                var ordinary=Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
                var start=home.west(6);
                level.setBlockAndUpdate(start.north(),ordinary);
                for(int i=0;i<3;i++)level.setBlockAndUpdate(home.east(i),hollow);
                level.setBlockAndUpdate(home.east(3),Blocks.STONE.defaultBlockState());
                if(!home.equals(SableGoals.findDen(level,start,13,2))) throw new AssertionError("den priority");
                level.setBlockAndUpdate(home.west(),Blocks.STONE.defaultBlockState());
                if(!start.north().equals(SableGoals.findDen(level,start,13,2)))throw new AssertionError("sealed hollow");
                var drift=Blocks.SNOW.defaultBlockState();
                var layers=net.minecraft.world.level.block.SnowLayerBlock.LAYERS;
                level.setBlockAndUpdate(home.west(),drift.setValue(layers,7));
                if(SableGoals.denAt(level,home))throw new AssertionError("deep drift");
                level.setBlockAndUpdate(home.west(),drift.setValue(layers,4));
                if(!SableGoals.denAt(level,home))throw new AssertionError("shallow drift");
                level.setBlockAndUpdate(home.west(),Blocks.AIR.defaultBlockState());
                var animal=(Sable)new Probe().spawn(level,"sable",start.getX()+.5,y,start.getZ()+.5);
                animal.keep(start.north());
                return animal;
            });
            boolean slept=false;
            for(int i=0;i<40&&!slept;i++){
                context.waitTicks(5);
                slept=server.computeOnServer(s->sable.curledNow()&&home.equals(sable.kept())
                        &&sable.distanceToSqr(home.getX()-.5,y,home.getZ()+.5)<.65);
            }
            if(!slept)throw new AssertionError(server.computeOnServer(s->"sable den "+sable.kept()+" at "+sable.position()+" goal="+sable.activity()+" active="+sable.active()));
            server.computeOnServer(s->{
                System.out.println("LIVE_SABLE settled="+sable.kept()+" at "+sable.position());
                s.overworld().setBlockAndUpdate(home,Blocks.STONE.defaultBlockState());
                return true;
            });
            context.waitTicks(42);
            server.computeOnServer(s->{
                if(home.equals(sable.kept()))throw new AssertionError("kept blocked hollow");
                System.out.println("LIVE_SABLE left blocked home");
                sable.discard();
                // This den sits on the far bank of the next test. Restore the flat landing.
                s.overworld().setBlockAndUpdate(home.west(6).north(),Blocks.AIR.defaultBlockState());
                for(int i=-1;i<=3;i++)s.overworld().setBlockAndUpdate(home.east(i),Blocks.AIR.defaultBlockState());
                return true;
            });
            server.runCommand("time set noon");

            // LIVE_CROSSING. Keep the channel apart from the later encounter tests.
            server.runCommand("fill "+(x-23)+" "+(y-3)+" "+(z-17)+" "+(x+32)+" "+(y-1)+" "+(z+17)+" minecraft:stone");
            server.runCommand("fill "+(x-6)+" "+(y-2)+" "+(z-15)+" "+(x+5)+" "+(y-1)+" "+(z+15)+" minecraft:water");
            var crossing=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.CrossingProbe(s.overworld(),x,y,z));
            var leap=new java.util.HashSet<java.util.UUID>();
            while(!server.computeOnServer(s->crossing.observe())) {
                context.waitTicks(2);
                context.runOnClient(client->{
                    for(var e:client.level.entitiesForRendering()) if(e instanceof org.realisticworldgen.fabric.fauna.Wildebeest animal) {
                        var renderer=client.getEntityRenderDispatcher().getRenderer(animal);
                        var state=(org.realisticworldgen.client.WildebeestRenderState)renderer.createRenderState(animal,.5F);
                        if(state.plungePhase>=.35F&&state.plungePhase<.7F&&leap.add(animal.getUUID()))
                            System.out.println("LIVE_LEAP phase="+state.plungePhase);
                    }
                });
            }
            if(leap.size()!=5) throw new AssertionError("rendered leaps "+leap.size());
            server.runCommand("fill "+(x-6)+" "+(y-2)+" "+(z-15)+" "+(x+5)+" "+(y-1)+" "+(z+15)+" minecraft:stone");
            server.runCommand("fill "+(x-20)+" "+(y-1)+" "+(z-20)+" "+(x+20)+" "+(y-1)+" "+(z+20)+" minecraft:grass_block");

            server.runCommand("time set 12100");
            var pride=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.LionProbe(s.overworld(),x,y,z));
            var forms=new java.util.HashSet<String>();
            while(!server.computeOnServer(s->pride.observe())) {
                context.waitTicks(2);
                context.runOnClient(client->{
                    for(var e:client.level.entitiesForRendering()) if(e instanceof org.realisticworldgen.fabric.fauna.Lion animal) {
                        var renderer=client.getEntityRenderDispatcher().getRenderer(animal);
                        var state=(org.realisticworldgen.client.LionRenderState)renderer.createRenderState(animal,.5F);
                        forms.add(org.realisticworldgen.client.LionRenderer.skin(state.isBaby,state.male).getPath());
                    }
                });
            }
            if(forms.size()!=3)throw new AssertionError("lion skins "+forms);
            System.out.println("LIVE_LIONS "+forms);
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("gamemode survival @a");
            var guard=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.LionProbe.Guard(
                    s.overworld(),world.getConnection().getServerPlayer(),x,y,z));
            while(!server.computeOnServer(s->guard.observe()))context.waitTicks(1);
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a "+(x+.5)+" "+(y+5)+" "+(z-4.5)+" 0 39");
            server.runCommand("time set noon");

            // Keep both animals in reach after knockback, without disabling the leopard's AI.
            server.runCommand("fill "+(x-1)+" "+(y-1)+" "+z+" "+(x+2)+" "+(y+3)+" "+(z+2)+" minecraft:glass hollow");
            var probe=new Probe();
            var young=server.computeOnServer(s->{
                var level=s.overworld();
                var nest=BuiltInRegistries.BLOCK.getValue(Identifier.parse("realistic_worldgen:bird_nest"));
                var chicks=new LinkedHashMap<AgeableMob,BlockPos>();
                for(String key:List.of("robin","canary")){
                    var nestPos=new BlockPos(x+(chicks.isEmpty()?-4:4),y,z-3);
                    level.setBlockAndUpdate(nestPos,nest.defaultBlockState());
                    var chick=(AgeableMob)probe.spawn(level,key,nestPos.getX()+.5,y+.25,nestPos.getZ()+.5);
                    chick.setAge(-24000);
                    chicks.put(chick,nestPos);
                }
                return chicks;
            });
            context.waitTicks(50);
            server.computeOnServer(s->{
                var level=s.overworld();
                young.forEach((chick,nestPos)->{
                    var pin=Brood.pinAt(level,nestPos,(int)Math.floorMod(chick.getUUID().getLeastSignificantBits(),4L));
                    if(pin==null||!chick.isAlive()||!chick.isBaby()||chick.tickCount<20||
                            chick.isPushable()||chick.position().distanceTo(pin.point())>.25)
                        throw new AssertionError("Nestling failed to settle "+chick+" at "+nestPos+" after "+chick.tickCount+" ticks");
                    System.out.println("LIVE_NESTLING "+chick.getType()+" ticks="+chick.tickCount+" settled");
                    probe.watch.remove(chick.getUUID());
                    chick.discard();
                    level.removeBlock(nestPos,false);
                });
                return true;
            });
            server.computeOnServer(s->{probe.start(s.overworld(),x,y,z);return true;});
            // Retaliation follows a real hit. Observe colony displays as their own AI initiates them.
            // Give the last flock a full 300 ticks and allow a display already in progress to fade.
            for(int tick=0;tick<1680;tick++) {
                if(tick>=1500&&probe.seenCalls.size()<2)break;
                // A bird can leave sight mid-call. Observe another flock unless we
                // have seen the same bird both display and settle for each species.
                if(tick>0&&tick<1500&&tick%300==0) {
                    int flock=tick/300;
                    server.computeOnServer(s->{
                        probe.colonies(s.overworld(),x,y,z,flock);
                        return true;
                    });
                }
                if(tick==12) server.computeOnServer(s->{probe.hit(s.overworld());return true;});
                context.waitTicks(1);
                context.runOnClient(client->probe.observe(client));
                if(tick>85&&probe.seenCalls.size()==2&&probe.quiet.containsAll(probe.seenCalls))break;
            }
            server.computeOnServer(s->{probe.clear(s.overworld());return true;});
            context.waitTicks(8);
            server.runCommand("fill "+(x-1)+" "+y+" "+z+" "+(x+2)+" "+(y+3)+" "+(z+2)+" minecraft:air");
            server.runCommand("fill "+(x-17)+" "+y+" "+(z+1)+" "+(x+17)+" "+(y+2)+" "+(z+16)+" minecraft:water");
            server.runCommand("fill "+(x-17)+" "+(y-1)+" "+(z+1)+" "+(x+17)+" "+(y-1)+" "+(z+16)+" minecraft:sand");
            server.runCommand("tp @a "+(x+.5)+" "+(y+3)+" "+(z+.5)+" 0 20");
            context.waitTicks(8);
            server.computeOnServer(s->{probe.roster(s.overworld(),x,y,z);return true;});
            for(int tick=0;tick<55;tick++){
                context.waitTicks(1);
                context.runOnClient(client->probe.observe(client));
            }
            server.computeOnServer(s->{probe.clear(s.overworld());return true;});
            probe.check();

            // A dry bank one block above deep water. The falling column marks a rapid.
            server.runCommand("fill "+(x-18)+" "+(y-6)+" "+(z-18)+" "+(x+18)+" "+(y+4)+" "+(z+17)+" minecraft:stone");
            server.runCommand("fill "+(x-17)+" "+y+" "+(z-17)+" "+(x+17)+" "+(y+4)+" "+(z+16)+" minecraft:air");
            server.runCommand("fill "+(x-8)+" "+(y-4)+" "+(z+1)+" "+(x+8)+" "+(y-1)+" "+(z+10)+" minecraft:water");
            // The spillway empties into the pool without spreading a second surface across the bank.
            server.runCommand("fill "+(x-1)+" "+y+" "+(z+3)+" "+(x+1)+" "+(y+2)+" "+(z+5)+" minecraft:glass");
            server.runCommand("fill "+x+" "+y+" "+(z+4)+" "+x+" "+(y+2)+" "+(z+4)+" minecraft:air");
            server.runCommand("setblock "+x+" "+(y+2)+" "+(z+4)+" minecraft:water");
            server.computeOnServer(s->{
                var level=s.overworld();
                for(int i=-2;i<=2;i++){
                    var salmon=(Mob)probe.spawn(level,"minecraft:salmon",x+i+.5,y-.6,z+1.5);
                    salmon.setNoAi(true);
                    salmon.setNoGravity(true);
                }
                return true;
            });
            // Fish first become aquatic when the server ticks them.
            context.waitTicks(20);
            server.runCommand("summon realistic_worldgen:brown_bear "+(x+.5)+" "+y+" "+(z-5.5)+" {Belly:0.25f,Foraging:1b,PersistenceRequired:1b}");
            var fisher=server.computeOnServer(s->{
                var level=s.overworld();
                return level.getEntitiesOfClass(org.realisticworldgen.fabric.BrownBear.class,
                    new net.minecraft.world.phys.AABB(x-2,y-2,z-8,x+2,y+2,z-3)).getFirst();
            });
            var phases=new TreeSet<String>();
            int heldAt=-1;
            boolean ate=false;
            for(int trial=0;trial<300;trial++){
                context.waitTicks(2);
                var step=server.computeOnServer(s->new FishingStep(fisher.doing().name(),fisher.fishLanded(),
                    fisher.getMainHandItem().is(net.minecraft.world.item.Items.SALMON),fisher.getMainHandItem().isEmpty(),
                    fisher.isInWater(),fisher.tickCount,fisher.position().toString()));
                if(phases.add(step.phase()))System.out.println("LIVE_FISHING "+step);
                if(step.held()&&step.landed()>0&&step.phase().equals("SCAVENGE")&&heldAt<0){
                    if(step.wet())throw new AssertionError("Expected a catch from the bank");
                    heldAt=step.tick();
                }
                if(heldAt>0&&step.empty()){
                    if(step.tick()-heldAt<50)throw new AssertionError("Catch was released too soon");
                    System.out.println("LIVE_FISH_MEAL "+step);
                    ate=true;
                    break;
                }
            }
            if(!ate||!phases.containsAll(Set.of("FISH","SWIPE","SCAVENGE")))
                throw new AssertionError("Incomplete fishing sequence "+phases);

            // A light at the den wakes the lone bear and the mother differently.
            // Test the renderer on the receiving client, including a newly tracked cub.
            var denIds=server.computeOnServer(s->{
                var level=s.overworld();
                fisher.discard();
                var ids=new ArrayList<UUID>();
                for(int offset:new int[]{-10,9}){
                    var bear=(BrownBear)probe.spawn(level,"brown_bear",x+offset+.5,y,z-6.5);
                    bear.adoptDen(bear.blockPosition(),true);
                    ids.add(bear.getUUID());
                }
                System.out.println("LIVE_DEN season="+org.realisticworldgen.fabric.season.Seasons.localPhase(level,
                    new net.minecraft.core.BlockPos(x,y,z)));
                return ids;
            });
            server.runCommand("tp @a "+(x+.5)+" "+(y+4)+" "+(z-14.5)+" 0 24");
            context.waitTicks(8);
            // The UUID selects opposite side beds on the two runs. Slot 2
            // reproduces the approach that used to stall just outside the den.
            server.runCommand("summon realistic_worldgen:brown_bear "+(x+1.5)+" "+y+" "+(z-6.5)+
                " {UUID:[I;847,0,847,"+(biomes?1:2)+"],Mother:\"" +denIds.get(1)+"\",Age:-24000,PersistenceRequired:1b}");
            UUID cubId=server.computeOnServer(s->s.overworld().getEntitiesOfClass(BrownBear.class,
                new net.minecraft.world.phys.AABB(x-2,y-1,z-10,x+5,y+2,z-3),BrownBear::isBaby).getFirst().getUUID());
            denIds.add(cubId);
            var walk=new HashSet<UUID>();
            // The walk and its final steering phase precede the client sleep blend.
            // Use the AI's own time limit, then test the full pose before triggering a wake.
            boolean settled=false;
            for(int i=0;i<org.realisticworldgen.fabric.mob.DenGoal.WALK_LIMIT;i++){
                context.waitTicks(1);
                context.runOnClient(client->{
                    for(var e:client.level.entitiesForRendering())if(e.getUUID().equals(cubId)&&e instanceof BrownBear bear){
                        var renderer=client.getEntityRenderDispatcher().getRenderer(bear);
                        var state=(BrownBearRenderState)renderer.createRenderState(bear,.5F);
                        if(state.denWalk>.5F&&state.walkAnimationSpeed>.02F&&walk.add(cubId))
                            System.out.println("LIVE_DEN approach="+state.denWalk+" stride="+state.walkAnimationSpeed);
                    }
                });
                if(walk.contains(cubId)&&i%5==0&&server.computeOnServer(s->
                        s.overworld().getEntity(cubId) instanceof BrownBear cub&&cub.asleep())) {
                    settled=true;
                    System.out.println("LIVE_DEN settled after "+i+" client ticks");
                    break;
                }
                if(i%100==99) server.computeOnServer(s->{
                    var cub=(BrownBear)s.overworld().getEntity(cubId);
                    var mom=(BrownBear)s.overworld().getEntity(denIds.get(1));
                    System.out.println("LIVE_DEN approaching "+cub.position()+" doing="+cub.doing()+" mother="+mom.position()
                            +" bed="+mom.den()+" cub slot="+Math.floorMod(cubId.hashCode(),3));
                    return true;
                });
            }
            if(!settled)throw new AssertionError("Cub never settled at its mother's den");
            if(!walk.contains(cubId))throw new AssertionError("Cub did not walk into the den");
            context.waitTicks(55);
            var sleeping=new HashSet<UUID>();
            var woke=new HashSet<UUID>();
            for(int tick=0;tick<165;tick++){
                if(tick==8){
                    if(!sleeping.containsAll(denIds))throw new AssertionError("Missing den sleepers "+sleeping);
                    for(int offset:new int[]{-10,9})
                        server.runCommand("setblock "+(x+offset)+" "+(y-1)+" "+(z-7)+" minecraft:sea_lantern");
                }
                context.waitTicks(1);
                context.runOnClient(client->{
                    for(var e:client.level.entitiesForRendering()){
                        if(!(e instanceof BrownBear bear)||!denIds.contains(e.getUUID()))continue;
                        int role=denIds.indexOf(e.getUUID());
                        var renderer=client.getEntityRenderDispatcher().getRenderer(bear);
                        var state=(BrownBearRenderState)renderer.createRenderState(bear,.5F);
                        if(state.sleep>.98F&&state.isBaby==(role==2))sleeping.add(e.getUUID());
                        if(role!=0&&state.groggy>0||role!=1&&state.denCharge>0)
                            throw new AssertionError("Incorrect wake for role "+role);
                        boolean awake=switch(role){
                            case 0 -> state.groggy>.55F&&state.sleep<.05F;
                            case 1 -> state.denCharge>.33F&&state.sleep<.05F;
                            default -> !bear.asleep()&&state.sleep<.05F;
                        };
                        if(awake&&woke.add(e.getUUID()))
                            System.out.println("LIVE_DEN role="+role+" sleep="+state.sleep+" stretch="+state.groggy+" charge="+state.denCharge);
                    }
                });
            }
            if(woke.size()!=3)throw new AssertionError("Missing wake animations "+woke);
            boolean clear=server.computeOnServer(s->denIds.stream().allMatch(id->
                s.overworld().getEntity(id) instanceof BrownBear bear&&!bear.asleep()&&bear.wakeTicks()==0));
            if(!clear)throw new AssertionError("Wake clock did not clear");
            server.runCommand("gamemode spectator @a");
            server.runCommand("time set noon");
            server.runCommand("tp @a -5168 140 2352");
            context.waitTicks(90);
            var seep=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.SeepProbe(s.overworld(),-5168,2352));
            var digging=new java.util.HashSet<java.util.UUID>();
            while(!server.computeOnServer(s->seep.observe())) {
                context.waitTicks(2);
                context.runOnClient(client->{
                    for(var e:client.level.entitiesForRendering()) if(e instanceof org.realisticworldgen.fabric.fauna.Elephant elephant) {
                        var renderer=client.getEntityRenderDispatcher().getRenderer(elephant);
                        var state=(org.realisticworldgen.client.ElephantRenderState)renderer.createRenderState(elephant,.5F);
                        if(state.pose==org.realisticworldgen.client.ElephantRenderState.Pose.DIG&&state.digPhase>.35F&&state.digPhase<.7F)
                            digging.add(elephant.getUUID());
                    }
                });
            }
            if(digging.size()!=1)throw new AssertionError("expected one digging render "+digging);
            System.out.println("LIVE_SEEP rendered="+digging.size());

            // The closest mound is outside the ordinary 96-block search.
            // Follow from above so this trial also works at five simulation chunks.
            server.runCommand("time set day");
            server.runCommand("tp @a 1300 145 -504");
            context.waitTicks(125);
            var food=server.computeOnServer(s->new org.realisticworldgen.fabric.fauna.ForageProbe(s.overworld(),1328,-560));
            for(int checks=0;!server.computeOnServer(s->food.observe());checks++) {
                if(checks%35==0) server.runCommand(server.computeOnServer(s->food.observerCommand()));
                context.waitTicks(4);
                if(checks>825)throw new AssertionError("Foraging timed out");
            }
        }
        try(var reopened=save.open()){
            context.waitTicks(30);
            long restored=reopened.getServer().computeOnServer(server->((PlanetChunkGenerator)server.overworld().getChunkSource().getGenerator()).model().fingerprint());
            if(restored!=fingerprint) throw new AssertionError("fingerprint changed");
        }
        System.out.println("RELEASE_CLIENT_OK biomes="+biomes+" mobs="+mobs);
    }
    record FishingStep(String phase,int landed,boolean held,boolean empty,boolean wet,int tick,String position) {}

    static final class Probe {
        // Only count the fixtures, even if another animal spawns nearby.
        private final Map<UUID,String> watch=new LinkedHashMap<>();
        private final Set<String> seenCalls=new HashSet<>(), quiet=new HashSet<>();
        private final Set<UUID> calling=new HashSet<>();
        private final Map<String,Set<Integer>> phases=new HashMap<>();
        private final Map<String,Integer> observed=new TreeMap<>();
        private final Set<String> roster=new TreeSet<>();
        private final List<String> poses=new ArrayList<>();
        private SnowLeopard cat;
        private LivingEntity attacker;
        private boolean census,swiped;
        private float health;
        private org.realisticworldgen.fabric.fauna.Anglerfish anglerfish;

        private Entity spawn(ServerLevel level,String key,double x,double y,double z) {
            var id=Identifier.parse(key.contains(":")?key:"realistic_worldgen:"+key);
            var type=BuiltInRegistries.ENTITY_TYPE.getValue(id);
            Entity e=Objects.requireNonNull(type.create(level,EntitySpawnReason.COMMAND));
            e.setPos(x,y,z);
            if(e instanceof Mob mob)mob.setPersistenceRequired();
            if(!level.addFreshEntity(e))throw new AssertionError(key+" did not spawn");
            watch.put(e.getUUID(),key);
            return e;
        }
        void start(ServerLevel level,int x,int y,int z){
            cat=(SnowLeopard)spawn(level,"snow_leopard",x+.5,y,z+1.5);
            attacker=(LivingEntity)spawn(level,"minecraft:cow",x+1.5,y,z+1.5);
            ((Mob)attacker).setNoAi(true);
            health=attacker.getHealth();
            colonies(level,x,y,z,0);
        }
        void colonies(ServerLevel level,int x,int y,int z,int flock){
            int offset=switch(flock) {case 1 -> -9; case 2 -> 11; case 3 -> -16; default -> 3;};
            for(int j=0;j<2;j++)for(int i=0;i<12;i++){
                String species=j==0?"adelie_penguin":"emperor_penguin";
                if(flock>0&&quiet.contains(species)&&seenCalls.contains(species))continue;
                var bird=spawn(level,species,x+(j==0?-10:6)+(i%4)*1.5,y,z+offset+(i/4)*1.6);
                bird.getRandom().setSeed(400L+flock*8297L+i*347+j*924);
            }
        }
        void hit(ServerLevel level){
            if(attacker.getHealth()!=health)throw new AssertionError("unprovoked strike");
            cat.getNavigation().stop();
            if(!cat.hurtServer(level,level.damageSources().mobAttack(attacker),1)) throw new AssertionError("hit rejected");
        }
        void roster(ServerLevel level,int x,int y,int z){
            census=true;
            if(BuiltInRegistries.ENTITY_TYPE.get(FaunaTags.key("eats/yeti_crab")).isEmpty())
                throw new AssertionError("Missing yeti crab diet tag");
            Set<String> skip=Set.of("silver_arrow","bottled_bioluminescence","volcanic_bomb","lizard_tail","burrow_mouth");
            Set<String> aquatic=Set.of(("midnight_parrotfish anglerfish archerfish beluga blind_cave_fish bluegill brine_shrimp_swarm brook_trout catfish cave_olm comb_jelly crab crayfish cuttlefish eel flounder flying_fish freshwater_mussel giant_isopod hagfish hermit_crab herring krill_swarm manatee manta_ray minnow mole_crab mudskipper narwhal octopus orca pike pond_snail pupfish reef_shark sculpin sea_otter sea_slug seahorse shrimp_swarm squat_lobster starfish sturgeon upside_down_jellyfish whale whale_shark spotted_garden_eel yellow_perch yeti_crab_cluster").split(" "));
            int dry=0,wet=0;
            for(var type:BuiltInRegistries.ENTITY_TYPE) {
                var id=BuiltInRegistries.ENTITY_TYPE.getKey(type);
                String key=id.getPath();
                if(!id.getNamespace().equals("realistic_worldgen")||skip.contains(key))continue;
                if(key.equals("fennec")&&(Math.abs(type.getWidth()-.45)>.00001||Math.abs(type.getHeight()-.5)>.00001))
                    throw new AssertionError("Fennec collision size changed");
                roster.add(key);
                boolean water=aquatic.contains(key);
                int n=water?wet++:dry++;
                var e=spawn(level,key,x-11.5+2*(n%12),y,z+.5+(water?3+2*(n/12):-2-2*(n/12)));
                if(e instanceof org.realisticworldgen.fabric.fauna.Anglerfish fish)anglerfish=fish;
            }
            System.out.println("LIVE_SPAWN "+roster.size());
        }
        void clear(ServerLevel level){
            if(census) {
                int scans=anglerfish.lure().scans;
                System.out.println("LIVE_LURE scans="+scans);
                if(scans==0)throw new AssertionError("The registered AI did not scan with the entity's lure");
            }
            if(!census)swiped=attacker.getHealth()<health;
            if(!census)System.out.println("LIVE_DEFENCE "+poses+" health "+health+" -> "+attacker.getHealth());
            for(UUID id:watch.keySet()){
                var e=level.getEntity(id);
                if(e!=null)e.discard();
            }
            watch.clear();
        }
        @SuppressWarnings({"rawtypes","unchecked"})
        void observe(net.minecraft.client.Minecraft client) {
            for(Entity e:client.level.entitiesForRendering()) {
                String id=watch.get(e.getUUID());
                if(id==null)continue;
                net.minecraft.client.renderer.entity.EntityRenderer renderer=client.getEntityRenderDispatcher().getRenderer(e);
                var state=renderer.createRenderState(e,.5f);
                if(!Float.isFinite(state.ageInTicks))throw new AssertionError(id+" invalid age");
                if(census){
                    observed.merge(id,1,Integer::sum);
                    continue;
                }
                if(state instanceof org.realisticworldgen.client.SnowLeopardRenderState s){
                    var pose=s.pose.toString();
                    if(poses.isEmpty()||!poses.getLast().equals(pose))poses.add(pose);
                }
                if(state instanceof org.realisticworldgen.client.PenguinRenderState s){
                    if(s.call>.35f&&s.callPhase>0&&s.callPhase<1){
                        phases.computeIfAbsent(id,k->new TreeSet<>()).add(Math.round(100*s.callPhase));
                        calling.add(e.getUUID());
                        if(phases.get(id).size()>=5)seenCalls.add(id);
                    } else if(calling.contains(e.getUUID())&&s.call==0)quiet.add(id);
                }
            }
        }
        void check(){
            System.out.println("LIVE_SAMPLES "+observed);
            var missing=new TreeSet<>(roster);missing.removeAll(observed.keySet());
            System.out.println("LIVE_RESULT roster="+roster.size()+" seen="+observed.size()+" missing="+missing+" calls="+seenCalls+" settled="+quiet+" poses="+poses);
            if(observed.getOrDefault("anglerfish",0)<20||observed.getOrDefault("sturgeon",0)<20)
                throw new AssertionError("Fish did not stay tracked through a scan interval");
            if(roster.size()!=215||!roster.contains("cave_cricket")||!roster.containsAll(org.realisticworldgen.fabric.fauna.OuterFaunaContent.ids())||!roster.containsAll(Set.of("bat_colony","oilbird","bighorn_sheep","macaw","maleo","puddling_butterflies","rock_dove","midnight_parrotfish","harvester_ant","yak","red_kangaroo","tiger","okapi","capybara","tapir","anaconda","komodo_dragon","bearded_vulture","american_pika","mountain_goat","atlantic_puffin","star_nosed_mole","texas_horned_lizard","thorny_devil","greater_roadrunner","lesser_egyptian_jerboa","oarfish","ocean_sunfish","marine_hatchetfish","peacock_mantis_shrimp","decorator_crab","bobbit_worm","sailfish","wandering_albatross","red_crowned_crane","fishing_cat","glass_frog","african_jacana","american_white_pelican","alligator_snapping_turtle","australian_lungfish","shoebill","common_basilisk","gharial","jaguar","leafcutter_ant","southern_cassowary","kakapo","rhinoceros_hornbill","three_toed_sloth","malayan_colugo","spectacled_flying_fox","satin_bowerbird","superb_lyrebird","african_wild_dog","maned_wolf","grass_mouse","aardvark","crested_porcupine","secretarybird","spotted_hyena","gerenuk","gemsbok","plains_zebra","springbok","chimpanzee","spider_monkey","gorilla","ring_tailed_lemur","opossum","wolverine","stoat","frostling","red_panda","dragonfly","spotted_garden_eel","whale_shark","platypus","quicksilver_lurker","black_bear","barn_owl","snowy_owl"))||
               !missing.isEmpty()||seenCalls.size()!=2||quiet.size()!=2||
               !poses.contains("HISS")||poses.indexOf("SWIPE")<=poses.indexOf("HISS")||!swiped)throw new AssertionError("See LIVE_RESULT");
        }
    }

}
