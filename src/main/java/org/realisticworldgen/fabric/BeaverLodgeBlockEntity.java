package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.fauna.RareCoat;
import org.realisticworldgen.fabric.mob.HomeGoal;
import org.realisticworldgen.fabric.mob.Lodging;

import java.util.HashSet;
import java.util.List;

/** R301, from play: "beaver dams should behave like beehives". THE LODGE KEEPS ITS BEAVERS, as a hive keeps its bees.
 *
 *  This is the lodge's vent -- the loose crown of sticks over the chamber, the one place in a lodge that is not packed
 *  with mud -- and it holds the colony exactly the way vanilla's beehive holds bees. The machinery of that is
 *  {@link Lodging}, shared now with the otters' holt (R365, from play: "the river otters should do the same beehive
 *  like behavior"); everything below is what makes a lodge a LODGE and not a holt.
 *
 *  <h2>When they are in</h2>
 *  A beaver is out from dusk to dawn and lies up through the day -- so the lodge is full by day and empty at night,
 *  the other way round from a hive. It comes home for a rest between loads when it has been hauling, and it comes home
 *  at a run when something frightens it. It stays in at least {@link #REST} ticks after a night's work and until its
 *  hours come round, and nobody comes out while a player is standing over the lodge ({@link #WARY}) -- a beaver that
 *  has slapped its tail and dived waits for the bank to be clear.
 *
 *  <h2>What it leaves: the store</h2>
 *  A beaver that has been out working brings wood in -- it eats the bark in the chamber and pushes the peeled sticks up
 *  and out, and marks the lodge with castoreum -- so each time one that has been out a while comes out again, the
 *  vent's {@link BeaverLodgeVentBlock#STORE} goes up by one, the hive's honey level. Full, it can be harvested. */
public final class BeaverLodgeBlockEntity extends Lodging {
    /** A family: a pair, last year's young and this year's kits. */
    public static final int CAPACITY=5;
    /** Ticks a beaver stays in at least: after a day's lie-up it only needs its hours. {@code REST} is the longest a stay
     *  is held (the smoke exercise waits that long); the real rests are {@link #REST_MIN} plus up to {@link #REST_SPAN}
     *  (RL-19b: a beaver that has hauled comes home for 300 to 600 ticks, no longer 1200), and a beaver that has slapped
     *  its tail and dived stays {@link #SLAP_MIN} plus up to {@link #SLAP_SPAN}. */
    public static final int REST=1200,DAY=200,REST_MIN=300,REST_SPAN=301,SLAP_MIN=400,SLAP_SPAN=401;
    /** How near a player keeps the colony in: somebody standing on the lodge (RL-19b; it was 12). */
    public static final double WARY=3;
    /** RL-19b. The peek: a daytime errand to the raft or the dam, one a resident per in-game day, at one chance in
     *  {@code PEEK_ODDS} on each look (every 20 ticks) outside the beavers' hours. */
    public static final int PEEK_ODDS=2400,DAY_TICKS=24000;
    /** RL-19b. The ten ticks of the way out through the mouth. */
    public static final int EXIT_TICKS=10;
    /** BV-7 (BEAVER-FAM part 1). How near a player has to come for the lodge to put its one greeting resident out, at any
     *  hour, the first time only. */
    public static final double GREET_RADIUS=64;
    /** BV-7. Looks (every 20 ticks) to wait before the greeting is tried again after it found no way out. */
    public static final int GREET_RETRY=15;
    /** BV-7 (part 3). How far from a finished lodge a colony-mate still counts as a founder. */
    public static final int FOUNDER_RADIUS=24;

    public BeaverLodgeBlockEntity(BlockPos pos,BlockState state) {super(StreamLife.LODGE_ENTITY,pos,state);}

    // ---------------------------------------------------------------- a family, when the world is made

    /** R301. A colony the world starts with is at home: a pair, and in some lodges a kit. Laid by the generator before the
     *  chunk has a level, so nothing here asks for one. */
    public void family(int beavers,boolean kit) {
        stays.clear();
        for(int i=0;i<beavers&&i<CAPACITY;i++) {
            var tag=new CompoundTag();
            if(kit&&i==beavers-1) tag.putInt("Age",-24000);
            stays.add(new Stay(TypedEntityData.of(StreamLife.BEAVER,tag),0,DAY,false));
        }
    }

    // ---------------------------------------------------------------- what makes it a lodge

    @Override protected int capacity() {return CAPACITY;}
    @Override protected boolean accepts(Mob mob) {
        return !isRemoved()&&mob instanceof Beaver&&mob.isAlive()&&mob.level()==level;
    }

    /** RL-19b. How long a beaver that goes in now stays in at least: frightened, 400 to 800; otherwise after hauling
     *  300 to 600; otherwise its day's lie-up. Pure on its arguments. */
    public static int leastStay(boolean alarmed,boolean brought,net.minecraft.util.RandomSource random) {
        if(alarmed) return SLAP_MIN+random.nextInt(SLAP_SPAN);
        return brought?REST_MIN+random.nextInt(REST_SPAN):DAY;
    }

    @Override protected Stay arriving(Mob mob) {
        var beaver=(Beaver)mob;
        boolean brought=beaver.bringsHome();
        int least=leastStay(beaver.alarmed()>0,brought,beaver.getRandom());
        beaver.goneHome(getBlockPos());
        var pos=getBlockPos();
        if(level!=null) level.playSound(null,pos.getX()+.5,pos.getY()-2.5,pos.getZ()+.5,SoundEvents.PLAYER_SPLASH,
                SoundSource.NEUTRAL,.35F,1.3F);
        var tag=save(beaver,RealisticWorldgen.LOGGER).copyTagWithoutId();
        tag.putBoolean(LODGED_PIEBALD,RareCoat.present(beaver.getUUID()));
        return new Stay(TypedEntityData.of(StreamLife.BEAVER,tag),0,least,brought);
    }
    static final String LODGED_PIEBALD="LodgedPiebald";
    @Override protected double wary() {return WARY;}
    @Override protected boolean alarmed(Mob mob) {return mob instanceof Beaver beaver&&beaver.alarmed()>0;}

    @Override protected boolean open(ServerLevel level,BlockPos pos) {
        return Beaver.outHours(level)
                &&level.getNearestPlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,wary(),EntitySelector.NO_SPECTATORS)==null;
    }

    /** A beaver that brought wood in raises the store as it goes -- the hive's honey filling a step at a time. */
    @Override protected void cameOut(ServerLevel level,BlockPos pos,Entity entity,Stay stay,boolean emergency) {
        if(entity instanceof Beaver beaver) {beaver.cameOut(level,pos,stay.ticks());beaver.tenant(playerPlaced());}
        if(peeking&&entity instanceof Beaver beaver) beaver.peek(level,pos);
        if(stay.brought()&&!emergency&&!peeking) {
            var state=level.getBlockState(pos);
            if(state.getBlock() instanceof BeaverLodgeVentBlock&&state.getValue(BeaverLodgeVentBlock.STORE)<BeaverLodgeVentBlock.FULL)
                level.setBlock(pos,state.setValue(BeaverLodgeVentBlock.STORE,state.getValue(BeaverLodgeVentBlock.STORE)+1),3);
        }
        if(!emergency)splash(level,entity);
    }

    // ---------------------------------------------------------------- the traffic: mouths and peeks

    private boolean peeking;
    private long peekDay=-1;
    private int peeks;

    /** RL-19b. The way out through a mouth: the beaver is put inside the mouth of the entrance (against its wall, the
     *  door being the water cell in front of it) and told to push out. */
    @Override protected void exited(ServerLevel level,BlockPos door,Entity entity,Stay stay,boolean emergency) {
        var out=mouthFacing(level,door);
        if(out==null||!(entity instanceof Beaver beaver)) return;
        entity.snapTo(door.getX()+.5-out.getStepX()*.3,door.getY()+.05,door.getZ()+.5-out.getStepZ()*.3,
                out.toYRot(),0);
        beaver.leaving(out);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE,entity.getX(),entity.getY()+.4,entity.getZ(),
                6,.15,.15,.15,.02);
    }
    /** The side an entrance next to this water cell opens out through it, or null if there is none (a door on the old
     *  ring, or on the bank). */
    public static Direction mouthFacing(LevelReader level,BlockPos door) {
        for(var way:Direction.Plane.HORIZONTAL) {
            var state=level.getBlockState(door.relative(way.getOpposite()));
            if(state.getBlock() instanceof BeaverLodgeEntranceBlock&&state.getValue(BeaverLodgeEntranceBlock.FACING)==way) return way;
        }
        return null;
    }
    /** Where the surfacing splash goes: two blocks out from the mouth. Pure. */
    public static BlockPos splashAt(BlockPos door,Direction out) {return door.relative(out);}

    /** Whether a resident may go on a peek: one a resident each in-game day, so a lodge sends out no more peeks than it
     *  has residents on a day. Pure. */
    public static boolean peekAllowed(long day,long lastDay,int peeksToday,int residents) {
        return day!=lastDay?residents>0:peeksToday<residents;
    }
    /** @return the diving time for this lodge's own door, which is the dive of the entrance, or 0 for the old ring. */
    @Override public int dives(Level level) {
        return hasEntrance(level,getBlockPos())?HomeGoal.DIVE_MOST:0;
    }
    /** BV-7. Whether a resident is a grown beaver: a kit (a negative Age) stays in. Pure on the stay. */
    public static boolean adult(Stay stay) {
        return stay.data().copyTagWithoutId().getIntOr("Age",0)>=0;
    }
    /** BV-7. The index of the first grown resident, or -1. Pure. */
    public static int adultIndex(List<Stay> stays) {
        for(int i=0;i<stays.size();i++) if(adult(stays.get(i))) return i;
        return -1;
    }
    /** BV-7 (BEAVER-FAM part 1). THE GREETING: whether this lodge puts one grown resident out now. Once only (a saved
     *  flag), never for a lodge a player put down from an item, never without a grown resident to send, and only when a
     *  player is within {@link #GREET_RADIUS} blocks ({@code nearest} is that player's distance, or infinity for none).
     *  The hour is deliberately not asked: the dam is occupied by day. Pure on its arguments. */
    public static boolean greetingDue(boolean greeted,boolean placed,int adults,double nearest) {
        return !greeted&&!placed&&adults>0&&nearest<=GREET_RADIUS;
    }
    private int greetWait;
    /** BV-7. Puts the first grown resident out on a peek's errand (to the raft or the water above the dam) if a player
     *  has come near and it has not been done. Returns whether it did. */
    private boolean greet(ServerLevel level,BlockPos pos) {
        if(greeted()||playerPlaced()) return false;
        if(greetWait>0) {greetWait--;return false;}
        int adults=0;
        for(var stay:residents()) if(adult(stay)) adults++;
        var near=level.getNearestPlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,GREET_RADIUS,EntitySelector.NO_SPECTATORS);
        double distance=near==null?Double.POSITIVE_INFINITY:Math.sqrt(near.distanceToSqr(pos.getX()+.5,pos.getY(),pos.getZ()+.5));
        if(!greetingDue(greeted(),playerPlaced(),adults,distance)) return false;
        peeking=true;
        try {
            // the flag is written first and rolled back if nobody could come out: a save between the steps never repeats it
            greeted(true);
            if(letOut(level,pos,adultIndex(residents()))!=null) {setChanged();return true;}
            greeted(false);
            greetWait=GREET_RETRY;
            return false;
        } finally {peeking=false;}
    }

    /** Daytime errands respect the same minimum stay as ordinary exits. Keep the original slot for letOut. */
    static int peekIndex(List<Stay> stays,net.minecraft.util.RandomSource random) {
        int[] rested=new int[stays.size()];
        int count=0;
        for(int i=0;i<stays.size();i++) {
            var stay=stays.get(i);
            if(stay.ticks()>=stay.least()) rested[count++]=i;
        }
        return count==0?-1:rested[random.nextInt(count)];
    }

    @Override protected void looked(ServerLevel level,BlockPos pos) {
        if(greet(level,pos)) return;
        if(Beaver.outHours(level)||level.getRandom().nextInt(PEEK_ODDS)!=0) return;
        long day=Math.floorDiv(level.getDefaultClockTime(),(long)DAY_TICKS);
        if(!peekAllowed(day,peekDay,peeks,count())) return;
        if(level.getNearestPlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,wary(),EntitySelector.NO_SPECTATORS)!=null) return;
        int index=peekIndex(stays,level.getRandom());
        if(index<0) return;
        peeking=true;
        try {
            if(letOut(level,pos,index)!=null) {
                if(peekDay!=day) {peekDay=day;peeks=0;}
                peeks++;
            }
        } finally {peeking=false;}
    }

    /** A colony at home is heard: the kits' whining through the roof, now and then. */
    @Override protected void murmur(ServerLevel level,BlockPos pos) {
        if(level.getRandom().nextInt(900)!=0) return;
        level.playSound(null,pos,AtmosphereContent.voice("beaver","hum"),SoundSource.NEUTRAL,.35F,
                1.35F+level.getRandom().nextFloat()*.2F);
    }

    @Override public List<Entity> flush(ServerLevel level) {
        var out=super.flush(level);
        var doors=new ExitSounds();
        var surfaces=out.size()>1?new ExitSounds():null;
        for(var entity:out) {
            if(doors.first(entity.blockPosition()))splash(level,entity);
            if(entity instanceof Beaver beaver)beaver.shareSplash(surfaces);
        }
        return out;
    }

    private static void splash(ServerLevel level,Entity entity) {
        level.playSound(null,entity.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.3F,1.4F);
    }

    // Only successful releases participate. One shared sound per mouth in this
    // batch, with movement, alarm counters and particles still per resident.
    static final class ExitSounds {
        private final HashSet<BlockPos> heard=new HashSet<>();
        boolean first(BlockPos at) {return heard.add(at.immutable());}
    }

    @Override protected void turnedOut(List<Entity> out) {
        var slaps=new ExitSounds();
        for(var entity:out)if(entity instanceof Beaver beaver)beaver.alarm(slaps.first(beaver.blockPosition()));
    }

    /** The vent says whether anybody is home, so a player can tell and the client can show it. */
    @Override protected void occupancy(boolean in) {
        if(level==null) return;
        var pos=getBlockPos();
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof BeaverLodgeVentBlock)) return;
        if(state.getValue(BeaverLodgeVentBlock.HOME)!=in) level.setBlock(pos,state.setValue(BeaverLodgeVentBlock.HOME,in),3);
    }

    // ---------------------------------------------------------------- the door

    @Override public BlockPos door(Level level,BlockPos vent,boolean emergency) {return doorAt(level,vent,emergency);}

    /** WHERE A BEAVER COMES OUT AND GOES IN: the pond round the lodge at the waterline. The vent is the roof's middle, three
     *  over the water, so the water is looked for two out from the lodge's middle on every side at the crest and a block
     *  either way -- open water with nothing solid in it. Where the pond has gone (a dam broken, the valley drained), dry
     *  ground beside the lodge; and in a hurry, the lodge's own roof. Starting on a side the level's random picks, so a
     *  colony does not always surface at the same corner. */
    public static BlockPos doorAt(Level level,BlockPos vent,boolean emergency) {
        int start=level.getRandom().nextInt(RING.length);
        var mouth=entranceDoor(level,vent,start);
        if(mouth!=null) return mouth;
        return ringDoorAt(level,vent,emergency,start);
    }

    /** Whether this lodge has an entrance block anywhere a door would be looked for. */
    public static boolean hasEntrance(LevelReader level,BlockPos vent) {
        return entranceDoor(level,vent,0)!=null;
    }
    /** RL-19b. THE MOUTH: an entrance block in the dome wall, in a ring of radius 3 round the lodge's middle at
     *  {@code crest - 1} (and, where the pond has been raised since the wall was laid, down to the lowest the pond has
     *  been raised: the entrance stays where it was built), and the door is the water cell in FRONT of it
     *  ({@code entrance.relative(facing)}). The columns are walked from {@code start} so a family does not surface at one
     *  mouth. Null while the lodge has no entrance (the old ring search is then the fallback), or when the water outside
     *  every mouth is blocked. */
    public static BlockPos entranceDoor(LevelReader level,BlockPos vent,int start) {
        int crest=vent.getY()-3;
        var cursor=new BlockPos.MutableBlockPos();
        int columns=MOUTH_RING.length;
        for(int y=crest-1;y>=crest-1-BeaverPond.RAISE_MOST;y--) for(int k=0;k<columns;k++) {
            int[] d=MOUTH_RING[(start+k)%columns];
            cursor.set(vent.getX()+d[0],y,vent.getZ()+d[1]);
            var state=level.getBlockState(cursor);
            if(!(state.getBlock() instanceof BeaverLodgeEntranceBlock)) continue;
            var front=cursor.relative(state.getValue(BeaverLodgeEntranceBlock.FACING));
            if(level.getFluidState(front).is(FluidTags.WATER)&&level.getBlockState(front).getCollisionShape(level,front).isEmpty())
                return front.immutable();
        }
        return null;
    }
    /** The columns one to three out from the lodge's middle. */
    private static final int[][] MOUTH_RING=mouthRing();
    private static int[][] mouthRing() {
        var out=new java.util.ArrayList<int[]>();
        for(int r=1;r<=3;r++) out.addAll(java.util.Arrays.asList(ring(r)));
        return out.toArray(new int[0][]);
    }

    private static BlockPos ringDoorAt(Level level,BlockPos vent,boolean emergency,int start) {
        int crest=vent.getY()-3;
        var cursor=new BlockPos.MutableBlockPos();
        for(int y:new int[]{crest,crest-1,crest+1}) for(int k=0;k<RING.length;k++) {
            int[] d=RING[(start+k)%RING.length];
            cursor.set(vent.getX()+d[0],y,vent.getZ()+d[1]);
            if(level.getFluidState(cursor).is(FluidTags.WATER)&&level.getBlockState(cursor).getCollisionShape(level,cursor).isEmpty())
                return cursor.immutable();
        }
        for(int y=crest;y<=crest+2;y++) for(int k=0;k<RING.length;k++) {
            int[] d=RING[(start+k)%RING.length];
            cursor.set(vent.getX()+d[0],y,vent.getZ()+d[1]);
            if(standable(level,cursor)) return cursor.immutable();
        }
        if(emergency) {
            var above=vent.above();
            if(level.getBlockState(above).getCollisionShape(level,above).isEmpty()) return above;
        }
        return null;
    }
    /** The sixteen columns two out from the lodge's middle. */
    private static final int[][] RING=ring(2);

    // ---------------------------------------------------------------- the founders (BV-7, BEAVER-FAM part 3)

    /** BV-7. The order the founders of a new lodge move in: the colony-mates as given, the builder (the one who laid the
     *  last block, and is in the middle of a goal) last, nobody twice, at most {@code capacity}, and the builder always
     *  among them. Pure. */
    public static <T> List<T> founderOrder(T builder,List<T> mates,int capacity) {
        var out=new java.util.ArrayList<T>();
        for(var mate:mates) if(mate!=builder&&!out.contains(mate)&&out.size()<capacity-1) out.add(mate);
        if(capacity>0) out.add(builder);
        return out;
    }
    /** BV-7. A finished lodge records its founders as the family: the grown beavers of this colony within
     *  {@link #FOUNDER_RADIUS} of the vent and the one that built it go in as residents, as if they had walked in (the
     *  lodge's own {@code take}, so a resident is a stay and the beaver is gone from the world in the same step).
     *  Nothing happens for a lodge that already has residents, one a player put down, or a vent that is not there.
     *  @return how many went in. */
    public static int found(ServerLevel level,BlockPos vent,Beaver builder) {
        if(!(level.getBlockEntity(vent) instanceof BeaverLodgeBlockEntity lodge)||lodge.count()>0||lodge.playerPlaced()) return 0;
        var site=builder.site();
        var mates=level.getEntitiesOfClass(Beaver.class,new net.minecraft.world.phys.AABB(vent).inflate(FOUNDER_RADIUS),
                other->other.isAlive()&&!other.isBaby()&&other.site()!=null&&site!=null&&other.site().keystone().equals(site.keystone()));
        int in=0;
        for(var founder:founderOrder(builder,mates,CAPACITY)) if(lodge.take(founder)) in++;
        return in;
    }

    // ---------------------------------------------------------------- the roof moves up

    /** The colony has built its roof higher: every beaver in the old vent goes to the new one with the store, and the old
     *  one comes out without anybody being put in the water. */
    public static void handOver(net.minecraft.world.level.LevelAccessor level,BlockPos from,BlockPos to) {
        if(!(level.getBlockEntity(from) instanceof BeaverLodgeBlockEntity old)) return;
        if(level.getBlockEntity(to) instanceof BeaverLodgeBlockEntity fresh&&fresh!=old) {
            for(var stay:old.stays) if(fresh.count()<CAPACITY) fresh.stays.add(stay);
            int store=level.getBlockState(from).getValue(BeaverLodgeVentBlock.STORE);
            var toState=level.getBlockState(to);
            level.setBlock(to,toState.setValue(BeaverLodgeVentBlock.STORE,Math.max(store,toState.getValue(BeaverLodgeVentBlock.STORE))),3);
            fresh.occupancy(fresh.count()>0);fresh.setChanged();
            old.stays.clear();
            if(old.playerPlaced()) fresh.playerPlaced(true);
            if(old.greeted()) fresh.greeted(true);
        }
        old.handing=true;
    }
}
