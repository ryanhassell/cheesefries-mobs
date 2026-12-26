package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.LieStillGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RouseToPreyGoal;
import org.realisticworldgen.planet.CaveRivers;
import org.realisticworldgen.planet.RiverCaveFeatures;
import org.realisticworldgen.planet.RiverCaveHabitats;

/** R292. The cave olm: a white blind salamander, a foot and a half long, in the still pools of limestone caves and the
 *  anchialine caves of R275.
 *
 *  <h2>What it is</h2>
 *  It is the animal that does nothing. A real olm lies on the floor of a pool for days at a stretch and can go years
 *  between meals, and that -- not the colour, not the gills -- is what has to come across: a player who finds one finds
 *  something lying on the bottom of a black pool that he has to look twice at to be sure is alive. So the animal is
 *  built round {@link LieStillGoal}, which is a long, individual stretch of NOT MOVING, and the only motion in it is
 *  the idle R334 requires -- the gills working, the flanks breathing, the tail hanging over a beat behind the body.
 *
 *  Disturbed, it does not dart. It swims with a slow whole-body ripple, a wave running nose to tail-tip, at about a
 *  third of the speed of anything else in the water, and it goes a short way and settles again. Everything about it is
 *  a reason not to hurry.
 *
 *  <h2>Rare, hard to find, and worth the search (R302)</h2>
 *  All three clauses of R292's last sentence are mechanisms and not adjectives:
 *  <ul>
 *  <li><b>Rare</b> -- one at a time, at a tenth of the blind cave fish's weight, and only in STILL water, which is a
 *      small share of the water in a cave system: a cave river's running channel is most of it and holds none.</li>
 *  <li><b>Hard to find</b> -- it is white in the dark, it does not move, and there is no sound to follow. But it is
 *      findable ON PURPOSE, which is the difference between rare and absent: the olm eats blind cave fish (R291), so a
 *      bucket of them poured into a still pool brings any olm within {@link #ROUSE} blocks out of the dark to take it
 *      ({@link RouseToPreyGoal}). Working that out is the search R292 asks a player to make.</li>
 *  <li><b>Worth it</b> -- it is a brewing ingredient, and it is NOT killed for it. A glass bottle in the hand and a
 *      right-click takes the mucus off its skin ({@link CaveWaterLife#BOTTLE_OF_OLM_MUCUS}), the animal is left alive,
 *      startled into its ripple, and will give again after {@link #MILK_AGAIN} ticks. An olm regrows a lost limb, so
 *      what the mucus brews is Regeneration -- the Overworld's own road to a potion that otherwise needs a ghast tear
 *      out of the Nether, reached instead by finding a thing that hides at the bottom of a cave.</li>
 *  </ul>
 *
 *  <h2>Cheap</h2>
 *  Nine tenths of this animal's life is {@link LieStillGoal}, which costs one decrement a tick and makes no query at
 *  all. The prey search is one small box every {@link MobBehaviour#SEARCH_EVERY} ticks and only while it is at rest.
 *  The disturbance is a counter set from outside -- by a blow, by a bottle, by nothing else. */
public final class CaveOlm extends WaterAnimal implements Mind.Holder,MobBehaviour.Busy {
    /** Ticks it lies still for, least and most: a minute and a half to four minutes at a stretch. */
    public static final int LIE_MIN=1800,LIE_MAX=4800;
    /** Blocks within which a blind cave fish rouses it, and the speed it goes at -- slow, because it is an olm. */
    public static final double ROUSE=9,ROUSE_SPEED=1.0;
    /** Ticks a disturbance keeps it off the bottom, and the ticks before the same animal will give mucus again. */
    public static final int DISTURBED_FOR=160,MILK_AGAIN=6000;

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(CaveOlm.class,EntityDataSerializers.BYTE);
    /** How far through the current piece of work, 0 to 1. Sent, because a strike has to land on the same tick on both
     *  sides (see {@link MobBehaviour.Busy}). */
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(CaveOlm.class,EntityDataSerializers.FLOAT);
    /** Whether it has been disturbed, which is the one thing about this animal a player can see from across a pool. */
    private static final EntityDataAccessor<Boolean> STIRRED=SynchedEntityData.defineId(CaveOlm.class,EntityDataSerializers.BOOLEAN);
    /** R433. Whether it has given its mucus lately, sent: a client that did not know answered a bottle with a success
     *  the server then refused, and the player's hand swung at nothing. */
    private static final EntityDataAccessor<Boolean> GIVEN=SynchedEntityData.defineId(CaveOlm.class,EntityDataSerializers.BOOLEAN);

    private int disturbed,milked;
    /** Client only: how far out of its stillness it is, 0 lying to 1 swimming, now and last tick. */
    public float stir,stirO;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CAVE_OLM,random);return mind;}
    public CaveOlm(EntityType<? extends CaveOlm> type,Level level) {
        super(type,level);
        // R349: a swim that goes where it is sent, path or no path (SwimControl) -- slowly, as an olm does.
        moveControl=new org.realisticworldgen.fabric.mob.SwimControl<>(this,85,10,
                org.realisticworldgen.fabric.mob.SwimControl.factor(SWIM_TOP,.35),.1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6.0).add(Attributes.MOVEMENT_SPEED,.35);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    /** R349's swim for the olm: the push its control asks for, and a little weight, so an olm left alone settles to the bottom it lies on. See {@link org.realisticworldgen.fabric.mob.SwimControl} for the crawl this
     *  replaces -- vanilla's water travel gave every mob the same two hundredths of push, less for a slow one. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swim(this,input,SINK);
    }
    /** R349. How fast an olm swims at most, blocks a tick at a speed of one -- a slow, eel-like wriggle -- and the
     *  weight that settles it onto the floor when nothing moves it. */
    public static final double SWIM_TOP=.07,SINK=.003;
    @Override public boolean canBreatheUnderwater() {return true;}

    @Override protected void registerGoals() {
        // One: what it came for. Two: getting away from whatever stirred it, slowly. Three: lying down again, which is
        // the lowest priority in the animal and is where it spends its life.
        // R433: a mind, ticked above everything, and nothing else of it: an olm's answer to a disturbance is its own.
        org.realisticworldgen.fabric.mob.Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new RouseToPreyGoal(this,BlindCaveFish.class,ROUSE,ROUSE_SPEED));
        // VU-F1: real olms eat small crustaceans; the squat lobster of the lava tubes' water is on its prey list too.
        goalSelector.addGoal(2,new RouseToPreyGoal(this,org.realisticworldgen.fabric.fauna.SquatLobster.class,ROUSE,ROUSE_SPEED));
        goalSelector.addGoal(3,new RandomSwimmingGoal(this,.7,120));
        goalSelector.addGoal(4,new LieStillGoal(this,LIE_MIN,LIE_MAX,()->disturbed>0));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.SLEEP.ordinal());
        data.define(PHASE,0F);
        data.define(STIRRED,false);
        data.define(GIVEN,false);
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,(byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,phase);}
    public float phase() {return entityData.get(PHASE);}
    /** Whether it is off the bottom: the one state the client eases between. */
    public boolean stirred() {return entityData.get(STIRRED);}

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("Milked",milked);
        mind().save(out);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        milked=in.getIntOr("Milked",0);
        mind().load(in);
        entityData.set(GIVEN,milked>0);
    }

    /** The coarse gate is the {@code underground_water_creature} list of the subterranean river and anchialine cave
     *  biomes; the fine one is STILL water, dark, in one of the two systems. An olm in the running channel of a cave
     *  river would be an olm being washed downstream. */
    public static boolean checkSpawnRules(EntityType<CaveOlm> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        if(level.getBrightness(LightLayer.BLOCK,pos)>BlindCaveFish.LIGHT) return false;
        if(MobSpawns.inCaveWater(level,pos,true,false)) return true;
        if(reason!=EntitySpawnReason.NATURAL) return false;
        var fluid=level.getFluidState(pos);
        if(!fluid.is(FluidTags.WATER)||!fluid.isSource()||level.canSeeSky(pos)) return false;
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;

        // A large lake is excavated after the original river. Its still margins can lie
        // outside the old channel and below its bed. Keep any through-current out.
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if(MobSpawns.anchialine(planet,x,z)!=null) return false;
        var habitat=RiverCaveHabitats.of(planet).at(x,y,z);
        if(!habitat.present()) return false;
        var channel=planet.caveRivers().column(x,z);
        var features=RiverCaveFeatures.of(planet);
        var fill=features.code(x,y,z);
        if(stillChamber(habitat.zone(),fill,channel==null?CaveRivers.Block.KEEP:channel.at(y))) return true;

        // A shaft can excavate a flooded undercut beyond the original river. Only its
        // bed under a sealed lip is sheltered. Exclude the entire channel and open plunge.
        if(channel!=null||habitat.zone()!=RiverCaveHabitats.Zone.PLUNGE_POOL
                ||fill!=RiverCaveFeatures.Block.WATER) return false;
        var body=features.bodyAt(x,y,z);
        if(body==null||body.id()!=habitat.featureId()||body.type()!=RiverCaveFeatures.Type.FALL_SHAFT
                ||!shelteredBed(features.code(x,y-1,z),features.code(x,y+1,z),features.code(x,body.head()+1,z))) return false;
        var key=level.getBiome(pos).unwrapKey().orElse(null);
        if(key==null||!key.identifier().getNamespace().equals("realistic_worldgen")
                ||!key.identifier().getPath().equals("cascade_gorge")) return false;
        return sealedPocket(level,pos,body.head());
    }

    private static final Identifier KARST=Identifier.fromNamespaceAndPath("realistic_worldgen","karst");
    private static boolean carbonate(BlockState rock) {
        return rock.is(Blocks.CALCITE)||KARST.equals(BuiltInRegistries.BLOCK.getKey(rock.getBlock()));
    }

    static boolean sealedPocket(LevelAccessor level,BlockPos pos,int head) {
        // RiverCaveFeatures.fall cuts a 5..12 block pool. Recheck the actual
        // column: a drained ledge or a replaced floor still has its old model.
        int depth=head-pos.getY()+1;
        if(depth<5||depth>12||!carbonate(level.getBlockState(pos.below()))) return false;
        var cap=level.getBlockState(pos.atY(head+1));
        if(!cap.is(Blocks.STONE)&&!cap.is(Blocks.DEEPSLATE)&&!carbonate(cap)) return false;
        var cursor=pos.mutable();
        for(int y=pos.getY();y<=head;y++) {
            var state=level.getBlockState(cursor.setY(y));
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }

    static boolean shelteredBed(RiverCaveFeatures.Block below,RiverCaveFeatures.Block above,RiverCaveFeatures.Block cap) {
        return below==RiverCaveFeatures.Block.FLOOR&&above==RiverCaveFeatures.Block.WATER
                &&cap==RiverCaveFeatures.Block.SHELL;
    }

    static boolean stillChamber(RiverCaveHabitats.Zone zone,RiverCaveFeatures.Block fill,CaveRivers.Block channel) {
        return zone==RiverCaveHabitats.Zone.LARGE_LAKE_WATER&&fill==RiverCaveFeatures.Block.WATER
                &&channel!=CaveRivers.Block.WATER&&channel!=CaveRivers.Block.FALLING;
    }

    /** Something touched it. Everything that disturbs an olm comes through here, so the animal has one idea of what
     *  being disturbed is and the goals read one counter. */
    public void disturb() {
        disturbed=DISTURBED_FOR;
        entityData.set(STIRRED,true);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(!super.hurtServer(level,source,amount)) return false;
        disturb();
        return true;
    }

    /** R302, the use, and it does not cost the animal its life. A glass bottle in the hand takes the mucus off its
     *  skin; the olm is startled into its ripple and swims off, and will give again in {@link #MILK_AGAIN} ticks. A
     *  rare animal that has to be killed for its one drop is a rare animal a player meets once. */
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        boolean given=level().isClientSide()?entityData.get(GIVEN):milked>0;
        if(!held.is(Items.GLASS_BOTTLE)||given) return super.mobInteract(player,hand);
        if(!level().isClientSide()) {
            held.consume(1,player);
            var filled=new ItemStack(CaveWaterLife.BOTTLE_OF_OLM_MUCUS);
            if(held.isEmpty()) player.setItemInHand(hand,filled);
            else player.getInventory().placeItemBackInInventory(filled,true,Prediction.SERVER_ONLY);
            milked=MILK_AGAIN;
            entityData.set(GIVEN,true);
            disturb();
        }
        playSound(WildlifeSounds.CAVE_OLM_SIP,1F,1.4F+random.nextFloat()*.2F);
        return InteractionResult.SUCCESS;
    }
    @Override public void playerTouch(Player player) {}

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(milked>0&&--milked==0) entityData.set(GIVEN,false);
        if(disturbed>0&&--disturbed==0) entityData.set(STIRRED,false);
        // A player who comes right up to one stirs it, without a search: this is the distance to the nearest player,
        // which the level already tracks for every entity, and not a box query of its own.
        // R433: what stirs it is what it FEELS -- a footfall on the bank, a swimmer's kick -- through its mind, which is
        // blind: a player creeping up is not felt until very close, and one wading in is felt from the far side of the pool.
        if(disturbed==0&&(tickCount+getId())%MobBehaviour.SEARCH_EVERY==0
                &&MobBehaviour.feared(this,3.5,e->e instanceof Player p&&!p.isSpectator())!=null) disturb();
    }
    /** The client eases the stir rather than switching it: an olm that has been touched does not snap into a swim, it
     *  lifts off the floor over about a second. */
    private void ease() {
        stirO=stir;
        float want=stirred()?1:0;
        stir=Math.clamp(stir+Math.clamp(want-stir,-.045F,.045F),0,1);
    }

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.CAVE_OLM_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.CAVE_OLM_DEATH;}
    @Override public void playSound(SoundEvent sound,float volume,float pitch) {
        // Half the volume of anything else in the cave: it is a small soft animal in a big quiet room.
        level().playSound(null,getX(),getY(),getZ(),sound,SoundSource.NEUTRAL,volume*.5F,pitch);
    }
    /** One at a time. A cluster of olms is not a thing. */
    @Override public int getMaxSpawnClusterSize() {return 1;}
    /** It stays where it is found: an olm that wandered off when the player left would be an olm nobody could come
     *  back to, and coming back to one is the whole of R292's search. */
    @Override public boolean removeWhenFarAway(double distance) {return false;}
}
