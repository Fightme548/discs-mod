package com.discmod;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Flies, bounces off walls (server-side only, the client just follows the server),
 * then flies back to the thrower like a boomerang.
 */
public class DiscProjectile extends ThrownItemEntity {
    private int bounces = 0;
    private boolean returning = false;
    public int flightTicks = 0; // also used by the renderer for the spin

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
    protected float getGravity() { return 0.015f; } // floats like a frisbee

    private int maxBounces() {
        return getStack().getItem() instanceof DiscItem d ? d.getMaxBounces() : 3;
    }

    @Override
    public void tick() {
        super.tick();
        flightTicks++;
        if (getWorld().isClient || isRemoved()) return;

        if (!returning && flightTicks > 160) startReturn(); // out of time: come back
        if (flightTicks > 600) { dropAndDiscard(); return; } // safety net

        if (returning) {
            if (!(getOwner() instanceof ServerPlayerEntity owner) || owner.isRemoved()
                    || owner.getWorld() != getWorld()) {
                dropAndDiscard(); // thrower is gone: just drop it
                return;
            }
            Vec3d target = owner.getPos().add(0, owner.getHeight() * 0.6, 0);
            Vec3d toOwner = target.subtract(getPos());
            if (toOwner.length() < 1.3) { giveBack(owner); return; }
            setVelocity(toOwner.normalize().multiply(1.3));
            velocityModified = true;
        }
    }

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
            server.getCommandManager().executeWithPrefix(server.getCommandSource(),
                    "ban " + victim.getGameProfile().getName() + " Slain by the God Disc");
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        if (getWorld().isClient || returning) return; // only the server bounces; walls don't stop the return trip
        Vec3d v = getVelocity();
        Vec3d n = Vec3d.of(hit.getSide().getVector());
        Vec3d out = v.subtract(n.multiply(2 * v.dotProduct(n))).multiply(0.9);
        setVelocity(out);
        setPosition(hit.getPos().add(n.multiply(0.2))); // push well clear of the wall so it can't slip inside
        velocityModified = true;
        bounces++;
        getWorld().playSound(null, getX(), getY(), getZ(),
                SoundEvents.ENTITY_ARROW_HIT, SoundCategory.PLAYERS, 0.5f, 1.6f);
        if (bounces >= maxBounces() || out.lengthSquared() < 0.01) startReturn();
    }

    @Override
    protected void onCollision(HitResult result) {
        if (getWorld().isClient || returning) return;
        super.onCollision(result);
        // Hitting an entity also sends the disc back.
        if (result.getType() == HitResult.Type.ENTITY) startReturn();
    }

    private void startReturn() {
        if (returning) return;
        returning = true;
        setNoGravity(true);
    }

    private void giveBack(ServerPlayerEntity owner) {
        ItemStack back = getStack().copy();
        back.setCount(1);
        getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4f, 1.4f);
        if (!owner.getInventory().insertStack(back)) {
            getWorld().spawnEntity(new ItemEntity(getWorld(), owner.getX(), owner.getY(), owner.getZ(), back));
        }
        discard();
    }

    private void dropAndDiscard() {
        if (isRemoved()) return;
        ItemStack back = getStack().copy();
        back.setCount(1);
        getWorld().spawnEntity(new ItemEntity(getWorld(), getX(), getY(), getZ(), back));
        discard();
    }
}
