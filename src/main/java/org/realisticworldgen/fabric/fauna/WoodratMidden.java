package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.HostOres;

/** A single den-floor search per natural rat. The visible litter belongs to the rat, never to a block inventory. */
public final class WoodratMidden {
    private static final String KIND="woodrat_midden";
    private boolean waiting;
    private BlockPos floor;
    private int checkIn;

    static void install() {UseBlockCallback.EVENT.register(WoodratMidden::use);}
    void spawned(EntitySpawnReason reason) {waiting=reason==EntitySpawnReason.NATURAL;}
    void save(ValueOutput out) {
        if(waiting)out.putBoolean("AwaitingMidden",true);
        if(floor!=null)out.putLong("MiddenFloor",floor.asLong());
    }
    void load(ValueInput in) {
        floor=in.getLong("MiddenFloor").map(BlockPos::of).orElse(null);
        // No active keys means searched, an old save, or a rat from an egg or breeding.
        waiting=floor==null&&in.getBooleanOr("AwaitingMidden",false);
        checkIn=0;
    }

    private static boolean enabled(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING)&&level.getGameRules().get(GameRules.MOB_DROPS);
    }
    public static boolean clear(Level level,BlockPos floor) {
        if(!level.isLoaded(floor)||!level.getBlockState(floor.above()).isAir())return false;
        var s=level.getBlockState(floor);
        return s.is(Blocks.STONE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.TUFF)||s.is(Blocks.DRIPSTONE_BLOCK)
                ||s.is(Blocks.CALCITE)||s.is(Blocks.GRANITE)||s.is(Blocks.DIORITE)||s.is(Blocks.ANDESITE)
                ||s.is(Blocks.BASALT)||s.is(Blocks.SMOOTH_BASALT)||s.is(Blocks.BLACKSTONE);
    }
    private static boolean nearby(CaveWoodrat rat,BlockPos at) {
        return rat.isAlive()&&!rat.isInvisible()&&!rat.isPassenger()&&!rat.isLeashed()&&!rat.isNoAi()
                &&at.above().equals(rat.home())&&rat.position().distanceToSqr(Vec3.atBottomCenterOf(at.above()))<=16;
    }
    private static boolean available(SiteLedger book,BlockPos at,long time) {
        return book.used(KIND,ChunkPos.pack(at),SiteLedger.day(time))==0;
    }
    void tick(CaveWoodrat rat,ServerLevel level) {
        if((!waiting&&floor==null)||--checkIn>0)return;
        checkIn=30;
        if(waiting&&(rat.awake()||rat.isAlert()||!rat.onGround()||!rat.getNavigation().isDone()))return;
        var at=rat.home().below();
        boolean ready=enabled(level)&&nearby(rat,at)&&clear(level,at)
                &&level.getBrightness(LightLayer.SKY,rat.home())==0
                &&available(SiteLedger.of(level),at,level.getGameTime());
        rat.showMidden(update(at,ready));
    }
    BlockPos update(BlockPos at,boolean ready) {
        if(!ready)return null;
        if(waiting) {floor=at.immutable();waiting=false;}
        return at.equals(floor)?floor:null;
    }

    // A nugget or shard needs a matching block. Neither storage blocks nor the rat's own find count.
    private static Item trace(BlockState s) {
        if(s.isAir())return null;
        if(s.is(Blocks.AMETHYST_CLUSTER))return Items.AMETHYST_SHARD;
        // Core maps stone, deepslate and host-specific ore ids without initializing Worldgen.
        var key=BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return key==null?null:oreFind(key.toString());
    }
    static Item oreFind(String key) {
        var ore=HostOres.oreOf(key);
        if(ore==Deposits.Ore.COPPER)return Items.COPPER_NUGGET;
        if(ore==Deposits.Ore.IRON)return Items.IRON_NUGGET;
        return ore==Deposits.Ore.GOLD?Items.GOLD_NUGGET:null;
    }
    // Only a delivered mineral gets a clue. Even the far corner of the search is under five blocks away.
    static Component hint(Item item) {
        String fallback;
        if(item==Items.COPPER_NUGGET) fallback="Copper Nugget";
        else if(item==Items.IRON_NUGGET) fallback="Iron Nugget";
        else if(item==Items.GOLD_NUGGET) fallback="Gold Nugget";
        else if(item==Items.AMETHYST_SHARD) fallback="Amethyst Shard";
        else return null;
        return Component.translatableWithFallback("message.realistic_worldgen.cave_woodrat.find",
                "Woodrat pile · %s · Check the rock within 5 blocks",
                Component.translatableWithFallback(item.getDescriptionId(),fallback));
    }
    static List<Item> finds(Level level,BlockPos floor,long seed) {
        return finds(floor,seed,p->level.isLoaded(p)?level.getBlockState(p):null);
    }
    static List<Item> finds(BlockPos floor,long seed,Function<BlockPos,BlockState> loaded) {
        var random=RandomSource.create(seed^floor.asLong());
        int count=random.nextInt(4);
        if(count==0)return List.of();
        var result=new ArrayList<Item>(count);
        Item closest=null;
        double best=26;
        for(var p:BlockPos.betweenClosed(floor.offset(-3,-2,-3),floor.offset(3,2,3))) {
            double d=p.distSqr(floor);
            if(d>=best)continue;
            var state=loaded.apply(p);
            if(state==null)continue;
            Item item=trace(state);
            if(item!=null) {best=d;closest=item;}
        }
        if(closest!=null&&random.nextDouble()<.65-.1*Math.sqrt(best))result.add(closest);
        while(result.size()<count)result.add(switch(random.nextInt(4)) {
            case 0->Items.BONE;
            case 1->Items.WHEAT_SEEDS;
            default->Items.STICK;
        });
        return result;
    }

    boolean claim(BlockPos at,SiteLedger book,long now,List<Item> finds,int free,Consumer<Item> give) {
        if(!at.equals(floor)||free<finds.size()||!available(book,at,now)
                ||!book.count(KIND,ChunkPos.pack(at),SiteLedger.day(now)))return false;
        // Spend even an empty search before handing anything out, including on a reentrant callback.
        floor=null;
        for(Item item:finds)give.accept(item);
        return true;
    }
    static boolean aimed(BlockHitResult hit) {
        Vec3 p=hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getDirection()==Direction.UP
                &&Math.abs(p.x)<=.36&&Math.abs(p.z)<=.36&&Math.abs(p.y-.5)<.02;
    }
    boolean rummage(Player player,BlockPos at,SiteLedger book,long time,long seed) {
        if(!at.equals(floor)||!available(book,at,time))return false;
        var inventory=player.getInventory();
        int free=(int)inventory.getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count();
        return claim(at,book,time,finds(player.level(),at,seed),free,item->{
            if(!inventory.add(new ItemStack(item)))return;
            var line=hint(item);
            if(line!=null)player.sendOverlayMessage(line);
        });
    }
    static InteractionResult use(Player player,Level level,InteractionHand hand,BlockHitResult hit) {
        if(hand!=InteractionHand.MAIN_HAND||!player.isShiftKeyDown()||!player.getMainHandItem().isEmpty()
                ||!player.getOffhandItem().isEmpty()||!player.isAlive()||player.gameMode()!=GameType.SURVIVAL
                ||!player.mayBuild()||!aimed(hit))return InteractionResult.PASS;
        var at=hit.getBlockPos();
        if(!clear(level,at))return InteractionResult.PASS;
        var rats=level.getEntitiesOfClass(CaveWoodrat.class,new AABB(at.above()).inflate(4),
                r->at.equals(r.middenFloor())&&r.isAlive());
        if(rats.isEmpty())return InteractionResult.PASS;
        if(!(level instanceof ServerLevel server))return InteractionResult.SUCCESS;
        if(!enabled(server)||!server.mayInteract(player,at)||!server.getWorldBorder().isWithinBounds(at)
                ||server.getBrightness(LightLayer.SKY,at.above())!=0
                ||!(player.pick(Math.min(5,player.blockInteractionRange()),1,false) instanceof BlockHitResult ray)
                ||!ray.getBlockPos().equals(at)||!aimed(ray))return InteractionResult.PASS;
        var book=SiteLedger.of(server);
        for(var rat:rats) {
            if(!nearby(rat,at))continue;
            if(!rat.midden.rummage(player,at,book,level.getGameTime(),server.getSeed()))return InteractionResult.PASS;
            for(var other:rats)other.showMidden(null);
            SoundEvents.GRAVEL.stepSound().ifPresent(sound->level.playSound(null,at,sound.value(),SoundSource.BLOCKS,.4F,1.2F));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
}
