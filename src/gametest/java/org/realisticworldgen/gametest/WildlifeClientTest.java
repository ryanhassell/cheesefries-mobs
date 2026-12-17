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
import org.realisticworldgen.fabric.bird.Brood;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.fauna.FaunaTags;
import net.minecraft.server.level.ServerLevel;
import org.realisticworldgen.fabric.fauna.SnowLeopard;

public final class WildlifeClientTest implements FabricClientGameTest {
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
            for(int tick=0;tick<1200;tick++) {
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
            // Start a cub outside. It must select its mother's bed, walk in and settle there.
            server.runCommand("summon realistic_worldgen:brown_bear "+(x+1.5)+" "+y+" "+(z-6.5)+
                " {Mother:\"" +denIds.get(1)+"\",Age:-24000,PersistenceRequired:1b}");
            UUID cubId=server.computeOnServer(s->s.overworld().getEntitiesOfClass(BrownBear.class,
                new net.minecraft.world.phys.AABB(x-2,y-1,z-10,x+5,y+2,z-3),BrownBear::isBaby).getFirst().getUUID());
            denIds.add(cubId);
            var walk=new HashSet<UUID>();
            for(int i=0;i<200;i++){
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
                        s.overworld().getEntity(cubId) instanceof BrownBear cub&&cub.asleep()))break;
            }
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
            for(int j=0;j<2;j++)for(int i=0;i<12;i++){
                var bird=spawn(level,j==0?"adelie_penguin":"emperor_penguin",x+(j==0?-10:6)+(i%4)*1.5,y,z+3+(i/4)*1.6);
                bird.getRandom().setSeed(400L+i*347+j*924);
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
            Set<String> aquatic=Set.of(("anglerfish archerfish beluga blind_cave_fish bluegill brine_shrimp_swarm brook_trout catfish cave_olm comb_jelly crab crayfish cuttlefish eel flounder flying_fish freshwater_mussel giant_isopod hagfish hermit_crab herring krill_swarm manatee manta_ray minnow mole_crab mudskipper narwhal octopus orca pike pond_snail pupfish reef_shark sculpin sea_otter sea_slug seahorse shrimp_swarm squat_lobster starfish sturgeon upside_down_jellyfish whale yellow_perch yeti_crab_cluster").split(" "));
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
            if(roster.size()!=121||!missing.isEmpty()||seenCalls.size()!=2||quiet.size()!=2||
               !poses.contains("HISS")||poses.indexOf("SWIPE")<=poses.indexOf("HISS")||!swiped)throw new AssertionError("See LIVE_RESULT");
        }
    }

}
