package dev.wigo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wigo.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(Screen.class)
public abstract class ScreenCaptureMixin {
    @WrapMethod(method="renderWithTooltip")
    private void capture(GuiGraphics graphics,int x,int y,float delta,Operation<Void> original) {
        if(dev.wigo.client.ExperimentalMenus.capture((Screen)(Object)this)){
            GuiCapture.begin((Screen)(Object)this,graphics,x,y);
            try{original.call(graphics,x,y,delta);}finally{GuiCapture.end();}
            ObserverBadge.draw(graphics,(Screen)(Object)this);return;
        }
        original.call(graphics,x,y,delta);
        Screen screen=(Screen)(Object)this;
        GuiCapture.begin(screen,graphics,x,y);
        if(GuiCapture.active()) {
            try(GuiLayout view=GuiLayout.open(screen,x,y);GuiViewport viewport=GuiViewport.open(screen.width,screen.height)) {
                GuiCapture.layout(view);float[] point=view.pointer().point(x,y);
                var scratch=new GuiGraphics(Minecraft.getInstance(),Minecraft.getInstance().renderBuffers().bufferSource());
                original.call(scratch,Math.round(point[0]),Math.round(point[1]),delta);
            } catch(RuntimeException invalid) {GuiCapture.fail();}
            finally {GuiCapture.end();}
        }
        if(screen instanceof ChatScreen chat)ChatPreview.draw(graphics,chat);
        ObserverBadge.draw(graphics,screen);
    }
}
