package dev.wigo.mixin;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(RenderPipelines.class)
public interface OitSnippetsAccessor {
    @Accessor("OIT_DEPTH_BOUNDS_SNIPPET") static RenderPipeline.Snippet depth(){throw new AssertionError();}
    @Accessor("OIT_TRANSMITTANCE_SNIPPET") static RenderPipeline.Snippet transmittance(){throw new AssertionError();}
    @Accessor("OIT_ACCUMULATE_SNIPPET") static RenderPipeline.Snippet accumulate(){throw new AssertionError();}
}
