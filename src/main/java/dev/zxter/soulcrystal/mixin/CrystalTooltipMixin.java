package dev.zxter.soulcrystal.mixin;

import dev.zxter.soulcrystal.ItemSoulCrystal;
import net.minecraft.client.gui.TooltipElement;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.lang.I18n;
import net.minecraft.core.net.command.TextFormatting;
import net.minecraft.core.player.inventory.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TooltipElement.class)
abstract class CrystalTooltipMixin {
    @Inject(method="getTooltipText(Lnet/minecraft/core/item/ItemStack;ZLnet/minecraft/core/player/inventory/slot/Slot;)Ljava/lang/String;", at=@At("HEAD"), cancellable=true)
    private void crystalTooltip(ItemStack stack, boolean description, Slot slot, CallbackInfoReturnable<String> cir) {
        if (!ItemSoulCrystal.isCrystal(stack)) return;
        var lang = I18n.getInstance();
        boolean full = ItemSoulCrystal.filled(stack);
        String text = TextFormatting.LIGHT_BLUE + lang.translateKey("item.soulcrystal.soul_crystal.name");
        if (full) {
            String type = ItemSoulCrystal.storedType(stack);
            String name = ItemSoulCrystal.storedName(stack);
            text += "\n" + TextFormatting.WHITE + lang.translateKey("soulcrystal.contains") + " " + type;
            if (!name.isBlank()) text += "\n" + TextFormatting.WHITE + lang.translateKey("soulcrystal.name") + " " + name;
            text += "\n" + TextFormatting.GRAY + lang.translateKey("soulcrystal.release_hint");
        } else {
            text += "\n" + TextFormatting.GRAY + lang.translateKey("soulcrystal.empty")
                    + "\n" + lang.translateKey("soulcrystal.capture_hint");
        }
        cir.setReturnValue(text);
    }
}
