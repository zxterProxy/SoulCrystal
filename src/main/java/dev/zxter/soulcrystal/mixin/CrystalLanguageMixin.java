package dev.zxter.soulcrystal.mixin;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import net.minecraft.core.lang.Language;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Language.class)
abstract class CrystalLanguageMixin {
    @Shadow @Final protected Properties entries;
    @Shadow public abstract String getId();
    @Inject(method="<init>", at=@At("RETURN"))
    private void crystalTranslations(CallbackInfo ci) {
        if (!"ru".equalsIgnoreCase(getId().split("[-_]")[0])) return;
        for (String file : new String[]{"item.lang", "messages.lang"}) {
            try (var in = Language.class.getResourceAsStream("/assets/soulcrystal/lang/ru_RU/" + file)) {
                if (in == null) continue;
                Properties props = new Properties();
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                props.forEach(entries::putIfAbsent);
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
    }
}
