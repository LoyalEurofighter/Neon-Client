package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.World;

import java.util.Locale;

/** Feature #21: Prints formatted death coordinates and dimension to local chat upon player death. */
public class DeathCoordsChatModule extends Module {
    public final BooleanSetting includeDimension = addSetting(
            new BooleanSetting("IncludeDimension", "Include dimension name (Overworld / Nether / End)", true)
    );
    public final BooleanSetting includeNetherConversion = addSetting(
            new BooleanSetting("NetherConversion", "Also show converted Overworld/Nether coordinates", true)
    );

    private boolean wasDead = false;

    public DeathCoordsChatModule() {
        super("DeathCoordsChat", "Prints formatted death coordinates and dimension to local chat on death", Category.MISC);
    }

    @Override
    protected void onDisable() {
        wasDead = false;
    }

    @Override
    protected void onDisconnect() {
        wasDead = false;
    }

    public static String formatDeathMessage(
            int x, int y, int z, String dimensionName, boolean includeDim, boolean includeConverted
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "Died at X: %d, Y: %d, Z: %d", x, y, z));
        if (includeDim && dimensionName != null && !dimensionName.isBlank()) {
            sb.append(" [").append(dimensionName).append("]");
        }
        if (includeConverted && dimensionName != null) {
            if ("Overworld".equalsIgnoreCase(dimensionName)) {
                sb.append(String.format(Locale.ROOT, " (Nether: %d, %d)", Math.floorDiv(x, 8), Math.floorDiv(z, 8)));
            } else if ("Nether".equalsIgnoreCase(dimensionName)) {
                sb.append(String.format(Locale.ROOT, " (Overworld: %d, %d)", x * 8, z * 8));
            }
        }
        return sb.toString();
    }

    @EventHandler
    private void onTick(InGameTickEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.world == null) {
            wasDead = false;
            return;
        }
        boolean deadNow = mc.player.isDead() || mc.player.getHealth() <= 0.0f;
        if (deadNow && !wasDead) {
            wasDead = true;
            int x = (int) Math.floor(mc.player.getX());
            int y = (int) Math.floor(mc.player.getY());
            int z = (int) Math.floor(mc.player.getZ());
            String dim = "Other";
            if (mc.world.getRegistryKey() == World.OVERWORLD) {
                dim = "Overworld";
            } else if (mc.world.getRegistryKey() == World.NETHER) {
                dim = "Nether";
            } else if (mc.world.getRegistryKey() == World.END) {
                dim = "The End";
            }
            ChatUtils.info(formatDeathMessage(x, y, z, dim, includeDimension.get(), includeNetherConversion.get()));
        } else if (!deadNow) {
            wasDead = false;
        }
    }
}
