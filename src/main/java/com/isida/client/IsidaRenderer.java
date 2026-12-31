package com.isida.client;

import com.isida.IsidaEntity;
import com.isida.IsidaMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class IsidaRenderer extends MobEntityRenderer<IsidaEntity, IsidaModel> {

    private static final Identifier NORMAL = texture("isida");
    private static final Identifier BLINK = texture("isida_blink");
    private static final Identifier SCARED = texture("isida_scared");
    private static final Identifier SAD = texture("isida_sad");
    private static final Identifier ANGRY = texture("isida_angry");
    private static final Identifier HAPPY = texture("isida_happy");

    private static Identifier texture(String name) {
        return new Identifier(IsidaMod.MOD_ID, "textures/entity/" + name + ".png");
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
    public void render(IsidaEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        this.model.sneaking = entity.isInSneakingPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(IsidaEntity entity) {
        // Что выше, то главнее
        if (entity.hurtTime > 0 || entity.isOnFire()) return SCARED; // ударили или горит
        if (entity.isAttacking()) return ANGRY;                      // дерётся
        if (entity.isSleeping()) return BLINK;                       // спит

        // Моргает 4 тика раз в 4 секунды
        if ((entity.age + entity.getId() * 7) % 80 < 4) return BLINK;

        // Мало здоровья или мокнет
        if (entity.getHealth() < entity.getMaxHealth() * 0.35F || entity.isWet()) return SAD;

        // Игрок ближе 3 блоков
        if (entity.getWorld().getClosestPlayer(entity, 3.0) != null) return HAPPY;

        return NORMAL;
    }
}
