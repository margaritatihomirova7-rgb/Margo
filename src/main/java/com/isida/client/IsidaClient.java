package com.isida.client;

import com.isida.IsidaMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

@Environment(EnvType.CLIENT)
public class IsidaClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
                IsidaMenuScreen.registerReceiver();
        EntityModelLayerRegistry.registerModelLayer(IsidaModel.LAYER, IsidaModel::getTexturedModelData);
        EntityRendererRegistry.register(IsidaMod.ISIDA, IsidaRenderer::new);
    }
}
