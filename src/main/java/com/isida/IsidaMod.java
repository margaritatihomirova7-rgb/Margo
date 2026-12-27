package com.isida;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

public class IsidaMod implements ModInitializer {

    public static final String MOD_ID = "isida";

    public static final EntityType<IsidaEntity> ISIDA = Registry.register(
        Registries.ENTITY_TYPE,
        new Identifier(MOD_ID, "isida"),
        FabricEntityTypeBuilder.<IsidaEntity>create(SpawnGroup.CREATURE, IsidaEntity::new)
            .dimensions(EntityDimensions.fixed(0.6F, 1.8F))
            .trackRangeChunks(10)
            .build());

    @Override
    public void onInitialize() {
        IsidaItems.register();
        IsidaNetworking.register();
        FabricDefaultAttributeRegistry.register(ISIDA, IsidaEntity.createIsidaAttributes());

        // Исида появляется вместе с игроком (при первом входе в мир),
        // а если она погибла — возвращается при следующем входе.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.player, server));

        // Команда /isida — позвать Исиду к себе или вернуть, если она пропала.
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("isida")
                .executes(context -> callIsida(context.getSource()))));
    }

    private static void onJoin(ServerPlayerEntity player, MinecraftServer server) {
        IsidaSaveData data = IsidaSaveData.of(server);
        IsidaSaveData.Record record = data.get(player.getUuid());

        if (record == null) {
            record = data.create(player.getUuid());
            IsidaEntity isida = spawnIsida(player, record);
            if (isida != null) {
                isida.say(IsidaTalk.Topic.GREET_FIRST, true);
            }
        } else if (record.dead) {
            record.dead = false;
            IsidaEntity isida = spawnIsida(player, record);
            if (isida != null) {
                isida.say(IsidaTalk.Topic.GREET_BACK, true);
            }
        }
    }

    private static IsidaEntity spawnIsida(ServerPlayerEntity player, IsidaSaveData.Record record) {
        ServerWorld world = player.getServerWorld();
        IsidaEntity isida = ISIDA.create(world);
        if (isida == null) {
            return null;
        }
        isida.refreshPositionAndAngles(player.getX() + 1.0, player.getY(), player.getZ() + 0.5,
            player.getYaw(), 0.0F);
        isida.setOwner(player);
        isida.restoreProgress(record.level, record.xp);
        record.isidaId = isida.getUuid();
        world.spawnEntity(isida);
        IsidaSaveData.of(world.getServer()).markDirty();
        return isida;
    }

    private static IsidaEntity findIsida(MinecraftServer server, UUID ownerId) {
        for (ServerWorld world : server.getWorlds()) {
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof IsidaEntity isida && ownerId.equals(isida.getOwnerUuid())) {
                    return isida;
                }
            }
        }
        return null;
    }

    private static int callIsida(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        MinecraftServer server = source.getServer();
        IsidaSaveData data = IsidaSaveData.of(server);

        IsidaSaveData.Record record = data.get(player.getUuid());
        if (record == null) {
            record = data.create(player.getUuid());
        }

        IsidaEntity existing = record.dead ? null : findIsida(server, player.getUuid());

        if (existing != null && existing.getWorld() == player.getWorld()) {
            existing.refreshPositionAndAngles(player.getX() + 1.0, player.getY(), player.getZ() + 0.5,
                player.getYaw(), 0.0F);
            existing.getNavigation().stop();
            source.sendFeedback(() -> Text.literal("Исида уже рядом с тобой."), false);
            return 1;
        }

        if (existing != null) {
            existing.discard();
        }

        record.dead = false;
        IsidaEntity isida = spawnIsida(player, record);
        if (isida != null) {
            isida.say(IsidaTalk.Topic.GREET_BACK, true);
        }
        return 1;
    }
}
