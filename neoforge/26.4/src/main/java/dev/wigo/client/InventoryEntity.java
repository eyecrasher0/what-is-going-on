package dev.wigo.client;
import dev.wigo.mixin.GraphicsMouseAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.world.entity.LivingEntity;
/** Scoped remote cursor coordinates for vanilla's entity portrait helper. */
public final class InventoryEntity {
    public static void draw(GuiGraphicsExtractor g,int x0,int y0,int x1,int y1,int size,float offset,float mouseX,float mouseY,LivingEntity entity){
        int oldX=g.mouseX(),oldY=g.mouseY();var mouse=(GraphicsMouseAccessor)g;
        mouse.wigoMouseX(Math.round(mouseX));mouse.wigoMouseY(Math.round(mouseY));
        try{EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g,x0,y0,x1,y1,size,offset,entity);}finally{mouse.wigoMouseX(oldX);mouse.wigoMouseY(oldY);}
    }
}
