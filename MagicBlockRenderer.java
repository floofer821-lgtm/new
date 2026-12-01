package dev.magicmod.magic.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.magicmod.magic.mc.MagicBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Draws a magical object as its ORIGINAL block model (vanilla block renderer, so resource packs and
 * shader packs treat it like a block), rotated about its centre with interpolated rotation, scaled during
 * formation/crumbling, and trembling while it loosens from the ground. No custom shaders or render types.
 */
public final class MagicBlockRenderer extends EntityRenderer<MagicBlockEntity> {
    private final BlockRenderDispatcher dispatcher;

    public MagicBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.dispatcher = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.45f;
        this.shadowStrength = 0.6f;
    }

    @Override
    public void render(MagicBlockEntity entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockState state = entity.blockState();
        if (state.getRenderShape() != RenderShape.MODEL) return;
        Vector3f rot = entity.renderRotation(partialTick);
        float scale = entity.renderScale(partialTick);
        Vec3 jitter = entity.renderJitter(partialTick);

        pose.pushPose();
        pose.translate(jitter.x, 0.5 + jitter.y, jitter.z);          // entity origin is the bottom centre
        pose.mulPose(Axis.YP.rotationDegrees(rot.x()));
        pose.mulPose(Axis.XP.rotationDegrees(rot.y()));
        pose.mulPose(Axis.ZP.rotationDegrees(rot.z()));
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -0.5, -0.5);
        dispatcher.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(MagicBlockEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
