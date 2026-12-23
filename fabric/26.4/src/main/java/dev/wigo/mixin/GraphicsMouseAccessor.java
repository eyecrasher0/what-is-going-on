package dev.wigo.mixin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(GuiGraphicsExtractor.class)
public interface GraphicsMouseAccessor {
    @Mutable @Accessor("mouseX") void wigoMouseX(int value);
    @Mutable @Accessor("mouseY") void wigoMouseY(int value);
}
