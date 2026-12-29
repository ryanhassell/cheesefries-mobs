package org.realisticworldgen.client;

import java.util.ArrayList;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.WritableRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.realisticworldgen.fabric.fauna.NaturalistMenu;

/** Brass-bound hide with an inset work surface and a separate inventory tray. */
public final class NaturalistScreen extends AbstractContainerScreen<NaturalistMenu> {
    private static final int EDGE=0xff39281d,BRASS=0xffdba552,PAPER=0xffffe0a2,INK=0xff462d20,TEAL=0xff214d43;

    public static void register() {
        FieldPageComparison.register();
        var menus=(WritableRegistry<MenuScreens.ScreenConstructor<?,?>>)BuiltInClientRegistries.MENU_SCREEN;
        MenuScreens.register(menus,NaturalistMenu.TYPE,NaturalistScreen::new);
    }

    public NaturalistScreen(NaturalistMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,176,166);
    }

    private static Component label(String key) {
        return Component.translatable("gui.realistic_worldgen.naturalist."+key);
    }

    @Override protected void updateSlotWidgets() {
        var widgets=new ArrayList<SlotWidget>(menu.slots.size());
        for(int i=0;i<menu.slots.size();i++) {
            var tips=i>2?SlotWidget.defaultTooltip(minecraft):SlotWidget.defaultTooltipWithCustomEmpty(
                    minecraft,Tooltip.create(label(i==0?"book":i==1?"page":"bind")));
            widgets.add(new SlotWidget(menu.getSlot(i),minecraft,imageWidth,leftPos,topPos,tips));
        }
        setSlotWidgets(widgets);
    }

    private static void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int light,int dark,int face) {
        g.fill(x,y,x+w,y+h,dark);
        g.fill(x,y,x+w-1,y+h-1,light);
        g.fill(x+1,y+1,x+w-1,y+h-1,face);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.pose().pushMatrix();
        g.pose().translate(leftPos,topPos);
        g.fill(3,0,173,166,EDGE);
        g.fill(0,3,176,163,EDGE);
        frame(g,1,1,174,164,BRASS,0xff5a341e,0xff8b4a2b);
        frame(g,3,3,170,160,0xff653923,BRASS,PAPER);
        frame(g,5,5,166,60,0xffffefbc,0xffbb8650,0xffebc784);
        frame(g,6,18,164,32,EDGE,0xffffe7ac,TEAL);
        // Gold corner studs, two raised sockets and a bright rim around the output.
        for(int x:new int[]{10,162})frame(g,x,9,4,4,0xfffff1c6,0xff8f551d,BRASS);
        for(int x:new int[]{20,65,132})frame(g,x,22,24,24,x==132?PAPER:0xff669378,EDGE,x==132?BRASS:0xff387061);
        g.fill(49,33,60,35,PAPER);
        g.fill(53,29,55,39,PAPER);
        g.fill(99,33,122,35,BRASS);
        for(int i=0;i<5;i++)g.fill(116+i,28+i,118+i,40-i,BRASS);
        for(var slot:menu.slots)frame(g,slot.x-1,slot.y-1,18,18,0xff614630,0xffffeebb,0xffa58c6b);
        g.pose().popMatrix();
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g) {
        boolean ready=menu.getSlot(2).hasItem();
        boolean duplicate=!ready&&menu.getSlot(0).hasItem()&&menu.getSlot(1).hasItem();
        var message=label(ready?"bind":duplicate?"duplicate":"insert");
        g.text(font,title,(imageWidth-font.width(title))/2,8,INK,false);
        g.text(font,message,(imageWidth-font.width(message))/2,53,duplicate?0xff8d2818:TEAL,false);
        g.text(font,playerInventoryTitle,8,71,INK,false);
    }
}
