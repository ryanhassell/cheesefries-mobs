package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** SMALL FAUNA 2.0.4 item 3 (SF2-5). The shared body of a creature that only crawls: the garden snail, the pond snail, the sea
 *  slug. ONE cheap non-living {@link Entity} (not a {@code LivingEntity}, not a {@code Mob}): no AI, no goals, no navigation,
 *  no health, no gravity, no physics, never saved. Like {@link FlatSprite} it does NOT call {@code Entity.tick()} (fire,
 *  fluids, portals and the void are all ways for the position to move that a snail on a leaf does not have).
 *
 *  <p>MOVEMENT. It sits on the top face of a block ({@link Terrain#solid} below it, nothing solid in its own cell) and moves
 *  along its heading at {@link #crawlSpeed()} blocks a tick ({@link #GARDEN_SNAIL}, {@link #POND_SNAIL}, {@link #SEA_SLUG}):
 *  one vector addition a tick, no search. Every {@link #CHECK_EVERY} ticks it looks {@link #LOOK} blocks ahead, which is more
 *  than it can travel before the next look, so it is never further than a verified cell from where it can stand:
 *  <ul><li>{@code OK}: the cell ahead has support and the same liquid as this one;</li>
 *  <li>{@code CLIMB}: the cell ahead is a block with room above it, and that is at most {@link #maxClimb()} (ONE) above where
 *  it was put (a snail on a stem, a slug on a rock);</li>
 *  <li>{@code DROP}: one step down, never below where it was put;</li>
 *  <li>{@code EDGE}: anything else (a drop, a wall too high, a change between water and air): it turns 30 to 90 degrees and
 *  looks again, up to {@link #TURNS_TRIED} times, and stands still until the next look if every way is closed.</li></ul>
 *  One time in four a look also nudges the heading 5 to 20 degrees, so a crowd put down on one block does not file off along
 *  one line (the loose-pathfinding rule). The diagonal's two side cells must agree with the cell it is heading for, so it
 *  never clips a corner.
 *
 *  <p>WITHDRAW. A hit or a touch pulls it into its shell: {@link #WITHDRAW_MIN} to {@link #WITHDRAW_MAX} ticks still
 *  ({@code withdrawn}, synced, for the renderer); a second hit while withdrawn discards it (no item). A hunter's
 *  {@link #takeableBy} is a no while it is withdrawn.
 *
 *  <p>BUDGET. Tracking range 2 (32 blocks), update interval 20 ticks (the client interpolates between packets), one block read
 *  set of at most five blocks per look. {@link #typeBuilder} makes a type with all of that. The render is each animal's own
 *  small model renderer; the glisten line of a garden snail goes to {@code client/TrackDecals}. */
public abstract class Crawler extends Entity implements MobBehaviour.Prey,SmallFauna {
    private boolean stocked;
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}

    /** Blocks a tick (2.0.4 item 3). */
    public static final double GARDEN_SNAIL=.004,POND_SNAIL=.003,SEA_SLUG=.003;
    /** The look-ahead check, ticks. */
    public static final int CHECK_EVERY=40;
    /** How far ahead the check looks, blocks: more than the fastest crawler goes in one check ({@code .004 * 40 = .16}). */
    public static final double LOOK=.3;
    /** The most blocks above where it was put that it climbs. */
    public static final int MAX_CLIMB=1;
    /** Ticks in the shell. */
    public static final int WITHDRAW_MIN=60,WITHDRAW_MAX=200;
    /** The turn at an edge, degrees. */
    public static final float TURN_MIN=30,TURN_MAX=90;
    /** The directions tried at one look before it stands still. */
    public static final int TURNS_TRIED=4;
    /** The foot-ripple wavelength for {@link #glide()}, blocks of travel for one phase. */
    public static final double GLIDE_WAVE=.08;
    /** Entity type numbers (chunks and ticks). */
    public static final int TRACKING_RANGE=2,UPDATE_INTERVAL=20;

    private static final EntityDataAccessor<Boolean> WITHDRAWN=SynchedEntityData.defineId(Crawler.class,EntityDataSerializers.BOOLEAN);

    private int age,checks,withdrawLeft,baseY=Integer.MIN_VALUE;
    private boolean startLiquid,started,idle;
    /** The cell and level it is heading into until the next look; {@link #planY} is the y it takes on entering. */
    private int planY;
    private double crawled,lastX=Double.NaN,lastZ=Double.NaN;

    protected Crawler(EntityType<?> type,Level level) {
        super(type,level);
        setNoGravity(true);
        noPhysics=true;
        setYRot(random.nextFloat()*360F);
    }

    /** A builder for a crawler's type: MISC, never saved or summoned, tracked to 32 blocks, updated every 20 ticks. */
    public static <T extends Crawler> EntityType.Builder<T> typeBuilder(EntityType.EntityFactory<T> factory,float width,float height) {
        return EntityType.Builder.<T>of(factory,MobCategory.MISC).sized(width,height).clientTrackingRange(TRACKING_RANGE)
                .updateInterval(UPDATE_INTERVAL).noSave().noSummon();
    }
    /** The resource key for a type id of this mod (for {@code typeBuilder(...).build(key)}). */
    public static ResourceKey<EntityType<?>> typeKey(String path) {
        return ResourceKey.create(Registries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {data.define(WITHDRAWN,false);}

    // ---------------------------------------------------------------- what a subclass says

    /** Blocks a tick along the heading while it crawls. */
    protected abstract double crawlSpeed();
    /** The most blocks above where it was put that it climbs: one. */
    protected int maxClimb() {return MAX_CLIMB;}
    /** Whether a block is something the crawler can climb onto although it is not a full block (a stem, a bulrush). Default no. */
    protected boolean climbable(BlockState state) {return false;}
    /** The random source of its choices (turns, wandering, time in the shell); a seam so a test can seed it. */
    protected RandomSource rng() {return random;}
    /** How much a meal of it feeds. */
    @Override public float worth() {return .05F;}

    // ---------------------------------------------------------------- the terrain it reads

    /** What the crawler asks of the world: two questions about one cell. A seam so a test walks it over an array. */
    public interface Terrain {
        /** The cell holds something that blocks it and can be stood on (a block, or a stem it may climb). */
        boolean solid(int x,int y,int z);
        /** The cell holds water (or any liquid). */
        boolean liquid(int x,int y,int z);
    }

    /** The world as a Terrain; a cell in an unloaded chunk is solid, so it turns back from it. */
    protected Terrain terrain() {
        Level level=level();
        return new Terrain() {
            private final BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
            @Override public boolean solid(int x,int y,int z) {
                at.set(x,y,z);
                if(!level.isLoaded(at)) return true;
                BlockState state=level.getBlockState(at);
                return !state.getCollisionShape(level,at).isEmpty()||climbable(state);
            }
            @Override public boolean liquid(int x,int y,int z) {
                at.set(x,y,z);
                return level.isLoaded(at)&&!level.getFluidState(at).isEmpty();
            }
        };
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** What a look finds. */
    public enum Verdict {OK,CLIMB,DROP,EDGE}
    /** A look's answer: the verdict and the y it would stand at. */
    public record Step(Verdict verdict,int y) {}

    /** Whether it can stand in a cell: something solid under it and nothing solid in it. */
    public static boolean canSit(Terrain t,int x,int y,int z) {return t.solid(x,y-1,z)&&!t.solid(x,y,z);}

    /** What stepping from the cell {@code (x,y,z)} into the column {@code (tx,tz)} finds. {@code baseY} is where it was put. */
    public static Step probe(Terrain t,int x,int y,int z,int tx,int tz,int baseY,int maxClimb) {
        boolean wet=t.liquid(x,y,z);
        if(!t.solid(tx,y,tz)) {
            if(t.solid(tx,y-1,tz)) return t.liquid(tx,y,tz)==wet?new Step(Verdict.OK,y):new Step(Verdict.EDGE,y);
            if(y-1>=baseY&&!t.solid(tx,y-1,tz)&&t.solid(tx,y-2,tz)) return t.liquid(tx,y-1,tz)==wet?new Step(Verdict.DROP,y-1):new Step(Verdict.EDGE,y);
            return new Step(Verdict.EDGE,y);
        }
        if(y+1-baseY<=maxClimb&&!t.solid(tx,y+1,tz)) return t.liquid(tx,y+1,tz)==wet?new Step(Verdict.CLIMB,y+1):new Step(Verdict.EDGE,y);
        return new Step(Verdict.EDGE,y);
    }

    /** A look along a heading from a point: the cell ahead, and the two side cells of a diagonal, must all give the same
     *  verdict at the same y (no corner clipped). Returns the step, or EDGE. */
    public static Step look(Terrain t,double px,double pz,int y,float yawDegrees,int baseY,int maxClimb) {
        double rad=Math.toRadians(yawDegrees);
        double ax=px-Math.sin(rad)*LOOK,az=pz+Math.cos(rad)*LOOK;
        int cx=(int)Math.floor(px),cz=(int)Math.floor(pz),tx=(int)Math.floor(ax),tz=(int)Math.floor(az);
        if(tx==cx&&tz==cz) return new Step(Verdict.OK,y);
        Step ahead=probe(t,cx,y,cz,tx,tz,baseY,maxClimb);
        if(ahead.verdict()==Verdict.EDGE) return ahead;
        if(tx!=cx&&tz!=cz) {
            Step sideX=probe(t,cx,y,cz,tx,cz,baseY,maxClimb),sideZ=probe(t,cx,y,cz,cx,tz,baseY,maxClimb);
            if(!sideX.equals(ahead)||!sideZ.equals(ahead)) return new Step(Verdict.EDGE,y);
        }
        return ahead;
    }

    /** The turn at an edge: {@link #TURN_MIN} to {@link #TURN_MAX} degrees either way. */
    public static float edgeTurn(RandomSource random) {
        float amount=TURN_MIN+random.nextFloat()*(TURN_MAX-TURN_MIN);
        return random.nextBoolean()?amount:-amount;
    }
    /** The small wander nudge of one look in four: 5 to 20 degrees either way; 0 otherwise. */
    public static float wander(RandomSource random) {
        if(random.nextInt(4)!=0) return 0;
        float amount=5F+random.nextFloat()*15F;
        return random.nextBoolean()?amount:-amount;
    }
    /** Ticks in the shell after a hit or a touch. */
    public static int withdrawTicks(RandomSource random) {return WITHDRAW_MIN+random.nextInt(WITHDRAW_MAX-WITHDRAW_MIN+1);}

    // ---------------------------------------------------------------- state

    public boolean withdrawn() {return entityData.get(WITHDRAWN);}
    /** Client easing for the renderer: 0..1 how far into the shell ({@code shut}) and how far flipped under the film ({@code flip}), a step of {@link #EASE} a tick, with last tick's value for the frame lerp. */
    public float shut,shutO,flip,flipO;
    public static final float EASE=.08F;
    /** Whether it hangs upside down under the surface film (the pond snail); the easing follows it. */
    protected boolean flipped() {return false;}
    public int age() {return age;}
    /** How many looks it has made. */
    public int checks() {return checks;}
    /** The y it was put at; it climbs at most {@link #maxClimb()} above it. */
    public int baseY() {return baseY;}
    /** Whether every direction was closed at the last look (it stands until the next). */
    public boolean stuck() {return idle;}
    /** The foot ripple phase 0..1 for the renderer, from the distance it has travelled (on either side). */
    public float glide() {return (float)((crawled/GLIDE_WAVE)%1.0);}
    /** Ticks left in the shell. */
    public int withdrawLeft() {return withdrawLeft;}

    /** Pulls into the shell for {@code ticks}. */
    public void withdraw(int ticks) {
        withdrawLeft=Math.max(withdrawLeft,ticks);
        entityData.set(WITHDRAWN,true);
    }
    /** A hit: into the shell; a second hit while in it discards the crawler (no item). */
    public void hit() {
        if(withdrawn()) {discard();return;}
        withdraw(withdrawTicks(rng()));
    }

    // ---------------------------------------------------------------- one tick

    /** One tick, on the server or the client. Public so a test drives it without a level. Only the server moves and decides;
     *  the client counts the distance the position packets carried it, for the foot ripple. */
    public final void advance(boolean server) {
        age++;
        shutO=shut;shut=Math.clamp(shut+(withdrawn()?EASE:-EASE),0F,1F);
        flipO=flip;flip=Math.clamp(flip+(flipped()?EASE:-EASE),0F,1F);
        if(!getDeltaMovement().equals(Vec3.ZERO)) setDeltaMovement(Vec3.ZERO);
        if(!Double.isNaN(lastX)) crawled+=Math.hypot(getX()-lastX,getZ()-lastZ);
        lastX=getX();lastZ=getZ();
        if(!server) return;
        if(withdrawLeft>0&&--withdrawLeft==0) entityData.set(WITHDRAWN,false);
        if(withdrawn()) return;
        if(!started) {start();}
        if((age+Math.floorMod(getUUID().hashCode(),CHECK_EVERY))%CHECK_EVERY==0) look();
        if(idle) return;
        double speed=crawlSpeed();
        double rad=Math.toRadians(getYRot());
        double nx=getX()-Math.sin(rad)*speed,nz=getZ()+Math.cos(rad)*speed;
        int oldCx=blockPosition().getX(),oldCz=blockPosition().getZ();
        int newCx=(int)Math.floor(nx),newCz=(int)Math.floor(nz);
        double y=getY();
        if(newCx!=oldCx||newCz!=oldCz) y=planY;
        setPos(nx,y,nz);
    }

    private void start() {
        started=true;
        baseY=(int)Math.floor(getY());
        planY=baseY;
        startLiquid=terrain().liquid(blockPosition().getX(),baseY,blockPosition().getZ());
    }

    /** The look: re-support, then the cell ahead; turn and look again at an edge. */
    private void look() {
        checks++;
        Terrain t=terrain();
        int x=(int)Math.floor(getX()),z=(int)Math.floor(getZ()),y=(int)Math.floor(getY());
        if(t.liquid(x,y,z)!=startLiquid) {discard();return;}
        if(!canSit(t,x,y,z)) {
            // The block under it was taken away: one block down if there is ground there, otherwise it is gone.
            if(y-1>=baseY-1&&canSit(t,x,y-1,z)) {setPos(getX(),y-1,getZ());y--;} else {discard();return;}
        }
        float yaw=getYRot();
        float wander=wander(rng());
        if(wander!=0) yaw+=wander;
        for(int tries=0;tries<=TURNS_TRIED;tries++) {
            Step step=look(t,getX(),getZ(),y,yaw,baseY,maxClimb());
            if(step.verdict()!=Verdict.EDGE) {
                setYRot(yaw);planY=step.y();idle=false;
                return;
            }
            yaw+=edgeTurn(rng());
        }
        idle=true;
    }

    @Override public void tick() {
        var level=level();
        advance(level!=null&&!level.isClientSide());
    }

    // ---------------------------------------------------------------- Prey

    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive()&&!withdrawn();}

    // ---------------------------------------------------------------- the player, damage

    /** A touch (right-click): into the shell. */
    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        if(!isAlive()) return InteractionResult.PASS;
        if(!level().isClientSide()&&!withdrawn()) withdraw(withdrawTicks(rng()));
        return InteractionResult.SUCCESS;
    }
    /** A hit from a player: shell, then gone. */
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if(attacker instanceof Player) {
            if(!level().isClientSide()) hit();
            return true;
        }
        return false;
    }
    /** Any other damage (an arrow, an explosion) counts as a hit; nothing is hurt, a crawler has no health. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        hit();
        return false;
    }

    // ---------------------------------------------------------------- an Entity that is only a creature on a leaf

    /** Never saved: a reload clears them; what puts them down puts more. */
    @Override public boolean shouldBeSaved() {return false;}
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
    @Override public boolean isPickable() {return isAlive();}
    @Override public boolean isPushable() {return false;}
    @Override public boolean canBeCollidedWith(Entity other) {return false;}
    @Override public boolean isAttackable() {return true;}
    @Override public boolean canBeHitByProjectile() {return false;}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
}
