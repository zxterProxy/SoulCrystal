package dev.zxter.soulcrystal;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.render.item.model.ItemModelStandard;
import net.minecraft.client.render.texture.stitcher.TextureRegistry;
import turniplabs.halplibe.event.defs.ClientEvents;
import turniplabs.halplibe.helper.TextureHelper;
import turniplabs.halplibe.util.dependency.Key;

public final class SoulCrystalClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Key key = Key.of(SoulCrystal.ID);
        ClientEvents.BEFORE_CLIENT_START.listen(key, () -> {
            net.minecraft.client.sound.SoundRepository.namespaceAdded(SoulCrystal.ID);
            for (var stitcher : TextureRegistry.stitcherMap.values()) {
                try { TextureHelper.initializeAllFiles(SoulCrystal.ID, stitcher, true); }
                catch (Exception e) { throw new IllegalStateException("Soul Crystal textures", e); }
            }
        });
        ClientEvents.ITEM_MODEL_RELOAD.listen(key, dispatcher ->
                dispatcher.addDispatch(new ItemModelStandard(SoulCrystal.CRYSTAL)));
    }
}
