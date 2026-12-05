package dev.zxter.soulcrystal;

import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.entity.Entity;
import net.minecraft.core.entity.EntityDispatcher;
import net.minecraft.core.entity.Mob;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.item.Item;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.util.helper.Side;
import net.minecraft.core.world.World;
import net.minecraft.core.world.pos.TilePosc;

public final class ItemSoulCrystal extends Item {
    private static final String SOUL = "SoulCrystalEntity";
    private static final String LABEL = "SoulCrystalLabel";
    private static final String TYPE = "SoulCrystalType";

    public ItemSoulCrystal(int id) {
        super("soul_crystal", "soulcrystal:item/soul_crystal", id);
        setMaxStackSize(1);
    }

    public static boolean isCrystal(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemSoulCrystal;
    }

    public static boolean filled(ItemStack stack) {
        return isCrystal(stack) && (hasSoul(stack) || stack.getMetadata() == 1);
    }

    static boolean hasSoul(ItemStack stack) {
        return stack.getData().containsKey(SOUL) && stack.getData().getCompound(SOUL).containsKey("id");
    }

    // A filled stack may be copied/replaced by the multiplayer inventory controller.
    // Compare the actual stored entity instead of Java object identity.
    static CompoundTag storedSoul(ItemStack stack) {
        return stack.getData().getCompound(SOUL);
    }

    public static String storedType(ItemStack stack) { return stack.getData().getString(TYPE); }
    public static String storedName(ItemStack stack) { return stack.getData().getString(LABEL); }

    @Override
    public boolean useOnEntity(ItemStack stack, Player player, Mob mob) {
        // Consume interaction on both sides; only the authoritative server changes data.
        if (player.world.isClientSide) return true;
        if (stack.stackSize != 1 || filled(stack)) return true;
        if (mob instanceof Player || mob.removed || !mob.isAlive() || mob.world != player.world
                || mob.vehicle != null || mob.passenger != null || mob.getDispatcherId() == null) {
            player.sendStatusMessageTranslated("soulcrystal.capture_failed");
            return true;
        }
        Rituals.beginCapture(player, stack, mob);
        return true;
    }

    static boolean canCapture(Player player, Mob mob) {
        return !(mob instanceof Player) && !mob.removed && mob.isAlive()
                && mob.world == player.world && mob.vehicle == null && mob.passenger == null
                && mob.getDispatcherId() != null;
    }

    static boolean captureNow(ItemStack stack, Player player, Mob mob) {
        if (!canCapture(player, mob) || filled(stack) || stack.stackSize != 1) return false;
        // Full entity NBT retains taming, owner, custom name, health and mob-specific fields.
        CompoundTag soul = new CompoundTag();
        try {
            soul.putString("id", mob.getDispatcherId().toString());
            mob.saveWithoutId(soul);
            String type = mob.getDispatcherId().toString();
            String name = Entity.getNameFromEntity(mob, true);
            for (String key : new String[]{"CustomName", "Name", "name", "customName"}) {
                if (soul.containsKey(key) && !soul.getString(key).isEmpty()) {
                    name = soul.getString(key);
                    break;
                }
            }
            stack.getData().put(SOUL, soul);
            stack.getData().putString(TYPE, type);
            stack.getData().putString(LABEL, name == null ? "" : name);
            stack.setMetadata(1);
            mob.remove();
            player.inventory.setChanged();
            player.sendStatusMessageTranslated("soulcrystal.captured");
            return true;
        } catch (RuntimeException e) {
            SoulCrystal.LOG.warning("Soul capture failed: " + e);
            player.sendStatusMessageTranslated("soulcrystal.capture_failed");
        }
        return false;
    }

    @Override
    public boolean onUseOnBlock(ItemStack stack, World world, Player player, TilePosc pos,
                                Side side, double hitX, double hitY) {
        if (!filled(stack)) return false;
        if (world.isClientSide) return true;
        // Never use a packet/controller stack as the authoritative inventory entry.
        ItemStack held = player.inventory.getCurrentItem();
        if (!isCrystal(held) || held.stackSize != 1 || !hasSoul(held)) {
            releaseFailure(player, "soulcrystal.restore_failed", "held crystal has no valid entity NBT");
            return true;
        }
        int x = pos.x() + side.offsetX();
        int y = pos.y() + side.offsetY();
        int z = pos.z() + side.offsetZ();
        if (!canReleaseAt(world, player, x, y, z)) return true;
        Rituals.beginRelease(player, held, x, y, z);
        return true;
    }

    static boolean canReleaseAt(World world, Player player, int x, int y, int z) {
        if (y < 0 || y >= world.getHeightBlocks() || !world.isChunkLoaded(x >> 4, z >> 4)) {
            return releaseFailure(player, "soulcrystal.no_space", "target outside loaded world: " + x + "," + y + "," + z);
        }
        if (!world.canMineBlock(player, x, y, z)) {
            return releaseFailure(player, "soulcrystal.protected", "target protected: " + x + "," + y + "," + z);
        }
        return true;
    }

    private static boolean releaseFailure(Player player, String message, String reason) {
        SoulCrystal.LOG.warning("Soul release refused: " + reason);
        player.sendStatusMessageTranslated(message);
        return false;
    }

    static boolean releaseNow(ItemStack stack, World world, Player player, int x, int y, int z) {
        if (!isCrystal(stack) || !hasSoul(stack) || stack.stackSize != 1) {
            return releaseFailure(player, "soulcrystal.restore_failed", "missing entity NBT at completion");
        }
        if (!canReleaseAt(world, player, x, y, z)) return false;
        Mob mob;
        try {
            Entity entity = EntityDispatcher.getInstance().createEntityFromNBT(stack.getData().getCompound(SOUL), world);
            if (!(entity instanceof Mob restored) || restored instanceof Player || !restored.isAlive()) {
                return releaseFailure(player, "soulcrystal.restore_failed", "entity dispatcher could not restore " + storedType(stack));
            }
            mob = restored;
            mob.absMoveTo(x + 0.5, y, z + 0.5, player.yRot, 0);
            mob.setPos(mob.x, mob.y + y - mob.bb.minY, mob.z);
            mob.xd = mob.yd = mob.zd = 0;
            mob.fallDistance = 0;
            if (mob.bb.minY < 0 || mob.bb.maxY > world.getHeightBlocks()
                    || !world.getCubes(mob, mob.bb).isEmpty()
                    || !world.getEntitiesWithinAABBExcludingEntity(mob, mob.bb).isEmpty()) {
                return releaseFailure(player, "soulcrystal.no_space", "spawn bounding box obstructed for " + storedType(stack));
            }
            // BTA returns the authoritative success flag. A spatial query immediately
            // after spawning is not a reliable registration/ownership check.
            if (!world.entityJoinedWorld(mob)) {
                return releaseFailure(player, "soulcrystal.restore_failed", "entityJoinedWorld returned false for " + storedType(stack));
            }
        } catch (RuntimeException e) {
            SoulCrystal.LOG.warning("Soul release failed: " + e);
            player.sendStatusMessageTranslated("soulcrystal.restore_failed");
            return false;
        }
        stack.getData().put(SOUL, new CompoundTag());
        stack.getData().putString(TYPE, "");
        stack.getData().putString(LABEL, "");
        stack.setMetadata(0);
        player.inventory.setChanged();
        player.sendStatusMessageTranslated("soulcrystal.released");
        return true;
    }
}
