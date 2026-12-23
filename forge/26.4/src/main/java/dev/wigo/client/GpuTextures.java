package dev.wigo.client;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.Identifier;
/** Providers own GPU lifetimes; local panel textures never become resource-pack data. */
public final class GpuTextures {
    public static void target(Identifier id,TextureTarget target){
        var handle=new TextureResources(target.getColorTexture(),target.getColorTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        Minecraft.getInstance().getTextureManager().registerProvider(id,new ExternalTextureProvider(handle){@Override public void releaseTexture(TextureHandle unused){target.destroyBuffers();}});
    }
    public static void image(Identifier id,NativeImage image){
        var handle=TextureResources.from2dImage(()->"WIGO local map",image);
        Minecraft.getInstance().getTextureManager().registerProvider(id,new ExternalTextureProvider(handle){@Override public void releaseTexture(TextureHandle unused){handle.close();}});
    }
}
