package dev.wigo.client;

import dev.wigo.mixin.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.*;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import java.lang.reflect.Field;
import java.util.*;

/** A bounded presentation pass. Never resizes the window or rebuilds live widgets. */
public final class GuiLayout implements AutoCloseable {
    public static final int WIDTH = 512, HEIGHT = 300;
    private static final Field LIST_HOVERED = listHoveredField();
    private final Screen screen;
    private final int oldWidth, oldHeight;
    private final List<WidgetBox> widgets = new ArrayList<>();
    private final List<ListBox> lists = new ArrayList<>();
    private final List<ScrollBox> scrolls = new ArrayList<>();
    private final Map<AbstractWidget,AbstractSelectionList<?>> widgetLists = new IdentityHashMap<>();
    private final Set<AbstractWidget> scrollChildren = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<HeaderAndFooterLayout> layouts = new ArrayList<>();
    private final Map<Field, Integer> offsets = new LinkedHashMap<>();
    private final boolean virtual;
    private boolean changed;
    private boolean nativeScrollLayout;
    private final int left, top;
    private PointerMap pointer;
    private GameModeSwitcherAccessor switcher;
    private int firstMouseX, firstMouseY;
    private boolean firstMouseSet;

    private GuiLayout(Screen screen) {
        this.screen = screen; oldWidth = screen.width; oldHeight = screen.height;
        virtual = !(screen instanceof AbstractContainerScreen<?>) && !(screen instanceof ChatScreen);
        if (screen instanceof AbstractContainerScreen<?> container) {
            var a = (ContainerScreenAccessor)container;
            left = a.wigoLeft() + (a.wigoWidth() - WIDTH) / 2;
            top = a.wigoTop() + (a.wigoHeight() - HEIGHT) / 2;
        } else { left = top = 0; }
        pointer = new PointerMap(0, 0, List.of());
    }
    public static GuiLayout open(Screen screen, int mouseX, int mouseY) {
        GuiLayout view = new GuiLayout(screen);
        try { view.apply(mouseX, mouseY); return view; }
        catch (RuntimeException error) { view.close(); throw error; }
    }
    public int left() { return left; }
    public int top() { return top; }
    public boolean virtual() { return virtual; }
    public PointerMap pointer() { return pointer; }

    private void apply(int mouseX, int mouseY) {
        if (!virtual) return;
        Set<GuiEventListener> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var child : screen.children()) collect(child, seen);
        if (screen instanceof GameModeSwitcherScreen) {
            switcher=(GameModeSwitcherAccessor)screen;
            for (var slot:switcher.wigoSlots()) collect(slot,seen);
            firstMouseX=switcher.wigoFirstX();firstMouseY=switcher.wigoFirstY();firstMouseSet=switcher.wigoFirstSet();
        }
        discoverLayouts();
        // Added mod buttons must neither enter the transmitted scene nor anchor its layout.
        // Keep their original boxes in widgets so close() restores the owner's whole screen.
        // The settings mannequin is never transmitted and must not anchor pointer mapping.
        var presentationWidgets = widgets.stream().filter(w -> !GuiCapture.decoration(screen,w.widget))
                .filter(w -> !(screen instanceof PauseScreen) || GuiCapture.pauseWidget(w.widget)).toList();
        var pauseBounds = screen instanceof PauseScreen
                ? presentationWidgets.stream().filter(w -> w.widget instanceof AbstractButton).toList() : presentationWidgets;
        var pauseGaps = omittedPauseRows(pauseBounds);
        int dx = WIDTH / 2 - oldWidth / 2, dy = HEIGHT / 2 - oldHeight / 2;
        int pauseLeft=pauseBounds.stream().filter(w->w.visible&&!(w.widget instanceof StringWidget)).mapToInt(w->w.x).min().orElse(0);
        int pauseRight=pauseBounds.stream().filter(w->w.visible&&!(w.widget instanceof StringWidget)).mapToInt(w->w.x+w.width).max().orElse(oldWidth);
        int pauseTop=pauseBounds.stream().filter(w->w.visible&&!(w.widget instanceof StringWidget)).mapToInt(w->w.y).min().orElse(0);
        int pauseBottom=pauseBounds.stream().filter(w->w.visible&&!(w.widget instanceof StringWidget)).mapToInt(w->w.y+w.height).max().orElse(oldHeight);
        // Vanilla's pause grid includes 50px top padding and a 4px cell margin.
        // Match its truncation after subtracting grid height, including short viewports.
        int pauseHeight=pauseBottom-pauseTop+54;
        int removedHeight=pauseGaps.values().stream().mapToInt(Integer::intValue).sum();
        int pauseDy=(HEIGHT-pauseHeight+removedHeight)/4-(oldHeight-pauseHeight)/4;
        changed = true; screen.width = WIDTH; screen.height = HEIGHT;
        if (screen instanceof PauseScreen)
            for (var box : widgets) if (!GuiCapture.pauseWidget(box.widget)) box.widget.setVisible(false);
        if(screen instanceof BookLayoutCache cache)cache.wigoClearBookLayout();
        if(switcher!=null) {switcher.wigoFirstX(firstMouseX+dx);switcher.wigoFirstY(firstMouseY+dy);}
        for (var entry : offsets.entrySet()) set(entry.getKey(), entry.getValue() + (entry.getKey().getName().equals("leftPos") ? dx : dy));
        if(nativeScrollLayout) ((ScreenLayoutInvoker)screen).wigoRepositionElements();
        else if(screen instanceof WigoScreen owned)owned.layoutWidgets();
        else for (var box : presentationWidgets) {
            AbstractWidget w = box.widget;
            if (w instanceof AbstractSelectionList<?>) continue;
            var parent=widgetLists.get(w);
            if(parent!=null) {
                // Older OptionsList rows update Y only; retain their centered columns after resizing.
                var list=lists.stream().filter(l->l.widget==parent).findFirst().orElseThrow();
                int rowDx=listX(list)-list.x+listWidth(list)/2-list.width/2;
                w.setRectangle(box.width,box.height,box.x+rowDx,box.y);
                continue;
            }
            boolean quarterButton=(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen
                    || screen instanceof net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen)&&w instanceof Button
                    && (w.getMessage().getString().equals(net.minecraft.network.chat.CommonComponents.GUI_DONE.getString())
                    || w.getMessage().getString().equals(net.minecraft.network.chat.CommonComponents.GUI_CANCEL.getString()));
            int moveY = quarterButton ? HEIGHT/4-oldHeight/4 : bookScreen() || technicalScreen() ? 0 : screen instanceof GameModeSwitcherScreen ? dy : screen instanceof PauseScreen ? (w instanceof StringWidget ? 0 : pauseDy)
                    : box.y < 33 ? 0 : box.y >= oldHeight - (lists.isEmpty() ? 40 : 64) ? HEIGHT - oldHeight : dy;
            if (screen instanceof PauseScreen && !(w instanceof StringWidget))
                moveY-=pauseGaps.headMap(box.y).values().stream().mapToInt(Integer::intValue).sum();
            boolean fullWidth=w instanceof EditBox&&box.width>=oldWidth-64;
            int moveX=fullWidth?0:screen instanceof PauseScreen && !(w instanceof StringWidget) ? WIDTH/2-(pauseLeft+pauseRight)/2 : dx;
            int width=fullWidth?Math.max(20,WIDTH-(oldWidth-box.width)):box.width;
            w.setRectangle(width, box.height, box.x + moveX, box.y + moveY);
        }
        for (var box : lists) {
            if(screen instanceof WigoScreen) continue;
            int y = box.y, footer = Math.max(0, oldHeight - box.y - box.height);
            int x = listX(box), width = listWidth(box);
            box.widget.updateSizeAndPosition(width, Math.max(25, HEIGHT - y - footer), x, y);
        }
        if(!nativeScrollLayout)layouts.forEach(HeaderAndFooterLayout::arrangeElements);
        for (var box : lists) {
            // Owned windows have already positioned their lists for this canvas.
            // Reusing the owner's old top/footer can collapse a centered list to one row.
            if(!(screen instanceof WigoScreen)) {
                int footer = Math.max(0, oldHeight - box.y - box.height);
                box.widget.updateSizeAndPosition(listWidth(box), Math.max(25, HEIGHT - box.y - footer), listX(box), box.y);
            }
            double scroll = box.scroll;
            // Keep off-screen rows reachable without snapping the cursor to the list's
            // center when it crosses the shorter observer viewport's bottom edge.
            if (box.atBottom) scroll = box.widget.maxScrollAmount();
            else if (box.height > box.widget.getHeight())
                scroll += Math.max(0, Math.clamp(mouseY,box.y,box.y+box.height)-box.y-box.widget.getHeight()+8);
            box.widget.setScrollAmount(scroll);
        }
        for(var box:scrolls) {
            double scroll=box.scroll;
            if(box.height>box.widget.getHeight())
                scroll+=Math.max(0,Math.clamp(mouseY,box.y,box.y+box.height)-box.y-box.widget.getHeight()+8);
            box.widget.setScrollAmount(scroll);
        }
        if (screen instanceof PauseScreen) {
            // Loaders may insert an extra icon into a centered vanilla icon row.
            // Center the remaining icons too, rather than leaving the removed slot's gap.
            Map<Integer,List<WidgetBox>> iconRows = new LinkedHashMap<>();
            for (var box : presentationWidgets)
                if (box.visible && box.widget instanceof AbstractButton && box.width <= 24 && box.height <= 24)
                    iconRows.computeIfAbsent(box.y, ignored -> new ArrayList<>()).add(box);
            for (var entry : iconRows.entrySet()) {
                var row = entry.getValue();
                if (row.size() < 2 || widgets.stream().noneMatch(w -> w.visible && w.y == entry.getKey()
                        && !GuiCapture.pauseWidget(w.widget))) continue;
                int min = row.stream().mapToInt(w -> w.widget.getX()).min().orElse(0);
                int max = row.stream().mapToInt(w -> w.widget.getX()+w.widget.getWidth()).max().orElse(0);
                int shift = WIDTH/2-(min+max)/2;
                for (var box : row)
                    box.widget.setRectangle(box.width,box.height,box.widget.getX()+shift,box.widget.getY());
            }
        }
        List<Mapping> mappings = new ArrayList<>();
        // Lists map by row position, rather than stretching the row under the cursor.
        for (var box : lists) if(box.widget.isVisible()&&box.width>0&&box.height>0) mappings.add(new Mapping(box.x, box.y, box.width, box.height,
                box.widget.getX() + (box.widget.getWidth() - box.width) / 2f,
                box.widget.getY() + (float)(box.scroll - box.widget.scrollAmount()), 1, 1));
        for(var box:scrolls)if(box.widget.isVisible()&&box.width>0&&box.height>0)mappings.add(new Mapping(box.x,box.y,box.width,box.height,
                box.widget.getX(),box.widget.getY()+(float)(box.scroll-box.widget.scrollAmount()),1,1));
        for (var box : presentationWidgets) {
            if (!box.visible || box.width<=0 || box.height<=0 || box.widget instanceof AbstractSelectionList<?> || widgetLists.containsKey(box.widget)
                    || screen instanceof PauseScreen && box.widget instanceof ContainerEventHandler && !(box.widget instanceof AbstractButton)
                    ||scrollChildren.contains(box.widget)||scrolls.stream().anyMatch(s->s.widget==box.widget)) continue;
            mappings.add(new Mapping(box.x, box.y, box.width, box.height, box.widget.getX(), box.widget.getY(),
                    box.widget.getWidth() / (float)Math.max(1, box.width), box.widget.getHeight() / (float)Math.max(1, box.height)));
        }
        pointer = new PointerMap(dx, dy, List.copyOf(mappings));
    }
    private NavigableMap<Integer,Integer> omittedPauseRows(List<WidgetBox> controls) {
        NavigableMap<Integer,Integer> gaps=new TreeMap<>();
        if (!(screen instanceof PauseScreen)) return gaps;
        var visible=controls.stream().filter(w->w.visible&&w.width>0&&w.height>0).toList();
        int left=visible.stream().mapToInt(w->w.x).min().orElse(0);
        int right=visible.stream().mapToInt(w->w.x+w.width).max().orElse(0);
        int top=visible.stream().mapToInt(w->w.y).min().orElse(0);
        int bottom=visible.stream().mapToInt(w->w.y+w.height).max().orElse(0);
        // Collapse a complete removed grid row, such as Forge's Mods button.
        // Floating corner buttons and controls beside a vanilla row do not form gaps.
        for (var box:widgets) if (box.visible && box.widget instanceof AbstractButton
                && !GuiCapture.pauseWidget(box.widget) && box.x==left && box.x+box.width==right
                && box.y>top && box.y+box.height<bottom
                && visible.stream().noneMatch(w->box.y<w.y+w.height&&box.y+box.height>w.y))
            gaps.merge(box.y,box.height+4,Math::max);
        return gaps;
    }
    private boolean bookScreen() {
        return screen instanceof BookEditScreen || screen instanceof BookViewScreen || screen instanceof BookSignScreen;
    }
    private boolean technicalScreen() {
        return screen instanceof net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen
                || screen instanceof net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen
                || screen instanceof net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
    }
    private boolean columns() { return lists.size()==2 && lists.stream().allMatch(l->l.width<oldWidth-64); }
    private int listWidth(ListBox box) {
        if(screen instanceof WigoScreen) return box.widget.getWidth();
        return columns() ? 224 : Math.max(20, WIDTH-(oldWidth-box.width));
    }
    private int listX(ListBox box) {
        if(screen instanceof WigoScreen) return box.widget.getX();
        if (!columns()) return box.x;
        int left=lists.stream().mapToInt(l->l.x).min().orElse(0);
        return (WIDTH-464)/2+(box.x==left?0:240);
    }
    private void collect(GuiEventListener child, Set<GuiEventListener> seen) {
        collect(child,seen,null,false);
    }
    private void collect(GuiEventListener child, Set<GuiEventListener> seen,AbstractSelectionList<?> parent,boolean inScroll) {
        if (!seen.add(child)) return;
        if (child instanceof AbstractWidget widget) {widgets.add(new WidgetBox(widget));if(parent!=null)widgetLists.put(widget,parent);if(inScroll)scrollChildren.add(widget);}
        if (child instanceof AbstractSelectionList<?> list) {lists.add(new ListBox(list));parent=list;}
        if(child instanceof AbstractContainerWidget area&&area.getClass().getName().equals("net.minecraft.client.gui.components.ScrollableLayout$Container")) {
            scrolls.add(new ScrollBox(area));inScroll=true;
        }
        if (child instanceof ContainerEventHandler container)
            for (var nested : container.children()) collect(nested, seen,parent,inScroll);
    }
    private void discoverLayouts() {
        // These fields belong to the vanilla screen, not the window or input handler.
        for (Class<?> type = screen.getClass(); type != Screen.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                try {
                    if (field.getType() == HeaderAndFooterLayout.class) {
                        field.setAccessible(true);
                        HeaderAndFooterLayout layout = (HeaderAndFooterLayout)field.get(screen);
                        if (layout != null) layouts.add(layout);
                    } else if(field.getType()==ScrollableLayout.class) {
                        field.setAccessible(true);nativeScrollLayout|=field.get(screen)!=null;
                    } else if (field.getType() == int.class && !java.lang.reflect.Modifier.isFinal(field.getModifiers()) && Set.of("leftPos", "topPos").contains(field.getName())) {
                        field.setAccessible(true); offsets.put(field, field.getInt(screen));
                    }
                } catch (IllegalAccessException error) { throw new IllegalStateException("Vanilla layout", error); }
            }
        }
    }
    private void set(Field field, int value) {
        try { field.setInt(screen, value); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Vanilla layout", error); }
    }
    @Override public void close() {
        if (!changed) return;
        screen.width = oldWidth; screen.height = oldHeight;
        if(screen instanceof BookLayoutCache cache)cache.wigoClearBookLayout();
        try {
            for (var entry : offsets.entrySet()) set(entry.getKey(), entry.getValue());
            for (var box : lists) box.widget.updateSizeAndPosition(box.width, box.height, box.x, box.y);
            if(nativeScrollLayout)((ScreenLayoutInvoker)screen).wigoRepositionElements();
            else if(screen instanceof WigoScreen owned)owned.layoutWidgets();
            else layouts.forEach(HeaderAndFooterLayout::arrangeElements);
            for(var box:scrolls)box.widget.setScrollAmount(box.scroll);
            for (var box : lists) {
                box.widget.updateSizeAndPosition(box.width, box.height, box.x, box.y);
                box.widget.setScrollAmount(box.scroll);
                setListHovered(box.widget, box.hovered);
            }
        } finally {
            if(switcher!=null) {switcher.wigoFirstX(firstMouseX);switcher.wigoFirstY(firstMouseY);switcher.wigoFirstSet(firstMouseSet);}
            for (var box : widgets) {
                box.widget.setRectangle(box.width, box.height, box.x, box.y);
                box.widget.setVisible(box.visible);
                ((WidgetAccessor)box.widget).wigoHovered(box.hovered);
                if(box.selected!=null)((GameModeSlotAccessor)box.widget).wigoSelected(box.selected);
            }
            changed = false;
        }
    }
    public record PointerMap(float dx, float dy, List<Mapping> mappings) {
        public float[] point(float x, float y) {
            for (var m : mappings) if (x >= m.x && x < m.x + m.width && y >= m.y && y < m.y + m.height)
                return m.point(x,y);
            if(mappings.isEmpty())return new float[]{x+dx,y+dy};
            // The same layout anchors describe controls and the empty space between
            // them. A generic center offset would jump at every control boundary.
            NavigableSet<Integer> rows=new TreeSet<>();
            for(var m:mappings){rows.add(m.y);rows.add(m.y+m.height);}
            Integer from=rows.floor((int)Math.floor(y)),to=rows.ceiling((int)Math.ceil(y));
            if(from==null){from=rows.first();to=rows.higher(from);}
            else if(to==null){to=rows.last();from=rows.lower(to);}
            float[] a=row(from,x);
            if(from.equals(to))return a;
            return between(a,row(to,x),(y-from)/(to-from));
        }
        private float[] row(int y,float x) {
            NavigableMap<Integer,float[]> points=new TreeMap<>();
            for(var m:mappings)if(y>=m.y&&y<=m.y+m.height) {
                points.putIfAbsent(m.x,m.point(m.x,y));
                points.putIfAbsent(m.x+m.width,m.point(m.x+m.width,y));
            }
            var from=points.floorEntry((int)Math.floor(x));var to=points.ceilingEntry((int)Math.ceil(x));
            if(from==null){from=points.firstEntry();to=points.higherEntry(from.getKey());}
            else if(to==null){to=points.lastEntry();from=points.lowerEntry(to.getKey());}
            if(from.getKey().equals(to.getKey()))return from.getValue();
            return between(from.getValue(),to.getValue(),(x-from.getKey())/(to.getKey()-from.getKey()));
        }
        private static float[] between(float[] a,float[] b,float t) {
            return new float[]{a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t};
        }
    }
    public record Mapping(int x, int y, int width, int height, float targetX, float targetY, float scaleX, float scaleY) {
        private float[] point(float x,float y){return new float[]{targetX+(x-this.x)*scaleX,targetY+(y-this.y)*scaleY};}
    }
    private record WidgetBox(AbstractWidget widget, int x, int y, int width, int height, boolean hovered, Boolean selected, boolean visible) {
        WidgetBox(AbstractWidget widget) { this(widget, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), ((WidgetAccessor)widget).wigoHovered(),widget instanceof GameModeSlotAccessor slot?slot.wigoSelected():null,widget.isVisible()); }
    }
    private static Field listHoveredField() {
        try { Field field = AbstractSelectionList.class.getDeclaredField("hovered"); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Vanilla list hover", error); }
    }
    private static Object listHovered(AbstractSelectionList<?> widget) {
        try { return LIST_HOVERED.get(widget); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Vanilla list hover", error); }
    }
    private static void setListHovered(AbstractSelectionList<?> widget, Object hovered) {
        try { LIST_HOVERED.set(widget, hovered); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Vanilla list hover", error); }
    }
    private record ListBox(AbstractSelectionList<?> widget, int x, int y, int width, int height, double scroll, boolean atBottom, Object hovered) {
        ListBox(AbstractSelectionList<?> widget) { this(widget, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), widget.scrollAmount(), widget.scrollAmount()>0&&widget.scrollAmount()>=widget.maxScrollAmount()-1, listHovered(widget)); }
        boolean contains(float px, float py) { return px >= x && px < x + width && py >= y && py < y + height; }
    }
    private record ScrollBox(AbstractContainerWidget widget,int x,int y,int width,int height,double scroll) {
        ScrollBox(AbstractContainerWidget widget){this(widget,widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight(),widget.scrollAmount());}
    }
}
