package com.isida.client;

import com.isida.IsidaEntity;
import com.isida.IsidaMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class IsidaRenderer extends MobEntityRenderer<IsidaEntity, IsidaModel> {

    private static final Identifier TEXTURE =
        new Identifier(IsidaMod.MOD_ID, "textures/entity/isida.png");
    
    @Override
    public void render(IsidaEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        this.model.sneaking = entity.isInSneakingPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }
    
    public IsidaRenderer(EntityRendererFactory.Context context) {
        super(context, new IsidaModel(context.getPart(IsidaModel.LAYER)), 0.5F);
        // Броня на модели и предмет в руке.
        this.addFeature(new ArmorFeatureRenderer<>(this,
            new BipedEntityModel<IsidaEntity>(context.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
            new BipedEntityModel<IsidaEntity>(context.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
            context.getModelManager()));
        this.addFeature(new HeldItemFeatureRenderer<>(this, context.getHeldItemRenderer()));
    }

    @Override
    public Identifier getTexture(IsidaEntity entity) {
        return TEXTURE;
    }
}
