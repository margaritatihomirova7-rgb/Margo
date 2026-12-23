package com.isida.client;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import com.isida.IsidaEntity;
import com.isida.IsidaMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class IsidaRenderer extends MobEntityRenderer<IsidaEntity, IsidaModel> {

    private static final Identifier TEXTURE =
        new Identifier(IsidaMod.MOD_ID, "textures/entity/isida.png");

    public IsidaRenderer(EntityRendererFactory.Context context) {
        super(context, new IsidaModel(context.getPart(IsidaModel.LAYER)), 0.5F);
                this.addFeature(new HeldItemFeatureRenderer<>(this, context.getHeldItemRenderer()));
    }

    @Override
    public Identifier getTexture(IsidaEntity entity) {
        return TEXTURE;
    }
}
