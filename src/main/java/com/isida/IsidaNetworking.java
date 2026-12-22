package com.isida;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Меню Исиды: ПКМ пустой рукой открывает окно, кнопки отправляют команды на сервер.
 * Весь серверный код меню собран здесь, чтобы не трогать IsidaEntity.
 */
public final class IsidaNetworking {

    /** Сервер -> игрок: «открой меню» (с данными для окна). */
    public static final Identifier OPEN_MENU = new Identifier("isida", "open_menu");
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

    /** Сколько опыта нужно до следующего уровня. Если менялась формула в IsidaEntity, поправь здесь. */
    public static int xpNeeded(int level) {
        return 8 + level * 4;
    }

    public static void register() {
        // ПКМ по Исиде пустой рукой (без Shift) открывает меню.
        // Shift + ПКМ и ПКМ с едой обрабатываются как раньше, внутри IsidaEntity.
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (hand != Hand.MAIN_HAND) {
                return ActionResult.PASS;
            }
            if (!(entity instanceof IsidaEntity)) {
                return ActionResult.PASS;
            }
            IsidaEntity isida = (IsidaEntity) entity;
            if (player.isSpectator() || player.isSneaking() || !player.getStackInHand(hand).isEmpty()) {
                return ActionResult.PASS;
            }
            if (!isida.isOwner(player)) {
                return ActionResult.PASS;
            }
            if (!world.isClient && player instanceof ServerPlayerEntity) {
                openMenu((ServerPlayerEntity) player, isida);
            }
            return ActionResult.SUCCESS;
        });

        // Команды из окна.
        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, responseSender) -> {
            int entityId = buf.readVarInt();
            int action = buf.readVarInt();
            server.execute(() -> handleAction(player, entityId, action));
        });
    }

    private static void openMenu(ServerPlayerEntity player, IsidaEntity isida) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(isida.getId());
        buf.writeVarInt(isida.getIsidaLevel());
        buf.writeVarInt(isida.getIsidaXp());
        buf.writeVarInt(xpNeeded(isida.getIsidaLevel()));
        buf.writeVarInt(isida.getIsidaHunger());
        buf.writeBoolean(isida.isSitting());
        ServerPlayNetworking.send(player, OPEN_MENU, buf);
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
            default:
                break;
        }
    }

    private static void toggleSit(ServerPlayerEntity player, IsidaEntity isida) {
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
