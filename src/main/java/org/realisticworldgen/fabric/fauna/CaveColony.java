package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One unsaved flock. ColonyRoutes provides a stable home, population and daily route. */
public final class CaveColony extends BirdFlock implements ShinyCharm.FreshFieldHost {
    private CaveFlight.Path path;
    private CaveFlight.Sample localRoost;
    private BatRefuge refuge;
    private int alarm;
    private int nextFlush;
    private int nextDuty;
    private BlockPos nest;
    private int seed;
    private boolean freshCoat=true;

    // Only a client that followed the passage sees the column build. Joining a
    // flight already above the mouth must not play a second departure.
    private int spiralStart=-1;
    public int spiralStart() {return spiralStart;}

    static int trackExit(Mode mode,int tick,int start) {
        return switch(mode) {
            case STREAM -> tick+1;
            case FEED -> start;
            default -> -1;
        };
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()&&bats())spiralStart=trackExit(mode(),tickCount,spiralStart);
    }

    public CaveColony(EntityType<? extends CaveColony> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    public boolean bats() {return getType()==CaveColonyContent.BATS;}
    @Override protected int memberLimit() {return bats()?120:24;}
    @Override public boolean shouldBeSaved() {return false;}
    @Override public void checkDespawn() {}
    @Override protected boolean canForage() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public void startWheel(double x,double z) {alarm=100;}

    @Override public boolean claimFreshCoat() {
        if(bats()||!freshCoat)return false;
        freshCoat=false;
        return true;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    // A planned flight gets a new entity UUID each time its chamber comes back
    // into range. Keep its look tied to the same world and room as its population.
    UUID oilbirdCoatKey() {
        return path==null?getUUID():new UUID(seed,path.route().room().segment());
    }

    void place(CaveFlight.Path path,int salt) {
        this.path=path;
        population(salt);
        setStocked(true);
        follow(path.at(level().getDefaultClockTime()));
    }

    /** A naturally selected cave has no solved passage to a distant mouth. The flock roosts
     *  and wheels in its own chamber, with the same light response and nest duties. */
    void roostHere() {
        population(getUUID().hashCode());
        localRoost=new CaveFlight.Sample(CaveFlight.Phase.ROOST,position(),Vec3.ZERO);
        setMode(Mode.ROOST);
    }

    private void population(int salt) {
        seed=salt;
        setCount(bats()?40+Math.floorMod(salt,81):8+Math.floorMod(salt,17));
    }

    // A display flock has no home. Natural local roosts also exist with custom rates off.
    boolean restingBats() {
        if(!bats()||mode()!=Mode.ROOST)return false;
        if(localRoost!=null)return !awakeHere();
        return path!=null&&org.realisticworldgen.fabric.SpawnRates.custom()
                &&path.at(level().getDefaultClockTime()).phase()==CaveFlight.Phase.ROOST;
    }

    private boolean awakeHere() {
        return localRoost!=null&&SmallFaunaStock.Rules.night(level().getDefaultClockTime());
    }

    private void follow(CaveFlight.Sample sample) {
        if(sample.phase()!=CaveFlight.Phase.ROOST)refuge=null;
        Vec3 centre=refuge==null?sample.at():refuge.position(level(),sample.at());
        Vec3 at=CaveFlight.clear(level(),centre);
        if(at==null) {discard();return;}
        setPos(at);
        var direction=sample.forward();
        if(direction.horizontalDistanceSqr()>.0001) {
            float heading=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
            setYRot(heading);
            setYBodyRot(heading);
        }
        setDeltaMovement(Vec3.ZERO);
        setMode(switch(sample.phase()) {
            case ROOST -> alarm>0||awakeHere()||refuge!=null&&refuge.moving()?Mode.WHEEL:Mode.ROOST;
            case SPIRAL -> Mode.FEED;
            case OUT,RETURN -> Mode.STREAM;
            case AWAY -> Mode.WHEEL;
        });
    }

    @Override public boolean shouldRenderAtSqrDistance(double dist) {return dist<=160*160;}

    private static boolean carried(net.minecraft.world.item.ItemStack item) {
        return item.getItem() instanceof net.minecraft.world.item.BlockItem placed
                &&placed.getBlock().defaultBlockState().getLightEmission()>0;
    }
    private static int lightReach(boolean bats) {return bats?6:8;}

    static boolean startles(boolean bats,double distanceSqr,boolean sprinting,boolean light) {
        int reach=lightReach(bats);
        return (bats&&sprinting&&distanceSqr<=8*8)||(light&&distanceSqr<=reach*reach);
    }

    private boolean disturbed() {
        boolean bats=bats();
        for(var player:level().players()) {
            if(!player.isAlive()||player.isSpectator())continue;
            double distanceSqr=player.distanceToSqr(this);
            if(distanceSqr>8*8)continue;
            boolean light=carried(player.getMainHandItem())||carried(player.getOffhandItem());
            if(startles(bats,distanceSqr,player.isSprinting(),light))return true;
        }
        // A cave with glow berries is still a roost. Watch for nearby lamps,
        // even when vines or an overhang interrupt block light propagation.
        return level() instanceof net.minecraft.server.level.ServerLevel server&&lampNearby(server,blockPosition(),lightReach(bats));
    }

    /** A fresh flush sends bats circling for 10–20 seconds. A lingering disturbance
     *  keeps the flock up without rolling a new duration on each scan. */
    static int alarmTicks(boolean bats,int remaining,net.minecraft.util.RandomSource random) {
        if(!bats)return 80;
        return remaining>0?Math.max(remaining,80):200+random.nextInt(201);
    }

    static boolean lamp(net.minecraft.world.level.block.state.BlockState state) {
        return state.getLightEmission()>0&&(state.getBlock() instanceof net.minecraft.world.level.block.TorchBlock
                ||state.getBlock() instanceof net.minecraft.world.level.block.LanternBlock
                ||state.is(net.minecraft.world.level.block.Blocks.REDSTONE_LAMP)
                ||state.getBlock() instanceof net.minecraft.world.level.block.AbstractCandleBlock
                ||state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock);
    }

    /** In an unlit room this checks at most eight section palettes, without
     *  touching individual cells or asking the game to load a chunk. */
    static boolean lampNearby(net.minecraft.server.level.ServerLevel server,BlockPos pos,int reach) {
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        int y0=Math.max(server.getMinY(),y-reach),y1=Math.min(server.getMaxY(),y+reach);
        for(int cx=(x-reach)>>4;cx<=(x+reach)>>4;cx++)for(int cz=(z-reach)>>4;cz<=(z+reach)>>4;cz++) {
            var chunk=server.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null)continue;
            for(int cy=y0>>4;cy<=y1>>4;cy++) {
                var section=chunk.getSection(server.getSectionIndexFromSectionY(cy));
                if(section.hasOnlyAir()||!section.maybeHas(CaveColony::lamp))continue;
                for(int dx=Math.max(x-reach,cx*16);dx<=Math.min(x+reach,cx*16+15);dx++)
                    for(int dz=Math.max(z-reach,cz*16);dz<=Math.min(z+reach,cz*16+15);dz++) {
                        int d2=(x-dx)*(x-dx)+(z-dz)*(z-dz);
                        if(d2>reach*reach)continue;
                        for(int dy=Math.max(y0,cy*16);dy<=Math.min(y1,cy*16+15);dy++) {
                            if(d2+(y-dy)*(y-dy)<=reach*reach&&lamp(section.getBlockState(dx&15,dy&15,dz&15)))return true;
                        }
                    }
            }
        }
        return false;
    }

    private CaveFlight.Sample visibleSample() {
        var sample=localRoost!=null?localRoost:path.at(level().getDefaultClockTime());
        var at=sample.at();
        if(sample.phase()==CaveFlight.Phase.AWAY||!level().hasChunkAt(BlockPos.containing(at))
                ||level().getNearestPlayer(at.x,at.y,at.z,156,false)==null) {
            discard();
            return null;
        }
        return sample;
    }

    /** Tracking can extend beyond simulation distance. Only advance the flight
     *  clock here, never AI, sounds or nesting in an inactive chunk. */
    void updateDistant() {
        var sample=visibleSample();
        if(sample==null)return;
        alarm=0;
        if(sample.phase()==CaveFlight.Phase.ROOST&&mode()==Mode.ROOST
                &&(refuge==null||!refuge.returnDue(level().getDefaultClockTime())))return;
        if(sample.phase()==CaveFlight.Phase.SPIRAL&&mode()==Mode.FEED)return;
        follow(sample);
    }

    @Override public void serverStep() {
        if(path==null&&localRoost==null) {
            // Command-created display flocks have no generated colony or nest.
            setMode(Mode.ROOST);
            return;
        }
        var sample=visibleSample();
        if(sample==null)return;
        if(alarm>0)alarm--;
        if(sample.phase()==CaveFlight.Phase.ROOST&&tickCount>=nextFlush) {
            nextFlush=tickCount+(bats()?40:5);
            if(disturbed()) {
                if(alarm==0&&bats()&&mode()==Mode.ROOST&&!awakeHere()) {
                    if(refuge==null)refuge=new BatRefuge();
                    refuge.flush(level(),BlockPos.containing(sample.at()),count(),seed);
                }
                if(alarm==0&&!isSilent()&&!bats())playSound(BigFaunaCall.OILBIRD_ALARM.event(),.22F,1F);
                alarm=alarmTicks(bats(),alarm,random);
            }
        }
        // A light detected on a scheduled click gets just the alarm.
        if(!bats()&&!isSilent()&&alarm==0&&Math.floorMod(tickCount+seed,
                sample.phase()==CaveFlight.Phase.ROOST?114:42)==0)
            playSound(BigFaunaCall.OILBIRD_CLICK.event(),.24F,.95F+.1F*random.nextFloat());
        if(!bats()&&sample.phase()==CaveFlight.Phase.ROOST&&!awakeHere()&&alarm==0&&tickCount>=nextDuty
                &&level() instanceof net.minecraft.server.level.ServerLevel server) {
            nextDuty=tickCount+400;
            if(nest==null||!level().hasChunkAt(nest)||!level().getBlockState(nest).is(CaveColonyContent.NEST))
                nest=OilbirdNest.tend(server,BlockPos.containing(sample.at()));
        }
        follow(sample);
    }
}
