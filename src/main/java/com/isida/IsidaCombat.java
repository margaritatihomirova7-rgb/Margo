package com.isida;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.WardenEntity;

/**
 * Бой Исиды. Работает только после покупки навыка «Боевой инстинкт».
 * До покупки эти цели ничего не делают, и Исида прячется за игроком.
 */
public final class IsidaCombat {

    private IsidaCombat() {
    }

    public static class AttackGoal extends MeleeAttackGoal {
        private final IsidaEntity isida;

        public AttackGoal(IsidaEntity isida) {
            super(isida, 1.25, true);
            this.isida = isida;
        }

        @Override
        public boolean canStart() {
            return IsidaSkills.combatUnlocked(this.isida) && !this.isida.isSitting() && super.canStart();
        }

        @Override
        public boolean shouldContinue() {
            return IsidaSkills.combatUnlocked(this.isida) && !this.isida.isSitting() && super.shouldContinue();
        }
    }

    public static class TargetGoal extends ActiveTargetGoal<HostileEntity> {
        private final IsidaEntity isida;

        public TargetGoal(IsidaEntity isida) {
            super(isida, HostileEntity.class, 10, true, false, TargetGoal::isFair);
            this.isida = isida;
        }

        /** Криперов и Хранителя не трогаем: слишком опасно. */
        private static boolean isFair(LivingEntity entity) {
            return !(entity instanceof CreeperEntity) && !(entity instanceof WardenEntity);
        }

        @Override
        public boolean canStart() {
            return IsidaSkills.combatUnlocked(this.isida) && !this.isida.isSitting() && super.canStart();
        }
    }
}
