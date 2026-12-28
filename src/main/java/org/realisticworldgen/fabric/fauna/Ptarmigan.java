package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;
import org.realisticworldgen.fabric.SurfaceSnowBlock;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.LooseFlock;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.WildlifeGround;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.season.SeasonRules;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCoat;

import java.util.EnumSet;
import java.util.UUID;

/** SMALL FAUNA 2.13 (SF2-19). THE PTARMIGAN: the grouse of the tundra and the high fells. Brown-mottled in summer, white in winter (white
 *  wings all year), it walks and freezes rather than flies, bursts up at your feet with whirring wings and glides away; in winter it roosts
 *  in the snow and keeps in small loose flocks; males display-fly in spring. A {@link PerchBird} that walks.
 *
 *  <ul>
 *  <li>WALK and PECK ({@link GroundStroll}): a slow walk of 2 to 4 steps and a browse (cosmetic) on grass, moss, gravel, rock and snow.</li>
 *  <li>FREEZE ({@link FreezeGoal}): a player within {@link #FREEZE_AT} (and past the flush distance): still and low ({@link #crouch}); a hen
 *      with chicks freezes the chicks with her ({@code Brood.HEN_FREEZE}).</li>
 *  <li>FLUSH at {@link #FLUSH} (3; half when sneaking): the whirring take-off ({@code ptarmigan.flush}) and a flight of about 14 blocks and a
 *      glide down (the base's flush).</li>
 *  <li>FLOCK in winter: {@link LooseFlock} (no leader to follow), keeping to the loose slots round a drifting point.</li>
 *  <li>SNOW ROOST: a winter night, standing on snow, it sinks {@link #ROOST_DEPTH} into the snow ({@link #roost()}: the renderer lowers it;
 *      no block changes), and only on snow ({@link #roostsOn}).</li>
 *  <li>DISPLAY (a male, in the breeding season): it rises 4 to 6 blocks and glides down with a croak ({@link DisplayGoal}), and the courtship
 *      display of the base's pairing is this flight.</li>
 *  <li>COAT: {@link SeasonCoat} on the rabbit's rule, read every {@link #COAT_EVERY} ticks per bird, a discrete {@link SkinStates} swap
 *      (SUMMER, MOULT, WINTER); a cell whose coldest daily mean is not below freezing keeps SUMMER.</li></ul>
 *
 *  Nest: a feather-lined scrape on tundra ground, four blotched buff eggs; the hen sits tight; PRECOCIAL chicks follow her in slots
 *  ({@link Brood.FollowGoal}) and crouch when she freezes. Eats: nothing in the mod (browse). Drops: feather 0-2, raw chicken 1.
 *  Contract: {@code skin}, {@code crouched} (the base's crouch flag: a freeze, a sit), {@code roost}, {@code male}. */
public final class Ptarmigan extends PerchBird implements SmallFauna, ShinyCharm.FreshFieldHost {
    /** BN 2.2: a scrape on the ground, four buff blotched eggs, PRECOCIAL chicks; the male's display is the flight. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(BirdNestBlock.Kind.SCRAPE,BirdBehaviour.ALONE,4,4,220,4200,6000,4,6,
            BirdEggs.Species.PTARMIGAN,false)
            .lived(new BirdRoutine.Routine(2,1,1,3,2,1.5,0,2,1.2,1.5,0),Courtship.Display.FLIGHT,10,BirdBehaviour.Young.PRECOCIAL);

    public static final double SPEED=.2,HEALTH=8;
    /** Flushes at 3 blocks (1.5 sneaking); freezes inside 8. */
    public static final double FLUSH=3,FREEZE_AT=8;
    /** The coat is read this often per bird. */
    public static final int COAT_EVERY=1200;
    /** The roost sinks the bird this much into the snow (0..1 of the body's depth; the renderer lowers it). */
    public static final float ROOST_DEPTH=.6F;
    /** A display rises 4 to 6 blocks. */
    public static final int RISE_LEAST=4,RISE_MOST=6;
    /** A slow walk: 2 to 4 steps at .8, a browse of 30 to 80 ticks, a bout of 200 to 500 and a rest after it. */
    public static final GroundStroll.Gait GAIT=new GroundStroll.Gait(.8,2,4,30,80,200,500,200,700);
    public static final byte CLAIM_ROOST=57;

    private static final EntityDataAccessor<Byte> SKIN=SkinStates.define(Ptarmigan.class);
    private static final EntityDataAccessor<Byte> ROOST=SynchedEntityData.defineId(Ptarmigan.class,net.minecraft.network.syncher.EntityDataSerializers.BYTE);

    private boolean freshCoat=true;
    private boolean roosting,freezing,displayHeld,stocked;
    private BlockPos bathAt;
    private int bathTicks,lastActTicks;
    /** The pair, the sex and the courtship act (BirdLife), as every program-2 card wires its own (Robin is the pattern). */
    private final BirdLife life=new BirdLife(getUUID());
    /** Client only, eased. */
    public float roostO,roostEased;
    /** Client only, eased: how far it is in the air, and how low it lies (the freeze, a sit). */
    public float flyO,flyEased,crouchO,crouchEased;

    public Ptarmigan(EntityType<? extends Ptarmigan> type,Level level) {super(type,level,1.5,.13,.07);}
    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(HEALTH,SPEED);}

    @Override protected Mind.Profile profile() {return Minds.PTARMIGAN;}
    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LOG_TOP);}
    @Override protected double flushDistance() {return FLUSH;}
    /** It browses, preens, and takes a snow bath (DUST); it does not sing or drink from a perch. */
    @Override protected int actWeight(Act act) {
        return switch(act) {
            case PECK->4;
            case PREEN->2;
            case DUST->canBathe()&&standingOnSnow()?1:0;
            case STRETCH->1;
            default->0;
        };
    }

    /** SF2-19 / A7. Only surface snow. Powder snow is a sinking hazard, not a bath. */
    static boolean bathSurface(LevelReader level,BlockPos feet) {
        return snowAt(level,feet);
    }
    private boolean canBathe() {
        return isAlive()&&!isBaby()&&onGround()&&!isInWater()&&!isPassenger()&&!isVehicle()&&getLeashData()==null
                &&hurtTime==0&&!flying()&&!nestBusy()&&!crouching()&&!freezing&&!roosting&&!displayHeld&&!courting()
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0004
                &&!night(level().getDefaultClockTime());
    }
    @Override protected void setAct(Act act) {
        super.setAct(act);
        bathAt=act==Act.DUST?blockPosition():null;
    }
    /** The shared perch clock keeps ticking even if another goal takes over the bird. */
    void bathStep() {
        if(bathAt==null) return;
        if(perchAct()!=Act.DUST) {bathAt=null;return;}
        int age=actTicks();
        // Check the bird every tick, the supporting snow on entry and every eight ticks including both shakes.
        if(age>=Act.DUST.ticks||!bathAt.equals(blockPosition())||!canBathe()
                ||((age==1||age%8==0)&&!standingOnSnow())) {
            setAct(Act.NONE);
            return;
        }
        if((age==16||age==40)&&level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.14,getZ(),4,.19,.055,.19,.018);
    }
    public float bathTime(float partial) {
        return bathTicks==0?0:bathTicks+partial;
    }
    /** Two short, opposite rolls. The snow lifts as each wing pushes down. */
    public static float bathRoll(float age) {
        float d=age<28?age-16:age-40;
        if(Math.abs(d)>=8) return 0;
        float wave=Mth.cos(d*Mth.PI/16);
        return (age<28?1:-1)*wave*wave;
    }
    @Override protected void flushed() {cry("ptarmigan","flush",flushSound(),.7F,.8F);}

    // ---------------------------------------------------------------- the coat

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(ROOST,(byte)0);
    }
    /** The coat it wears (a discrete skin state; the renderer swaps the whole skin). */
    public SeasonCoat.Coat coat() {return SkinStates.get(entityData,SKIN,SeasonCoat.Coat.values());}
    /** One independent lifetime draw. The synced native coat still controls when it shows. */
    boolean summerAdult() {return !isBaby()&&coat()==SeasonCoat.Coat.SUMMER;}

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** The coat for a local phase, the cell's coldest daily mean and a bird's identity bits: the rabbit's rule with a moult band. */
    public static SeasonCoat.Coat coatNow(double localPhase,double coldestDailyMeanC,long identityBits) {
        return SeasonCoat.coatFor(localPhase,coldestDailyMeanC,identityBits);
    }
    /** Reads the coat where the bird stands (the seasons off or no planet: SUMMER). */
    private void readCoat() {
        var next=SeasonCoat.Coat.SUMMER;
        if(level() instanceof ServerLevel server&&Seasons.serviceEnabled()&&SeasonRules.effectsEnabled(server.getServer())) {
            var model=MobSpawns.planet(server);
            if(model!=null) {
                var air=FaunaClimate.at(server,blockPosition());
                next=coatNow(air.localPhase(),FaunaClimate.coldestDailyMean(server,model,blockPosition()),getUUID().getLeastSignificantBits());
            }
        }
        SkinStates.set(entityData,SKIN,next,SeasonCoat.Coat.values());
    }
    /** 0..1: how far into the snow it has sunk. */
    public float roost() {return level().isClientSide()?roostEased:entityData.get(ROOST)/100F;}
    /** The roost, interpolated for the renderer. */
    public float roost(float partial) {return Mth.lerp(partial,roostO,roostEased);}
    /** 0..1: how far it is in the air, eased (client), for the renderer. */
    public float fly(float partial) {return Mth.lerp(partial,flyO,flyEased);}
    /** 0..1: how low it lies, eased (client), for the renderer. */
    public float crouchAmount(float partial) {return Mth.lerp(partial,crouchO,crouchEased);}

    /** It roosts only on snow, only by night, only in a winter or moulting coat. */
    public static boolean roostsOn(boolean night,boolean onSnow,SeasonCoat.Coat coat) {
        return night&&onSnow&&coat!=SeasonCoat.Coat.SUMMER;
    }
    private static boolean layer(BlockState state) {
        return state.is(Blocks.SNOW)||state.getBlock() instanceof SurfaceSnowBlock;
    }
    private static boolean supported(LevelReader level,BlockPos pos,BlockState snow) {
        var floor=level.getBlockState(pos.below());
        // Even a one-layer dusting can survive on a hot block or in the canopy.
        return !floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(BlockTags.LEAVES)&&floor.getFluidState().isEmpty()
                &&snow.canSurvive(level,pos);
    }
    /** The collision top of settled snow. Even eight layers put the feet inside the layer cell. */
    private static double snowTop(LevelReader level,BlockPos feet,double birdY) {
        if(!level.hasChunkAt(feet)) return Double.NaN;
        var here=level.getBlockState(feet);
        double top=feet.getY();
        if(here.isAir()) {
            if(!level.getBlockState(feet.below()).is(Blocks.SNOW_BLOCK)) return Double.NaN;
        } else {
            if(!layer(here)||!supported(level,feet,here)) return Double.NaN;
            top+=(here.getValue(SnowLayerBlock.LAYERS)-1)/8.0;
        }
        // At five layers or a higher adjoining step the .55-block adult reaches the cell above.
        double head=Math.max(top,birdY)+.55-(feet.getY()+1);
        if(head>0) {
            var up=feet.above();
            var roof=level.getBlockState(up);
            if(!roof.isAir()) {
                var shape=roof.getCollisionShape(level,up);
                if(!roof.getFluidState().isEmpty()||shape.isEmpty()||shape.min(Direction.Axis.Y)<head)
                    return Double.NaN;
            }
        }
        return top;
    }
    public static boolean snowAt(LevelReader level,BlockPos feet) {
        return !Double.isNaN(snowTop(level,feet,feet.getY()));
    }
    /** Weather can deepen a layer under a still bird. At a step the real support can also be next door. */
    boolean standingOnSnow() {
        var feet=blockPosition();
        double top=snowTop(level(),feet,getY());
        if(Math.abs(top-getY())<1e-6) return true;
        if(Double.isNaN(top)||top>getY()) return false;
        var support=mainSupportingBlockPos.orElse(null);
        return support!=null&&support.getY()==feet.getY()&&!support.equals(feet)&&getBoundingBox().intersects(support)
                &&Math.abs(snowTop(level(),support,getY())-getY())<1e-6;
    }
    public static boolean night(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=13000&&t<23000;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            int age=actTicks();
            if(age!=lastActTicks||bathTicks!=0) bathTicks=age>0&&age<Act.DUST.ticks&&perchAct()==Act.DUST?age:0;
            lastActTicks=age;
            roostO=roostEased;
            float target=entityData.get(ROOST)/100F;
            roostEased+=Math.clamp(target-roostEased,-.05F,.05F);
            // SF2-53: the render contract's eased flags, so the wings open and the body drops over a few ticks and never in one frame.
            flyO=flyEased;crouchO=crouchEased;
            flyEased+=Math.clamp((flightPhase()!=org.realisticworldgen.fabric.bird.BirdFlight.Phase.GROUNDED?1F:0F)-flyEased,-.12F,.12F);
            crouchEased+=Math.clamp((crouching()?1F:0F)-crouchEased,-.10F,.10F);
            return;
        }
        bathStep();
        coatStep();
        boolean displaying=courting()||displayHeld;
        if(displaying!=(display()>0)) setDisplay(displaying?1F:0F);
    }
    /** The server tick's coat work (a seam: the test level is no ServerLevel, so the test cannot run the whole aiStep). */
    void coatStep() {if(coatDue(tickCount,getId())) readCoat();}
    /** Whether the coat is read this tick: on the bird's first server ticks (a stocked bird must not wear the default skin for up to a minute) and then every {@link #COAT_EVERY}. */
    public static boolean coatDue(int tickCount,int id) {return tickCount<=1||(tickCount+id)%COAT_EVERY==1;}
    /** Test seam: wears a coat without reading the climate. */
    void wearCoat(SeasonCoat.Coat coat) {SkinStates.set(entityData,SKIN,coat,SeasonCoat.Coat.values());}

    // ---------------------------------------------------------------- goals

    /** The base perches at priority 3, so a card's goals that must run sit above it: 0 the nestling pin, 1 roost, freeze and display (they
     *  take the bird from a stroll), 2 the flock, the stroll, the chick's file behind the hen, territory and courtship. The stroll and the
     *  flock end by themselves (a bout, then a rest), and the perch goal has the bird between them. */
    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        goalSelector.addGoal(1,new RoostGoal());
        goalSelector.addGoal(1,new FreezeGoal());
        goalSelector.addGoal(1,new DisplayGoal());
        goalSelector.addGoal(2,new Brood.FollowGoal(this,false));
        goalSelector.addGoal(2,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(2,new Courtship.CourtshipGoal(this,this));
        goalSelector.addGoal(2,new LooseFlock.FlockGoal(this,()->coat()==SeasonCoat.Coat.WINTER&&!nestBusy(),2.0));
        goalSelector.addGoal(2,new GroundStroll(this,GAIT,Ptarmigan::ground,()->!roosting&&!freezing,this::browsing,()->1.0));
    }
    /** Whether a nestling is held on its nest. */
    public boolean pinned() {return isBaby()&&pinPoint()!=null;}
    @Override public void travel(Vec3 input) {
        if(pinned()) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return pinned()?0:super.getDefaultGravity();}
    @Override public boolean isPushable() {return !pinned()&&super.isPushable();}
    @Override public boolean isInWall() {return !pinned()&&super.isInWall();}
    @Override public boolean precocial() {return true;}

    // ---------------------------------------------------------------- the pair, the nest, the stock (Robin's pattern)

    @Override public AgeableMob chick() {return PerchersContent.PTARMIGAN.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean needsMate() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    /** Whether the pairing is performing its courtship display through this bird (the hen's freeze is not one). */
    boolean courting() {return life.displaying()&&life.act()!=Brood.HEN_FREEZE;}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }
    @Override public boolean stocked() {return stocked;}
    /** A stocked bird carries the stock tag too: NestingGoal then lays no nest (a stocked animal writes no block) and its young inherit it. */
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    /** Gone at 64 blocks from every player when stocked and nobody asked it to stay. */
    @Override public void checkDespawn() {
        if(stocked&&!SmallFaunaStock.persistent(this)&&level() instanceof ServerLevel server&&server.getNearestPlayer(this,64)==null&&!nestBusy()) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        // Also protect residents saved before an ordinary field draw existed.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        life.load(input);
    }
    /** The ground it walks on: soil, snow, moss, gravel, stone. */
    public static boolean ground(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        // GroundStroll targets the collision top. A single layer has none, so use its host instead.
        if(layer(state)) return supported(level,cell,state)&&level.getBlockState(cell.above()).isAir();
        var up=cell.above();
        var cover=level.getBlockState(up);
        // Thin generated snow uses its supporting block, including basalt, frozen peat and rock gravels.
        if(!(WildlifeGround.dirtOrGrass(state)||state.is(BlockTags.MOSS_BLOCKS)
                ||state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.GRAVEL)||state.is(Blocks.COBBLESTONE)
                ||state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(Blocks.SAND)
                ||cover.getBlock() instanceof SurfaceSnowBlock&&state.isFaceSturdy(level,cell,Direction.UP))) return false;
        if(cover.isAir()) return true;
        if(layer(cover)) return cover.getValue(SnowLayerBlock.LAYERS)==1&&supported(level,up,cover);
        // GroundStroll sees empty collision in powder, fire and thorny plants. Keep safe grass browsable.
        return !state.is(Blocks.SNOW_BLOCK)&&!cover.is(Blocks.POWDER_SNOW)&&!PowderSnowLayerBlock.isLayer(cover)
                &&!SnowloggedVegetationBlock.isSnowlogged(cover)&&!cover.is(BlockTags.FIRE)
                &&!cover.is(Blocks.SWEET_BERRY_BUSH)&&!cover.is(Blocks.WITHER_ROSE);
    }
    /** A browse: the head down and up, over the pause. */
    private void browsing(int left) {
        if(bathAt!=null) setAct(Act.NONE);
        setPeck(left%12<6?Mth.abs(Mth.sin(left*.5F)):0F);
    }

    /** A player within 8 and beyond the flush distance: still and low. A hen with chicks freezes them with her. */
    public final class FreezeGoal extends Goal {
        private int look;
        private Player watcher;
        public FreezeGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(level().isClientSide()||flight().flying()||nestBusy()||(isBaby()&&pinned())) return false;
            if(--look>0) return false;
            look=4;
            var p=level().getNearestPlayer(Ptarmigan.this,FREEZE_AT);
            if(p==null||p.isSpectator()||Flush.should(p.distanceTo(Ptarmigan.this),p.isShiftKeyDown(),FLUSH)) return false;
            watcher=p;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return watcher!=null&&watcher.isAlive()&&!watcher.isSpectator()&&watcher.distanceTo(Ptarmigan.this)<=FREEZE_AT+2&&!flight().flying();
        }
        @Override public void start() {
            freezing=true;setCrouch(true);getNavigation().stop();
            if(!isBaby()) setAct(Brood.HEN_FREEZE,40);
        }
        @Override public void tick() {
            getNavigation().stop();
            if(watcher!=null) getLookControl().setLookAt(watcher,20,20);
            if(!isBaby()&&tickCount%20==0) setAct(Brood.HEN_FREEZE,40);
        }
        @Override public void stop() {
            freezing=false;setCrouch(false);watcher=null;
            if(act()==Brood.HEN_FREEZE) setAct((byte)0,0);
        }
    }

    /** A winter night on snow: it sinks into it and keeps still until the morning. Checked every 20 ticks. */
    public final class RoostGoal extends Goal {
        private int look,checked;
        public RoostGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean standing() {
            return onGround()&&!flight().flying()&&!isInWater()&&!isPassenger()&&!nestBusy();
        }
        private boolean wants() {
            return roostsOn(night(level().getDefaultClockTime()),standingOnSnow(),coat());
        }
        @Override public boolean canUse() {
            if(level().isClientSide()||isBaby()||!standing()) return false;
            if(--look>0) return false;
            look=20;
            return wants();
        }
        @Override public boolean canContinueToUse() {
            if(!standing()) return false;
            // Full goal checks alternate with the entity id. Odd ids can miss every multiple of 20.
            if(tickCount-checked<20) return true;
            checked=tickCount;
            return wants();
        }
        @Override public void start() {
            checked=tickCount;
            roosting=true;getNavigation().stop();
            entityData.set(ROOST,(byte)Math.round(ROOST_DEPTH*100));
        }
        @Override public void tick() {getNavigation().stop();}
        @Override public void stop() {
            roosting=false;
            entityData.set(ROOST,(byte)0);
        }
    }

    /** A male, in the breeding season, now and then: up 4 to 6 blocks, a croak, and a glide down to a point beside where it began. */
    public final class DisplayGoal extends Goal {
        private enum Phase {RISE,GLIDE}
        private Phase phase=Phase.RISE;
        private long nextLook;private int trip;
        private BlockPos home;
        public DisplayGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(level().isClientSide()||isBaby()||!male()||flight().flying()||nestBusy()) return false;
            long now=level().getGameTime();
            if(now<nextLook) return false;
            nextLook=now+200+random.nextInt(400);
            if(BirdSeason.breeding(level(),blockPosition())<=Courtship.BREEDING_FROM) return false;
            // The pairing's own display (the courtship act) starts it at once; otherwise a male displays now and then.
            return courting()||random.nextInt(6)==0;
        }
        @Override public boolean canContinueToUse() {return trip<400;}
        @Override public void start() {
            trip=0;phase=Phase.RISE;home=blockPosition();
            int up=RISE_LEAST+random.nextInt(RISE_MOST-RISE_LEAST+1);
            displayHeld=true;setDisplay(1F);
            flight().flyTo(home.offset(random.nextInt(5)-2,up,random.nextInt(5)-2));
        }
        @Override public void tick() {
            trip++;
            if(flight().flying()) return;
            if(phase==Phase.RISE) {
                phase=Phase.GLIDE;
                cry("ptarmigan","croak",croakSound(),.8F,.8F);
                flight().flyTo(home.offset(random.nextInt(7)-3,0,random.nextInt(7)-3));
                return;
            }
            trip=400;
        }
        @Override public void stop() {displayHeld=false;if(!courting()) setDisplay(0F);}
    }

    // ---------------------------------------------------------------- voices (hooks)

    static SoundEvent croakSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("ptarmigan","croak");}
    static SoundEvent flushSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("ptarmigan","flush");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.PTARMIGAN_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.PTARMIGAN_DEATH;}
    @Override protected float getSoundVolume() {return .7F;}
    @Override public float getVoicePitch() {return isBaby()?1.5F:.8F+random.nextFloat()*.1F;}
}
