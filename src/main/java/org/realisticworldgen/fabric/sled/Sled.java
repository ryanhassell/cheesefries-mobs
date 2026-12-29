package org.realisticworldgen.fabric.sled;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverObservation;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.WildlifeGround;

/** A server-steered tandem. Each animal keeps its own ordinary lead, health and AI. */
public final class Sled extends VehicleEntity {
    private static final Codec<List<UUID>> MEMBERS=UUIDUtil.CODEC.listOf(1,4);
    private static final Identifier MUSH=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"mushing/dog_sled");
    private static final Identifier SLEIGH_RIDE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"mushing/reindeer_sleigh");
    private final List<UUID> team=new ArrayList<>(4);
    private final List<UUID> lateLeads=new ArrayList<>();
    private UUID driver;
    private double speed;
    private int unresolvedTicks;

    public Sled(EntityType<? extends Sled> type,Level level) {super(type,level);}

    private boolean sleigh() {return getType()==SledContent.REINDEER_SLEIGH;}
    private int capacity() {return sleigh()?2:4;}
    @Override protected Item getDropItem() {
        return sleigh()?SledContent.REINDEER_SLEIGH_ITEM:SledContent.DOG_SLED_ITEM;
    }
    @Override public ItemStack getPickResult() {return new ItemStack(getDropItem());}
    @Override public boolean isPickable() {return !isRemoved();}
    @Override public boolean canBeCollidedWith(Entity other) {return !isRemoved();}
    @Override public float maxUpStep() {return 1;}
    @Override protected double getDefaultGravity() {return .08;}
    @Override protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this,3);
    }
    @Override protected boolean canAddPassenger(Entity other) {
        return other instanceof Player&&!other.isSpectator()&&getPassengers().size()<2;
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        if(passenger instanceof Player rider&&rider.getVehicle()==this) {
            // Match both seat poses to the runners, including the short turn through +/-180.
            // Leave the player's view and head angles entirely under vanilla control.
            float yaw=getYRot();
            rider.yBodyRotO=yaw-Mth.wrapDegrees(yaw-yRotO);
            rider.setYBodyRot(yaw);
        }
    }
    @Override public boolean canUsePortal(boolean allowPassengers) {
        return team.isEmpty()&&super.canUsePortal(allowPassengers);
    }
    @Override public Vec3 getRopeHoldPosition(float partial) {
        return getPosition(partial).add(new Vec3(0,sleigh()?11/16.:7/16.,19/16.)
                .yRot(-getYRot(partial)*Mth.DEG_TO_RAD));
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        for(int side:new int[]{1,-1}) {
            Vec3 exit=position().add(new Vec3(side*1.32,0,0).yRot(-getYRot()*Mth.DEG_TO_RAD));
            for(int height:new int[]{0,1,-1}) {
                var pos=BlockPos.containing(exit).above(height);
                // Vanilla rejects its powder snow, but weather drifts look like open air to the exit search.
                if(!level().getFluidState(pos).isEmpty()||WildlifeGround.freezingPowder(level().getBlockState(pos))) continue;
                var safe=DismountHelper.findSafeDismountLocation(rider.getType(),level(),pos,true);
                if(safe!=null&&!rider.getDimensions(rider.getPose()).makeBoundingBox(safe).intersects(getBoundingBox()))
                    return safe;
            }
        }
        return super.getDismountLocationForPassenger(rider);
    }

    private boolean owner(Player player) {return player.getUUID().equals(driver);}
    private boolean attached(Mob animal) {
        var lead=animal.getLeashData();
        return lead!=null&&lead.leashHolder==this;
    }

    private boolean waitingForThisSled(Mob animal) {
        var lead=animal.getLeashData();
        return lead!=null&&lead.leashHolder==null&&lead.delayedLeashInfo!=null
                &&lead.delayedLeashInfo.left().filter(getUUID()::equals).isPresent();
    }
    private static void detach(ServerLevel level,Mob animal) {
        if(level.getGameRules().get(GameRules.ENTITY_DROPS)) animal.dropLeash();
        else animal.removeLeash();
    }
    @Override public void notifyLeashHolder(Leashable tied) {
        // Vanilla can reconnect a saved tether after a keeper has released or replaced a
        // team. Finish vanilla's current leash tick before detaching any such orphan.
        if(tied instanceof Mob mob&&level() instanceof ServerLevel&&!team.contains(mob.getUUID())
                &&!lateLeads.contains(mob.getUUID())) lateLeads.add(mob.getUUID());
    }
    private void clearLateLeads(ServerLevel level) {
        if(lateLeads.isEmpty()) return;
        for(UUID id:lateLeads) {
            if(!team.contains(id)&&level.getEntity(id) instanceof Mob mob&&attached(mob)) detach(level,mob);
        }
        lateLeads.clear();
    }

    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 hit) {
        if(!isAlive()||player.isSpectator()||hand!=InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if(!(level() instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if(player.isSecondaryUseActive()) {
            if(owner(player)&&player.getItemInHand(hand).isEmpty()&&!isVehicle()) {
                unhitch(server,player);
                playSound(SoundEvents.LEAD_UNTIED,.45F,1);
            }
            return InteractionResult.SUCCESS;
        }
        if((driver==null||owner(player))&&team.size()<capacity()&&hitch(server,player))
            return InteractionResult.SUCCESS;
        if(team.isEmpty()) {
            player.sendOverlayMessage(SledContent.instructions(sleigh()));
            return InteractionResult.SUCCESS;
        }
        // The keeper boards first. The other seat is open to a companion, never to a second driver.
        if(!owner(player)&&getPassengers().stream().noneMatch(p->p.getUUID().equals(driver)))
            return InteractionResult.PASS;
        if(player.startRiding(this)&&owner(player))
            player.sendOverlayMessage(Component.translatable("hint.realistic_worldgen.sled.drive"));
        return InteractionResult.SUCCESS;
    }

    private boolean hitch(ServerLevel level,Player player) {
        var candidates=level.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(10),
                animal->animal.distanceToSqr(this)<=100&&!team.contains(animal.getUUID())
                        &&HitchRules.eligible(animal,player,sleigh()));
        candidates.sort(Comparator.comparingDouble((Mob m)->m.distanceToSqr(this)).thenComparing(Entity::getUUID));
        boolean added=false;
        for(var animal:candidates) {
            if(team.size()>=capacity()) break;
            animal.setLeashedTo(this,true);
            if(!attached(animal)) continue;
            driver=player.getUUID();
            team.add(animal.getUUID());
            TowGoal.install(animal);
            added=true;
        }
        if(added) playSound(SoundEvents.LEAD_TIED,.45F,1);
        return added;
    }

    private void unhitch(ServerLevel level,Player keeper) {
        for(var id:team) {
            if(!(level.getEntity(id) instanceof Mob mob)) continue;
            if(waitingForThisSled(mob)) mob.setLeashedTo(this,false);
            if(!attached(mob)) continue;
            if(keeper!=null&&mob.distanceToSqr(keeper)<=100) mob.setLeashedTo(keeper,true);
            else detach(level,mob);
        }
        team.clear();
        driver=null;
        speed=0;
        unresolvedTicks=0;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(source.getEntity() instanceof Player player&&driver!=null&&!owner(player)) return false;
        return super.hurtServer(level,source,amount);
    }
    @Override public void remove(RemovalReason reason) {
        if(reason.shouldDestroy()&&level() instanceof ServerLevel level) unhitch(level,null);
        super.remove(reason);
    }

    /** Slot positions in the sled's frame, with the nearest pair closest to the runners.
     *  A lone animal is centered. Keep the longest trace inside the lead's elastic range. */
    public Vec3 towPoint(Mob animal) {
        int slot=team.indexOf(animal.getUUID());
        if(slot<0||!attached(animal)||!HitchRules.valid(animal,driver,sleigh())) return null;
        return position().add(slotOffset(slot,team.size(),sleigh()).yRot(-getYRot()*Mth.DEG_TO_RAD));
    }
    static Vec3 slotOffset(int slot,int size,boolean sleigh) {
        boolean lone=(size&1)==1&&slot==size-1;
        double lateral=lone?0:((slot&1)==0?-1:1)*(sleigh?.84:.53);
        return new Vec3(lateral,0,sleigh?2.75:2.20+1.72*(slot/2));
    }
    public double travelSpeed() {return speed;}

    // Resolve by UUID only in the loaded level. Do not discard valid saves when the animal or
    // its vanilla tether loads after the sled. Never take a lead that has gone to someone else.
    private boolean ready(ServerLevel level) {
        boolean unresolved=false,lagging=false;
        for(var it=team.iterator();it.hasNext();) {
            var id=it.next();
            var entity=level.getEntity(id);
            if(entity==null) {
                if(unresolvedTicks<200) unresolved=true;
                else it.remove();
                continue;
            }
            if(!(entity instanceof Mob animal)) {it.remove();continue;}
            if(waitingForThisSled(animal)) {
                unresolved=true;
                continue;
            }
            var slot=towPoint(animal);
            if(slot==null) {
                if(attached(animal)) detach(level,animal);
                it.remove();
                continue;
            }
            if(tickCount<=2||unresolvedTicks>0||tickCount%40==0) TowGoal.install(animal);
            if(!animal.isEffectiveAi()||animal.isInLiquid()||animal.position().distanceToSqr(slot)>1.45*1.45)
                lagging=true;
        }
        unresolvedTicks=unresolved?unresolvedTicks+1:0;
        if(team.isEmpty()) driver=null;
        return !unresolved&&!lagging&&!team.isEmpty();
    }

    // Keep getControllingPassenger null on both sides. ServerPlayer already receives standard
    // WASD input for mounted players. The vehicle, including gravity, is authoritative here.
    private ServerPlayer activeDriver() {
        for(var rider:getPassengers()) {
            if(!(rider instanceof ServerPlayer player)||!owner(player)||player.getVehicle()!=this
                    ||player.level()!=level()||player.isSpectator()||!player.isAlive()) continue;
            if(player.connection==null||!player.connection.isAcceptingMessages()||!player.connection.hasClientLoaded())
                return null;
            return player.isShiftKeyDown()?null:player;
        }
        return null;
    }
    private static boolean snow(BlockState state) {
        return state.is(BlockTags.SNOW)||state.is(WorldgenContent.SURFACE_SNOW)||state.is(WorldgenContent.POWDER_SNOW_LAYER);
    }
    private SledMotion.Surface surface() {
        if(isInLiquid()) return SledMotion.Surface.WATER;
        var floor=level().getBlockState(getOnPos());
        if(snow(floor)||snow(level().getBlockState(blockPosition()))) return SledMotion.Surface.SNOW;
        return floor.is(BlockTags.ICE)?SledMotion.Surface.ICE:SledMotion.Surface.LAND;
    }

    @Override public void tick() {
        super.tick();
        if(getHurtTime()>0) setHurtTime(getHurtTime()-1);
        if(getDamage()>0) setDamage(Math.max(0,getDamage()-1));
        if(!(level() instanceof ServerLevel server)||isRemoved()) return;
        clearLateLeads(server);
        boolean pulling=ready(server);
        ServerPlayer rider=activeDriver();
        Input input=rider==null?null:rider.getLastClientInput();
        boolean starting=speed==0;
        if(input==null||input.shift()||!pulling) speed=0;
        else {
            var step=SledMotion.drive(speed,getYRot(),input,surface(),team.size(),sleigh(),false);
            setYRot(Mth.wrapDegrees(step.yaw()));
            speed=step.speed();
        }
        Vec3 travel=new Vec3(0,0,speed).yRot(-getYRot()*Mth.DEG_TO_RAD);
        // In reverse the runners lead the animals. Guard the runner footprint too, including
        // the rider's headroom on a rise. A blocked trail never cancels gravity.
        if(speed!=0&&TowGoal.passage(server,getBoundingBox().expandTowards(0,isVehicle()?1:0,0),
                travel,maxUpStep(),onGround())==TowGoal.Passage.BLOCKED) {
            speed=0;
            travel=Vec3.ZERO;
        }
        setDeltaMovement(travel.x,getDeltaMovement().y,travel.z);
        applyGravity();
        Vec3 before=position();
        move(MoverType.SELF,getDeltaMovement());
        if(horizontalCollision) speed=0;
        // Credit the same driver whose input moved a ready team, only on departure.
        if(starting&&speed!=0&&rider!=null&&rider.getVehicle()==this&&(getX()!=before.x||getZ()!=before.z))
            RiverObservation.award(rider,sleigh()?SLEIGH_RIDE:MUSH);
        if(verticalCollision) setDeltaMovement(getDeltaMovement().multiply(1,0,1));
        applyEffectsFromBlocks();
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        if(driver!=null&&!team.isEmpty()) {
            out.store("Keeper",UUIDUtil.CODEC,driver);
            out.store("Team",MEMBERS,team);
        }
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        team.clear();
        lateLeads.clear();
        speed=0;
        unresolvedTicks=0;
        driver=in.read("Keeper",UUIDUtil.CODEC).orElse(null);
        if(driver!=null) in.read("Team",MEMBERS).orElse(List.of()).stream().distinct()
                .filter(id->!id.equals(getUUID())).limit(capacity()).forEach(team::add);
        if(team.isEmpty()) driver=null;
    }
}
