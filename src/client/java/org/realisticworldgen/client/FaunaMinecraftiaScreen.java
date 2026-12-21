package org.realisticworldgen.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import org.realisticworldgen.atlas.BookBinding;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.client.FaunaIndex.Animal;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.FaunaMinecraftia;

/** Fixed page coordinates keep the illustrated index and its hit targets in sync at every GUI scale. */
final class FaunaMinecraftiaScreen extends Screen {
    private static final int INK = 0xff412b20, MOSS = 0xff23554b, RUST = 0xff923f26, PAPER = 0xffffefc7;
    private static final int RULE = 0xffc29e69, FADED = 0xff63605c, LIGHT = 0xfffff4d6;
    private static final int GRID_X = 15, GRID_Y = 53, CELL = 25, ROWS_Y = 58, ROW = 12, VISIBLE = 8;
    private record Box(int x, int y, int w, int h) {
        boolean contains(double mx, double my) { return mx >= x && mx < x+w && my >= y && my < y+h; }
        void fill(GuiGraphicsExtractor g, int color) { g.fill(x,y,x+w,y+h,color); }
    }
    private static final Box BACK = new Box(15,186,22,16), NEXT = new Box(116,186,22,16);
    private static final Box CLOSE = new Box(279,0,15,18), MAP = new Box(171,186,112,16);
    private final FaunaIndex index = new FaunaIndex();
    private final Map<String, ItemStack> icons = new HashMap<>();
    private int left, top, scale, mx, my;

    FaunaMinecraftiaScreen() { super(Component.translatable("item.realistic_worldgen.fauna_minecraftia")); }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.realistic_worldgen.fauna." + key, args).getString();
    }

    private String dimension() {
        return minecraft.level == null ? "" : minecraft.level.dimension().identifier().toString();
    }

    @Override protected void init() {
        scale = Math.max(1, Math.min(width / 320, height / 240));
        left = (width - 304 * scale) / 2;
        top = (height - 232 * scale) / 2;
        tick();
    }

    @Override public void tick() { index.refresh(WildlifeDiscoveries.entries(), dimension()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g) { g.fill(0,0,width,height,0xb5191410); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        mx = Math.floorDiv(g.mouseX()-left,scale);
        my = Math.floorDiv(g.mouseY()-top,scale);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left,top);
        pose.scale(scale,scale);
        binding(g);
        center(g,title.getString(),77,12,MOSS,122);
        if (index.empty()) center(g,tr("loading"),77,100,FADED,124);
        else {
            grid(g);
            if (index.animal().discovered()) profile(g);
            else unknown(g);
        }
        center(g,tr("keys"),152,223,LIGHT,304);
        pose.popMatrix();
    }

    private static final net.minecraft.network.chat.FontDescription FACE=
            new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("realistic_worldgen","folio"));
    private static Component ink(String text) {return Component.literal(text).withStyle(s->s.withFont(FACE));}
    private static final Identifier BINDING=Identifier.fromNamespaceAndPath("realistic_worldgen",BookBinding.TEXTURE);

    private void binding(GuiGraphicsExtractor g) {
        BookBinding.spread((x,y,w,h,u,v,sw,sh)->g.blit(GuiPipeline.TEXTURED,BINDING,x,y,u,v,w,h,sw,sh,
                BookBinding.WIDTH,BookBinding.HEIGHT),0,0,152,304,216,1);
        g.fill(15,25,138,26,RULE);
        CLOSE.fill(g,over(CLOSE) ? RUST : 0xff753123);
        g.fill(281,0,282,18,0xffcf8550);
        center(g,"x",287,5,LIGHT,10);
    }

    private void grid(GuiGraphicsExtractor g) {
        count(g,tr("species"),index.found(),index.size(),15,29);
        count(g,tr("forms"),index.formsFound(),index.totalForms(),15,40);
        int first = index.page()*FaunaIndex.PAGE;
        for (int slot = 0; slot < FaunaIndex.PAGE && first+slot < index.size(); slot++) {
            Box cell = cell(slot);
            Animal animal = index.at(first+slot);
            boolean chosen = first+slot == index.selected();
            int x = cell.x, y = cell.y;
            cell.fill(g,chosen ? MOSS : over(cell) ? RUST : RULE);
            g.fill(x+1,y+1,x+22,y+22,chosen ? 0xffbdd4b3 : over(cell) ? LIGHT : 0xfff3dfb5);
            if (animal.discovered()) {
                g.item(icon(animal),x+4,y+3);
                if (animal.seen() == animal.forms().size()) g.fill(x+3,y+19,x+20,y+21,MOSS);
            } else center(g,"?",x+11,y+8,FADED,15);
            if (over(cell)) g.setTooltipForNextFrame(Component.literal(name(animal)),g.mouseX(),g.mouseY());
        }
        button(g,BACK,"<",index.page()>0);
        button(g,NEXT,">",index.page()+1<index.pages());
        center(g,tr("page",index.page()+1,index.pages()),77,190,INK,75);
    }

    private ItemStack icon(Animal animal) {
        return icons.computeIfAbsent(animal.species(), path -> {
            // Some species have no spawn egg. Illustrate them with a familiar field sign.
            String item = path.equals("earthworm") ? path : path+"_spawn_egg";
            return BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",item))
                    .orElseGet(() -> switch (path) {
                        case "bat_colony" -> Items.BAT_SPAWN_EGG;
                        case "embered" -> Items.BLAZE_POWDER;
                        case "smoldered" -> Items.CHARCOAL;
                        case "harvester_ant" -> Items.WHEAT_SEEDS;
                        case "pocket_gopher" -> Items.ROOTED_DIRT;
                        case "termite" -> Items.OAK_LOG;
                        default -> Items.FEATHER;
                    }).getDefaultInstance();
        });
    }

    private static String name(Animal animal) {
        return animal.discovered() ? Component.translatableWithFallback("entity.realistic_worldgen."+animal.species(),
                animal.species().replace('_',' ')).getString() : tr("unknown");
    }

    private void unknown(GuiGraphicsExtractor g) {
        // A paw-print seal, with no texture or label looked up for the hidden species.
        int wax = 0xffc4a26b;
        for (int x : new int[]{203,215,228,240}) {
            int y = x == 203 || x == 240 ? 57 : 49;
            g.fill(x+1,y,x+9,y+13,wax);
            g.fill(x,y+2,x+10,y+11,wax);
        }
        g.fill(212,73,241,94,wax);
        g.fill(216,68,237,96,wax);
        g.fill(207,79,246,92,wax);
        center(g,"?",227,79,FADED,14);
        center(g,tr("unknown"),227,108,FADED,118);
        g.fill(185,123,269,124,RULE);
        int y = 135;
        for (var line : font.split(ink(tr("hint")),111)) {
            g.text(font,line,227-font.width(line)/2,y,INK,false);
            y += 11;
        }
    }

    private void profile(GuiGraphicsExtractor g) {
        var animal = index.animal();
        g.item(icon(animal),165,14);
        var lines = font.split(ink(name(animal)),93);
        int y = lines.size() == 1 ? 18 : 12;
        for (int i = 0; i < Math.min(3,lines.size()); i++)
            g.text(font,lines.get(i),184,y+10*i,MOSS,false);
        g.fill(165,43,289,44,RULE);
        count(g,tr("forms"),animal.seen(),animal.forms().size(),165,47);
        int first = firstRow();
        for (int i = first; i < Math.min(first+VISIBLE,animal.forms().size()); i++) {
            var e = animal.forms().get(i);
            var row = row(i-first);
            boolean selected = i == index.variant();
            if (selected || over(row)) row.fill(g,selected ? 0xffd1dfbd : LIGHT);
            if (selected) g.fill(165,row.y,167,row.y+ROW-1,MOSS);
            boolean rare = e.seen() && e.form().equals("shiny");
            String label = variantName(e);
            int color = !e.seen() ? FADED : rare ? RUST : INK;
            g.text(font,ink(font.plainSubstrByWidth(label,102)),172,row.y+2,color,false);
            if (rare) star(g,279,row.y+5);
        }
        if (animal.forms().size() <= 4) {
            int cy = 106 + animal.forms().size()*ROW/2;
            for (int side : new int[]{-1,1}) {
                // Two fern fronds frame the plate.
                for (int i = 0; i < 9; i++) {
                    int x = 227 + side*(20 + 3*i);
                    int stem = cy + 11 - i*i/4;
                    g.fill(x-1,stem-1,x+2,stem+2,0xff8b874d);
                    if (i%2 == 1) {
                        g.fill(x-2,stem-6,x+1,stem-1,0xff74804e);
                        g.fill(x,stem+1,x+4,stem+4,0xffa1a263);
                    }
                }
            }
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(211,cy-16);
            pose.scale(2f,2f);
            g.item(icon(animal),0,0);
            pose.popMatrix();
        }
        location(g,index.entry());
    }

    private static String variantName(Entry e) {
        if (!e.seen()) return "?";
        if (e.form().equals("shiny")) return tr("shiny");
        String name = FaunaMinecraftia.variantName(e.species(),e.form());
        return name.isEmpty() ? tr("standard") : Character.toUpperCase(name.charAt(0))+name.substring(1);
    }

    private static void star(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x-4,y,x+5,y+1,RUST);
        g.fill(x,y-4,x+1,y+5,RUST);
        g.fill(x-1,y-1,x+2,y+2,0xffd38c23);
    }

    private void location(GuiGraphicsExtractor g, Entry e) {
        g.fill(165,155,289,156,RULE);
        if (!e.seen() || e.dimension().isEmpty()) {
            center(g,tr(e.seen() ? "missing" : "unseen"),227,174,FADED,124);
            return;
        }
        String world = switch (e.dimension()) {
            case "minecraft:overworld" -> tr("overworld");
            case "minecraft:the_nether" -> tr("the_nether");
            case "minecraft:the_end" -> tr("the_end");
            default -> e.dimension();
        };
        if (font.width(world) > 124) {
            if (mx >= 165 && mx < 289 && my >= 160 && my < 172)
                g.setTooltipForNextFrame(Component.literal(world),g.mouseX(),g.mouseY());
            world = font.plainSubstrByWidth(world,114)+"…";
        }
        center(g,world,227,161,MOSS,124);
        center(g,tr("location",e.x(),e.z()),227,173,INK,124);
        boolean here = FaunaIndex.onMap(e,dimension());
        boolean enabled = here && WildlifeAtlas.canOpen();
        button(g,MAP,tr("map"),enabled);
        if (!enabled && over(MAP)) g.setTooltipForNextFrame(Component.literal(tr(here ? "atlas" : "dimension")),g.mouseX(),g.mouseY());
    }

    private void count(GuiGraphicsExtractor g, String label, int n, int total, int x, int y) {
        g.text(font,ink(label),x,y,INK,false);
        String value = n+" / "+total;
        g.text(font,ink(value),x+123-font.width(ink(value)),y,MOSS,false);
    }

    private void button(GuiGraphicsExtractor g, Box box, String text, boolean enabled) {
        box.fill(g,!enabled ? 0xffddcca9 : over(box) ? RUST : MOSS);
        center(g,text,box.x+box.w/2,box.y+4,enabled ? LIGHT : FADED,box.w-4);
    }

    private void center(GuiGraphicsExtractor g, String text, int x, int y, int color, int limit) {
        float size = Math.min(1f,limit/(float)Math.max(1,font.width(ink(text))));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x-Math.round(font.width(ink(text))*size/2),y);
        pose.scale(size,size);
        g.text(font,ink(text),0,0,color,false);
        pose.popMatrix();
    }

    private boolean over(Box box) { return box.contains(mx,my); }
    private static Box cell(int slot) {
        return new Box(GRID_X+slot%FaunaIndex.COLUMNS*CELL,GRID_Y+slot/FaunaIndex.COLUMNS*CELL,23,23);
    }
    private static Box row(int slot) { return new Box(165,ROWS_Y+slot*ROW,124,ROW); }
    private int firstRow() { return index.variant()/VISIBLE*VISIBLE; }

    private void openMap() {
        if (!index.empty() && FaunaIndex.onMap(index.entry(),dimension()) && WildlifeAtlas.canOpen())
            WildlifeAtlas.open(index.entry());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() != 1) return super.mouseClicked(event,twice);
        double x = (event.x()-left)/scale, y = (event.y()-top)/scale;
        if (CLOSE.contains(x,y)) onClose();
        else if (index.empty()) return false;
        else if (BACK.contains(x,y)) index.turn(-1);
        else if (NEXT.contains(x,y)) index.turn(1);
        else if (MAP.contains(x,y)) openMap();
        else {
            int first = index.page()*FaunaIndex.PAGE;
            for (int i = 0; i < FaunaIndex.PAGE && first+i < index.size(); i++) {
                if (cell(i).contains(x,y)) { index.select(first+i); return true; }
            }
            for (int i = 0; i < VISIBLE && firstRow()+i < index.animal().forms().size(); i++) {
                if (row(i).contains(x,y)) { index.chooseVariant(firstRow()+i); return true; }
            }
            return false;
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (index.empty() || dy == 0) return false;
        int step = dy > 0 ? -1 : 1;
        if (x >= left+152*scale && index.animal().discovered()) index.chooseVariant(index.variant()+step);
        else index.turn(step);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_LEFT -> index.select(index.selected()-1);
            case InputConstants.KEY_RIGHT -> index.select(index.selected()+1);
            case InputConstants.KEY_UP -> index.select(index.selected()-FaunaIndex.COLUMNS);
            case InputConstants.KEY_DOWN -> index.select(index.selected()+FaunaIndex.COLUMNS);
            case InputConstants.KEY_HOME -> index.select(0);
            case InputConstants.KEY_END -> index.select(index.size()-1);
            case InputConstants.KEY_PAGEUP -> index.turn(-1);
            case InputConstants.KEY_PAGEDOWN -> index.turn(1);
            case InputConstants.KEY_TAB -> index.chooseVariant(index.variant()+(event.hasShiftDown() ? -1 : 1));
            case InputConstants.KEY_RETURN -> openMap();
            default -> { return super.keyPressed(event); }
        }
        return true;
    }
}
