package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.fauna.Octopus;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.WithdrawGoal;

/** R316. The hermit crab of the beaches, the tide pools and the strand: a small soft-bodied crab wearing a shell it did
 *  not make, and the animal that pays off the sea otter's work two requirements away (R296).
 *
 *  THE VACANCY CHAIN IS THE WHOLE ANIMAL. A hermit crab grows and its shell does not, so sooner or later it is wearing
 *  something too small, and the only way out is a shell somebody else is not using. On a real beach this produces a
 *  queue: crabs gather at a good empty shell and line up by size, and the moment the biggest one moves in, the next
 *  takes the shell IT just left, and so on down the line -- one shell arriving on the sand rehouses the whole row. That
 *  is what is built here, and it is why a player who empties a bag of shells (R296's {@link SeaOtterContent#SEA_SHELL},
 *  or the ones off a broken {@link SeaShellsBlock}) onto a beach comes back to bigger crabs: the shells are not
 *  decoration, they are the housing stock.
 *
 *  So the states are: WANDER, and then, once the animal has outgrown what it is in --
 *  <ul>
 *  <li>SEEK, walking to a bed of shells or to a shell a player has dropped;</li>
 *  <li>QUEUE, standing off it because a BIGGER crab has already claimed it, and waiting its turn;</li>
 *  <li>REACH, at the shell with both claws in the aperture, measuring it, which is what a real one does and takes it
 *      several seconds;</li>
 *  <li>SWAP, out of the old shell and into the new -- the one moment in its life it has no armour at all -- and the old
 *      one is LAID BACK DOWN on the sand, which is the link in the chain;</li>
 *  <li>and WITHDRAWN, from the shared {@link WithdrawGoal}: pulled right inside with the big claw across the aperture,
 *      taking half damage while it is shut, and staying shut until whatever came near has gone.</li>
 *  </ul>
 *
 *  Nothing here is a scan. The growth is a counter; the search for a shell happens at a state change and every
 *  {@link #SEEK_EVERY} ticks at most, over a small box; the queue is one entity query of the same box; and a withdrawn
 *  crab does nothing whatever until the goal lets it out. */
public final class HermitCrab extends PathfinderMob implements Mind.Holder,MobBehaviour.Withdraws,MobBehaviour.Alarmable {
    /** What it is doing. */
    public enum Work {WANDER,SEEK,QUEUE,REACH,SWAP}
    /** Sizes of crab and of shell, 0 the newly settled to {@link #BIGGEST} the beach's best. A shell's size is the depth
     *  of the bed it came out of, so four shells laid in one place make a shell twice the one a single shell makes. */
    public static final int BIGGEST=4;

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(HermitCrab.class,EntityDataSerializers.BYTE);
    /** The size of the shell it is wearing, or {@link #NAKED} while it is between two of them. Sent, because which crab
     *  on a beach has done well is the whole thing a player is meant to be able to see. */
    private static final EntityDataAccessor<Byte> SHELL=SynchedEntityData.defineId(HermitCrab.class,EntityDataSerializers.BYTE);
    /** How big the animal itself is. Sent, because a crab too big for its shell sits proud of it. */
    private static final EntityDataAccessor<Byte> BODY=SynchedEntityData.defineId(HermitCrab.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SHUT=SynchedEntityData.defineId(HermitCrab.class,EntityDataSerializers.BOOLEAN);
    public static final byte NAKED=-1;

    /** Ticks between one size and the next, and the spread so a beach's crabs do not all come of age together. */
    public static final int GROW=3600,GROW_SPREAD=1800;
    /** Blocks out it will look for a shell, how often it may look, and how long it spends measuring one. */
    public static final double LOOK=12;
    public static final int SEEK_EVERY=60,REACH_TICKS=45,SWAP_TICKS=30;
    /** How close it has to get to a shell to work at it, and how far behind the claimant a queuing crab stands. */
    public static final double AT=1.8,BEHIND=2.6;
    /** How close a body has to come before it shuts, and how long it stays shut after that body has gone. */
    public static final double FRIGHTENED=4.5;
    public static final int SHUT_FOR=120;
    /** How much of a blow the shell takes while the animal is sealed inside it. */
    public static final float SEALED_SHARE=.5F;
    /** The band about the waterline it lives in, in metres. TIGHTER THAN THE SHORE CRAB'S (R289 takes 6 over and 2
     *  under): a hermit crab has to be able to wet its gills, so it keeps to the wrack line and the pools and does not
     *  go up the dry back of a beach the way a shore crab will. Named here so the census and the spawn rule cannot
     *  drift apart. */
    public static final int ABOVE_SEA=3,BELOW_SEA=1;

    private Work work=Work.WANDER;
    private int grow,timer,seek;
    /** The shell it is walking to, the size that shell will give it, and whether it is an item on the sand. */
    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use; nothing the
     *  client draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HERMIT_CRAB,random);return mind;}
    private BlockPos target;
    private int targetSize;
    private ItemEntity loose;
    /** Client only, eased: how far in it is, how far out of its shell, and how far into a measure. */
    public float hide,hideO,bare,bareO,reach,reachO;

    public HermitCrab(EntityType<? extends HermitCrab> type,Level level) {
        super(type,level);
        grow=GROW/2+random.nextInt(GROW_SPREAD);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5.0).add(Attributes.MOVEMENT_SPEED,.22)
                .add(Attributes.STEP_HEIGHT,1.0);
    }
    // SF2-29 uses a private prey claim, not Mob.getTarget(). Let the existing senses
    // notice the dark hunting approach, but never a resting, curious or fleeing octopus.
    public static boolean huntingOctopus(Entity e) {
        return e instanceof Octopus o&&o.isAlive()&&o.isInWater()&&!o.isNoAi()&&!o.isPassenger()
                &&!o.isVehicle()&&huntingMode(o.mode());
    }
    static boolean huntingMode(Octopus.Mode mode) {
        return mode==Octopus.Mode.HUNT||mode==Octopus.Mode.POUNCE;
    }
    static boolean canSeal(Work work,byte shell,boolean wet,double distanceSqr) {
        // The mind widens flight distance for predators. Only shut at the usual close range.
        return wet&&shell!=NAKED&&work!=Work.SWAP&&distanceSqr<=FRIGHTENED*FRIGHTENED;
    }
    private boolean closesFor(Entity threat) {
        return MobBehaviour.A_BODY_COMING.test(threat)||huntingOctopus(threat)
                &&canSeal(work,shell(),isInWater(),distanceToSqr(threat));
    }

    // WithdrawGoal holds MOVE and JUMP without interruption. Let the existing safety
    // goals take over when the crab needs air, even mid-hold.
    private final class ShellDoor extends WithdrawGoal {
        ShellDoor() {super(HermitCrab.this,FRIGHTENED,SHUT_FOR,HermitCrab.this::closesFor);}
        private boolean needsAir() {
            return mind().drowning()||mind().choking();
        }
        @Override public boolean canUse() {return !needsAir()&&super.canUse();}
        @Override public boolean canContinueToUse() {return !needsAir()&&super.canContinueToUse();}
    }
    @Override protected void registerGoals() {
        // The door comes first: a crab that has seen something coming does nothing else at all until it has gone.
        goalSelector.addGoal(0,new ShellDoor());
        // R433: it stops and watches before the door shuts -- and it could drown, having no float of its own.
        Minds.wire(this,mind(),goalSelector).wary(1,1.0,null);
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.7));
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.WANDER.ordinal());
        data.define(SHELL,(byte)1);
        data.define(BODY,(byte)1);
        data.define(SHUT,false);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public byte shell() {return entityData.get(SHELL);}
    public byte body() {return entityData.get(BODY);}
    /** Whether the animal no longer fits what it is wearing, which is what starts everything else. */
    public boolean outgrown() {return shell()!=NAKED&&body()>shell();}
    @Override public boolean withdrawn() {return entityData.get(SHUT);}
    @Override public void setWithdrawn(boolean withdrawn) {
        entityData.set(SHUT,withdrawn);
        // Being shut ends whatever it was doing: it will start again, from the beginning, when it comes out.
        if(withdrawn&&working()!=Work.WANDER) endSearch();
    }
    @Override public void setAlarm(boolean alarmed) {}
    @Override public boolean alarmed() {return withdrawn();}
    private void setWork(Work next) {if(working()!=next) entityData.set(WORK,(byte)next.ordinal());work=next;timer=0;}
    private void endSearch() {setWork(Work.WANDER);target=null;loose=null;}
    private boolean canChangeShell() {return isAlive()&&!isNoAi()&&!isPassenger()&&outgrown();}
    private boolean availableShell(ItemEntity item) {
        return item.isAlive()&&item.level()==level()&&!item.hasPickUpDelay()
                &&item.getItem().is(SeaOtterContent.SEA_SHELL)&&!item.getItem().has(DataComponents.CUSTOM_NAME);
    }

    /** R202, R316. The strand rule, shared with every other animal of the tideline ({@link MobSpawns#onTheStrand}): the
     *  shore the R227 rule itself claims, not vanilla's beach biome, which covers ground that rule never named. A hermit
     *  crab needs the sea within reach of a walk, so it is kept to the bare shore and the wetland fringe at the
     *  waterline, and never to the dunes behind. */
    public static boolean checkSpawnRules(EntityType<HermitCrab> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onTheStrand(level,pos,ABOVE_SEA,BELOW_SEA);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()||withdrawn()) return;
        // It grows, and a crab that has grown past its shell starts looking. This is the only thing that runs every
        // tick, and it is one decrement.
        if(--grow<=0) {
            grow=GROW+random.nextInt(GROW_SPREAD);
            if(body()<BIGGEST) entityData.set(BODY,(byte)(body()+1));
        }
        switch(working()) {
            case WANDER->wandering();
            case SEEK->seeking();
            case QUEUE->queueing();
            case REACH->reaching();
            case SWAP->swapping();
        }
    }
    /** The client eases everything, so a crab shutting its door takes about half a second rather than snapping. */
    private void ease() {
        hideO=hide;bareO=bare;reachO=reach;
        var state=working();
        hide=Math.clamp(hide+Math.clamp((withdrawn()?1:0)-hide,-.09F,.09F),0,1);
        bare=Math.clamp(bare+Math.clamp((state==Work.SWAP?1:0)-bare,-.10F,.10F),0,1);
        reach=Math.clamp(reach+Math.clamp((state==Work.REACH?1:0)-reach,-.07F,.07F),0,1);
    }

    /** Walking about. Only a crab that has outgrown its shell looks for another, and it looks at most once every
     *  {@link #SEEK_EVERY} ticks: the gate is one integer test, and the search is behind it. */
    private void wandering() {
        if(!outgrown()||--seek>0) return;
        seek=SEEK_EVERY;
        if(!findShell()) return;
        setWork(claimed()?Work.QUEUE:Work.SEEK);
    }
    /** A bed of shells, or a shell somebody dropped on the sand, within {@link #LOOK} blocks. The bed is looked for as
     *  expanding rings rather than as a cube scan, so the usual case -- nothing near -- costs a few dozen block reads;
     *  the dropped item is one small box query. Anything that would not be an improvement is ignored, which is why a
     *  crab in a good shell never walks anywhere. */
    private boolean findShell() {
        loose=null;target=null;
        if(!canChangeShell()||!(level() instanceof ServerLevel server)) return false;
        boolean griefing=NaturalSite.griefing(server);
        if(!griefing&&!LandStock.stocked(this)) return false;
        // A shell a player left is the most interesting thing on a beach, so it is looked at first.
        if(griefing) for(var entity:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(LOOK),this::availableShell)) {
            loose=entity;target=entity.blockPosition();
            // A loose shell is one shell, so it houses a crab one size up from the smallest and no more.
            targetSize=Math.min(BIGGEST,shell()+1);
            return true;
        }
        int reach=(int)LOOK;
        var cursor=new BlockPos.MutableBlockPos();
        var from=blockPosition();
        for(int r=1;r<=reach;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            if(!level().hasChunkAt(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
            for(int dy=-2;dy<=2;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                var state=level().getBlockState(cursor);
                if(!state.is(SeaOtterContent.SEA_SHELLS)) continue;
                // A DEEPER BED IS A BIGGER SHELL. This is the clause R316 asks for in one line: a beach where shells
                // are scattered carries bigger crabs, because the shells themselves are the housing stock.
                int size=Math.min(BIGGEST,state.getValue(SeaShellsBlock.SHELLS));
                if(size<=shell()) continue;
                target=cursor.immutable();targetSize=size;
                return true;
            }
        }
        return false;
    }
    /** Whether a BIGGER crab has already claimed what this one has found. One query of the same box the search used. */
    private boolean claimed() {
        if(target==null) return false;
        for(var other:level().getEntitiesOfClass(HermitCrab.class,getBoundingBox().inflate(LOOK),
                c->c!=this&&c.isAlive()&&target.equals(c.target)))
            if(other.body()>=body()) return true;
        return false;
    }
    private void seeking() {
        if(target==null||!stillThere()) {endSearch();return;}
        // Somebody bigger has arrived since: fall in behind it rather than fighting over it.
        if(timer%40==0&&claimed()) {setWork(Work.QUEUE);return;}
        walkTo(target,1);
        if(++timer>400) {endSearch();return;}
        if(distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(target))<AT*AT) setWork(Work.REACH);
    }
    /** Waiting its turn. THE QUEUE IS THE POINT: it stands off the shell, keeps watch on it, and the moment the crab
     *  ahead of it has moved in -- and laid down the shell IT was wearing -- this one looks again and finds that older,
     *  smaller shell waiting for it. One shell arriving on a beach rehouses the whole row. */
    private void queueing() {
        if(target==null||!stillThere()) {endSearch();return;}
        // Hold station a little way off, facing the shell, which is what a queue looks like from a boat.
        var to=net.minecraft.world.phys.Vec3.atCenterOf(target);
        if(distanceToSqr(to)>BEHIND*BEHIND*1.6) walkTo(target,.8);
        else getNavigation().stop();
        getLookControl().setLookAt(to);
        if(++timer%40!=0) return;
        if(!claimed()) setWork(Work.SEEK);
        // It does not queue for ever: a crab that has waited a full minute goes back to looking, and will usually find
        // the smaller shell the crab ahead of it has just put down.
        if(timer>1200) endSearch();
    }
    /** At the shell, both claws in the aperture, measuring it. A real one does this for several seconds and often walks
     *  away again, which is why it is a state of its own and not a moment. */
    private void reaching() {
        if(target==null||!stillThere()) {endSearch();return;}
        getNavigation().stop();
        getLookControl().setLookAt(net.minecraft.world.phys.Vec3.atCenterOf(target));
        if(++timer<REACH_TICKS) return;
        setWork(Work.SWAP);
        playSound(AtmosphereContent.voice("hermitcrab","scrape"),.4F,1.5F+random.nextFloat()*.3F);
    }
    /** Out of the old and into the new. The old shell is LAID BACK DOWN where the animal stands, which is the link in
     *  the vacancy chain and the reason a queue behind it is worth standing in. */
    private void swapping() {
        if(!canChangeShell()||loose!=null&&!availableShell(loose)) {endSearch();return;}
        getNavigation().stop();
        if(++timer<SWAP_TICKS) {
            // Naked, and it knows it: it will not move while it is out of one shell and not yet in the next.
            setDeltaMovement(getDeltaMovement().multiply(.1,1,.1));
            return;
        }
        if(level() instanceof ServerLevel server&&target!=null&&takeShell(server)) {
            byte old=shell();
            entityData.set(SHELL,(byte)targetSize);
            if(old!=NAKED&&old>0) layDown(server,old);
            playSound(AtmosphereContent.voice("hermitcrab","seal"),.5F,1.3F);
        }
        endSearch();
    }
    /** Taking the shell out of the world: one off a dropped stack, or one off the top of a bed. */
    private boolean takeShell(ServerLevel server) {
        // Stocked crabs can use a bed without removing or laying any shells.
        if(!NaturalSite.griefing(server)&&(loose!=null||!LandStock.stocked(this))) return false;
        // The item can be picked up or the bed disturbed during the swap.
        if(loose!=null) {
            if(!availableShell(loose)||distanceToSqr(loose)>AT*AT) return false;
            var stack=loose.getItem();
            if(stack.getCount()==1) loose.discard();
            else loose.setItem(stack.copyWithCount(stack.getCount()-1));
            return true;
        }
        var state=shellBed();
        if(state==null||distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(target))>AT*AT) return false;
        if(LandStock.stocked(this)) return true; // AB-2b: a stocked crab takes no shell out of a bed
        int left=state.getValue(SeaShellsBlock.SHELLS)-1;
        return server.setBlock(target,left>0?state.setValue(SeaShellsBlock.SHELLS,left):Blocks.AIR.defaultBlockState(),3);
    }
    /** The shell it has just moved out of, laid on the sand under it as a bed of its own depth, so the crab behind it in
     *  the queue finds exactly the shell this one was wearing. */
    private void layDown(ServerLevel server,int size) {
        if(LandStock.stocked(this)) return; // AB-2b: a stocked crab lays no shell bed
        var at=blockPosition();
        var state=server.getBlockState(at);
        if(state.is(SeaOtterContent.SEA_SHELLS)) {
            int deep=Math.min(SeaShellsBlock.MAX,state.getValue(SeaShellsBlock.SHELLS)+size);
            server.setBlock(at,state.setValue(SeaShellsBlock.SHELLS,deep),3);
            return;
        }
        if(!state.isAir()&&!state.canBeReplaced()) return;
        // Waterlogged in STANDING water only: in a running block it would make a source where the water ran.
        var bed=SeaShellsBlock.laid(size,state.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER),random);
        if(bed.canSurvive(server,at)) server.setBlock(at,bed,3);
    }
    /** Whether what it walked all this way for is still there. */
    private boolean stillThere() {
        if(!canChangeShell()) return false;
        if(loose!=null) return availableShell(loose);
        return shellBed()!=null;
    }
    private BlockState shellBed() {
        if(!level().hasChunkAt(target)) return null;
        var state=level().getBlockState(target);
        return state.is(SeaOtterContent.SEA_SHELLS)&&state.getValue(SeaShellsBlock.SHELLS)>=targetSize?state:null;
    }
    private void walkTo(BlockPos pos,double speed) {
        if(getNavigation().isDone()) getNavigation().moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,speed);
    }

    /** Sealed, the shell takes the blow and not the animal: half of it, which is what the door is for and what makes
     *  standing still and waiting worth a player's while. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        return super.hurtServer(level,source,withdrawn()?damage*SEALED_SHARE:damage);
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Shell",shell());
        output.putInt("Body",body());
        output.putInt("Grow",grow);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(SHELL,(byte)Math.clamp(input.getIntOr("Shell",1),NAKED,BIGGEST));
        entityData.set(BODY,(byte)Math.clamp(input.getIntOr("Body",1),0,BIGGEST));
        grow=input.getIntOr("Grow",GROW);
        mind().load(input);
        // Nothing is resumed mid-swap: a crab loaded out of a shell it was halfway into starts again where it stands.
        endSearch();
    }
    /** R398. A hermit crab walking is mostly its HOUSE: the shell's lip over stone with the legs ticking under it. */
    @Override protected void playStepSound(net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("hermitcrab","step"),.16F,.95F+random.nextFloat()*.25F);
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("hermitcrab","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("hermitcrab","death");}
    @Override protected float getSoundVolume() {return .3F;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.6F;}
    /** R398. ALL rather than EVENTS, now that the animal has a step of its own: the emission was what silenced a
     *  block's footfall under it, and a shell over stone is not a block's footfall. */
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
    /** A crab carrying a house is not a fast animal and it does not fall far. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}
}
