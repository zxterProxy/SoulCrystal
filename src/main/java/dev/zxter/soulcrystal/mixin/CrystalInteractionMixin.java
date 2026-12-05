package dev.zxter.soulcrystal.mixin;

import dev.zxter.soulcrystal.ItemSoulCrystal;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.entity.Mob;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Player.class)
abstract class CrystalInteractionMixin {
    // Optional compatibility hook: prevent a pet's normal interact action from taking priority.
    // The regular Item.useOnEntity override remains the fallback if this call site is absent.
    @Redirect(method="*", at=@At(value="INVOKE", target="Lnet/minecraft/core/entity/Entity;interact(Lnet/minecraft/core/entity/player/Player;)Z"), require=0)
    private boolean crystalFirst(Entity entity, Player player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (entity instanceof Mob mob && !(entity instanceof Player) && ItemSoulCrystal.isCrystal(held)) {
            return ((ItemSoulCrystal) held.getItem()).useOnEntity(held, player, mob);
        }
        return entity.interact(player);
    }
}
