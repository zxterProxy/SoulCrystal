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

    private static boolean hasSoul(ItemStack stack) {
        return stack.getData().containsKey(SOUL) && stack.getData().getCompound(SOUL).containsKey("id");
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
        if (stack.stackSize != 1 || !hasSoul(stack)) return true;
        int x = pos.x() + side.offsetX();
        int y = pos.y() + side.offsetY();
        int z = pos.z() + side.offsetZ();
        if (y < 0 || y >= world.getHeightBlocks() || !world.canMineBlock(player, x, y, z)
                || !world.isChunkLoaded(x >> 4, z >> 4)) {
            player.sendStatusMessageTranslated("soulcrystal.no_space");
            return true;
        }
        Rituals.beginRelease(player, stack, x, y, z);
        return true;
    }

    static boolean releaseNow(ItemStack stack, World world, Player player, int x, int y, int z) {
        if (!hasSoul(stack) || stack.stackSize != 1 || y < 0 || y >= world.getHeightBlocks()
                || !world.canMineBlock(player, x, y, z) || !world.isChunkLoaded(x >> 4, z >> 4)) {
            player.sendStatusMessageTranslated("soulcrystal.no_space");
            return false;
        }
        Mob mob;
        try {
            Entity entity = EntityDispatcher.getInstance().createEntityFromNBT(stack.getData().getCompound(SOUL), world);
            if (!(entity instanceof Mob restored) || restored instanceof Player || !restored.isAlive()) {
                player.sendStatusMessageTranslated("soulcrystal.restore_failed");
                return false;
            }
            mob = restored;
            mob.absMoveTo(x + 0.5, y, z + 0.5, player.yRot, 0);
            mob.setPos(mob.x, mob.y + y - mob.bb.minY, mob.z);
            mob.xd = mob.yd = mob.zd = 0;
            mob.fallDistance = 0;
            if (mob.bb.minY < 0 || mob.bb.maxY > world.getHeightBlocks()
                    || !world.getCubes(mob, mob.bb).isEmpty()
                    || !world.getEntitiesWithinAABBExcludingEntity(mob, mob.bb).isEmpty()) {
                player.sendStatusMessageTranslated("soulcrystal.no_space");
                return false;
            }
            world.entityJoinedWorld(mob);
            // Do not empty the crystal unless the entity actually entered the world.
            if (!world.getEntitiesWithinAABB(Mob.class, mob.bb).contains(mob)) {
                mob.remove();
                player.sendStatusMessageTranslated("soulcrystal.restore_failed");
                return false;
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
