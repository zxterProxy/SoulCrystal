package dev.zxter.soulcrystal;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.item.Item;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.item.Items;
import turniplabs.halplibe.HalpLibe;
import turniplabs.halplibe.event.defs.CommonEvents;
import turniplabs.halplibe.helper.ItemBuilder;
import turniplabs.halplibe.helper.RecipeBuilder;
import turniplabs.halplibe.helper.creativeInventory.CreativeInventoryCategory;
import turniplabs.halplibe.helper.creativeInventory.CreativeInventoryPlacement;
import turniplabs.halplibe.util.dependency.Key;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Logger;

public final class SoulCrystal implements ModInitializer {
    public static final String ID = "soulcrystal";
    public static final Logger LOG = Logger.getLogger(ID);
    public static ItemSoulCrystal CRYSTAL;

    @Override
    public void onInitialize() {
        HalpLibe.registerMod(ID, true);
        Key key = Key.of(ID);
        CommonEvents.BEFORE_GAME_START.listen(key, () -> {
            net.minecraft.core.sound.SoundTypes.loadSoundsJson(ID);
            CRYSTAL = new ItemBuilder(ID).setStackSize(1)
                    .setCreativeInventoryPlacement(new CreativeInventoryPlacement.Category(CreativeInventoryCategory.MISC_TOOLS))
                    .build(new ItemSoulCrystal(itemId()));
        });
        CommonEvents.RECIPES_NAMESPACE_INIT.listen(key, () -> RecipeBuilder.initNameSpace(ID));
        CommonEvents.RECIPES_READY.listen(key, () -> {
            Item rubyglass = findRubyglass();
            if (rubyglass == null) {
                LOG.severe("Soul Crystal recipe not registered: cannot identify the Rubyglass item in BTA Items.");
                return;
            }
            RecipeBuilder.Shaped(ID, "LLL", "LRL", "LLL")
                    .addInput('L', new ItemStack(Items.DYE, 1, 4))
                    .addInput('R', new ItemStack(rubyglass))
                    .create("soul_crystal", new ItemStack(CRYSTAL));
        });
    }

    // Resolve the vanilla item, not the Rubyglass block. Avoid relying on an
    // unverified field spelling or hard-coded numeric item ID.
    private static Item findRubyglass() {
        ArrayList<Field> matches = new ArrayList<>();
        for (Field field : Items.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !Item.class.isAssignableFrom(field.getType())) continue;
            String normalized = field.getName().replace("_", "").toUpperCase(Locale.ROOT);
            if (normalized.contains("RUBYGLASS")) matches.add(field);
        }
        for (String preferred : new String[]{"RUBYGLASS", "SHARDRUBYGLASS", "RUBYGLASSSHARD", "GEMRUBYGLASS", "RUBYGLASSGEM", "ITEMRUBYGLASS"}) {
            for (Field field : matches) {
                if (field.getName().replace("_", "").toUpperCase(Locale.ROOT).equals(preferred)) {
                    Item item = readRubyglass(field);
                    if (item != null) return item;
                }
            }
        }
        if (matches.size() == 1) return readRubyglass(matches.get(0));
        LOG.warning("Rubyglass item candidates: " + matches);
        return null;
    }

    private static Item readRubyglass(Field field) {
        try {
            Item item = (Item) field.get(null);
            if (item != null) LOG.info("Soul Crystal recipe uses Items." + field.getName());
            return item;
        } catch (IllegalAccessException e) {
            LOG.warning("Cannot access Rubyglass item: " + e);
            return null;
        }
    }

    private static int itemId() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("soulcrystal.properties");
        Properties props = new Properties();
        try {
            Files.createDirectories(path.getParent());
            if (Files.exists(path)) {
                try (var in = Files.newInputStream(path)) { props.load(in); }
            } else {
                props.setProperty("itemId", "29071");
                try (var out = Files.newOutputStream(path)) { props.store(out, "Keep the same itemId on client and server; do not change it in an existing world."); }
            }
            return Integer.parseInt(props.getProperty("itemId", "29071"));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid Soul Crystal configuration: " + path, e);
        }
    }
}
