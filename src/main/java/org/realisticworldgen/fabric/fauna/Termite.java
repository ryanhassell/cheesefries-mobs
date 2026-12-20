package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.PlanetGlobalWeather;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.TermiteLife;
import org.realisticworldgen.fabric.TermiteNestBlockEntity;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.Noise;

import java.util.UUID;

/** TM-M1, TM-M2, TERMITE-OVERHAUL 3A.3 and 3A.4. A TERMITE BODY: a baby bee's size, walking out of a nest's mouth on a short sortie and home again.
 *  A {@code Mob} with NO goals and NO path navigation: the walk is {@link TermiteWalk.Plan} steered by
 *  {@code MoveControl.setWantedPosition}, a straight leg over ground it has read at most three times (3A.3 "Cheap").
 *
 *  A body is NEVER SAVED ({@link #shouldBeSaved}): a chunk unloading or a restart returns it to the nest for free, with {@code workers}
 *  unchanged. Only a KILL costs a worker ({@link #die}); going home, being unloaded or digging in cost none. Every nest lookup checks
 *  the chunk is loaded first ({@link Home#loaded}), because a plain {@code getBlockEntity} on an unloaded chunk can force a synchronous
 *  load. A body with no nest, as from {@code /summon}, is gone at its first check with no count changed (the hummingbird rule).
 *
 *  Every {@link TermiteWalk#CHECK} ticks it asks (3A.3): the hour, a player within {@link TermiteWalk#PLAYER_NEAR} who is not a
 *  spectator, its nest still there with its chunk loaded, and the rain at its own position.
 *
 *  TM-M2: a SOLDIER ({@link #soldier}) is a body a breach sent out or turned. It fights per {@link TermiteAlarm.Fight} for 300 ticks at
 *  1.5 x the walk, nips the player who broke the block once ({@code doHurtTarget}: 1 damage, no effect, scaled by vanilla's difficulty
 *  rule in {@code Player.hurtServer}), then goes home alive. A fight ignores the hour, the rain and a nest that is gone. An EATER (a
 *  mob in the tag {@code realistic_worldgen:eats_termites}) within 1.5 takes a body 1 time in 4 at the 20-tick check. */
public final class Termite extends Mob {
    /** Head down: the pause at the end of a leg (the client draws it). */
    private static final EntityDataAccessor<Boolean> FEEDING=SynchedEntityData.defineId(Termite.class,EntityDataSerializers.BOOLEAN);
    /** TM-M2: a soldier, drawn in the alarm skin (dark head, black jaw tips), as vanilla's angry bee has its own texture. */
    private static final EntityDataAccessor<Boolean> SOLDIER=SynchedEntityData.defineId(Termite.class,EntityDataSerializers.BOOLEAN);

    /** One body in six is a young one, by its id: paler, the same model at the same size. A pure function of the id. */
    public static boolean youngOf(UUID id) {return Math.floorMod(Noise.mix(id.getLeastSignificantBits()^0x7E2A11L),6L)==0;}

    /** A released worker has a nest and door. A natural forager returns to its opening in bare soil.
     *  Only workers from a block entity affect the nest's population. */
    private BlockPos nest;
    private BlockPos soilOpening;
    private Direction door;
    private TermiteWalk.Plan plan;
    /** For the tests: ground reads made in all, path navigation calls (never any), and the checks that ran. */
    public int groundReads,checks;
    private boolean finished;

    public Termite(EntityType<? extends Termite> type,Level level) {super(type,level);}

    /** MAX_HEALTH 1; ATTACK_DAMAGE 1 (since {@code doHurtTarget} reads it, for TM-M2's nip); MOVEMENT_SPEED .12 (about .031 blocks a
     *  tick); STEP_HEIGHT 1 so a one-block rise is climbed and not hopped. */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1.0).add(Attributes.MOVEMENT_SPEED,.12)
                .add(Attributes.ATTACK_DAMAGE,1.0).add(Attributes.STEP_HEIGHT,1.0).add(Attributes.FOLLOW_RANGE,8.0);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FEEDING,false);
        data.define(SOLDIER,false);
    }

    // ---------------------------------------------------------------- what it is

    public boolean feeding() {return entityData.get(FEEDING);}
    /** TM-I2, the CLIENT's eased head-down pause (0 to 1) and last tick's, for the renderer: the synched {@link #feeding} flag is a
     *  boolean, and a head that snapped down would show at two blocks. Never read on the server. */
    public float bow,bowO;
    /** The easing step of {@link #bow}: a third of the way to the flag a tick, a pause taking about 8 ticks to show. */
    public static final float BOW_EASE=.3F;
    /** One easing step, pure. */
    public static float easeBow(float bow,boolean feeding) {return bow+((feeding?1F:0F)-bow)*BOW_EASE;}
    @Override public void tick() {
        super.tick();
        if(level().isClientSide()) {bowO=bow;bow=easeBow(bow,feeding());}
    }
    public boolean young() {return youngOf(getUUID());}
    /** The alarm skin: a breach sent it out or turned it. Stays true until it is gone. */
    public boolean soldier() {return entityData.get(SOLDIER);}
    /** Fighting now (the 300 ticks have not run out and the nip has not been given). */
    public boolean fighting() {return fight!=null;}
    public TermiteAlarm.Fight fight() {return fight;}
    public UUID target() {return target;}
    /** For the tests: nips given. */
    public int nips;
    private TermiteAlarm.Fight fight;
    private UUID target;

    /** Turns this body soldier about a breach: it goes for {@code who} (null: an animal's tear, it mills and nips nothing). */
    public void soldier(Vec3 breach,UUID who) {
        fight=new TermiteAlarm.Fight(breach.x,breach.y,breach.z,who!=null);
        target=who;
        entityData.set(SOLDIER,true);
    }
    public BlockPos nest() {return nest;}
    public Direction door() {return door;}
    public TermiteWalk.Plan plan() {return plan;}
    public boolean finished() {return finished;}

    /** Called by whatever released it: the nest block it came out of and the face it came out of. */
    public void setNest(BlockPos nest,Direction door) {
        this.nest=nest;this.door=door;
        soilOpening=null;
        this.plan=null;
    }
    void forageFrom(BlockPos pos) {
        soilOpening=pos.immutable();
    }
    /** The centre of the nest's open face: where it came out and where it goes home to. */
    public static Vec3 mouthOf(BlockPos nest,Direction door) {
        return new Vec3(nest.getX()+.5+door.getStepX(),nest.getY(),nest.getZ()+.5+door.getStepZ());
    }

    // ---------------------------------------------------------------- a body with no pushing, no leash, no save

    @Override public boolean isPushable() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() {return false;}
    /** NEVER SAVED: a reload clears them, and the nest's count is unchanged. */
    @Override public boolean shouldBeSaved() {return false;}
    @Override public boolean removeWhenFarAway(double distanceSqr) {return true;}
    @Override public boolean isPersistenceRequired() {return false;}
    @Override public boolean shouldDropExperience() {return false;}
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
    /** Quiet: vanilla's silverfish for a hurt and a death; no voice, no footsteps, no vibrations. */
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.TERMITE_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.TERMITE_DEATH;}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}

    /** No path navigation is ever asked for: a counting one, so a test can say none was. */
    public int navigationCalls;
    @Override protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this,level) {
            @Override public boolean moveTo(double x,double y,double z,double speed) {navigationCalls++;return super.moveTo(x,y,z,speed);}
            @Override public boolean moveTo(net.minecraft.world.entity.Entity entity,double speed) {navigationCalls++;return super.moveTo(entity,speed);}
            @Override public net.minecraft.world.level.pathfinder.Path createPath(BlockPos target,int reach) {navigationCalls++;return super.createPath(target,reach);}
        };
    }

    // ---------------------------------------------------------------- what the world is, to a body

    /** What a body asks of the world, over a seam so a test counts the asks and needs no real chunk. */
    public interface Home {
        long now();
        /** The day's clock ({@code getDefaultClockTime()}), for the hours table. */
        long clock();
        /** Rain or snow over a position ({@link PlanetGlobalWeather#precipitatingOver}, which answers for a column with no roof test). */
        boolean raining(BlockPos at);
        /** A player who is not a spectator within {@code range} of the point. */
        boolean playerNear(Vec3 at,double range);
        /** Whether the chunk holding a block is loaded: asked BEFORE {@link #nestAt}, always. */
        boolean loaded(BlockPos at);
        /** The nest's block entity, or null if the block is gone. Only ever asked of a loaded chunk. */
        TermiteNestBlockEntity nestAt(BlockPos at);
        /** Blocks, for the ground reads. */
        BlockGetter blocks();
        /** The small burst of the mound's own block, at a point (the pop is hidden). */
        void burst(Vec3 at);
        /** Takes a finished body out of the world (the level discards it). */
        void remove(Termite body);
        /** TM-M2: where the player a soldier is after stands ({x,y,z}), or null when it is gone, dead or a spectator. */
        default double[] playerAt(UUID who) {return null;}
        /** TM-M2: the nip itself, to a player in reach; whether it landed. */
        default boolean nip(Termite body,UUID who) {return false;}
        /** TM-M2: a mob of the tag eats_termites (other than the pangolin and the anteater, which eat through their feed) within
         *  {@code range} of the point. */
        default boolean eaterNear(Vec3 at,double range) {return false;}
        /** TM-M2: the eating sound at a point. */
        default void eaten(Vec3 at) {}
    }

    /** {@link Home} over a server level. */
    public record LevelHome(ServerLevel level) implements Home {
        @Override public long now() {return level.getGameTime();}
        @Override public long clock() {return level.getDefaultClockTime();}
        @Override public boolean raining(BlockPos at) {return PlanetGlobalWeather.precipitatingOver(level,at);}
        @Override public boolean playerNear(Vec3 at,double range) {
            return level.getNearestPlayer(at.x,at.y,at.z,range,EntitySelector.NO_SPECTATORS)!=null;
        }
        @Override public boolean loaded(BlockPos at) {return level.hasChunkAt(at);}
        @Override public TermiteNestBlockEntity nestAt(BlockPos at) {
            return level.getBlockEntity(at) instanceof TermiteNestBlockEntity be?be:null;
        }
        @Override public BlockGetter blocks() {return level;}
        @Override public void remove(Termite body) {body.discard();}
        @Override public double[] playerAt(UUID who) {
            var p=level.getPlayerByUUID(who);
            if(p==null||!p.isAlive()||p.isSpectator()) return null;
            return new double[]{p.getX(),p.getY(),p.getZ()};
        }
        @Override public boolean nip(Termite body,UUID who) {
            var p=level.getPlayerByUUID(who);
            if(p==null||!p.isAlive()||p.isSpectator()) return false;
            body.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
            return body.doHurtTarget(level,p);
        }
        @Override public boolean eaterNear(Vec3 at,double range) {
            var box=new net.minecraft.world.phys.AABB(at.x-range,at.y-range,at.z-range,at.x+range,at.y+range,at.z+range);
            return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,box,e->
                    e.isAlive()&&eatsByStanding(e.getType(),t->e.typeHolder().is(EATS_TERMITES))
                            &&e.getBoundingBox().distanceToSqr(at)<=range*range).isEmpty();
        }
        @Override public void eaten(Vec3 at) {
            level.playSound(null,at.x,at.y,at.z,WildlifeSounds.TERMITE_CHEW,SoundSource.NEUTRAL,.5F,1.4F);
        }
        @Override public void burst(Vec3 at) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,WorldgenContent.TERMITE_MOUND.defaultBlockState()),
                    at.x,at.y+.1,at.z,5,.12,.06,.12,.02);
        }
    }

    /** The mobs that eat a termite they stand beside. The pangolin and the giant anteater are in it too, but eat through their feed
     *  (one body within 3 on each fed), not by standing near. */
    public static final TagKey<EntityType<?>> EATS_TERMITES=TagKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"eats_termites"));
    /** Whether a mob of this type eats a body it stands beside: it is in the tag ({@code inTag}) and is not the pangolin or the giant
     *  anteater, which take one body on each feed instead. */
    public static boolean eatsByStanding(EntityType<?> type,java.util.function.Predicate<EntityType<?>> inTag) {
        return inTag.test(type)&&type!=SavannaLife.PANGOLIN&&type!=SavannaLife.GIANT_ANTEATER;
    }

    /** What a check decides. EATEN: a mob of the tag took it (one worker fewer). */
    public enum Verdict {STAY,HOME,DIG_IN,EATEN}

    /** The slow check (every {@link TermiteWalk#CHECK} ticks), over a {@link Home}. DIG_IN is gone with no count changed. */
    public Verdict check(Home home) {
        checks++;
        if(soilOpening==null) {
            if(nest==null||!home.playerNear(position(),TermiteWalk.PLAYER_NEAR)||!home.loaded(nest))return Verdict.DIG_IN;
        } else if(!home.loaded(soilOpening))return Verdict.DIG_IN;
        if(home.eaterNear(position(),TermiteAlarm.EAT_RANGE)&&random.nextInt(TermiteAlarm.EAT_ONE_IN)==0) return Verdict.EATEN;
        if(fight!=null) return Verdict.STAY;                                    // a breach ignores the hour, the rain and a nest that is gone
        if(nest!=null&&home.nestAt(nest)==null) return Verdict.HOME;
        boolean rain=soilOpening!=null?level().isRainingAt(blockPosition()):home.raining(blockPosition());
        if(!TermiteWalk.mayForage(home.clock(),rain)) return Verdict.HOME;
        return Verdict.STAY;
    }
    /** Killed (not went home, not unloaded, not dug in): one worker fewer, saved. The chunk is checked loaded first; a death in an
     *  unloaded chunk is forgiven. */
    public void killed(Home home) {
        if(nest==null||!home.loaded(nest)) return;
        var be=home.nestAt(nest);
        if(be!=null) be.kill(home.now());
    }
    /** Eaten by a mob (the tag's, or a pangolin's or anteater's feed): one worker fewer, saved; the body is gone and the sound plays. */
    public void eatenBy(Home home) {
        if(finished) return;
        finished=true;
        killed(home);
        home.eaten(position());
        home.remove(this);
    }
    @Override public void die(DamageSource source) {
        super.die(source);
        if(level() instanceof ServerLevel server&&!finished) killed(new LevelHome(server));
    }

    // ---------------------------------------------------------------- the server step

    /** The ground at an end, read once per call: the height to stand at, or NaN. Refuses water, a drop over
     *  {@link TermiteWalk#MAX_DROP}, a wall (a rise over the step height) and an end on the mound's family. */
    public static double surface(BlockGetter blocks,double x,double z,double fromY) {
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z),y0=(int)Math.floor(fromY+1e-4);
        var cursor=new BlockPos.MutableBlockPos();
        // Head room first: the cell above the one it stands in, and the one it would stand in.
        if(solid(blocks,cursor.set(bx,y0+1,bz))) return Double.NaN;
        // drop 0: the cell it stands in is solid (a rise of one, climbed); 1: level ground below; 1 + MAX_DROP: the deepest it will step down to.
        for(int drop=0;drop<=TermiteWalk.MAX_DROP+1;drop++) {
            cursor.set(bx,y0-drop,bz);
            var state=blocks.getBlockState(cursor);
            if(!state.getFluidState().isEmpty()) return Double.NaN;
            if(solid(blocks,cursor)) {
                if(TermiteLife.family(state)) return Double.NaN;
                double top=cursor.getY()+state.getCollisionShape(blocks,cursor).max(Direction.Axis.Y);
                if(top-fromY>1.0) return Double.NaN;
                if(!blocks.getFluidState(cursor.above()).isEmpty()) return Double.NaN;
                return top;
            }
        }
        return Double.NaN;
    }
    private static boolean solid(BlockGetter blocks,BlockPos pos) {
        return !blocks.getBlockState(pos).getCollisionShape(blocks,pos).isEmpty();
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        step(home!=null?home:new LevelHome(level));
    }

    /** One server tick over a {@link Home}: the life limit, the slow check, the walk. Public so a test drives it without a level's tick. */
    public void step(Home home) {
        if(finished||walkOnly) return;
        if(tickCount>=TermiteWalk.LIFE) {finish(home,false);return;}
        if(nest==null&&soilOpening==null) {finish(home,false);return;}
        if(plan==null) {
            var mouth=soilOpening!=null?Vec3.atBottomCenterOf(soilOpening):mouthOf(nest,door==null?Direction.NORTH:door);
            plan=new TermiteWalk.Plan(mouth.x,mouth.y,mouth.z,Noise.mix(getUUID().getLeastSignificantBits()),random);
        }
        if(tickCount%TermiteWalk.CHECK==0||tickCount==0) {
            switch(check(home)) {
                case DIG_IN -> {finish(home,false);return;}
                case EATEN -> {eatenBy(home);return;}
                case HOME -> plan.goHome();
                case STAY -> {}
            }
        }
        TermiteWalk.Ground ground=(x,z,fromY)->{
            if(soilOpening!=null&&!home.loaded(BlockPos.containing(x,fromY,z)))return Double.NaN;
            groundReads++;
            return surface(home.blocks(),x,z,fromY);
        };
        double speed=1.0;
        TermiteWalk.Target steer;
        if(fight!=null) {
            speed=TermiteAlarm.SPEED_FACTOR;
            double[] who=target==null?null:home.playerAt(target);
            steer=fight.tick(getX(),getY(),getZ(),who,ground,random);
            if(fight.contact()&&target!=null&&home.nip(this,target)) {nips++;fight.nipped();}
            if(fight.over()) {fight=null;plan.goHome();}
            entityData.set(FEEDING,false);
        } else {
            steer=plan.tick(getX(),getY(),getZ(),ground,random);
            if(plan.gone()) {finish(home,plan.arrived());return;}
            entityData.set(FEEDING,plan.feeding());
        }
        if(steer==null) getMoveControl().setWait();
        else getMoveControl().setWantedPosition(steer.x(),steer.y(),steer.z(),speed);
    }

    /** A test seam: the world this body asks, instead of the level it is in. Null (the default) is the level. */
    private Home home;
    private boolean walkOnly;
    /** A test seam: the step does nothing, so a test can steer the body with its MoveControl and watch what the physics does. */
    public void walkOnly() {walkOnly=true;}
    public void useHome(Home home) {this.home=home;}

    /** Gone. Home through the mouth ({@code arrived}): the nest rests {@link TermiteWalk#NEST_REST} ticks, and a burst marks it.
     *  Dug in where it stood: nothing changes. Either way no count changes. */
    public void finish(Home home,boolean arrived) {
        if(finished) return;
        finished=true;
        if(arrived) {
            home.burst(position());
            if(nest!=null&&home.loaded(nest)) {
                var be=home.nestAt(nest);
                if(be!=null) be.restUntil(home.now()+TermiteWalk.NEST_REST);
            }
        } else if(nest!=null) home.burst(position());
        home.remove(this);
    }
}
