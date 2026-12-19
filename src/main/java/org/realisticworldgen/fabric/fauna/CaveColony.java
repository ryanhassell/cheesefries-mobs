package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One unsaved flock. ColonyRoutes provides a stable home, population and daily route. */
public final class CaveColony extends BirdFlock {
    private CaveFlight.Path path;
    private int alarm;
    private int nextFlush;
    private int nextDuty;
    private BlockPos nest;
    private int seed;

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

    void place(CaveFlight.Path path,int salt) {
        this.path=path;
        this.seed=salt;
        setCount(bats()?40+Math.floorMod(salt,81):8+Math.floorMod(salt,17));
        setStocked(true);
        follow(path.at(level().getDefaultClockTime()));
    }

    private void follow(CaveFlight.Sample sample) {
        Vec3 at=CaveFlight.clear(level(),sample.at());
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
            case ROOST -> alarm>0?Mode.WHEEL:Mode.ROOST;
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
    private boolean disturbed(int reach) {
        for(var player:level().players()) {
            if(player.isSpectator()||player.distanceToSqr(this)>reach*reach)continue;
            if(bats()&&player.isSprinting()||carried(player.getMainHandItem())||carried(player.getOffhandItem()))return true;
        }
        // A cave with glow berries is still a roost. Watch for nearby lamps,
        // even when vines or an overhang interrupt block light propagation.
        var pos=blockPosition();
        for(var at:BlockPos.betweenClosed(pos.offset(-reach,-reach,-reach),pos.offset(reach,reach,reach))) {
            if(at.distSqr(pos)>reach*reach||!level().hasChunkAt(at))continue;
            var state=level().getBlockState(at);
            if(state.getLightEmission()>0&&(state.getBlock() instanceof net.minecraft.world.level.block.TorchBlock
                    ||state.getBlock() instanceof net.minecraft.world.level.block.LanternBlock
                    ||state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock))return true;
        }
        return false;
    }

    @Override public void serverStep() {
        if(path==null) {
            // Command-created display flocks have no generated colony or nest.
            setMode(Mode.ROOST);
            return;
        }
        var sample=path.at(level().getDefaultClockTime());
        var at=sample.at();
        if(sample.phase()==CaveFlight.Phase.AWAY||!level().hasChunkAt(BlockPos.containing(at))
                ||level().getNearestPlayer(at.x,at.y,at.z,156,false)==null) {
            discard();
            return;
        }
        if(alarm>0)alarm--;
        if(!bats()&&!isSilent()&&alarm==0&&Math.floorMod(tickCount+seed,
                sample.phase()==CaveFlight.Phase.ROOST?114:42)==0)
            playSound(BigFaunaCall.OILBIRD_CLICK.event(),.24F,.95F+.1F*random.nextFloat());
        if(sample.phase()==CaveFlight.Phase.ROOST&&tickCount>=nextFlush) {
            nextFlush=tickCount+(bats()?40:5);
            int reach=bats()?6:8;
            boolean light=disturbed(reach);
            if(light) {
                if(alarm==0&&!isSilent()&&!bats())playSound(BigFaunaCall.OILBIRD_ALARM.event(),.22F,1F);
                alarm=80;
            }
        }
        if(!bats()&&sample.phase()==CaveFlight.Phase.ROOST&&alarm==0&&tickCount>=nextDuty
                &&level() instanceof net.minecraft.server.level.ServerLevel server) {
            nextDuty=tickCount+400;
            if(nest==null||!level().hasChunkAt(nest)||!level().getBlockState(nest).is(CaveColonyContent.NEST))
                nest=OilbirdNest.tend(server,BlockPos.containing(sample.at()));
        }
        follow(sample);
    }
}
