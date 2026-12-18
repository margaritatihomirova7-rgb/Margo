package com.isida.client;

import com.isida.IsidaEntity;
import com.isida.IsidaMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.render.entity.model.EntityModelPartNames;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;

/**
 * Модель игрока + кошачьи ушки, хвост и корона.
 * Текстура 128x64: левая половина (64x64) — обычный скин игрока,
 * правая половина — текстуры ушей, хвоста и короны.
 */
@Environment(EnvType.CLIENT)
public class IsidaModel extends PlayerEntityModel<IsidaEntity> {

    public static final EntityModelLayer LAYER =
        new EntityModelLayer(new Identifier(IsidaMod.MOD_ID, "isida"), "main");

    public IsidaModel(ModelPart root) {
        super(root, false);
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = PlayerEntityModel.getTexturedModelData(Dilation.NONE, false);
        ModelPartData root = data.getRoot();
        ModelPartData head = root.getChild(EntityModelPartNames.HEAD);
        ModelPartData body = root.getChild(EntityModelPartNames.BODY);

        // Ушки.
        head.addChild("isida_ear_left",
            ModelPartBuilder.create().uv(84, 0).cuboid(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F),
            ModelTransform.of(3.0F, -8.0F, 0.0F, 0.0F, 0.0F, 0.2F));
        head.addChild("isida_ear_right",
            ModelPartBuilder.create().uv(92, 0).cuboid(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F),
            ModelTransform.of(-3.0F, -8.0F, 0.0F, 0.0F, 0.0F, -0.2F));

        // Корона: ободок и четыре зубца.
        ModelPartData crown = head.addChild("isida_crown",
            ModelPartBuilder.create().uv(64, 0).cuboid(-2.0F, -2.0F, -2.0F, 4.0F, 2.0F, 4.0F),
            ModelTransform.pivot(0.0F, -8.4F, -1.0F));
        float[][] spikes = {{1.5F, 1.5F}, {-1.5F, 1.5F}, {1.5F, -1.5F}, {-1.5F, -1.5F}};
        for (int i = 0; i < spikes.length; i++) {
            crown.addChild("isida_spike_" + i,
                ModelPartBuilder.create().uv(80, 0).cuboid(-0.5F, -1.0F, -0.5F, 1.0F, 1.0F, 1.0F),
                ModelTransform.pivot(spikes[i][0], -2.0F, spikes[i][1]));
        }

        // Хвост из двух частей: основание и загнутый кончик.
        ModelPartData tail = body.addChild("isida_tail",
            ModelPartBuilder.create().uv(100, 0).cuboid(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F),
            ModelTransform.of(0.0F, 10.0F, 2.0F, 0.6F, 0.0F, 0.0F));
        tail.addChild("isida_tail_tip",
            ModelPartBuilder.create().uv(108, 0).cuboid(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F),
            ModelTransform.of(0.0F, 6.0F, 0.0F, 1.2F, 0.0F, 0.0F));

        return TexturedModelData.of(data, 128, 64);
    }
}
