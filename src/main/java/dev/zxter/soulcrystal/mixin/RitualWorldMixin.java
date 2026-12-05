package dev.zxter.soulcrystal.mixin;

import dev.zxter.soulcrystal.Rituals;
import net.minecraft.core.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.List;

@Mixin(World.class)
abstract class RitualWorldMixin implements Rituals.Host {
    @Unique private final List<Rituals.Action> soulcrystal$pending = new ArrayList<>();
    @Override public List<Rituals.Action> soulcrystal$actions() { return soulcrystal$pending; }
    @Inject(method="tick", at=@At("TAIL"))
    private void soulcrystal$tick(CallbackInfo ci) {
        Rituals.tick((World)(Object)this, soulcrystal$pending);
    }
}
