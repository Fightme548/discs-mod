package com.discmod;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

public class DiscProjectile extends ThrownItemEntity {
    public DiscProjectile(EntityType<? extends DiscProjectile> type, World world) {
        super(type, world);
    }

    public DiscProjectile(World world, LivingEntity owner, ItemStack stack) {
        super(ModEntities.DISC, owner, world);
        setItem(stack);
    }

    @Override
    protected Item getDefaultItem() { return ModItems.GOD; }

    @Override
    protected void onEntityHit(EntityHitResult result) {
        super.onEntityHit(result);
        if (getWorld().isClient) return;
        if (!(getStack().getItem() instanceof DiscItem disc)) return;
        if (!(result.getEntity() instanceof LivingEntity target)) return;
        if (target == getOwner()) return;

        target.damage(getDamageSources().thrown(this, getOwner()), disc.getDamage());

        if (disc.isGod() && target.isDead()
                && target instanceof ServerPlayerEntity victim
                && getOwner() instanceof ServerPlayerEntity killer
                && Networking.banningEnabled(killer)) {
            MinecraftServer server = killer.getServer();
            // Uses the vanilla /ban command so it goes in the normal ban list and kicks the player.
            server.getCommandManager().executeWithPrefix(server.getCommandSource(),
                    "ban " + victim.getGameProfile().getName() + " Slain by the God Disc");
        }
    }

    @Override
    protected void onCollision(HitResult result) {
        super.onCollision(result);
        if (!getWorld().isClient && !isRemoved()) {
            // Drop the disc back as an item so it is never lost.
            ItemStack back = getStack().copy();
            back.setCount(1);
            getWorld().spawnEntity(new ItemEntity(getWorld(), getX(), getY(), getZ(), back));
            discard();
        }
    }
}
