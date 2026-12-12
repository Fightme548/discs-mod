package com.discmod;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Draws the disc lying flat like a frisbee, spinning around its vertical axis. */
public class DiscRenderer extends EntityRenderer<DiscProjectile> {
    private final ItemRenderer itemRenderer;

    public DiscRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.itemRenderer = ctx.getItemRenderer();
    }

    @Override
    public void render(DiscProjectile entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();
        matrices.translate(0.0, 0.1, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((entity.flightTicks + tickDelta) * 45f)); // spin
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));                                   // lie flat
        matrices.scale(1.6f, 1.6f, 1.6f);
        itemRenderer.renderItem(entity.getStack(), ModelTransformationMode.GROUND, light,
                OverlayTexture.DEFAULT_UV, matrices, vertexConsumers, entity.getWorld(), entity.getId());
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(DiscProjectile entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
