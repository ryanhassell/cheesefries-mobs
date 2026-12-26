package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.function.Predicate;

public final class YetiCrabCluster extends SwarmEntity {

    public static final int COUNT_MIN=3,COUNT_MAX=5,DRAW_CAP=5;
    /** The hitbox: a cluster of full-size crabs about two and a half blocks across and high (so a hit lands on any crab of the ring). */
    public static final float WIDTH=2.4F,HEIGHT=2.4F;
    /** Members sit on a ring of 1.3 blocks (five on a pentagon, 1.53 apart, a full-size crab being about 1.4 wide); a block of wall must stand behind it above and below. */
    public static final Shape.Wall SHAPE=new Shape.Wall(1.3,1.0);
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.1;
    /** The wall is looked at every this many ticks (staggered by the UUID). */
    public static final int CHECK_EVERY=20;
    /** How long the drop-off of one crab lasts on the client (ticks), and the shuffle's period. */
    public static final int DROP_TICKS=40;
    /** Ticks between two hits that each drop a crab (the invulnerability gap of any mob). */
    public static final int HIT_GAP=10;

    // ---------------------------------------------------------------- where it may stand (pure)

    /** How far (blocks) the site search reaches from where the cluster is put: across, down and up. */
    public static final int SEARCH_REACH=4,SEARCH_DOWN=3,SEARCH_UP=10;
    /** A vent block of a smoker must be within this many blocks across and this many up from the cell (a chimney leans a tenth of a block
     *  a block and wanders a third: the orifice of the stem a cell leans on is within three across). */
    public static final int VENT_REACH=3,VENT_ABOVE=24,VENT_BELOW=1;
    /** At least this many of the nine blocks behind a cell's three-by-three patch must be wall, and this many of the nine cells in front water. */
    public static final int WALL_NEEDED=5,WATER_NEEDED=5;
    /** A new cluster keeps this far (blocks) from the cell of another. */
    public static final double APART=2.5;

    /** What a site search needs to know of the world (a test gives it a grid). */
    public interface Terrain {
        boolean water(int x,int y,int z);
        /** A block of the chimney's own rock (sulfide, the vent, gypsum crust, blackstone). */
        boolean wall(int x,int y,int z);
        /** The vent block of a smoker's orifice. */
        boolean vent(int x,int y,int z);
    }
    /** The cell the cluster's middle is in, the face it clings to (the way from the cell to the wall) and how good the site is. */
    public record Site(BlockPos cell,Direction face,int score) {}

    /** Pure: whether a smoker's orifice stands near (x, y, z): within {@link #VENT_REACH} across, {@link #VENT_BELOW} below and
     *  {@link #VENT_ABOVE} above. */
    public static boolean ventNear(Terrain t,int x,int y,int z) {
        return ventNear(t,x,y,z,VENT_REACH,VENT_BELOW,VENT_ABOVE);
    }
    private static boolean ventNear(Terrain t,int x,int y,int z,int reach,int below,int above) {
        for(int dy=-below;dy<=above;dy++) for(int dx=-reach;dx<=reach;dx++) for(int dz=-reach;dz<=reach;dz++)
            if(t.vent(x+dx,y+dy,z+dz)) return true;
        return false;
    }
    /** Pure: the horizontal unit step along a face (the axis the cluster spreads across). */
    private static int[] along(Direction face) {return face.getAxis()==Direction.Axis.X?new int[]{0,1}:new int[]{1,0};}
    /** Pure: the score of a cell and a face, or -1 when the cluster cannot cling there: the cell is water and the cell over it too, the wall
     *  is behind the cell and behind the one above or below it, at least {@link #WALL_NEEDED} of the nine blocks behind the cell's
     *  three-by-three patch are wall and {@link #WATER_NEEDED} of the nine in front are water, and a smoker's vent is near. */
    public static int fits(Terrain t,int x,int y,int z,Direction face) {
        if(face.getAxis()==Direction.Axis.Y) return -1;
        if(!t.water(x,y,z)||!t.water(x,y+1,z)) return -1;
        int fx=face.getStepX(),fz=face.getStepZ();
        if(!t.wall(x+fx,y,z+fz)||!(t.wall(x+fx,y+1,z+fz)||t.wall(x+fx,y-1,z+fz))) return -1;
        var a=along(face);
        int wall=0,water=0;
        for(int k=-1;k<=1;k++) for(int dy=-1;dy<=1;dy++) {
            int px=x+a[0]*k,pz=z+a[1]*k;
            if(t.wall(px+fx,y+dy,pz+fz)) wall++;
            if(t.water(px,y+dy,pz)) water++;
        }
        if(wall<WALL_NEEDED||water<WATER_NEEDED) return -1;
        if(!ventNear(t,x,y,z)) return -1;
        return wall*10+water;
    }
    /** Pure: the best site within the search box of {@code from}, or null: the highest {@link #fits} score, the nearer cell to the vent
     *  side (lower) on a tie, then the seed. {@code free} says whether a cell may be used (another cluster is not too near). */
    public static Site findSite(Terrain t,BlockPos from,long seed,Predicate<BlockPos> free) {
        Site best=null;
        long bestKey=Long.MIN_VALUE;
        for(int dy=-SEARCH_DOWN;dy<=SEARCH_UP;dy++) for(int dx=-SEARCH_REACH;dx<=SEARCH_REACH;dx++) for(int dz=-SEARCH_REACH;dz<=SEARCH_REACH;dz++) {
            int x=from.getX()+dx,y=from.getY()+dy,z=from.getZ()+dz;
            if(!t.water(x,y,z)) continue;
            for(var face:Direction.Plane.HORIZONTAL) {
                int score=fits(t,x,y,z,face);
                if(score<0) continue;
                var cell=new BlockPos(x,y,z);
                if(free!=null&&!free.test(cell)) continue;
                long h=seed^(x*0x9E3779B97F4A7C15L)^(y*0xC2B2AE3D27D4EB4FL)^(z*0x165667B19E3779F9L)^face.ordinal();
                h^=h>>>29;h*=0xBF58476D1CE4E5B9L;h^=h>>>32;
                long key=((long)score<<32)|(h&0x7FFFFFFFL);
                if(key>bestKey) {bestKey=key;best=new Site(cell,face,score);}
            }
        }
        return best;
    }

    /** The world as a {@link Terrain}: water is water, wall is the chimney's rock, vent is a {@code sulfide_vent}. */
    public static Terrain terrain(LevelReader level) {
        return terrain(level,p->ready(level,p));
    }
    // A FULL ticket can exist while generation is still pending. Never join that future.
    private static boolean ready(LevelReader level,int cx,int cz) {
        return level instanceof ServerLevel server?server.getChunkSource().getChunkNow(cx,cz)!=null:level.hasChunk(cx,cz);
    }
    private static boolean ready(LevelReader level,BlockPos pos) {
        return ready(level,pos.getX()>>4,pos.getZ()>>4);
    }
    // One synchronous search extends four cells, then up to three more for the orifice.
    // Snapshot at most four chunks for that search only. A missing neighbour cannot
    // supply evidence, but a complete site on the loaded side still counts.
    private static Terrain searchTerrain(LevelReader level,BlockPos from) {
        int reach=SEARCH_REACH+VENT_REACH;
        int x0=(from.getX()-reach)>>4,z0=(from.getZ()-reach)>>4;
        int x1=(from.getX()+reach)>>4,z1=(from.getZ()+reach)>>4;
        int width=x1-x0+1;
        var loaded=new boolean[width*(z1-z0+1)];
        for(int z=z0;z<=z1;z++) for(int x=x0;x<=x1;x++)
            loaded[(z-z0)*width+x-x0]=ready(level,x,z);
        return terrain(level,p->loaded[((p.getZ()>>4)-z0)*width+(p.getX()>>4)-x0]);
    }
    private static Terrain terrain(LevelReader level,Predicate<BlockPos> loaded) {
        return new Terrain() {
            private final BlockPos.MutableBlockPos m=new BlockPos.MutableBlockPos();
            @Override public boolean water(int x,int y,int z) {return loaded.test(m.set(x,y,z))&&level.getFluidState(m).is(FluidTags.WATER);}
            @Override public boolean wall(int x,int y,int z) {return loaded.test(m.set(x,y,z))&&isWall(level.getBlockState(m));}
            @Override public boolean vent(int x,int y,int z) {return loaded.test(m.set(x,y,z))&&level.getBlockState(m).is(WorldgenContent.SULFIDE_VENT);}
        };
    }
    /** The rock a chimney is built of (HydrothermalVents.chimneyRock): sulfide, the vent, the gypsum crust and blackstone. */
    public static boolean isWall(BlockState state) {
        return state.is(WorldgenContent.SULFIDE)||state.is(WorldgenContent.SULFIDE_VENT)||state.is(WorldgenContent.GYPSUM)||state.is(Blocks.BLACKSTONE);
    }
    /** Whether the stock may put a cluster at {@code pos} (water, with a smoker's wall within reach). */
    public static boolean hasSite(LevelReader level,BlockPos pos) {
        return findSite(searchTerrain(level,pos),pos,0L,null)!=null;
    }
    // The caller has already checked the planet and the hydrothermal biome.
    // Keep MobSpawns.inVentChimney's separate window around the initial water cell.
    static boolean hasVentSite(LevelReader level,BlockPos pos) {
        var t=searchTerrain(level,pos);
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        return t.water(x,y,z)&&ventNear(t,x,y,z,MobSpawns.VENT_REACH,MobSpawns.VENT_BELOW,MobSpawns.VENT_ABOVE)
                &&findSite(t,pos,0L,null)!=null;
    }

    private static boolean vanillaOcean(Level level) {
        return level.dimension()==Level.OVERWORLD&&MobSpawns.planet(level)==null;
    }
    private static boolean vanillaWall(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(Blocks.GRAVEL)||state.is(Blocks.MAGMA_BLOCK);
    }
    /** Ordinary oceans have no smoker chimneys. Keep the 2.4-wide spawn box clear of the cliff
     *  by sampling two blocks from it, then settling one block toward the submerged face. */
    public static boolean hasVanillaSite(ServerLevel level,BlockPos pos) {
        return hasVanillaSite((ServerLevelAccessor)level,pos);
    }
    static boolean hasVanillaSite(ServerLevelAccessor level,BlockPos pos) {
        return vanillaOcean(level.getLevel())&&vanillaSite(level,pos)!=null;
    }
    private static Site vanillaSite(ServerLevelAccessor level,BlockPos pos) {
        if(!ready(level,pos)||!level.getFluidState(pos).is(FluidTags.WATER)||!level.getBlockState(pos.below()).isSolid()) return null;
        var chunk=ChunkPos.containing(pos);
        for(var face:Direction.Plane.HORIZONTAL) {
            var cell=pos.above().relative(face);
            var wall=cell.relative(face);
            if(!chunk.equals(ChunkPos.containing(wall))||!level.getWorldBorder().isWithinBounds(wall)) continue;
            if(!vanillaWall(level.getBlockState(wall))||!vanillaWall(level.getBlockState(wall.below()))) continue;
            if(level.getFluidState(cell.below()).is(FluidTags.WATER)&&level.getFluidState(cell).is(FluidTags.WATER)
                    &&level.getFluidState(cell.above()).is(FluidTags.WATER)&&clear(level.getLevel(),cell,null)) return new Site(cell,face,0);
        }
        return null;
    }

    // ---------------------------------------------------------------- the animal

    private static final EntityDataAccessor<Byte> FACE=SynchedEntityData.defineId(YetiCrabCluster.class,EntityDataSerializers.BYTE);
    /** No site was found when it was put down: it is gone on its first tick. */
    private boolean orphan;
    private final YetiCrabCurrent current;
    /** The tick of the last crab to drop (so a swing that lands twice drops one). */
    private int lastDrop=-HIT_GAP;
    /** Client only: the count last seen, the crab that has just dropped off (its index) and its age in ticks (-1: none). */
    private int lastCount=-1,dropIndex=-1,dropAge=-1,dropAgeO=-1;

    public YetiCrabCluster(EntityType<? extends YetiCrabCluster> type,Level level) {
        super(type,level);
        current=level.isClientSide()?new YetiCrabCurrent():null;
        setNoGravity(true);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FACE,(byte)Direction.NORTH.get2DDataValue());
    }
    @Override public Shape shape() {return SHAPE;}
    @Override public int maxCount() {return COUNT_MAX;}
    @Override public String foodId() {return FoodWeb.YETI_CRAB;}
    /** A yeti crab is a meal of .40 in the food web, though nothing in the mod eats it. */
    @Override public float worth() {return .40F;}
    @Override public boolean isPushable() {return false;}
    /** It clings to the face of rock beside it: the rock is no suffocation. */
    @Override public boolean isInWall() {return false;}
    /** The wall holds it; water, a push or a current cannot move it. */
    @Override public void travel(Vec3 input) {setDeltaMovement(Vec3.ZERO);}
    @Override public boolean scares(LivingEntity e) {return false;}

    // ---------------------------------------------------------------- the render contract

    /** The way from the cluster to its wall (horizontal): the face it clings to. */
    public Direction face() {return Direction.from2DDataValue(entityData.get(FACE));}
    public void setFace(Direction face) {if(face.getAxis()!=Direction.Axis.Y) entityData.set(FACE,(byte)face.get2DDataValue());}
    /** How many crabs the client draws: all of them, never more than {@link #DRAW_CAP}. */
    public int drawn() {return Math.clamp(count(),0,DRAW_CAP);}
    /** Client only: the index of the crab that has just dropped off (-1: none) and its age at a partial tick (-1: none). The drop lasts
     *  {@link #DROP_TICKS}; the crab that goes is the one with the highest index, and the layout of a member is a function of its index. */
    public int dropIndex() {return dropAge<0?-1:dropIndex;}
    public float dropAge(float partial) {return dropAge<0?-1F:dropAgeO<0?dropAge:Mth.lerp(partial,dropAgeO,dropAge);}
    /** Water flow at local X offsets -1, 0 and +1, in that order. */
    public float current(int strip,float partial) {return current==null?0:current.sample(strip,partial);}
    /** The cell of the cluster's middle (the water cell it is in front of the wall from). */
    public BlockPos cell() {return BlockPos.containing(getX(),getY()+HEIGHT/2.0,getZ());}
    /** The block it clings to. */
    public BlockPos wallPos() {return cell().relative(face());}

    // ---------------------------------------------------------------- the step

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            trackDrops();
            current.tick(level(),position(),face(),tickCount+getId(),
                    isAlive()&&count()>0&&isInWater()&&!isNoAi()&&!isPassenger()&&getScale()==1);
        }
    }
    private void trackDrops() {
        int count=count();
        dropAgeO=dropAge;
        if(lastCount>=0&&count<lastCount) {dropIndex=count;dropAge=0;dropAgeO=-1;}
        else if(dropAge>=0) dropAge=dropAge+1>=DROP_TICKS?-1:dropAge+1;
        lastCount=count;
    }
    /** One server tick of its own, public so a test drives it without a server: no motion; gone when it has no wall (on its first tick if
     *  it found none, then every {@link #CHECK_EVERY} ticks); and the facing kept. */
    @Override public void serverStep() {
        setDeltaMovement(Vec3.ZERO);
        float yaw=face().toYRot();
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        if(orphan) {letGo();return;}
        if(((tickCount+Math.floorMod(getUUID().hashCode(),CHECK_EVERY))%CHECK_EVERY)==0&&!anchored()) letGo();
    }
    /** Recheck the saved face after reload and when the supporting rock changes. */
    public boolean anchored() {
        return anchored(level(),wallPos());
    }
    static boolean anchored(LevelReader level,BlockPos pos) {
        // Keep an existing cluster until the next scheduled check can see its support.
        if(!ready(level,pos)) return true;
        var wall=level.getBlockState(pos);
        return isWall(wall)||vanillaWall(wall)&&level instanceof Level sea&&vanillaOcean(sea);
    }
    private void letGo() {
        if(level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+HEIGHT/2.0,getZ(),8,.5,.5,.5,0);
        setCount(0);
        discard();
    }
    public boolean orphaned() {return orphan;}

    // ---------------------------------------------------------------- a hit drops a crab

    /** Any hit drops one crab off the face; a command or the void kills the whole cluster as for any animal. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {discard();return true;}
        if(!isAlive()||isInvulnerable()||count()<=0||tickCount-lastDrop<HIT_GAP) return false;
        lastDrop=tickCount;
        dropOne();
        return true;
    }
    /** One crab falls off: count minus one and one vanilla bubble burst; at none the cluster is gone. No scatter, no fleeing. */
    public void dropOne() {
        int left=count()-1;
        // These losses bypass ordinary damage. Play once before the last crab is discarded.
        if(!level().isClientSide()) playSound(left<=0?WildlifeSounds.YETI_CRAB_CLUSTER_DEATH:
                WildlifeSounds.YETI_CRAB_CLUSTER_HURT,.42F,.95F+random.nextFloat()*.1F);
        if(level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+HEIGHT/2.0,getZ(),6,.4,.4,.4,0);
        if(left<=0) {setCount(0);discard();return;}
        setCount(left);
    }

    // ---------------------------------------------------------------- where it comes from

    /** Three to five, evenly. */
    public static int rollCount(RandomSource random) {return COUNT_MIN+random.nextInt(COUNT_MAX-COUNT_MIN+1);}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        var server=level.getLevel();
        if(server==null) orphan=true;
        else if(reason==EntitySpawnReason.NATURAL&&vanillaOcean(server)) {
            setCount(rollCount(random));
            var site=vanillaSite(level,blockPosition());
            if(site==null) orphan=true;else place(site);
        } else settle(server);
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** Rolls the count and looks for a wall near where it was put: on a smoker's chimney it clings there, anywhere else it is
     *  {@link #orphaned} (gone on its first tick). Returns whether it found one. */
    public boolean settle(Level level) {
        setCount(rollCount(random));
        var site=findSite(searchTerrain(level,blockPosition()),blockPosition(),random.nextLong(),cell->clear(level,cell,this));
        if(site==null) {orphan=true;return false;}
        place(site);
        return true;
    }
    /** Puts the cluster on a site: its middle on the cell's middle, its face set. */
    public void place(Site site) {
        setFace(site.face());
        setPos(site.cell().getX()+.5,site.cell().getY()+.5-HEIGHT/2.0,site.cell().getZ()+.5);
        float yaw=site.face().toYRot();
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        home=blockPosition();
        orphan=false;
    }
    /** Whether no other cluster has its cell within {@link #APART} blocks of {@code cell} (one box query). */
    private static boolean clear(Level level,BlockPos cell,YetiCrabCluster self) {
        var box=new AABB(cell).inflate(APART);
        for(var other:level.getEntitiesOfClass(YetiCrabCluster.class,box,c->c!=self&&c.isAlive()))
            if(other.cell().distSqr(cell)<APART*APART) return false;
        return true;
    }

    /** The stock puts it where a smoker's wall is in reach; a spawn egg or a command needs the same wall (else it is gone). */
    public static boolean checkSpawnRules(EntityType<YetiCrabCluster> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.NATURAL&&level instanceof ServerLevelAccessor region&&vanillaOcean(region.getLevel())) return vanillaSite(region,pos)!=null;
        return ready(level,pos)&&level.getFluidState(pos).is(FluidTags.WATER)&&hasSite(level,pos);
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Face",face().get2DDataValue());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setFace(Direction.from2DDataValue(input.getIntOr("Face",Direction.NORTH.get2DDataValue())));
    }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.YETI_CRAB_CLUSTER_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.YETI_CRAB_CLUSTER_DEATH;}
}
