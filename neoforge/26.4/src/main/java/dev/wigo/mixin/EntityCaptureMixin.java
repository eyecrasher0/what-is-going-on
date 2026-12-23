package dev.wigo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wigo.client.GuiCapture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(EntityPortraitWidget.class)
public abstract class EntityCaptureMixin {
    @WrapMethod(method="extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFLnet/minecraft/world/entity/Entity;)V")
    private static void entity(GuiGraphicsExtractor g,int x0,int y0,int x1,int y1,float size,float offset,Entity subject,Operation<Void> original) {
        if(!(subject instanceof LivingEntity entity)){original.call(g,x0,y0,x1,y1,size,offset,subject);return;}
        float mouseX=g.mouseX(),mouseY=g.mouseY();
        LivingEntity previous = GuiCapture.inventoryEntity;
        GuiCapture.inventoryEntity=entity; GuiCapture.inventoryMouseX=mouseX; GuiCapture.inventoryMouseY=mouseY;
        try { original.call(g,x0,y0,x1,y1,size,offset,subject); } finally { GuiCapture.inventoryEntity=previous; }
    }
}
