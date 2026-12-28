package com.isida;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Красный ёлочный шарик: любимая игрушка Исиды. */
public final class IsidaItems {

    public static final Item BALL = new Item(new FabricItemSettings().maxCount(1));

    private static final String GIFT_TAG = "isida_ball";

    private IsidaItems() {
    }

    public static void register() {
        IsidaHelp.register();
        Registry.register(Registries.ITEM, new Identifier(IsidaMod.MOD_ID, "red_ball"), BALL);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(BALL));

        // При первом входе в мир игрок получает шарик.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            if (!player.getCommandTags().contains(GIFT_TAG)) {
                player.addCommandTag(GIFT_TAG);
                ItemStack ball = new ItemStack(BALL);
                ball.setCustomName(Text.literal("Красный ёлочный шарик"));
                player.getInventory().offerOrDrop(ball);
            }
        });
    }
}
