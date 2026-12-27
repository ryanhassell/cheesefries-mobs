package org.realisticworldgen.fabric.sled;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** Two wood-and-wool vehicles. The normal lead is the only harness. */
public final class SledContent {
    private SledContent() {}

    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final EntityType<Sled> DOG_SLED=type("dog_sled",new Vec3(0,8.9,5.5),new Vec3(0,8.625,-7.875));
    public static final EntityType<Sled> REINDEER_SLEIGH=type("reindeer_sleigh",new Vec3(0,11.05,4.5),new Vec3(0,10.625,-7.875));
    public static final Item DOG_SLED_ITEM=new RunnerItem("dog_sled",DOG_SLED);
    public static final Item REINDEER_SLEIGH_ITEM=new RunnerItem("reindeer_sleigh",REINDEER_SLEIGH);

    // Model pixels, +Z forward here. Offset from the pad centres for the splayed feet in
    // the seated player pose, so boots clear the front bow and both legs rest on the seat.
    private static EntityType<Sled> type(String name,Vec3 front,Vec3 back) {
        return EntityType.Builder.of(Sled::new,MobCategory.MISC).sized(1.25F,.84F)
                .passengerAttachments(front.scale(1/16.),back.scale(1/16.))
                .clientTrackingRange(10).updateInterval(3)
                .build(ResourceKey.create(Registries.ENTITY_TYPE,id(name)));
    }

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("dog_sled"),DOG_SLED);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("reindeer_sleigh"),REINDEER_SLEIGH);
        Registry.register(BuiltInRegistries.ITEM,id("dog_sled"),DOG_SLED_ITEM);
        Registry.register(BuiltInRegistries.ITEM,id("reindeer_sleigh"),REINDEER_SLEIGH_ITEM);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            entries.accept(DOG_SLED_ITEM);
            entries.accept(REINDEER_SLEIGH_ITEM);
        });
    }

    static Component instructions(boolean sleigh) {
        return Component.translatable("hint.realistic_worldgen."+(sleigh?"reindeer_sleigh":"dog_sled")+".hitch");
    }

    static final class RunnerItem extends Item {
        private final EntityType<Sled> type;

        RunnerItem(String name,EntityType<Sled> type) {
            super(new Properties().setId(ResourceKey.create(Registries.ITEM,id(name))).stacksTo(1));
            this.type=type;
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,
                                              Consumer<Component> out,TooltipFlag flag) {
            out.accept(instructions(type==REINDEER_SLEIGH).copy().withStyle(ChatFormatting.GRAY));
        }

        @Override public InteractionResult useOn(UseOnContext context) {
            var player=context.getPlayer();
            var level=context.getLevel();
            var pos=context.getClickedPos();
            var stack=context.getItemInHand();
            if(player==null||player.isSpectator()||context.getClickedFace()!=Direction.UP
                    ||!player.mayUseItemAt(pos.above(),Direction.UP,stack)) return InteractionResult.FAIL;
            if(!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            var shape=context.getClickedBlockState().getCollisionShape(level,pos);
            if(!context.getClickedFluidState().isEmpty()) return InteractionResult.FAIL;
            double floor;
            if(shape.isEmpty()) {
                // A single snow layer has an outline but no collision. Rest on the block
                // underneath without replacing the vanilla layer or weather-owned cover.
                var below=pos.below();
                if(!(context.getClickedBlockState().getBlock() instanceof SnowLayerBlock)
                        ||!level.getBlockState(below).isFaceSturdy(level,below,Direction.UP)) return InteractionResult.FAIL;
                floor=pos.getY();
            } else floor=pos.getY()+shape.max(Direction.Axis.Y);
            var sled=type.create(level,EntitySpawnReason.SPAWN_ITEM_USE);
            if(sled==null) return InteractionResult.FAIL;
            sled.snapTo(pos.getX()+.5,floor,pos.getZ()+.5,context.getRotation(),0);
            var box=sled.getBoundingBox();
            if(!level.getWorldBorder().isWithinBounds(box)||!level.noCollision(sled,box)||level.containsAnyLiquid(box)
                    ||!level.getEntities(sled,box,e->e instanceof Sled||e.isPickable()&&!e.isSpectator()).isEmpty()
                    ||!server.addFreshEntity(sled)) return InteractionResult.FAIL;
            stack.consume(1,player);
            sled.playSound(SoundEvents.ARMOR_EQUIP_LEATHER,.4F,.8F);
            level.gameEvent(player,GameEvent.ENTITY_PLACE,sled.position());
            return InteractionResult.SUCCESS;
        }
    }
}
