package dev.wigo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wigo.client.GuiCapture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(AbstractWidget.class)
public abstract class WidgetCaptureMixin {
    @WrapMethod(method="extractRenderState")
    private void vanillaOnly(GuiGraphicsExtractor g,Operation<Void> original) {
        boolean page=GuiCapture.decoration(this);
        if(page&&GuiCapture.capturing())return;
        if (page) GuiCapture.muted++;
        var previous=GuiCapture.widget((AbstractWidget)(Object)this);
        try {original.call(g);} finally {GuiCapture.widget(previous);if(page) GuiCapture.muted--;}
    }
}
