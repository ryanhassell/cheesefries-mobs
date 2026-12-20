package org.realisticworldgen.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.animal.fish.Cod;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.HerringContent;
import org.realisticworldgen.fabric.mob.BaitFeedGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Shoals;
import org.realisticworldgen.planet.WhaleRoads;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** R349. THE BAITBALL, as an event in a world rather than as a number in a spawn table: the ocean's {@link SalmonRun}.
 *
 *  This class is the event's halves -- WHEN it is on and WHERE, what puts the fish in the sea, what DRAWS everything that
 *  eats fish to it, and what tells a far-off player's client there is churn to draw. The shoal itself, and how sixty fish
 *  move as one thing and ball up when hunted, is {@link Shoal}; which water holds shoals and which days and hours a site
 *  holds a ball is the pure {@link Shoals}, which the census reads offline; and the animals that come are the dolphin
 *  and the Adelie penguin ({@link BaitFeedGoal}, put on them as they arrive), the orca pod ({@code BaitBallGoal}) and the
 *  great whale ({@code LungeGoal}), each of which finds the ball on its own from the short list of live shoals.
 *
 *  <h2>The life of one event</h2>
 *  <ol>
 *  <li>A player is within reach of a SITE (and within the simulation distance, because nothing there would move
 *      otherwise) at an hour of a day that site holds a ball. The shoal is put in the water at the site, a few metres down,
 *      {@link #FEWEST} to {@link #MOST} vanilla cod by the site's strength.</li>
 *  <li>It cruises as a shoal. After {@link #ARRIVE_AFTER} ticks, the things that live in that water ARRIVE from over the
 *      horizon -- dolphins where the sea is temperate or warm, an orca pod where it is the pod's (and Adelie
 *      penguins when a penguin coast lies within {@link #DRAW} and the sea is cold), a whale on the road. None of that is a spawn of the fish-eaters at the ball: they come from {@link #ARRIVE_FROM} blocks off, on the
 *      far side of the ball from the player, and they have to get there.</li>
 *  <li>The first thing to work the shoal balls it. The churn and the fish-eaters working it are seen from across the
 *      water: the ball is told to every client within
 *      {@link #TELL_REACH} blocks so the churn can be drawn at the water's own surface however far off it is.</li>
 *  <li>It ENDS. It is eaten down to {@link Shoal#END} and the last fish scatter; or its hours run out and the whole of
 *      it scatters; or nobody is near enough to watch, and it is taken out of the world with a note of how many fish were
 *      left, so a player who comes back while its hours still run finds the same ball, no bigger than it was. An event
 *      that has ended is SPENT for the day: a site throws at most one ball a day, which is {@link Shoals}' bound.</li>
 *  </ol>
 *
 *  <h2>What it costs</h2>
 *  By night, and on any level that is not a planet, one clock read a second. By day, a handful of cached site lookups a
 *  second per player. Per live ball, the shoal's own tick, and a packet twice
 *  a second to players in sight. */
public final class Baitballs {
    private Baitballs() {}

    /** The tag on every animal a baitball brought in from over the horizon. It is what lets a whale or an orca, which
     *  this mod never otherwise tidies away, go back where it came from once the ball is over. */
    public static final String DRAWN="realistic_worldgen:drawn";
    /** How far from a player a site's ball is started, at most; never beyond the simulation distance. */
    public static final double REACH=176;
    /** The fewest and the most fish a ball starts with, by the site's strength. */
    public static final int FEWEST=38,MOST=72;
    /** How long a new shoal cruises before what lives in its water arrives, and how far off it arrives from. */
    public static final int ARRIVE_AFTER=100;
    public static final double ARRIVE_FROM=72;
    /** How far a penguin coast may lie from a ball and still send penguins, and how far off a client is told of one. */
    public static final double DRAW=112,TELL_REACH=256;
    /** How many of each animal an arrival brings, and how many already there make an arrival unnecessary. */
    public static final int DOLPHINS_LEAST=3,DOLPHINS_MOST=5,PENGUINS_LEAST=3,PENGUINS_MOST=6,POD_LEAST=3,POD_MOST=5;
    /** The warm edge of the cold sea: below it the water is the pod's and the penguins'; at and above it, the dolphins'.
     *  (Where the old seabird bands began.) */
    public static final double WARM_FLOOR=MobSpawns.SEA_COLD-.30;

    /** One event, live in the world. {@code event} is null for a ball started by command. */
    static final class Live {
        final Shoals.Event event;final Shoal shoal;final long key;
        final List<Mob> drawn=new ArrayList<>();
        int age;boolean arrived;
        Live(Shoals.Event event,Shoal shoal,long key) {this.event=event;this.shoal=shoal;this.key=key;}
    }
    private static final Map<ServerLevel,Map<Long,Live>> LIVE=new WeakHashMap<>();
    /** Events that have been, by key: how many fish were left. Zero means over for the day. */
    private static final Map<ServerLevel,Map<Long,Integer>> SPENT=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<Long,Optional<Shoals.Site>>> SITES=new WeakHashMap<>();

    public static void register() {
        BaitballPackets.register();
        ServerTickEvents.START_LEVEL_TICK.register(level->{
            Shoal.tickAll(level);
            long tick=level.getGameTime();
            if(SpawnRates.custom()&&tick%20==0&&level.getGameRules().get(GameRules.SPAWN_MOBS)) schedule(level);
            if(tick%20==7) tend(level);
            if(tick%10==3) tell(level);
            if(!Shoal.live(level).isEmpty()) for(var player:level.players()) fishing(player);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->dispatcher.register(
                Commands.literal("planet").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(command())));
    }

    /** R302, R349. THE BEST FISHING IN THE GAME IS UNDER THE CHURN. A hook cast into a shoal -- within its fish, near
     *  enough to be taken -- has its wait for a bite run {@link #BITE} times as fast, through the same two clocks salmon
     *  roe works on ({@code FishingBaitMixin}, accessors and nothing else). What comes up is vanilla's own catch. A player
     *  who reads the churn and sails to it is paid for it in fish, which is what a baitball has always been to
     *  anyone with a line. One list read a tick for each player with a line out, and only while a shoal is live. */
    public static final int BITE=4;
    static void fishing(net.minecraft.server.level.ServerPlayer player) {
        var hook=player.fishing;
        if(hook==null||!hook.isInWater()) return;
        var shoal=Shoal.nearest(hook.level(),hook.getX(),hook.getY(),hook.getZ(),4+Math.sqrt(MOST),Shoal.END);
        if(shoal==null) return;
        double reach=shoal.balled()>.5?shoal.radius()+2.5:Math.sqrt(shoal.size())*.6+2.5;
        double dx=hook.getX()-shoal.x(),dz=hook.getZ()-shoal.z();
        if(dx*dx+dz*dz>reach*reach||Math.abs(hook.getY()-shoal.y())>reach+4) return;
        var clocks=(org.realisticworldgen.mixin.FishingBaitMixin)(Object)hook;
        for(int i=1;i<BITE;i++) {
            int lured=clocks.realisticWorldgen$lured();
            if(lured>1) {clocks.realisticWorldgen$lured(lured-1);continue;}
            int hooked=clocks.realisticWorldgen$hooked();
            if(hooked>1) clocks.realisticWorldgen$hooked(hooked-1);
        }
    }

    // ---------------------------------------------------------------- when and where

    /** Starts the ball any site within reach of a player holds at this moment. Nothing by night. */
    static void schedule(ServerLevel level) {
        if(level.players().isEmpty()) return;
        long dayTime=level.getDefaultClockTime();
        int hour=(int)Math.floorMod(dayTime,(long)Shoals.DAY);
        if(hour<Shoals.FIRST||hour>=Shoals.DUSK) return;
        var planet=MobSpawns.planet(level);
        if(planet==null) return;
        if(!level.tickRateManager().runsNormally()) return;
        double reach=Math.min(REACH,level.getServer().getPlayerList().getSimulationDistance()*16-12);
        if(reach<24) return;
        long day=Math.floorDiv(dayTime,(long)Shoals.DAY);
        var live=LIVE.computeIfAbsent(level,k->new HashMap<>());
        var spent=SPENT.computeIfAbsent(level,k->new HashMap<>());
        for(var player:level.players()) {
            if(player.isSpectator()) continue;
            int x0=Math.floorDiv((int)Math.floor(player.getX()-reach),Shoals.SITE),x1=Math.floorDiv((int)Math.ceil(player.getX()+reach),Shoals.SITE);
            int z0=Math.floorDiv((int)Math.floor(player.getZ()-reach),Shoals.SITE),z1=Math.floorDiv((int)Math.ceil(player.getZ()+reach),Shoals.SITE);
            for(int cz=z0;cz<=z1;cz++) for(int cx=x0;cx<=x1;cx++) {
                var site=site(level,planet,cx,cz);
                if(site==null) continue;
                double dx=site.x()+.5-player.getX(),dz=site.z()+.5-player.getZ();
                if(dx*dx+dz*dz>reach*reach) continue;
                var at=new BlockPos(site.x(),planet.config.seaLevel(),site.z());
                var event=Shoals.event(planet.seed,site,day,BirdSeason.phase(level,at));
                if(event==null||!event.live(dayTime)) continue;
                long key=event.key();
                if(live.containsKey(key)) continue;
                Integer left=spent.get(key);
                if(left!=null&&left<=Shoal.END) continue;
                if(!level.isPositionEntityTicking(at)) continue;
                begin(level,planet,event,left);
            }
        }
    }
    private static Shoals.Site site(ServerLevel level,PlanetModel planet,int cx,int cz) {
        var cache=SITES.computeIfAbsent(level,k->new HashMap<>());
        if(cache.size()>8192) cache.clear();
        return cache.computeIfAbsent(((long)cx<<32)^(cz&0xFFFFFFFFL),k->Optional.ofNullable(Shoals.site(planet,cx,cz))).orElse(null);
    }

    /** SMALL FAUNA 2.10. The thermal at and below which a bait ball is herring (temperate seas and colder, the edge of
     *  {@code MobSpawns.coldSeaColumn}); warmer seas keep cod until a warm-water bait fish exists. */
    public static final double HERRING_THERMAL=MobSpawns.HERRING_WARMEST;
    /** Whether a ball at this thermal is herring. Pure. */
    public static boolean herringWater(double thermal) {return thermal<=HERRING_THERMAL;}
    /** The fish a ball is made of at this thermal. Pure. */
    public static EntityType<? extends Mob> species(double thermal) {
        return herringWater(thermal)?HerringContent.HERRING:EntityTypes.COD;
    }
    /** The fish a ball started by hand at this column is made of (cod where the level is no planet). */
    static EntityType<? extends Mob> speciesAt(ServerLevel level,double x,double z) {
        var planet=MobSpawns.planet(level);
        return planet==null?EntityTypes.COD:species(MobSpawns.thermal(planet,Mth.floor(x),Mth.floor(z)));
    }

    /** Puts the fish in the sea at a site: a few metres under the water's own surface, read from the fluid. */
    static Live begin(ServerLevel level,PlanetModel planet,Shoals.Event event,Integer left) {
        var site=event.site();
        var spent=SPENT.computeIfAbsent(level,k->new HashMap<>());
        double[] water=water(level,site.x(),site.z());
        if(water==null) {spent.put(event.key(),0);return null;}
        int count=left!=null?left:(int)Math.round(FEWEST+(MOST-FEWEST)*site.strength());
        var shoal=Shoal.start(level,site.x()+.5,water[2],site.z()+.5,count,event.key(),species(MobSpawns.thermal(planet,site.x(),site.z())));
        if(shoal==null) {spent.put(event.key(),0);return null;}
        var live=new Live(event,shoal,event.key());
        LIVE.computeIfAbsent(level,k->new HashMap<>()).put(live.key,live);
        if(RealisticWorldgen.VERBOSE) RealisticWorldgen.LOGGER.info("Baitball at [{}, {}, {}]: {} fish, strength {}",
                site.x(),Mth.floor(water[2]),site.z(),shoal.size(),String.format(Locale.ROOT,"%.2f",site.strength()));
        return live;
    }
    /** The water at a column: its surface (from the fluid's own height), its floor, and the depth a cruising shoal is put
     *  at -- or null where the column is not open water. */
    static double[] water(ServerLevel level,int x,int z) {
        // A LEVEL's heightmap answers the free block ABOVE the top; the top itself is one under it (R399).
        int top=Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        var cursor=new BlockPos.MutableBlockPos(x,top,z);
        var fluid=level.getFluidState(cursor);
        if(!fluid.is(FluidTags.WATER)) return null;
        double surface=top+fluid.getHeight(level,cursor);
        int y=top;
        while(y>level.getMinY()&&level.getFluidState(cursor.set(x,y-1,z)).is(FluidTags.WATER)) y--;
        double floor=y,depth=surface-floor;
        if(depth<6) return null;
        return new double[]{surface,floor,Math.max(floor+2,surface-Math.clamp(depth*.4,2.5,9))};
    }

    // ---------------------------------------------------------------- the life of an event

    /** Once a second: ends what is over, puts away what nobody is watching, and brings and draws the animals. */
    static void tend(ServerLevel level) {
        var live=LIVE.get(level);
        if(live==null||live.isEmpty()) return;
        var spent=SPENT.computeIfAbsent(level,k->new HashMap<>());
        long dayTime=level.getDefaultClockTime();
        var planet=MobSpawns.planet(level);
        double reach=Math.min(REACH,level.getServer().getPlayerList().getSimulationDistance()*16-12)+48;
        for(var it=live.values().iterator();it.hasNext();) {
            var ball=it.next();
            var shoal=ball.shoal;
            if(shoal.over()) {
                spent.put(ball.key,0);
                finish(ball,"eaten");
                it.remove();continue;
            }
            if(ball.event!=null&&!ball.event.live(dayTime)) {
                shoal.scatter();spent.put(ball.key,0);
                finish(ball,"its hours ran out");
                it.remove();continue;
            }
            if(ball.event!=null&&!watched(level,shoal,reach)) {
                spent.put(ball.key,shoal.size());
                shoal.vanish();
                finish(ball,"nobody near");
                it.remove();continue;
            }
            ball.age+=20;
            if(!ball.arrived&&ball.age>=ARRIVE_AFTER&&planet!=null
                    &&(ball.event==null||SpawnRates.custom()&&level.getGameRules().get(GameRules.SPAWN_MOBS))) {
                ball.arrived=true;
                arrive(level,planet,ball);
            }
        }
    }
    private static boolean watched(ServerLevel level,Shoal shoal,double reach) {
        if(!level.isPositionEntityTicking(BlockPos.containing(shoal.x(),shoal.y(),shoal.z()))) return false;
        for(var player:level.players()) {
            if(player.isSpectator()) continue;
            double dx=player.getX()-shoal.x(),dz=player.getZ()-shoal.z();
            if(dx*dx+dz*dz<reach*reach) return true;
        }
        return false;
    }
    private static void finish(Live ball,String why) {
        // The dolphins and penguins brought in for the ball go back to the sea they came from once nobody is near to see them.
        for(var animal:ball.drawn)
            if((animal instanceof Dolphin||animal instanceof Penguin)&&animal.isAlive()
                    &&animal.level().getNearestPlayer(animal,48)==null) animal.discard();
        if(RealisticWorldgen.VERBOSE) RealisticWorldgen.LOGGER.info("Baitball {} over ({}): {} eaten, taken by {}, worked by {}",
                Long.toHexString(ball.key),why,ball.shoal.eaten(),ball.shoal.takenBy(),ball.shoal.seen());
    }

    /** WHAT LIVES IN THIS WATER ARRIVES, named per water band so every ball gets a predator: dolphins in temperate and
     *  warm seas, the orca pod (and Adelie penguins where a penguin coast is near) in cold seas, a whale on a road. */
    public record Arrivals(boolean dolphins,boolean pod,boolean penguins,boolean whale) {
        public boolean any() {return dolphins||pod||penguins||whale;}
    }
    /** THE ARRIVAL CHOICE, pure. {@code t} is the sea's thermal value; {@code everything} brings every animal the water
     *  holds (the smoke run). At least one predator always comes: the dolphins are certain in water at or above
     *  {@link #WARM_FLOOR}; below it the pod is brought even off orca water when nothing else would come. */
    public static Arrivals arrivals(double t,boolean podWater,boolean road,boolean penguinCoast,boolean everything,RandomSource random) {
        boolean warm=t>=WARM_FLOOR;
        boolean dolphins=warm;
        boolean pod=podWater&&(everything||random.nextFloat()<.6F);
        boolean penguins=!warm&&penguinCoast&&(everything||random.nextFloat()<.7F);
        boolean whale=road&&(everything||random.nextFloat()<.4F);
        if(!dolphins&&!pod&&!penguins&&!whale) pod=true;
        return new Arrivals(dolphins,pod,penguins,whale);
    }
    /** Whether a penguin coast (the Adelie's own rule) lies within {@link #DRAW} of the ball: 12 bearings at three reaches. */
    static boolean penguinCoastNear(PlanetModel planet,int x,int z) {
        for(double reach:new double[]{32,64,DRAW})
            for(int k=0;k<12;k++) {
                double angle=k*Math.PI/6;
                if(PenguinContent.adelieCoastColumn(planet,x+(int)Math.round(Math.cos(angle)*reach),z+(int)Math.round(Math.sin(angle)*reach)))
                    return true;
            }
        return false;
    }
    static void arrive(ServerLevel level,PlanetModel planet,Live ball) {arrive(level,planet,ball,false);}
    /** The same, with {@code everything} bringing every animal this water holds rather than a throw for each: for the
     *  smoke run, which has one ball to see them all at. */
    static void arrive(ServerLevel level,PlanetModel planet,Live ball,boolean everything) {
        var shoal=ball.shoal;
        int x=Mth.floor(shoal.x()),z=Mth.floor(shoal.z());
        double t=planet.column(x,z).temperature();
        var random=level.getRandom();
        boolean podWater=WhaleRoads.orcaWater(planet,x,z),road=WhaleRoads.road(planet,x,z);
        var a=arrivals(t,podWater,road,t<WARM_FLOOR&&penguinCoastNear(planet,x,z),everything,random);
        boolean pod=a.pod(),whale=a.whale();
        var near=new AABB(shoal.x()-DRAW,shoal.y()-40,shoal.z()-DRAW,shoal.x()+DRAW,shoal.y()+64,shoal.z()+DRAW);
        // From beyond the ball, as the nearest player sees it: they come in toward the player, over the ball.
        double away=random.nextDouble()*Math.PI*2;
        var player=level.getNearestPlayer(shoal.x(),shoal.y(),shoal.z(),-1,false);
        if(player!=null) away=Math.atan2(shoal.z()-player.getZ(),shoal.x()-player.getX());
        double surface=Double.isFinite(shoal.surface())?shoal.surface():shoal.y()+4;
        if(a.dolphins()&&level.getEntitiesOfClass(Dolphin.class,near).size()<DOLPHINS_LEAST) {
            int n=DOLPHINS_LEAST+random.nextInt(DOLPHINS_MOST-DOLPHINS_LEAST+1);
            for(int i=0;i<n;i++) {
                var from=from(level,shoal,away+(random.nextDouble()-.5)*.9,surface-3,true);
                if(from==null) continue;
                var dolphin=EntityTypes.DOLPHIN.create(level,EntitySpawnReason.EVENT);
                if(dolphin==null) continue;
                bring(level,ball,dolphin,from);
                dolphin.getGoalSelector().addGoal(3,new BaitFeedGoal(dolphin,FoodWeb.DOLPHIN,1.3,false));
            }
        }
        if(a.penguins()&&level.getEntitiesOfClass(Penguin.class,near).size()<PENGUINS_LEAST) {
            int n=PENGUINS_LEAST+random.nextInt(PENGUINS_MOST-PENGUINS_LEAST+1);
            for(int i=0;i<n;i++) {
                var from=from(level,shoal,away+(random.nextDouble()-.5)*.9,surface-2,true);
                if(from==null) continue;
                var penguin=PenguinContent.ADELIE_PENGUIN.create(level,EntitySpawnReason.EVENT);
                if(penguin==null) continue;
                bring(level,ball,penguin,from);
                penguin.getGoalSelector().addGoal(2,new BaitFeedGoal(penguin,FoodWeb.ADELIE,1.2,true));
            }
        }
        if(pod&&level.getEntitiesOfClass(Orca.class,near).size()<POD_LEAST) {
            int n=POD_LEAST+random.nextInt(POD_MOST-POD_LEAST+1);
            var first=from(level,shoal,away,surface-4,true);
            for(int i=0;first!=null&&i<n;i++) {
                var orca=GreatWhales.ORCA.create(level,EntitySpawnReason.EVENT);
                if(orca==null) continue;
                var at=new net.minecraft.world.phys.Vec3(first.x+(random.nextDouble()-.5)*6,first.y,first.z+(random.nextDouble()-.5)*6);
                if(!level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER)) at=first;
                bring(level,ball,orca,at);
            }
        }
        if(whale&&level.getEntitiesOfClass(Whale.class,near).isEmpty()) {
            var from=from(level,shoal,away+(random.nextDouble()-.5)*.6,surface-7,true);
            var animal=from==null?null:GreatWhales.WHALE.create(level,EntitySpawnReason.EVENT);
            if(animal!=null) bring(level,ball,animal,from);
        }
    }
    /** Where an arrival starts: out along a bearing from the ball, as far as the simulation reaches, in water or in air. */
    private static net.minecraft.world.phys.Vec3 from(ServerLevel level,Shoal shoal,double bearing,double y,boolean wet) {
        // The bearing asked for first, then round the compass from it: the sea on one side of a ball is often a hill.
        for(double turn:new double[]{0,1,-1,2,-2,3}) {
            var at=from(level,shoal,bearing+turn*Math.PI/3,y,wet,0);
            if(at!=null) return at;
        }
        return null;
    }
    /** Why arrivals could not be placed, for the smoke's report: not ticking, not water, not air. */
    static final int[] MISSED=new int[3];
    private static net.minecraft.world.phys.Vec3 from(ServerLevel level,Shoal shoal,double bearing,double y,boolean wet,int unused) {
        for(double d=ARRIVE_FROM;d>=24;d-=16) {
            double x=shoal.x()+Math.cos(bearing)*d,z=shoal.z()+Math.sin(bearing)*d;
            var pos=BlockPos.containing(x,y,z);
            if(!level.isPositionEntityTicking(pos)) {MISSED[0]++;continue;}
            boolean water=level.getFluidState(pos).is(FluidTags.WATER);
            if(wet?water&&level.getFluidState(pos.below(3)).is(FluidTags.WATER):level.getBlockState(pos).isAir()) return new net.minecraft.world.phys.Vec3(x,y,z);
            MISSED[wet?1:2]++;
        }
        return null;
    }
    private static void bring(ServerLevel level,Live ball,Mob animal,net.minecraft.world.phys.Vec3 at) {
        animal.snapTo(at.x,at.y,at.z,level.getRandom().nextFloat()*360,0);
        animal.addTag(DRAWN);
        level.addFreshEntity(animal);
        ball.drawn.add(animal);
    }

    /** Twice a second, every client within {@link #TELL_REACH} of a ball that is being worked is told where it is. */
    static void tell(ServerLevel level) {
        var live=LIVE.get(level);
        if(live==null||live.isEmpty()||level.players().isEmpty()) return;
        for(var ball:live.values()) {
            var shoal=ball.shoal;
            if(shoal.over()||shoal.balled()<.15) continue;
            var packet=new BaitballPackets.Ball((int)(ball.key^ball.key>>>32),(float)shoal.x(),(float)shoal.y(),(float)shoal.z(),
                    (float)shoal.radius(),shoal.size(),(float)shoal.balled());
            for(var player:level.players()) {
                if(player.distanceToSqr(shoal.x(),player.getY(),shoal.z())>TELL_REACH*TELL_REACH) continue;
                if(ServerPlayNetworking.canSend(player,BaitballPackets.Ball.TYPE)) ServerPlayNetworking.send(player,packet);
            }
        }
    }


    // ---------------------------------------------------------------- the world smoke

    /** R349 in the world smoke ({@code gradlew worldSmoke -Psmoke=baitball}), on a dedicated server with nobody on it:
     *  at the nearest site to spawn, once its chunks are generated and held, it runs {@link #benchAt} -- the cost, on
     *  the real water of a real site -- and then puts a ball there, brings every animal that water holds, and watches it
     *  for up to {@code watch} ticks, writing what the ball was doing every ten seconds: how many fish, how packed, what
     *  has worked it and what has taken fish from it. Called from the smoke's own thread; everything that touches the
     *  world is handed to the server thread. */
    static String smoke(net.minecraft.server.MinecraftServer server,ServerLevel level,int x,int z,int watch,
                        java.util.function.BooleanSupplier stopping)
            throws InterruptedException,java.util.concurrent.ExecutionException,java.util.concurrent.TimeoutException {
        var out=new StringBuilder();
        var planet=MobSpawns.planet(level);
        if(planet==null) return "baitball: not a planet";
        double[] water=server.submit(()->water(level,x,z)).get(30,java.util.concurrent.TimeUnit.SECONDS);
        if(water==null) return "baitball: the site's column is not open water";
        out.append(String.format(Locale.ROOT,"site [%d, %d]: surface %.3f (the fluid's own top face), floor %.0f, shoal put at %.1f",
                x,z,water[0],water[1],water[2]));
        var at=new net.minecraft.world.phys.Vec3(x+.5,water[2],z+.5);
        for(int n:new int[]{60,120}) {
            String bench=server.submit(()->benchAt(level,at,n,200,5)).get(300,java.util.concurrent.TimeUnit.SECONDS);
            out.append("\n    ").append(bench);
        }
        out.append("\n    ").append(parting(server,level,x,z,water,stopping));
        var ball=server.submit(()->{
            var shoal=Shoal.start(level,at.x,at.y,at.z,MOST,level.getRandom().nextLong());
            if(shoal==null) return null;
            var live=new Live(null,shoal,shoal.key());
            LIVE.computeIfAbsent(level,k->new HashMap<>()).put(live.key,live);
            live.arrived=true;live.age=ARRIVE_AFTER;
            arrive(level,planet,live,true);
            return live;
        }).get(30,java.util.concurrent.TimeUnit.SECONDS);
        if(ball==null) return out.append("\n    the shoal could not be put in the water").toString();
        out.append("\n    brought: ").append(server.submit(()->kinds(ball.drawn)).get(30,java.util.concurrent.TimeUnit.SECONDS))
                .append(String.format(Locale.ROOT," (places refused: %d not ticking, %d not water, %d not air)",MISSED[0],MISSED[1],MISSED[2]));
        int from=server.getTickCount(),next=0;
        while(!stopping.getAsBoolean()) {
            int t=server.getTickCount()-from;
            if(t>=next) {
                next+=200;
                out.append("\n    ").append(server.submit(()->line(level,ball,server.getTickCount()-from)).get(30,java.util.concurrent.TimeUnit.SECONDS));
            }
            if(ball.shoal.over()||t>=watch) break;
            try {Thread.sleep(100);} catch(InterruptedException e) {Thread.currentThread().interrupt();break;}
        }
        String end=server.submit(()->{
            String last=line(level,ball,server.getTickCount()-from);
            if(!ball.shoal.over()) ball.shoal.scatter();
            finish(ball,"smoke over");
            var live=LIVE.get(level);
            if(live!=null) live.remove(ball.key);
            for(var animal:ball.drawn) animal.discard();
            return last;
        }).get(30,java.util.concurrent.TimeUnit.SECONDS);
        out.append("\n    at the end: ").append(end);
        return out.toString();
    }
    /** R349's "splits round an obstacle and closes again", in the smoke: a dozen stone columns stood in the water round the
     *  site, floor to a block under the surface -- stacks and reef pinnacles -- and an unhunted shoal of forty-eight left
     *  among them for thirty seconds. Reported: the most fish at once pushed to their own side of the body's line by rock
     *  and how many are still pushed aside at the end (the body closing), and whether it lost any fish doing it. */
    private static String parting(net.minecraft.server.MinecraftServer server,ServerLevel level,int x,int z,double[] water,
                                  java.util.function.BooleanSupplier stopping)
            throws InterruptedException,java.util.concurrent.ExecutionException,java.util.concurrent.TimeoutException {
        var school=server.submit(()->{
            var random=new java.util.Random(x*31L+z);
            var cursor=new BlockPos.MutableBlockPos();
            for(int k=0;k<12;k++) {
                int px=x+(int)Math.round((random.nextDouble()-.5)*28),pz=z+(int)Math.round((random.nextDouble()-.5)*28);
                if(Math.abs(px-x)<3&&Math.abs(pz-z)<3) continue;
                for(int y=(int)water[1];y<(int)Math.floor(water[0])-1;y++) {
                    cursor.set(px,y,pz);
                    if(level.getFluidState(cursor).is(FluidTags.WATER)) level.setBlock(cursor,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);
                }
            }
            return Shoal.start(level,x+.5,water[2],z+.5,48,level.getRandom().nextLong());
        }).get(30,java.util.concurrent.TimeUnit.SECONDS);
        if(school==null) return "parting: the school could not be put in the water";
        int from=server.getTickCount();
        while(!stopping.getAsBoolean()&&server.getTickCount()-from<600&&!school.over()) {
            try {Thread.sleep(100);} catch(InterruptedException e) {Thread.currentThread().interrupt();break;}
        }
        return server.submit(()->{
            String line=String.format(Locale.ROOT,"parting: a shoal of 48 among twelve stone columns for %d ticks, unhunted: most parting %s; aside at the end %d; %d fish left, shed %s, eaten %d",
                    server.getTickCount()-from,school.parted(),school.asideNow(),school.size(),school.shed(),school.eaten());
            school.vanish();
            Shoal.live(level).remove(school);
            return line;
        }).get(30,java.util.concurrent.TimeUnit.SECONDS);
    }
    private static String kinds(List<Mob> animals) {
        var count=new java.util.TreeMap<String,Integer>();
        for(var a:animals) count.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).getPath(),1,Integer::sum);
        return count.isEmpty()?"nothing":count.toString();
    }
    /** The goals an animal is running, and how fast it is going: for an animal that is not doing what it was brought for. */
    private static String goals(Mob mob) {
        var running=new StringBuilder();
        for(var goal:mob.getGoalSelector().getAvailableGoals())
            if(goal.isRunning()) running.append(running.isEmpty()?"":"+").append(goal.getGoal().getClass().getSimpleName().replace("Goal",""));
        return String.format(Locale.ROOT,"(%s, %.2f b/t)",running,mob.getDeltaMovement().length());
    }
    private static String line(ServerLevel level,Live ball,int tick) {
        var s=ball.shoal;
        // What is where: each drawn animal's distance to the ball and what it is doing, so a run shows them COMING.
        var near=new java.util.TreeMap<String,String>();
        for(var a:ball.drawn) {
            if(!a.isAlive()) continue;
            String what=a instanceof Orca o?o.working().name()+goals(o):a instanceof Whale w?w.working().name()+goals(w)
                    +String.format(Locale.ROOT," %s y%.1f took %d",w.lungeGoal().phase(),w.getY(),w.lungeGoal().taken()):"";
            near.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).getPath(),
                    String.format(Locale.ROOT,"%.0f %s",Math.sqrt(a.distanceToSqr(s.x(),s.y(),s.z())),what),(x,y)->x+", "+y);
        }
        return String.format(Locale.ROOT,"t=%4d %-6s %3d fish, packed %.2f, radius %.2f, middle %.1f under the surface; eaten %d %s; shed %s; most parting %s; worked by %s; drawn at [%s]",
                tick,s.state(),s.size(),s.balled(),s.radius(),Double.isFinite(s.surface())?s.surface()-s.y():Double.NaN,
                s.eaten(),s.takenBy(),s.shed(),s.parted(),s.seen(),near.toString());
    }

    // ---------------------------------------------------------------- /planet shoal

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("shoal")
                .then(Commands.literal("start").executes(c->start(c,MOST))
                        .then(Commands.argument("fish",IntegerArgument.integer(Shoal.END+1,400)).executes(c->start(c,IntegerArgument.getInteger(c,"fish")))))
                .then(Commands.literal("arrive").executes(Baitballs::arriveNow))
                .then(Commands.literal("status").executes(Baitballs::status))
                .then(Commands.literal("sites").executes(Baitballs::sites))
                .then(Commands.literal("bench")
                        .then(Commands.argument("fish",IntegerArgument.integer(1,2000))
                                .then(Commands.argument("ticks",IntegerArgument.integer(20,20000))
                                        .executes(c->bench(c,IntegerArgument.getInteger(c,"fish"),IntegerArgument.getInteger(c,"ticks"),3))
                                        .then(Commands.argument("rounds",IntegerArgument.integer(1,20))
                                                .executes(c->bench(c,IntegerArgument.getInteger(c,"fish"),IntegerArgument.getInteger(c,"ticks"),
                                                        IntegerArgument.getInteger(c,"rounds")))))));
    }
    private static int start(CommandContext<CommandSourceStack> context,int fish) {
        var source=context.getSource();var level=source.getLevel();var at=source.getPosition();
        var species=speciesAt(level,at.x,at.z);
        var shoal=Shoal.start(level,at.x,at.y,at.z,fish,level.getRandom().nextLong(),species);
        if(shoal==null) {source.sendFailure(Component.literal("Not in water."));return 0;}
        var live=new Live(null,shoal,shoal.key());
        LIVE.computeIfAbsent(level,k->new HashMap<>()).put(live.key,live);
        source.sendSuccess(()->Component.literal("Shoal of "+shoal.size()+(species==EntityTypes.COD?" cod":" herring")+" started at "+fmt(at.x)+" "+fmt(at.y)+" "+fmt(at.z)),true);
        return shoal.size();
    }
    private static int arriveNow(CommandContext<CommandSourceStack> context) {
        var source=context.getSource();var level=source.getLevel();var planet=MobSpawns.planet(level);
        var live=nearest(level,source.getPosition());
        if(live==null||planet==null) {source.sendFailure(Component.literal("No shoal near, or not a planet."));return 0;}
        live.arrived=true;live.age=Math.max(live.age,ARRIVE_AFTER);
        arrive(level,planet,live);
        source.sendSuccess(()->Component.literal("Arrived at the shoal: "+live.drawn.size()+" animals brought in."),true);
        return live.drawn.size();
    }
    private static Live nearest(ServerLevel level,net.minecraft.world.phys.Vec3 at) {
        var live=LIVE.get(level);
        if(live==null) return null;
        Live best=null;double closest=Double.MAX_VALUE;
        for(var ball:live.values()) {
            double d=at.distanceToSqr(ball.shoal.x(),ball.shoal.y(),ball.shoal.z());
            if(d<closest) {closest=d;best=ball;}
        }
        return best;
    }
    private static int status(CommandContext<CommandSourceStack> context) {
        var source=context.getSource();var level=source.getLevel();
        var live=LIVE.get(level);
        if(live==null||live.isEmpty()) {source.sendSuccess(()->Component.literal("No live shoals."),false);return 0;}
        for(var ball:live.values()) {
            var s=ball.shoal;
            String line=String.format(Locale.ROOT,"shoal %s at %.1f %.1f %.1f: %s, %d fish, %d eaten %s, packed %.2f, radius %.2f, surface %.2f, hunted %d ticks ago by %s, age %d, drawn %d%s",
                    Long.toHexString(ball.key),s.x(),s.y(),s.z(),s.state(),s.size(),s.eaten(),s.takenBy(),s.balled(),s.radius(),
                    s.surface(),s.sinceHunted(),s.seen(),s.age(),ball.drawn.stream().filter(Mob::isAlive).count(),
                    ball.event==null?" (by command)":String.format(Locale.ROOT," (site strength %.2f, until %d)",ball.event.site().strength(),ball.event.end()));
            source.sendSuccess(()->Component.literal(line),false);
        }
        return live.size();
    }
    /** The sites round a position, and what each holds today. */
    private static int sites(CommandContext<CommandSourceStack> context) {
        var source=context.getSource();var level=source.getLevel();var planet=MobSpawns.planet(level);
        if(planet==null) {source.sendFailure(Component.literal("Not a planet."));return 0;}
        var at=source.getPosition();
        long dayTime=level.getDefaultClockTime(),day=Math.floorDiv(dayTime,(long)Shoals.DAY);
        int cx=Math.floorDiv((int)at.x,Shoals.SITE),cz=Math.floorDiv((int)at.z,Shoals.SITE),found=0;
        for(int dz=-3;dz<=3;dz++) for(int dx=-3;dx<=3;dx++) {
            var site=site(level,planet,cx+dx,cz+dz);
            if(site==null) continue;
            found++;
            float phase=BirdSeason.phase(level,new BlockPos(site.x(),planet.config.seaLevel(),site.z()));
            var event=Shoals.event(planet.seed,site,day,phase);
            String line=String.format(Locale.ROOT,"site %d %d: strength %.2f, season %.2f, today %s",site.x(),site.z(),site.strength(),
                    Shoals.season(phase),event==null?"none":event.start()+".."+event.end()+(event.live(dayTime)?" LIVE":""));
            source.sendSuccess(()->Component.literal(line),false);
        }
        int count=found;
        source.sendSuccess(()->Component.literal(count+" sites within 3 cells; day clock "+Math.floorMod(dayTime,(long)Shoals.DAY)),false);
        return found;
    }

    /** R349's cost question, measured in the running server on real chunks: THE SAME FISH, ticked as vanilla cod and then
     *  as one shoal, cruising and balled.
     *
     *  The whole bench runs inside ONE server task, so nothing else ticks the fish while it runs, and each fish is ticked
     *  by hand through the level's own {@code tickNonPassenger} -- exactly the call the level makes each tick -- inside a
     *  nanosecond timer. The shoal's own tick is inside the same timer, so the shoal is charged for its controller as well
     *  as for its fish; the controller is also timed alone. Rounds alternate so the JIT and the machine's other work fall
     *  on both sides alike, and the median of each is reported. Goal work is counted directly: the running goals of every
     *  plain cod at the end of each of its rounds, and whether any shoal fish's {@code noActionTime} -- which only
     *  vanilla's AI step advances -- moved at all while it was in the shoal. */
    private static int bench(CommandContext<CommandSourceStack> context,int count,int ticks,int rounds) {
        var source=context.getSource();
        String result=benchAt(source.getLevel(),source.getPosition(),count,ticks,rounds);
        if(result==null) {source.sendFailure(Component.literal("Not in water."));return 0;}
        source.sendSuccess(()->Component.literal(result),false);
        return 1;
    }
    static String benchAt(ServerLevel level,net.minecraft.world.phys.Vec3 at,int count,int ticks,int rounds) {
        if(!level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER)) return null;
        var fish=new ArrayList<Cod>();
        var random=level.getRandom();
        try {
            net.minecraft.world.entity.SpawnGroupData group=null;
            for(int i=0;i<count;i++) {
                var cod=EntityTypes.COD.create(level,EntitySpawnReason.EVENT);
                if(cod==null) break;
                double r=Math.sqrt(count)*.4;
                double x=at.x+(random.nextDouble()-.5)*2*r,y=at.y+(random.nextDouble()-.5)*r*.5,z=at.z+(random.nextDouble()-.5)*2*r;
                if(!level.getFluidState(BlockPos.containing(x,y,z)).is(FluidTags.WATER)) {x=at.x;y=at.y;z=at.z;}
                cod.snapTo(x,y,z,random.nextFloat()*360,0);
                // As a natural spawn does it: the first of a group leads and the rest follow, so vanilla's schooling runs.
                group=cod.finalizeSpawn(level,level.getCurrentDifficultyAt(cod.blockPosition()),EntitySpawnReason.NATURAL,group);
                if(i%8==7) group=null;
                level.addFreshEntity(cod);
                fish.add(cod);
            }
            int warm=Math.max(20,ticks/4);
            long[] plain=new long[rounds],school=new long[rounds],balled=new long[rounds],controller=new long[rounds];
            long plainGoals=0;int plainSamples=0,shoalAi=0,shoalFish=0,released=0;
            for(int round=0;round<rounds;round++) {
                // PLAIN: vanilla cod.
                for(int t=0;t<warm;t++) for(var cod:fish) if(!cod.isRemoved()) level.tickNonPassenger(cod);
                long start=System.nanoTime();
                for(int t=0;t<ticks;t++) for(var cod:fish) if(!cod.isRemoved()) level.tickNonPassenger(cod);
                plain[round]=System.nanoTime()-start;
                for(var cod:fish) if(!cod.isRemoved()) {
                    plainSamples++;
                    for(var goal:cod.getGoalSelector().getAvailableGoals()) if(goal.isRunning()) plainGoals++;
                }
                // THE SAME FISH AS ONE SHOAL, cruising.
                var members=new ArrayList<Mob>();for(var cod:fish) if(!cod.isRemoved()) members.add(cod);
                var shoal=Shoal.adopt(level,members,-1-round);
                if(shoal==null) break;
                int[] before=new int[members.size()];
                for(int i=0;i<members.size();i++) before[i]=members.get(i).getNoActionTime();
                for(int t=0;t<warm;t++) {shoal.tick();for(var m:members) if(!m.isRemoved()) level.tickNonPassenger(m);}
                long alone=0;
                start=System.nanoTime();
                for(int t=0;t<ticks;t++) {
                    long c=System.nanoTime();shoal.tick();alone+=System.nanoTime()-c;
                    for(var m:members) if(!m.isRemoved()) level.tickNonPassenger(m);
                }
                school[round]=System.nanoTime()-start;
                controller[round]=alone;
                // BALLED: the same shoal, told every tick that it is being worked.
                for(int t=0;t<warm;t++) {shoal.hunted(null);shoal.tick();for(var m:members) if(!m.isRemoved()) level.tickNonPassenger(m);}
                start=System.nanoTime();
                for(int t=0;t<ticks;t++) {shoal.hunted(null);shoal.tick();for(var m:members) if(!m.isRemoved()) level.tickNonPassenger(m);}
                balled[round]=System.nanoTime()-start;
                // A fish the shoal LET GO (stranded, or lost behind rock) is a vanilla cod again and runs vanilla's AI, as
                // it should; only a fish still in the shoal counts against it.
                for(int i=0;i<members.size();i++) {
                    var m=members.get(i);
                    if(!(m instanceof org.realisticworldgen.fabric.mob.ShoalMember member)||member.realisticWorldgen$shoal()!=shoal) {released++;continue;}
                    shoalFish++;
                    // Vanilla's AI step is the only thing that ADDS to noActionTime; a hurt resets it, which is not AI.
                    if(m.getNoActionTime()>before[i]) shoalAi++;
                }
                shoal.scatter();
                Shoal.live(level).remove(shoal);
            }
            int alive=(int)fish.stream().filter(f->!f.isRemoved()).count();
            double p=median(plain)/ticks/1e6,s=median(school)/ticks/1e6,b=median(balled)/ticks/1e6,c=median(controller)/ticks/1e6;
            String result=String.format(Locale.ROOT,
                    "bench, %d cod, %d ticks x %d rounds, medians: VANILLA %.4f ms a tick (%.1f us a fish, %.2f goals running a fish); "
                    +"SHOAL cruising %.4f ms a tick (%.2fx vanilla; the controller alone %.4f ms, %.1f%% of it); SHOAL balled %.4f ms a tick (%.2fx); "
                    +"fish still in the shoal whose vanilla AI step ran: %d of %d (the shoal let %d go, lost or stranded)",
                    alive,ticks,rounds,p,p*1000/Math.max(1,alive),plainSamples==0?0:(double)plainGoals/plainSamples,
                    s,s/p,c,100*c/Math.max(1e-9,s),b,b/p,shoalAi,shoalFish,released);
            RealisticWorldgen.LOGGER.info(result);
            return result;
        } finally {
            for(var cod:fish) cod.discard();
        }
    }
    private static double median(long[] values) {
        var sorted=values.clone();java.util.Arrays.sort(sorted);
        return sorted[sorted.length/2];
    }
    private static String fmt(double v) {return String.format(Locale.ROOT,"%.1f",v);}
}
