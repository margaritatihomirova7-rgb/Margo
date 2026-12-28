package com.isida;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Серверная часть меню Исиды: команды из окна (сесть, погладить, задания).
 * Само окно открывается из IsidaEntity.interactMob.
 */
public final class IsidaNetworking {

    /** Игрок -> сервер: «выполни команду». */
    public static final Identifier ACTION = new Identifier("isida", "action");

    public static final int ACTION_TOGGLE_SIT = 0;
    public static final int ACTION_PET = 1;
    // Дальше будут: 2 — рыбалка, 3 — рубка дерева, 4 — копание.

    private static final String[] PET_LINES = {
        "Н-ну... можешь продолжать. Но только потому что я разрешила.",
        "Мурр... Это не значит, что ты мне нравишься! Просто у тебя тёплые руки.",
        "Хм. Ладно. Королева позволяет. Чуть левее.",
        "Не останавливайся. Это приказ. ...Пожалуйста."
    };

    private static final Map<UUID, Long> LAST_PET_XP = new HashMap<>();

    private IsidaNetworking() {
    }

    /** Сколько опыта нужно до следующего уровня. */
    public static int xpNeeded(int level) {
       return 6 + level * 3;
    }

    public static void register() {
        // Тип окна Исиды (слоты и инвентарь).
        IsidaScreenHandler.register();
        IsidaSkills.register();

        // Команды из окна.
        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
            int entityId = buf.readVarInt();
            int action = buf.readVarInt();
            server.execute(() -> handleAction(player, entityId, action));
        });
    }

    private static void handleAction(ServerPlayerEntity player, int entityId, int action) {
        Entity entity = player.getServerWorld().getEntityById(entityId);
        if (!(entity instanceof IsidaEntity)) {
            return;
        }
        IsidaEntity isida = (IsidaEntity) entity;
        if (!isida.isOwner(player) || player.squaredDistanceTo(isida) > 144.0) {
            return;
        }

        switch (action) {
            case ACTION_TOGGLE_SIT:
                toggleSit(player, isida);
                break;
            case ACTION_PET:
                pet(player, isida);
                break;
            case 2:
            case 3:
            case 4:
                IsidaJobs.toggle(player, isida, action);
                break;
            default:
                break;
        }
    }

    private static void toggleSit(ServerPlayerEntity player, IsidaEntity isida) {
        IsidaJobs.stop(isida);
        boolean sit = !isida.isSitting();
        isida.setSitting(sit);
        isida.getNavigation().stop();
        isida.setTarget(null);
        tell(player, sit
            ? "Мне сидеть? Хм. Ладно, но только потому что я сама так захотела."
            : "Наконец-то. Королева встаёт. Вперёд!");
    }

    private static void pet(ServerPlayerEntity player, IsidaEntity isida) {
        ServerWorld world = player.getServerWorld();
        world.spawnParticles(ParticleTypes.HEART,
            isida.getX(), isida.getBodyY(0.9), isida.getZ(), 6, 0.35, 0.35, 0.35, 0.02);
        isida.playSound(SoundEvents.ENTITY_CAT_PURR, 1.0F, 1.0F);
        IsidaSkills.onPet(player, isida);
        tell(player, PET_LINES[isida.getRandom().nextInt(PET_LINES.length)]);

        // Опыт за поглаживание: не чаще раза в 2 минуты.
        long now = world.getTime();
        Long last = LAST_PET_XP.get(isida.getUuid());
        if (last == null || now - last >= 2400L) {
            LAST_PET_XP.put(isida.getUuid(), now);
            isida.addXp(1);
        }
    }

    private static void tell(ServerPlayerEntity player, String line) {
        player.sendMessage(
            Text.literal("<Исида> ").formatted(Formatting.GOLD, Formatting.BOLD)
                .append(Text.literal(line).formatted(Formatting.YELLOW)),
            false);
    }
}
