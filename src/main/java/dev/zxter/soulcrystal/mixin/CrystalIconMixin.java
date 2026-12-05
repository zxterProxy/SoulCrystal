package dev.zxter.soulcrystal.mixin;

import dev.zxter.soulcrystal.ItemSoulCrystal;
import net.minecraft.client.render.item.model.ItemModelStandard;
import net.minecraft.client.render.texture.stitcher.IconCoordinate;
import net.minecraft.client.render.texture.stitcher.TextureRegistry;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemModelStandard.class)
abstract class CrystalIconMixin {
    @Inject(method="getIcon", at=@At("HEAD"), cancellable=true)
    private void crystalIcon(Entity entity, ItemStack stack, CallbackInfoReturnable<IconCoordinate> cir) {
        if (ItemSoulCrystal.isCrystal(stack)) {
            cir.setReturnValue(TextureRegistry.getTexture("soulcrystal:item/soul_crystal_" + (ItemSoulCrystal.filled(stack) ? 1 : 0)));
        }
    }
}
