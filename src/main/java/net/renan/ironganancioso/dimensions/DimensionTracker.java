package net.renan.ironganancioso.dimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber
public final class DimensionTracker {
    private static boolean suppressed;

    private DimensionTracker() {
    }

    static void setSuppressed(boolean value) {
        suppressed = value;
    }

    static boolean isDrop(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb;
    }

    public static void onBlockChange(LevelChunk chunk, BlockPos pos, BlockState newState) {
        if (!(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return;
        DimensionBaselineData data = trackingData(level);
        if (data == null)
            return;
        BlockState oldState = chunk.getBlockState(pos);
        if (oldState == newState || !data.recordBlock(pos.asLong(), oldState, newState))
            return;
        BlockEntity blockEntity = oldState.hasBlockEntity() ? chunk.getBlockEntity(pos) : null;
        if (blockEntity != null)
            data.recordBlockEntity(pos.asLong(), blockEntity.saveWithFullMetadata());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (event.getLevel().isClientSide() || entity instanceof Player || event.loadedFromDisk())
            return;
        if (suppressed) {
            if (isDrop(entity))
                event.setCanceled(true);
            return;
        }
        DimensionBaselineData data = trackingData(event.getLevel());
        if (data == null)
            return;
        long chunk = entity.chunkPosition().toLong();
        if (isDrop(entity))
            data.flagDrops(chunk);
        else if (entity.getType().canSerialize())
            data.trackSpawn(chunk, entity.getUUID());
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        DimensionBaselineData data = entity instanceof Player ? null : trackingData(event.getLevel());
        if (data == null)
            return;
        UUID id = entity.getUUID();
        Entity.RemovalReason reason = entity.getRemovalReason();
        boolean unloaded = reason == null || reason == Entity.RemovalReason.UNLOADED_TO_CHUNK;
        if (data.isSpawn(id)) {
            if (unloaded || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER)
                data.moveSpawn(id, entity.chunkPosition().toLong());
            else
                data.forgetSpawn(id);
        } else if (!unloaded) {
            recordRemoval(data, entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        DimensionBaselineData data = entity instanceof Player ? null : trackingData(entity.level());
        if (data != null && !data.isSpawn(entity.getUUID()))
            recordRemoval(data, entity);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        DimensionBaselineData data = trackingData(level);
        if (data == null)
            return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        protectContents(level, data, pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
            protectContents(level, data, pos.relative(ChestBlock.getConnectedDirection(state)));
    }

    private static void protectContents(Level level, DimensionBaselineData data, BlockPos pos) {
        BlockEntity blockEntity = data.hasBlock(pos.asLong()) ? null : level.getBlockEntity(pos);
        if (blockEntity == null)
            return;
        data.recordBlock(pos.asLong(), level.getBlockState(pos), null);
        data.recordBlockEntity(pos.asLong(), blockEntity.saveWithFullMetadata());
    }

    private static void recordRemoval(DimensionBaselineData data, Entity entity) {
        if (!isDrop(entity) && entity.getType().canSerialize())
            data.recordRemoved(entity.chunkPosition().toLong(), entity.getUUID(), () -> snapshot(entity));
    }

    private static CompoundTag snapshot(Entity entity) {
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        tag.putString("id", EntityType.getKey(entity.getType()).toString());
        if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
            tag.putFloat("Health", living.getMaxHealth());
            tag.putShort("DeathTime", (short) 0);
            tag.putShort("HurtTime", (short) 0);
            tag.putShort("Fire", (short) 0);
            tag.remove("ActiveEffects");
        }
        return tag;
    }

    private static DimensionBaselineData trackingData(Level level) {
        if (suppressed || !(level instanceof ServerLevel serverLevel) || !DimensionResetManager.isTracking(serverLevel))
            return null;
        DimensionBaselineData data = DimensionBaselineData.get(serverLevel);
        return serverLevel.players().isEmpty() && !data.hasPendingWork() ? null : data;
    }
}
