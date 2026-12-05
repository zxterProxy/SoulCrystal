package dev.zxter.soulcrystal;

import com.mojang.nbt.tags.CompoundTag;
import net.minecraft.core.entity.Mob;
import net.minecraft.core.entity.player.Player;
import net.minecraft.core.item.ItemStack;
import net.minecraft.core.sound.SoundCategory;
import net.minecraft.core.world.World;
import java.util.ArrayList;
import java.util.List;

/** Transient server-side actions, owned by a world; never serialized. */
public final class Rituals {
    private static final int DURATION = 30;
    private static final double MAX_RANGE_SQ = 36.0;
    private static final int MAX_ACTIVE = 16;
    private static final int BLUE = 0x86A8F0, RED = 0xF18B80;
    private Rituals() {}

    public interface Host { List<Action> soulcrystal$actions(); }

    public static void beginCapture(Player player, ItemStack crystal, Mob mob) {
        var actions = ((Host) player.world).soulcrystal$actions();
        if (actions.size() >= MAX_ACTIVE || actions.stream().anyMatch(a -> a.player == player || a.target == mob)) return;
        if (!ItemSoulCrystal.canCapture(player, mob)) return;
        Action a = new Action(player, crystal, mob, 0, 0, 0);
        if (!a.valid(player.world)) return;
        actions.add(a);
        player.sendStatusMessageTranslated("soulcrystal.capturing");
        a.drawSafely(player.world, 0);
    }

    public static void beginRelease(Player player, ItemStack crystal, int x, int y, int z) {
        var actions = ((Host) player.world).soulcrystal$actions();
        if (actions.size() >= MAX_ACTIVE || actions.stream().anyMatch(a -> a.player == player)) return;
        Action a = new Action(player, crystal, null, x, y, z);
        if (!a.valid(player.world)) {
            SoulCrystal.LOG.warning("Soul release refused before ritual: " + a.invalidReason(player.world));
            player.sendStatusMessageTranslated("soulcrystal.interrupted");
            return;
        }
        actions.add(a);
        player.sendStatusMessageTranslated("soulcrystal.releasing");
        a.drawSafely(player.world, 0);
    }

    public static void tick(World world, List<Action> actions) {
        if (world.isClientSide || actions.isEmpty()) return;
        var it = actions.iterator();
        while (it.hasNext()) {
            Action a = it.next();
            boolean removed = false;
            try {
                String reason = a.invalidReason(world);
                if (reason != null) {
                    if (a.target == null) SoulCrystal.LOG.warning("Soul release interrupted: " + reason);
                    it.remove();
                    removed = true;
                    if (!a.player.removed && a.player.world == world && a.player.isAlive())
                        a.player.sendStatusMessageTranslated("soulcrystal.interrupted");
                    continue;
                }
                a.age++;
                if (a.age >= DURATION) {
                    // Remove the pending operation first; commit once, on the world thread.
                    it.remove();
                    removed = true;
                    double x = a.x(), y = a.y(), z = a.z();
                    boolean ok = a.target != null
                            ? ItemSoulCrystal.captureNow(a.crystal, a.player, a.target)
                            : ItemSoulCrystal.releaseNow(a.player.inventory.getCurrentItem(), world, a.player, a.bx, a.by, a.bz);
                    if (ok) {
                        playCompletionSound(world, x, y + 0.4, z);
                        burst(world, x, y + 0.65, z, a.tint());
                    }
                    continue;
                }
                if (a.age % 5 == 0) a.drawSafely(world, a.age);
            } catch (RuntimeException ex) {
                // A failed particle or sound must never cause a second entity transfer.
                if (!removed) it.remove();
                SoulCrystal.LOG.warning("Soul ritual interrupted: " + ex);
            }
        }
    }

    public static final class Action {
        final Player player;
        final ItemStack crystal;
        final Mob target;
        final int bx, by, bz;
        final int slot;
        final CompoundTag soul;
        int age;
        Action(Player player, ItemStack crystal, Mob target, int bx, int by, int bz) {
            this.player = player; this.crystal = crystal; this.target = target;
            this.bx = bx; this.by = by; this.bz = bz;
            this.slot = player.inventory.getCurrentSlot();
            this.soul = target == null ? ItemSoulCrystal.storedSoul(crystal) : null;
        }
        double x() { return target != null ? target.x : bx + 0.5; }
        double y() { return target != null ? target.bb.minY : by; }
        double z() { return target != null ? target.z : bz + 0.5; }
        int tint() { return target != null ? BLUE : RED; }
        boolean valid(World world) { return invalidReason(world) == null; }
        String invalidReason(World world) {
            if (player.world != world || player.removed || !player.isAlive()) return "player unavailable";
            if (!world.getEntitiesWithinAABB(Player.class, player.bb).contains(player)) return "player not in world";
            ItemStack held = player.inventory.getCurrentItem();
            if (player.inventory.getCurrentSlot() != slot || !ItemSoulCrystal.isCrystal(held)
                    || held.stackSize != 1 || ItemSoulCrystal.filled(held) != (target == null)) return "held item/slot changed";
            if (target != null) {
                if (held != crystal) return "capture crystal replaced";
            } else {
                // The server can replace the stack with an equivalent copy after a block-use packet.
                if (!ItemSoulCrystal.hasSoul(held) || !soul.equals(ItemSoulCrystal.storedSoul(held))) return "stored entity NBT changed or missing";
            }
            double dx = player.x - x(), dy = player.y - y(), dz = player.z - z();
            if (dx * dx + dy * dy + dz * dz > MAX_RANGE_SQ) return "out of ritual range";
            if (!world.isChunkLoaded(((int)Math.floor(x())) >> 4, ((int)Math.floor(z())) >> 4)) return "chunk unloaded";
            if (target != null) {
                if (!ItemSoulCrystal.canCapture(player, target)
                        || !world.getEntitiesWithinAABB(Mob.class, target.bb).contains(target)) return "target unavailable";
            } else if (!world.canMineBlock(player, bx, by, bz)) return "target protected";
            return null;
        }
        void drawSafely(World world, int age) {
            try { draw(world, age); }
            catch (RuntimeException ex) { SoulCrystal.LOG.warning("Ritual particles unavailable: " + ex); }
        }
        void draw(World world, int age) {
            double t = age / (double) DURATION;
            double size = target == null ? 1.0 : Math.max(0.9, Math.min(2.2,
                    Math.max(target.bb.maxX - target.bb.minX, target.bb.maxZ - target.bb.minZ) * 0.65 + 0.5));
            double radius = size * (0.62 + 0.38 * Math.min(1.0, t * 3));
            double angle = t * Math.PI * 0.75;
            double cx = x(), cy = y() + 0.07, cz = z();
            // Fixed outer ring, rotating inscribed square, 4 bright corner markers.
            for (int i = 0; i < 32; i++) {
                double phi = 2 * Math.PI * i / 32;
                dot(world, cx + Math.cos(phi)*radius, cy, cz + Math.sin(phi)*radius, tint());
            }
            for (int edge = 0; edge < 4; edge++) {
                double a = angle + edge * Math.PI/2, b = a + Math.PI/2;
                for (int j = 0; j < 5; j++) {
                    double q = j / 5.0;
                    double px = cx + radius * (Math.cos(a)*(1-q)+Math.cos(b)*q);
                    double pz = cz + radius * (Math.sin(a)*(1-q)+Math.sin(b)*q);
                    dot(world, px, cy, pz, j == 0 ? 0xFFE6D9 : tint());
                }
            }
        }
    }
    private static void playCompletionSound(World world, double x, double y, double z) {
        try {
            world.playSoundEffect(null, SoundCategory.WORLD_SOUNDS, x, y, z,
                    "soulcrystal:ritual.complete", 0.85f, 1.0f);
        } catch (RuntimeException ex) {
            SoulCrystal.LOG.warning("Ritual sound unavailable: " + ex);
        }
    }
    private static void dot(World world, double x, double y, double z, int rgb) {
        world.spawnParticle("puffrgb", x, y, z, ((rgb >> 16)&255)/255.0,
                ((rgb >> 8)&255)/255.0, (rgb&255)/255.0, -1, 24.0, true);
    }
    private static void burst(World world, double x, double y, double z, int tint) {
        for (int i = 0; i < 28; i++) {
            double a = world.rand.nextDouble() * Math.PI * 2;
            double dy = (world.rand.nextDouble() - 0.5) * 0.6;
            double dx = Math.cos(a)*0.27, dz = Math.sin(a)*0.27;
            world.spawnParticle("explode", x+dx, y+dy, z+dz, dx*2, dy*2, dz*2, 0, 24.0, true);
            if (i % 2 == 0) dot(world, x+dx*2, y+dy*2, z+dz*2, tint);
        }
    }
}
