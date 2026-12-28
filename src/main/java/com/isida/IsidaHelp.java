package com.isida;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/** Замечает, что хозяйка рубит дерево или копает руду, и сообщает об этом Исиде. */
public final class IsidaHelp {

    private static final List<TagKey<Block>> ORE_TAGS = List.of(
        BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES, BlockTags.GOLD_ORES,
        BlockTags.REDSTONE_ORES, BlockTags.LAPIS_ORES, BlockTags.DIAMOND_ORES, BlockTags.EMERALD_ORES);

    private IsidaHelp() {
    }

    private static boolean isOre(BlockState state) {
        for (TagKey<Block> tag : ORE_TAGS) {
            if (state.isIn(tag)) {
                return true;
            }
        }
        return false;
    }

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return;
            }
            int job = 0;
            if (state.isIn(BlockTags.LOGS)) {
                job = IsidaJobs.CHOP;
            } else if (isOre(state)) {
                job = IsidaJobs.MINE;
            }
            if (job == 0) {
                return;
            }
            for (IsidaEntity isida : world.getEntitiesByClass(IsidaEntity.class,
                serverPlayer.getBoundingBox().expand(32.0),
                e -> serverPlayer.getUuid().equals(e.getOwnerUuid()))) {
                isida.noteOwnerWork(job);
            }
        });
    }
}
