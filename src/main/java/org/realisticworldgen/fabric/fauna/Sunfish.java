package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.storage.ValueInput;
import org.realisticworldgen.planet.PlanetModel;

/** A fin breaks the surface before the fish rolls broadside to the sun. */
public final class Sunfish extends PelagicFish {
    private static final EntityDataAccessor<Integer> DISPLAY=SynchedEntityData.defineId(Sunfish.class,EntityDataSerializers.INT);
    public float roll,rollO;
    public static final int SCULL_TICKS=26;
    private final SunfishScull scull=new SunfishScull();
    private int glance=-1,release=-1,side;
    private boolean freshCoat=true;
    public Sunfish(EntityType<? extends Sunfish> type,Level level) {super(type,level);}
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }
    // Existing residents without a stored field choice keep the original markings.
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(28);}
    static boolean range(PlanetModel planet,int x,int z) {return offshore(planet,x,z,20);}
    static boolean water(LevelAccessor level,BlockPos p) {return column(level,p,1,5);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,0);
    }
    public int display() {return entityData.get(DISPLAY);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.OCEAN_SUNFISH_LAP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.OCEAN_SUNFISH_THUMP.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rollO=roll;
            roll=Mth.approach(roll,isInWater()?display()*.01F:0,.04F);
        } else if(level() instanceof ServerLevel server)observe(server);
    }
    private boolean watching(Player p) {
        return p!=null&&p.isAlive()&&p.isInWater()&&!p.isSpectator()&&!p.isInvisible()
                &&!p.isSwinging()&&(!p.isUsingItem()||p.isScoping())&&!p.isSprinting()
                &&SunfishScull.watching(position(),yBodyRot,p.getEyePosition(),p.getLookAngle());
    }

    private void observe(ServerLevel server) {
        long now=server.getGameTime();
        if(!scull.due(now,getId(),still))return;
        Player watcher=null;
        if(isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&hurtTime==0&&getScale()==1
                &&!horizontalCollision&&!verticalCollision&&SunfishScull.basking(display(),still,rest,getDeltaMovement())) {
            if(scull.viewer()==null)
                watcher=server.getNearestPlayer(getX(),getY(),getZ(),8,e->e instanceof Player p&&watching(p));
            else {
                var current=server.getPlayerByUUID(scull.viewer());
                if(watching(current))watcher=current;
            }
        }
        byte event=scull.step(server,now,position(),yBodyRot,watcher==null?null:watcher.getUUID(),
                watcher==null?null:watcher.getEyePosition());
        if(event!=0)server.broadcastEntityEvent(this,event);
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==SunfishScull.RIGHT||event==SunfishScull.LEFT) {
            side=event==SunfishScull.RIGHT?1:-1;
            glance=tickCount;
            release=-1;
        } else if(event==SunfishScull.STOP)release=tickCount;
        else super.handleEntityEvent(event);
    }

    public int glanceSide() {return side;}
    public float glanceAge(float partial) {
        if(glance<0||tickCount-glance>=SCULL_TICKS||!isInWater()||hurtTime>0)return -1;
        return tickCount-glance+partial;
    }
    public float glanceRelease(float partial) {return release<0?0:tickCount-release+partial;}

    private final SunfishBask bask=new SunfishBask();
    private int rest,still;
    static int surface(LevelReader level,BlockPos p,PelagicWater sea) {
        // The first air cell can be exactly 48 blocks up. Check that last cell too.
        int depth=sea.depth(level,p,49);
        if(depth<=0||depth>48)return Integer.MIN_VALUE;
        var cell=p.above(depth);
        if(!level.getBlockState(cell).isAir()||!level.canSeeSky(cell))return Integer.MIN_VALUE;
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL)
            if(!sea.surfaceEdge(level,cell.relative(d)))return Integer.MIN_VALUE;
        return cell.getY();
    }
    @Override void swimTick(ServerLevel level) {
        long time=Math.floorMod(level.getDefaultClockTime(),24000);
        if(rest>0)rest--;
        if(disturbed(4))rest=180;
        boolean calm=SunfishBask.daylight(time,rest,level.isRaining())&&getTarget()==null
                &&!horizontalCollision&&!verticalCollision&&!isVehicle()&&getScale()==1;
        boolean approaching=bask.active();
        int top=calm&&!approaching?SunfishBask.surface(level,position(),PelagicWater.SEA):Integer.MIN_VALUE;
        var course=bask.step(level,PelagicWater.SEA,level.getGameTime(),calm&&display()==0,top,
                position(),getDeltaMovement(),getYRot());
        if(course!=null) {
            still=0;
            swim(course.bearing(),course.speed(),0,1.4);
            return;
        }
        if(calm&&approaching)top=SunfishBask.surface(level,position(),PelagicWater.SEA);
        if(top!=Integer.MIN_VALUE) {
            double target=top-1.06;
            if(Math.abs(target-getY())<.18) {
                if(++still==1)playSound(BigFaunaCall.OCEAN_SUNFISH_SPLASH.event(),.19F,.92F);
            } else still=0;
            if(still>170)rest=425;
            entityData.set(DISPLAY,Math.clamp(display()+(still>=24?3:-4),0,100));
            swim(getYRot(),still>0?.001:.018,Math.clamp((target-getY())*.18,-.09,.15),1);
        } else {
            still=0;
            entityData.set(DISPLAY,Math.max(0,display()-5));
            var p=blockPosition();
            double rise=!open(level,p.below(3))?.074:!open(level,p.above(6))?-.095:
                    rest==0&&time<11000?.054:.014*Math.sin(tickCount*.04);
            swim(cruise(),display()>0?.026:.073,rise,1.4);
        }
    }
}
