package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.planet.PanAction;
import org.realisticworldgen.planet.RockFamily;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** PF-W1B. THE DIPPER (design prospecting-fauna/dipper.md): a small dark bird with a white bib that bobs on a mid-stream stone, then walks under
 *  the water along the bed of the riffle, on {@link PerchBird} (the kingfisher's state-machine pattern; {@code Kingfisher} is final and the
 *  plunge rules are not reused: the dipper catches no entity). A PAIR holds a territory of {@link DipperForage#TERRITORY} blocks of stream.
 *
 *  <ul>
 *  <li>THE BOB: the perching bird's BOB act, weighted heavy ({@link #actWeight}); it perches on boulders and bank stones (a rock top).</li>
 *  <li>THE BED WALK ({@link BedWalkGoal}): it flies to a forage column of its pair's cached list, goes down into the water and walks the bed
 *      {@link DipperForage#WALK_LEAST} to {@link DipperForage#WALK_MOST} ticks between spots CLAIMED from {@link DipperForage#claim}, comes
 *      up and flies back to its stone. It changes no block and eats no entity. The forage columns are found once, at spawn
 *      ({@link DipperForage#find}, at most 12 column reads; a reloaded bird finds them once again at its first tick, nothing is saved), and
 *      the walk reads no model.</li>
 *  <li>FLIGHT: low, along the channel (the perching bird's flight, which stays near its stone).</li>
 *  <li>THE NEST: a {@code bird_nest} on a LEDGE or in a CREVICE within {@link NestSites#DIPPER_WATER} blocks of the water
 *      ({@link NestSites#dipperNest}), four white eggs, altricial chicks pinned on the nest until they fly. A STOCKED dipper never nests
 *      (the stock tag): the nests are those of dippers hatched from clutches and spawn eggs. It drops a feather (the loot table).</li>
 *  <li>THE SONG, by day from a stone, carries about 24 blocks (volume 1.5).</li></ul>
 *
 *  THE RENDER CONTRACT: the inherited {@code flight}, {@code perched}, {@code perchAct}, {@code beg}, {@code crouch}, {@code baby}, plus
 *  {@link #under()} (0 above the water, 1 submerged on the bed, 0..1 going down or up), {@link #bob} and {@link #sing()}. */
public final class Dipper extends PerchBird implements SmallFauna {
    private static final EntityDataAccessor<Byte> UNDER=SynchedEntityData.defineId(Dipper.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.2;
    /** A player within this many blocks (half when sneaking) flushes it to another stone. */
    public static final double FLUSH=7;
    /** The song comes every 1200 to 2400 ticks by day, and carries 24 blocks (volume 1.5: a sound's range is 16 x volume). */
    public static final int SONG_LEAST=1200,SONG_MOST=2400;
    public static final float SONG_VOLUME=.65F;
    /** A stocked dipper that nobody is near goes at once, beyond this many blocks. */
    public static final double FAR=64;
    /** Ticks it rests on its stone between two bed walks. */
    public static final int REST_LEAST=300,REST_MOST=900;
    /** Blocks a tick it goes down, walks and comes up. */
    public static final double DIVE_SPEED=.1,WALK_SPEED=.07;
    /** The most blocks of water it will go down into (the stock puts it on water 1 to 2 deep). */
    public static final int MOST_DEEP=3;

    /** BIRD NESTS: a LEDGE or CREVICE within 3 blocks of the stream (the finder is {@link NestSites#dipperNest}), alone, four white eggs,
     *  a territory of {@link DipperForage#TERRITORY}, altricial chicks. It sings and bobs a great deal and never dust-bathes. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.LEDGE,BirdBehaviour.ALONE,4,4,220,4200,6600,4,6,BirdEggs.Species.DIPPER,false,false,
            NestSites.Finder.LEDGE)
            .lived(new BirdRoutine.Routine(2.5,1,1,4,1,2,.3,0,1.5,1,2),Courtship.Display.SING,DipperForage.TERRITORY,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private int songAt,restUntil,columnReads,reddAfter;
    private DipperForage.Columns forage;
    private boolean bedActive,wasPerched;
    private static final byte BED_PROBE=102;
    static final int PROBE_TICKS=12;
    private static final int SECOND_DIP=PROBE_TICKS+4;
    private static final Set<Identifier> FAMILY_GRAVEL=Arrays.stream(RockFamily.values())
            .map(f->Identifier.fromNamespaceAndPath("realistic_worldgen",f.id()+"_gravel"))
            .collect(Collectors.toUnmodifiableSet());
    private static final TagKey<Block> PANNABLE=TagKey.create(Registries.BLOCK,Identifier.parse("realistic_worldgen:pannable"));
    private static final Identifier GRAVEL=Identifier.withDefaultNamespace("gravel");
    private int probeAt=-1;

    static boolean timeForPair(int left) {return left>=SECOND_DIP+PROBE_TICKS;}

    // Loose pebbles get a second search after the bird lifts its bill.
    // Only the exposed block under the feet matters.
    static boolean shallowGravel(Identifier bed,int depth) {
        return depth>=PanAction.MIN_WATER&&depth<=PanAction.MAX_WATER
                &&(GRAVEL.equals(bed)||FAMILY_GRAVEL.contains(bed));
    }

    /** Client only. A short final approach need not fill the landing signal, and
     *  leaving water need not arm a ground launch. Carry the actual wing opening
     *  across either change for up to one beat, including an interrupted launch. */
    public static final class Crossing {
        // Same launch interval as KingfisherRenderer.flyBlend. Keep its clock
        // unchanged on ordinary takeoffs, including the frames across either end.
        private static final float CLOSED=.25F,OPEN=.65F,STEP=.10F;
        private float before,now=-1;

        public void tick(boolean aloft,float under,float launch) {
            float target=(!aloft||under>0)?CLOSED:launch>0?launch:OPEN;
            if(now<0)now=target;
            before=now;
            if(Math.abs(target-now)<=STEP||(now<=CLOSED&&target<=CLOSED)||(now>=OPEN&&target>=OPEN))now=target;
            else {
                before=Math.clamp(now,CLOSED,OPEN);
                now=Math.clamp(target,before-STEP,before+STEP);
            }
        }

        public float launch(float partial) {return Mth.lerp(partial,before,now);}
    }
    private Crossing crossing;
    public Crossing crossing() {return crossing;}

    public Dipper(EntityType<? extends Dipper> type,Level level) {
        super(type,level,1.0,.12,.07);
        songAt=200+random.nextInt(SONG_LEAST);
    }

    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(MAX_HEALTH,MOVEMENT_SPEED);}

    /** The stock puts it down on a riffle by day; an egg, a command or a hatch may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Dipper> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- what the perching bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.DIPPER;}
    /** The top of a boulder or a bank stone. */
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.ROCK_TOP);}
    /** A stone beside a usable spot on the pair's riffle beats an equally free dry one.
     * The usual finder still chooses, reserves and releases the stone. */
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        return perch.kind()==PerchFinder.Kind.ROCK_TOP&&riffleEdge(level(),perch.support(),forage)!=null
                ?PerchFinder.TEMP*1.5:0;
    }

    /** Only the four edges of a candidate stone, within the cached bed walk. A shelf can
     * stand one step above open water. Never read across an unloaded bank. */
    static BlockPos riffleEdge(LevelReader river,BlockPos stone,DipperForage.Columns pair) {
        if(pair==null||pair.isEmpty())return null;
        for(var side:Direction.Plane.HORIZONTAL) {
            var edge=stone.relative(side);
            boolean near=false;
            for(var c:pair.columns()) {
                if(Math.abs(edge.getX()-c.getX())<=DipperForage.SPOT_SPREAD
                        &&Math.abs(edge.getZ()-c.getZ())<=DipperForage.SPOT_SPREAD
                        &&Math.abs(edge.getY()-c.getY())<=3) {near=true;break;}
            }
            if(!near||!river.hasChunkAt(edge)||!river.getBlockState(edge.above()).isAir())continue;
            var top=river.getBlockState(edge);
            if(top.isAir()) {
                edge=edge.below();
                top=river.getBlockState(edge);
            }
            if(!top.is(Blocks.WATER))continue;
            for(int d=1;d<=MOST_DEEP;d++) {
                var floor=edge.below(d);
                var bed=river.getBlockState(floor);
                if(bed.is(Blocks.WATER))continue;
                if(bed.getFluidState().isEmpty()&&bed.isCollisionShapeFullBlock(river,floor))return edge;
                break;
            }
        }
        return null;
    }

    @Override protected double flushDistance() {return FLUSH;}
    /** It bobs a great deal (the cue), preens and stretches; it never pecks the ground, dusts or drinks. */
    @Override protected int actWeight(Act act) {
        return switch(act) {case BOB->BOB_WEIGHT;case PREEN->1;case STRETCH->1;default->0;};
    }
    public static final int BOB_WEIGHT=6;
    @Override protected int dwellTicks() {return 120+random.nextInt(240);}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** The song is sung by day (day time 22500 to 12300). */
    public static boolean songHours(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=22500||t<12300;
    }
    /** Ticks to the next song: 1200 to 2400. */
    public static int songIn(RandomSource random) {return SONG_LEAST+random.nextInt(SONG_MOST-SONG_LEAST+1);}
    /** How far a sound of this volume carries (vanilla: 16 blocks per unit of volume above 1). */
    public static double songRange(float volume) {return 16.0*Math.max(1F,volume);}
    /** Ticks of rest between two bed walks. */
    public static int restIn(RandomSource random) {return REST_LEAST+random.nextInt(REST_MOST-REST_LEAST+1);}

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(UNDER,(byte)0);
    }
    private void sync(float value) {
        byte b=(byte)Math.clamp(Math.round(value*100F),0,100);
        if(entityData.get(UNDER)!=b) entityData.set(UNDER,b);
    }
    /** 0..1: how far into the water it is (1 walking the bed). */
    public float under() {return entityData.get(UNDER)/100F;}
    @Override public void handleEntityEvent(byte event) {
        if(event==BED_PROBE)probeAt=tickCount;
        else super.handleEntityEvent(event);
    }
    public float probe(float partial) {
        return probeAt<0||under()<1||isBaby()||flying()?0:probeDepth(tickCount-probeAt+partial);
    }
    static float probeDepth(float t) {
        float down=Math.clamp(Math.min(t/5,(PROBE_TICKS-t)/5),0,1);
        return down*down*(3-2*down);
    }
    /** 0..1: a bob on a perch (the perch bird's BOB act). */
    public float bob(float partial) {
        return perchAct()==Act.BOB?Math.clamp((actTicks()+partial)/Act.BOB.ticks,0F,1F):0F;
    }
    /** 0..1: singing (the bill open, the head up): the song or a courtship display. */
    public float sing() {return perchAct()==Act.SING||display()>0F?1F:0F;}
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the forage columns (found once)

    /** The pair's forage columns, or null while none were found. */
    public DipperForage.Columns forageColumns() {return forage;}
    /** Column reads this bird has made (the tests: none after spawn). */
    public int columnReads() {return columnReads;}
    void setForageForTest(DipperForage.Columns columns) {forage=columns;}
    /** Finds the forage columns of this bird's territory ONCE: a dipper of its pair within 8 blocks lends its list (no read), else at most
     *  {@link DipperForage#MAX_READS} column reads of the planet's model. */
    private void acquireForage(ServerLevel server) {
        if(forage!=null) return;
        for(var other:server.getEntitiesOfClass(Dipper.class,getBoundingBox().inflate(8),d->d!=this&&d.forage!=null)) {
            forage=other.forage;
            return;
        }
        var planet=MobSpawns.planet(server);
        if(planet==null) {forage=new DipperForage.Columns(List.of(),0);return;}
        forage=DipperForage.find(DipperContent.reader(planet),blockPosition(),random);
        columnReads+=forage.reads();
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new FloatGoal(this) {
            @Override public boolean canUse() {return !bedActive&&super.canUse();}
        });
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        goalSelector.addGoal(1,new Territory.ChaseGoal(this,this,v->goTo(BlockPos.containing(v)),Dipper::songSound));
        goalSelector.addGoal(1,new Courtship.CourtshipGoal(this,this,this::flyBeside));
        goalSelector.addGoal(2,new BedWalkGoal());
        goalSelector.addGoal(5,new FledglingGoal());
    }
    private Spots.Approach flyBeside(Vec3 point) {
        return Spots.approach(new Spots.Mover() {
            @Override public Vec3 position() {return Dipper.this.position();}
            @Override public boolean navigationDone() {return !flying()&&getNavigation().isDone();}
            @Override public void pathTo(BlockPos block,double speed) {goTo(block);}
            @Override public void stopPath() {getNavigation().stop();}
            @Override public void steerTo(Vec3 p,double speed) {getMoveControl().setWantedPosition(p.x,p.y,p.z,speed);}
        },point,1.0);
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }

    // ---------------------------------------------------------------- the bed walk

    private boolean water(BlockPos pos) {return level().getFluidState(pos).is(FluidTags.WATER);}
    /** The water surface cell at x,z near {@code y}, or Integer.MIN_VALUE when there is none. */
    static int waterTop(Level level,int x,int y,int z) {
        int top=Integer.MIN_VALUE;
        var m=new BlockPos.MutableBlockPos();
        for(int dy=3;dy>=-MOST_DEEP-2;dy--) {
            m.set(x,y+dy,z);
            if(level.getFluidState(m).is(FluidTags.WATER)) {top=y+dy;break;}
        }
        if(top==Integer.MIN_VALUE) return top;
        while(level.getFluidState(m.set(x,top+1,z)).is(FluidTags.WATER)&&top<y+8) top++;
        return top;
    }
    /** The feet height standing on the bed under the water cell at x,{@code top},z, or NaN when the water is deeper than {@link #MOST_DEEP}. */
    static double bedFeet(Level level,int x,int top,int z) {
        var m=new BlockPos.MutableBlockPos();
        for(int d=0;d<=MOST_DEEP;d++) {
            m.set(x,top-d,z);
            if(!level.getFluidState(m).is(FluidTags.WATER)) return m.getY()+1;
        }
        return Double.NaN;
    }
    boolean bedActive() {return bedActive;}

    /** THE BED WALK: fly to a forage spot, go down, walk the bed between claimed spots, come up and fly home. Changes no block, eats nothing. */
    final class BedWalkGoal extends Goal {
        private enum Mode {FLY_IN,DOWN,WALK,UP}
        private Mode mode=Mode.FLY_IN;
        private BlockPos spot,home,landing;
        private int wait,left,top,probeUntil;
        private BlockState gravel;
        private boolean over=true;
        BedWalkGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        private boolean ready() {
            return isAlive()&&!isBaby()&&!isPassenger()&&hurtTime<=0&&!nestBusy()&&mind().fear()<.2F;
        }
        @Override public boolean canUse() {
            if(level().isClientSide()||tickCount<restUntil||!ready()||flying()||hovering()) return false;
            if(!songHours(level().getDefaultClockTime())||random.nextInt(40)!=0) return false;
            if(forage==null&&level() instanceof ServerLevel server) acquireForage(server);
            return forage!=null&&!forage.isEmpty();
        }
        private boolean approaching() {
            return mode==Mode.FLY_IN&&landing!=null&&landing.equals(flight().target());
        }
        @Override public boolean canContinueToUse() {return !over&&ready()&&(!flying()||approaching());}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            over=false;mode=Mode.FLY_IN;wait=probeUntil=0;gravel=null;home=blockPosition();
            spot=DipperForage.claim(Spots.Claims.of(level()),getUUID(),forage.columns(),position0(),random,level().getGameTime());
            if(spot==null||!level().hasChunkAt(spot)) {stop();return;}
            top=waterTop(level(),spot.getX(),spot.getY(),spot.getZ());
            if(top==Integer.MIN_VALUE||Double.isNaN(bedFeet(level(),spot.getX(),top,spot.getZ()))) {stop();return;}
            landing=new BlockPos(spot.getX(),top+1,spot.getZ());
            if(near()) dive();
            else flight().flyTo(landing);
        }
        private BlockPos position0() {return blockPosition();}
        /** On the ground within three blocks of the spot and no more than three off the water surface: it goes down from here. */
        private boolean near() {
            double dx=spot.getX()+.5-getX(),dz=spot.getZ()+.5-getZ();
            return !flying()&&dx*dx+dz*dz<=9&&Math.abs(top+1-getY())<=3;
        }
        private void dive() {
            bedActive=true;mode=Mode.DOWN;
            if(flying()) flight().stop();
            setDeltaMovement(Vec3.ZERO);
        }

        @Override public void tick() {
            if(over) return;
            if(!canContinueToUse()) {stop();return;}
            long now=level().getGameTime();
            if(mode!=Mode.UP&&(!level().hasChunkAt(spot)||!water(new BlockPos(spot.getX(),top,spot.getZ()))
                    ||tickCount%20==0&&!Spots.Claims.of(level()).refresh(spot,DipperForage.CLAIM,getUUID(),now))) {
                stop();return;
            }
            switch(mode) {
                case FLY_IN->{
                    if(++wait>300) {over=true;return;}
                    if(near()) dive();
                    else if(!flying()&&wait>40) flight().flyTo(landing);
                }
                case DOWN->{
                    stepTo(spot.getX()+.5,spot.getZ()+.5,DIVE_SPEED,DIVE_SPEED);
                    sync(Math.clamp((float)((top+1-getY())/Math.max(.5,top+1-bedY())),0F,1F)*.9F);
                    if(Math.abs(getY()-bedY())<.05) {mode=Mode.WALK;left=DipperForage.walkTicks(random);sync(1F);}
                }
                case WALK->{
                    if(--left<=0) {mode=Mode.UP;return;}
                    double dx=spot.getX()+.5-getX(),dz=spot.getZ()+.5-getZ();
                    boolean arrived=dx*dx+dz*dz<.12;
                    if(probeUntil>tickCount) {
                        var bed=arrived?probeSite(now):null;
                        if(bed==null||(gravel!=null&&bed!=gravel))stop();
                        else if(gravel!=null&&probeUntil-tickCount==PROBE_TICKS) {
                            if(shallowGravel(bed))level().broadcastEntityEvent(Dipper.this,BED_PROBE);
                            else probeUntil=tickCount;
                        }
                        return;
                    }
                    if(arrived) {
                        // One stop per walk, even when the next claim is this same patch.
                        var bed=probeUntil==0&&left>=PROBE_TICKS?probeSite(now):null;
                        if(bed!=null) {
                            if(timeForPair(left)&&shallowGravel(bed))gravel=bed;
                            probeUntil=tickCount+PROBE_TICKS+(gravel==null?0:SECOND_DIP);
                            level().broadcastEntityEvent(Dipper.this,BED_PROBE);
                        } else nextSpot(now);
                        return;
                    }
                    stepTo(spot.getX()+.5,spot.getZ()+.5,WALK_SPEED,DIVE_SPEED);
                    // a cell that is no longer water here (the bank): back up
                    if(!water(blockPosition())) mode=Mode.UP;
                }
                case UP->{
                    sync(Math.clamp((float)((top+1.2-getY())/Math.max(.5,top+1.2-bedY())),0F,1F)*.9F);
                    setDeltaMovement(Vec3.ZERO);
                    setPos(getX(),getY()+DIVE_SPEED,getZ());
                    if(getY()>=top+1.0) {
                        bedActive=false;sync(0F);
                        if(home!=null) flight().flyTo(home);
                        over=true;
                    }
                }
            }
        }
        // Only at contact and at the follow-up. probeSite already checked the loaded, wet column.
        private boolean shallowGravel(BlockState bed) {
            if(!bed.is(PANNABLE))return false;
            var floor=blockPosition().below();
            return Dipper.shallowGravel(BuiltInRegistries.BLOCK.getKey(bed.getBlock()),PanAction.waterAbove(n->water(floor.above(n))));
        }
        private BlockState probeSite(long now) {
            var feet=blockPosition();
            if(isNoAi()||getY()-feet.getY()>=.05||!level().hasChunkAt(feet)||!water(feet)
                    ||!level().getBlockState(feet).getCollisionShape(level(),feet).isEmpty())return null;
            var floor=feet.below();
            var bed=level().getBlockState(floor);
            return bed.isFaceSturdy(level(),floor,Direction.UP)
                    &&Spots.Claims.of(level()).refresh(spot,DipperForage.CLAIM,getUUID(),now)?bed:null;
        }
        /** The next spot of the walk: another claim from the held columns; none free ends the walk. */
        private void nextSpot(long now) {
            var old=spot;
            var next=DipperForage.claim(Spots.Claims.of(level()),getUUID(),forage.columns(),blockPosition(),random,now);
            // A bird can pick its own cell again. In that case the renewed claim is the same claim.
            if(old!=null&&!old.equals(next)) Spots.Claims.of(level()).release(old,DipperForage.CLAIM,getUUID());
            spot=null;
            if(next==null) {mode=Mode.UP;return;}
            int t=level().hasChunkAt(next)?waterTop(level(),next.getX(),next.getY(),next.getZ()):Integer.MIN_VALUE;
            if(t==Integer.MIN_VALUE||Double.isNaN(bedFeet(level(),next.getX(),t,next.getZ()))) {Spots.Claims.of(level()).release(next,DipperForage.CLAIM,getUUID());mode=Mode.UP;return;}
            spot=next;top=t;
        }
        private double bedY() {
            int t=waterTop(level(),(int)Math.floor(getX()),(int)Math.floor(getY()),(int)Math.floor(getZ()));
            if(t==Integer.MIN_VALUE) return getY();
            double feet=bedFeet(level(),(int)Math.floor(getX()),t,(int)Math.floor(getZ()));
            return Double.isNaN(feet)?getY():feet;
        }
        /** One step toward a point along the bed at {@code speed} blocks a tick, and down or up toward the bed at {@code vertical}. */
        private void stepTo(double tx,double tz,double speed,double vertical) {
            double dx=tx-getX(),dz=tz-getZ(),d=Math.hypot(dx,dz);
            double nx=getX(),nz=getZ();
            if(d>1e-4) {double s=Math.min(speed,d)/d;nx+=dx*s;nz+=dz*s;}
            double bed=bedFeet(level(),Mth.floor(nx),top,Mth.floor(nz));
            double ny=getY();
            if(!Double.isNaN(bed)) ny=ny>bed?Math.max(bed,ny-vertical):Math.min(bed,ny+vertical);
            if(d>1e-3) {setYRot((float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90F);yBodyRot=getYRot();yHeadRot=getYRot();}
            setDeltaMovement(Vec3.ZERO);
            setPos(nx,ny,nz);
            fallDistance=0;
        }
        @Override public void stop() {
            if(home==null) return;
            over=true;
            if(flying()&&approaching()) flight().stop();
            if(spot!=null) Spots.Claims.of(level()).release(spot,DipperForage.CLAIM,getUUID());
            if(bedActive) {bedActive=false;if(ready()&&!flying()) flight().flyTo(home);}
            sync(0F);
            spot=home=landing=null;gravel=null;
            restUntil=tickCount+restIn(random);
        }
    }

    /** No physics while it walks the bed: it is moved by the goal alone. */
    @Override public void travel(Vec3 input) {
        if(bedActive) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return bedActive?0:super.getDefaultGravity();}
    @Override public boolean isPushedByFluid() {return !bedActive&&super.isPushedByFluid();}

    /** A chick free of its nest but not yet grown walks about, close to the ground. */
    private final class FledglingGoal extends WaterAvoidingRandomStrollGoal {
        FledglingGoal() {super(Dipper.this,.7);}
        @Override public boolean canUse() {return isBaby()&&pinPoint()==null&&super.canUse();}
        @Override public boolean canContinueToUse() {return isBaby()&&pinPoint()==null&&super.canContinueToUse();}
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            if(!isBaby()) {
                if(crossing==null)crossing=new Crossing();
                crossing.tick(flightPhase()!=BirdFlight.Phase.GROUNDED,under(),motion.launch);
            }
            if(probeAt>=0&&(tickCount-probeAt>=PROBE_TICKS||under()<1||flying()||isBaby()))probeAt=-1;
            return;
        }
        tickOwn();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        setDisplay(life.displaying()?1F:0F);
        long clock=level().getDefaultClockTime();
        if(perchAct()==Act.SING&&actTicks()==2) song();
        boolean landed=perched()&&!wasPerched;
        wasPerched=perched();
        boolean scan=DipperRedd.due(tickCount,getId(),reddAfter);
        boolean due=tickCount>=songAt&&songHours(clock)&&!isBaby()&&!nestBusy()&&!flying()&&!bedActive;
        if(due&&perched()&&perchAct()==Act.NONE&&mind().fear()<.2F) {
            setAct(Act.SING);
            songAt=tickCount+songIn(random);
        } else if((landed||scan)&&level() instanceof ServerLevel server
                &&perched()&&onGround()&&perchAct()==Act.NONE&&!isBaby()&&!flying()&&!bedActive&&!nestBusy()
                &&getTarget()==null&&!isPassenger()&&!isInWater()&&!isNoAi()&&isAlive()&&hurtTime==0&&mind().fear()<.2F
                &&!life.displaying()&&songHours(clock)) {
            var eye=getEyePosition();
            var wake=scan?DipperRedd.find(server,eye):null;
            // Recheck actual footing after the approach. A salmon wake takes priority.
            if(wake==null&&landed&&!hovering()&&under()==0) {
                var stone=blockPosition().below();
                if(new PerchFinder.LevelSite(server).kind(stone)!=PerchFinder.Kind.ROCK_TOP)return;
                var edge=riffleEdge(server,stone,forage);
                if(edge==null)return;
                getLookControl().setLookAt(edge.getX()+.5,edge.getY()+1,edge.getZ()+.5);
                setAct(Act.BOB);
                return;
            }
            if(wake==null)return;
            reddAfter=tickCount+DipperRedd.REST;
            float yaw=DipperRedd.heading(eye,wake);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            setAct(Act.BOB);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.FISHING,wake.x,wake.y,wake.z,3,.12,0,.12,.015);
        }
    }
    void setSongAtForTest(int at) {songAt=at;}

    // ---------------------------------------------------------------- the nest

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public AgeableMob chick() {return DipperContent.DIPPER.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean needsMate() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public SoundEvent callSound() {return songSound();}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        // the forage columns are found ONCE, here (a chick finds none: it never forages)
        if(level.getLevel() instanceof ServerLevel server&&!isBaby()) acquireForage(server);
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    /** A stocked dipper carries the stock tag too: {@code NestingGoal} then lays no nest (a stocked animal writes no block) and its young inherit it. */
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&stocked&&!SmallFaunaStock.persistent(this)&&server.getNearestPlayer(this,FAR)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public void remove(Entity.RemovalReason reason) {
        if(level()!=null&&!level().isClientSide()) {
            // a walk cut short gives its spot back
            var claims=Spots.Claims.of(level());
            if(forage!=null) for(var s:DipperForage.spots(forage.columns())) claims.release(s,DipperForage.CLAIM,getUUID());
        }
        super.remove(reason);
    }

    // ---------------------------------------------------------------- the voices: the song carries 24 blocks; hurt and death stay vanilla

    static SoundEvent songSound() {return WildlifeSounds.DIPPER_SONG;}
    private void song() {
        if(!level().isClientSide()) playSound(songSound(),SONG_VOLUME,1F+random.nextFloat()*.07F);
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.DIPPER_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.DIPPER_DEATH;}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return isBaby()?1.13F:.97F+random.nextFloat()*.08F;}

    // ---------------------------------------------------------------- saved

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        life.load(input);
    }
}
