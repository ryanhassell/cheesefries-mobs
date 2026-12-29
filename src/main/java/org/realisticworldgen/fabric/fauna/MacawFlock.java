package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.List;

/** One flock, one canopy and at most one mineral bank expedition each morning. */
public final class MacawFlock extends BirdFlock {
    private static final BirdEggs.Species MACAW=BirdEggs.Species.MACAW;
    private BlockPos home;
    private long visited=Long.MIN_VALUE;
    private MacawSites.Landing bank;
    private int transit,depart;
    private boolean outward;
    private List<MacawSites.Landing> seats=List.of();
    private BlockPos seatCentre;
    private boolean wallSeats;
    private int refresh,seatLimit;
    public MacawFlock(EntityType<? extends BirdFlock> type,Level level) {super(type,level);}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(level,difficulty,reason,group);
        setCount(rollCount(random,8,20));
        if(level instanceof ServerLevel server)home=MacawSites.canopy(server,blockPosition());
        if(home==null)home=blockPosition().immutable();
        roost(home,Direction.UP);
        depart=25;
        return data;
    }

    @Override protected boolean canForage() {return false;}
    @Override protected int surfaceAt(int x,int z) {
        if(!level().hasChunkAt(new BlockPos(x,0,z)))return blockPosition().getY()-3;
        return super.surfaceAt(x,z);
    }
    @Override public void roost(BlockPos pos,Direction face) {
        // A daytime trip can end at a different tree from home. Check the actual touchdown cell.
        if(face==Direction.UP&&mode()==Mode.STREAM&&!MacawCanopy.holds(level(),pos)) {
            startWheel(getX()+1,getZ());
            return;
        }
        resetFallDistance();
        super.roost(pos,face);
        setArea(position());
    }
    public boolean onBank() {return mode()==Mode.ROOST&&roostFace().getAxis().isHorizontal();}
    static boolean morning(long time) {return Math.floorMod(time,24000)<3500;}
    /** Client cache. Birds without a free place keep circling above the bank or the tree. */
    public List<MacawSites.Landing> perches() {
        if(mode()!=Mode.ROOST) {
            seatCentre=null;
            return List.of();
        }
        boolean wall=onBank();
        var centre=wall?blockPosition().relative(roostFace()):blockPosition();
        // A growing flock only needs another scan if the previous one stopped at its limit.
        int limit=count();
        boolean moreSeats=wall&&limit>seatLimit&&seats.size()==seatLimit;
        if(tickCount>=refresh||wall!=wallSeats||!centre.equals(seatCentre)||moreSeats) {
            seatCentre=centre;
            wallSeats=wall;
            seatLimit=limit;
            seats=wall?MacawSites.faces(level(),centre,limit,roostFace()):MacawCanopy.seats(level(),centre,limit);
            refresh=tickCount+20;
        }
        return seats;
    }

    private void fly(BlockPos dest,Direction face) {
        outward=face.getAxis().isHorizontal();
        int y=Math.max(dest.getY(),blockPosition().getY())+MacawCanopy.APPROACH_RISE;
        var end=Vec3.atBottomCenterOf(dest);
        var high=new Vec3(end.x,y,end.z);
        var start=position();
        if(onBank()) {
            var away=roostFace().getOpposite();
            for(int step=1;step<=4;step++) {
                var p=blockPosition().relative(away,step);
                if(!level().hasChunkAt(p)||!level().isEmptyBlock(p)||!level().isEmptyBlock(p.above()))break;
                if(step>=3&&level().canSeeSky(p)) {start=Vec3.atCenterOf(p);break;}
            }
        }
        var up=new Vec3(start.x,y,start.z);
        transit=0;
        beginStream(new Stream(start.distanceToSqr(position())>4?List.of(start,up,high,end):List.of(up,high,end),End.ROOST,dest,face));
    }
    private void returnHome() {
        var near=home!=null&&level().hasChunkAt(home)?home:blockPosition();
        var target=MacawCanopy.landing(level(),near);
        if(target==null&&!near.equals(blockPosition()))target=MacawCanopy.landing(level(),blockPosition());
        if(target==null) {
            startWheel(getX()+1,getZ());
            return;
        }
        // A blocked approach alone must not replace the flock's saved home.
        if(home==null||!target.equals(home)&&!MacawCanopy.holds(level(),home))home=target;
        fly(target,Direction.UP);
    }
    @Override protected void onWheelEnd() {
        if((home==null||!level().hasChunkAt(home))&&stocked()&&!isPersistenceRequired()&&!requiresCustomPersistence())discard();
        else returnHome();
    }
    void checkCanopy() {
        if(mode()==Mode.ROOST&&!onBank()&&!MacawCanopy.holds(level(),blockPosition()))startWheel(getX()+1,getZ());
    }
    private static final double ALARM_SQR=49;
    static boolean startles(double distanceSqr,boolean sneaking) {
        return distanceSqr<(sneaking?6:ALARM_SQR);
    }
    void checkRoost() {
        if(tickCount%5!=0)return;
        checkCanopy();
        if(mode()!=Mode.ROOST)return;
        // A quiet observer must not hide someone else approaching the same bank or canopy.
        Player nearest=null;
        double best=ALARM_SQR;
        for(var player:level().players()) {
            double d=distanceToSqr(player);
            if(d<best&&player.isAlive()&&!player.isSpectator()&&player.level()==level()&&startles(d,player.isShiftKeyDown())) {
                nearest=player;
                best=d;
            }
        }
        if(nearest!=null)startWheel(nearest.getX(),nearest.getZ());
    }
    @Override public void serverStep() {
        if(!(level() instanceof ServerLevel server))return;
        resetFallDistance();
        if(home==null)home=blockPosition().immutable();
        if(mode()==Mode.STREAM) {
            if(stream()==null||++transit>400||horizontalCollision||verticalCollision&&transit>10||!server.hasChunkAt(stream().roostAt())) {
                startWheel(getX()+1,getZ());
            } else if(outward&&(transit%20==0||position().distanceToSqr(Vec3.atCenterOf(bank.air()))<9)
                    &&!MacawSites.holds(server,bank))returnHome();
        }
        super.serverStep();
        checkRoost();
        if(mode()!=Mode.ROOST)return;
        long clock=server.getDefaultClockTime();
        if(!isSilent()&&Math.floorMod(clock,24000)<12500&&((tickCount+seed())&511)==0)
            playSound(BigFaunaCall.MACAW_RASP.event(),.117F,.95F+random.nextFloat()*.1F);
        if(tickCount%20!=0)return;
        if(Math.floorMod(clock,24000)<12500&&random.nextInt(600)==0)spawnAtLocation(server,Items.FEATHER);
        if(onBank()) {
            if(bank==null)bank=MacawSites.restore(server,blockPosition(),roostFace());
            if(!morning(clock)||!MacawSites.holds(server,bank))returnHome();
            return;
        }
        if(tickCount%400==0)nest(server);
        long day=Math.floorDiv(clock,24000);
        if(morning(clock)&&day!=visited&&tickCount>=depart) {
            visited=day;
            bank=MacawSites.bank(server,home);
            if(bank!=null)fly(bank.air(),bank.face());
        } else if(!morning(clock)&&Math.floorMod(clock,24000)<11200&&tickCount%1200==0) {
            var landing=MacawSites.canopy(server,home.offset(random.nextInt(49)-24,0,random.nextInt(49)-24));
            if(landing!=null&&landing.distSqr(blockPosition())>100)fly(landing,Direction.UP);
        }
    }
    private void nest(ServerLevel level) {
        if(!level.hasChunkAt(home)||!BirdSeason.nesting(level,home)||!NestLedger.allows(level,home,MACAW)
                ||!org.realisticworldgen.fabric.mob.NaturalSite.griefing(level))return;
        var current=nextNest();
        if(current!=null) {
            if(!level.hasChunkAt(current)||level.getBlockState(current).is(MacawContent.CLUTCH))return;
            releaseNest(current);
            NestClaims.release(level,current,getUUID(),null);
        }
        var at=MacawNestBlock.find(level,home);
        if(at==null||!NestClaims.claim(level,at,getUUID(),null))return;
        if(!MacawNestBlock.lay(level,at)) {
            NestClaims.release(level,at,getUUID(),null);
            return;
        }
        NestLedger.of(level).plan(at,MACAW,BirdNestBlock.Kind.HOLLOW,level.getGameTime());
        addNest(at);
    }
    static LevelClock.Fledger fledger(LevelClock.Fledger previous) {
        return (level,nest,species,n)->{
            if(species!=MACAW){previous.fledge(level,nest,species,n);return;}
            var centre=Vec3.atCenterOf(nest);
            var adults=level.getEntitiesOfClass(MacawFlock.class,new AABB(nest).inflate(64),f->f.isAlive())
                    .stream().min(java.util.Comparator.comparingDouble(f->f.distanceToSqr(centre))).orElse(null);
            if(adults!=null){adults.setCount(Math.min(20,adults.count()+n));return;}
            var family=MacawContent.MACAW.create(level,EntitySpawnReason.NATURAL);
            if(family==null)return;
            family.home=MacawSites.canopy(level,nest);
            if(family.home==null)family.home=nest.relative(level.getBlockState(nest).getValue(TreeHollowBlock.FACING));
            family.roost(family.home,Direction.UP);
            family.setCount(8);
            family.setStocked(true);
            level.addFreshEntity(family);
        };
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(home!=null)output.putLong("MacawHome",home.asLong());
        output.putLong("MacawVisit",visited);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        home=BlockPos.of(input.getLongOr("MacawHome",blockPosition().asLong()));
        visited=input.getLongOr("MacawVisit",Long.MIN_VALUE);
    }
}
