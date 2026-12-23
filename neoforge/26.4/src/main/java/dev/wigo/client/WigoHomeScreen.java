package dev.wigo.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** F8 entry point: global enable switch, existing settings and Info. */
public final class WigoHomeScreen extends WigoScreen {
    private Button enabled,settings,info,done;
    public WigoHomeScreen(Screen previous){super(previous,"wigo.home.title");}
    @Override protected int preferredWidth(){return 220;}
    @Override protected int preferredHeight(){return 176;}
    @Override protected void init(){
        enabled=button(toggle("wigo.home.enabled",Settings.enabled),()->{WigoClient.enabled(!Settings.enabled);enabled.setMessage(toggle("wigo.home.enabled",Settings.enabled));},"wigo.home.enabled.description");
        settings=addRenderableWidget(new WigoIconButton(Component.translatable("wigo.home.settings"),b->minecraft.gui.setScreen(new WigoSettingsScreen(this)),null,true));
        info=addRenderableWidget(new WigoIconButton(Component.literal("Info"),b->minecraft.gui.setScreen(new WigoInfoScreen(this)),Identifier.fromNamespaceAndPath("wigo","textures/gui/info.png"),false));
        done=button(Component.translatable("gui.done"),this::onClose,null);
        layoutWidgets();
    }
    @Override public void layoutWidgets(){
        int x=bodyX(),y=bodyY(),w=bodyWidth();
        enabled.setRectangle(w,20,x,y+34);
        settings.setRectangle((w-6)/2,24,x,y+64);
        info.setRectangle((w-6)/2,24,x+(w+6)/2,y+64);
        done.setRectangle(w,20,x,bodyBottom()-28);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g){int x=g.mouseX(),y=g.mouseY();float delta=g.partialTicks();super.extractRenderState(g);heading(g,null);
        String hint=WigoClient.hintKey();
        paragraph(g,Component.translatable(hint!=null?hint:WigoClient.statusKey()),96,hint!=null&&Settings.recovered?0xFF9C2525:SECONDARY);
    }
}
