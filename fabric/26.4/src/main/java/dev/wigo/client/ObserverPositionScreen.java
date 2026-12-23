package dev.wigo.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Click to place; Escape/F8 leave the original position untouched. */
public final class ObserverPositionScreen extends WigoScreen {
    public ObserverPositionScreen(WigoSettingsScreen previous){super(previous,"wigo.settings.observers.position");}
    @Override protected void init(){}
    @Override public void layoutWidgets(){}
    @Override public void extractBackground(GuiGraphicsExtractor g){int x=g.mouseX(),y=g.mouseY();float delta=g.partialTicks();g.fill(0,0,width,height,0x90101010);}
    @Override public void extractRenderState(GuiGraphicsExtractor g){int x=g.mouseX(),y=g.mouseY();float delta=g.partialTicks();
        super.extractRenderState(g);
        g.centeredText(font,Component.translatable("wigo.settings.observers.place"),width/2,16,0xFFFFFFFF);
        g.centeredText(font,Component.translatable("wigo.settings.observers.cancel"),width/2,29,0xFFBBBBBB);
        ObserverBadge.paint(g,width,height,x,y,"0");
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled){
        if(event.buttonInfo().button()!=1)return false;
        var layout=ObserverBadgeLayout.at(width,height,event.x(),event.y(),font.width("0"));
        Settings.observerX=(layout.eyeX()+ObserverBadgeLayout.EYE_WIDTH/2)/(double)width;
        Settings.observerY=(layout.y()+ObserverBadgeLayout.HEIGHT/2)/(double)height;
        Settings.save();onClose();return true;
    }
}
