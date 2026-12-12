package com.discmod;

import java.util.List;
import java.util.Map;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/** Right-click to see the direction and distance to the nearest undiscovered disc altar in this dimension. */
public class DiscLocatorItem extends Item {
    private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};

    public DiscLocatorItem(Settings settings) { super(settings); }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("Right-click: points to the nearest").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("undiscovered disc altar (Overworld or Nether)").formatted(Formatting.GRAY));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity player) {
            boolean inNether = world.getRegistryKey() == World.NETHER;
            if (!inNether && world.getRegistryKey() != World.OVERWORLD) {
                player.sendMessage(Text.literal("The locator only works in the Overworld and the Nether."), true);
                return TypedActionResult.fail(stack);
            }
            Map<String, String> altars = DiscManager.altarLocations(player.getServer());
            String bestId = null;
            BlockPos bestPos = null;
            double best = Double.MAX_VALUE;
            boolean otherDimension = false;
            for (Map.Entry<String, String> e : altars.entrySet()) {
                String[] a = e.getValue().split(",");
                boolean altarInNether = a.length > 3 && a[3].equals("n");
                if (altarInNether != inNether) { otherDimension = true; continue; }
                BlockPos p = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                double dx = p.getX() + 0.5 - player.getX(), dz = p.getZ() + 0.5 - player.getZ();
                double d = dx * dx + dz * dz;
                if (d < best) { best = d; bestId = e.getKey(); bestPos = p; }
            }
            if (bestPos == null) {
                player.sendMessage(Text.literal(otherDimension
                        ? "No undiscovered disc altars here. The rest are in the "
                                + (inNether ? "Overworld." : "Nether.")
                        : "No undiscovered disc altars left."), true);
            } else {
                double dx = bestPos.getX() + 0.5 - player.getX(), dz = bestPos.getZ() + 0.5 - player.getZ();
                float targetYaw = (float) (Math.atan2(-dx, dz) * 180.0 / Math.PI);
                float rel = MathHelper.wrapDegrees(targetYaw - player.getYaw());
                int idx = Math.floorMod(Math.round(rel / 45f), 8);
                player.sendMessage(Text.literal("Nearest altar (" + bestId + " disc): "
                        + (int) Math.sqrt(best) + " blocks  " + ARROWS[idx]), true);
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.2f);
            }
            player.getItemCooldownManager().set(this, 20);
        }
        return TypedActionResult.success(stack, world.isClient());
    }
}
