package net.renan.ironganancioso.containers;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.core.RuleData;

import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

@Mod.EventBusSubscriber
public final class BlockEntityOpeningBlocker {
    private static final String MODULE = "blocos";
    private static final String DATA_NAME = "ironganancioso_noopenblock";
    private static final String PROTECTION_NAME = "ironganancioso_protectblock";
    private static final List<String> STORAGE_ENTITIES =
            List.of("chest_minecart", "hopper_minecart", "chest_boat", "donkey", "mule", "llama", "trader_llama");
    private static List<String> blockableCache;

    private BlockEntityOpeningBlocker() {
    }

    static RuleData rules(MinecraftServer server) {
        return RuleData.get(server, DATA_NAME);
    }

    static RuleData protection(MinecraftServer server) {
        return RuleData.get(server, PROTECTION_NAME);
    }

    static List<String> blockableIds(MinecraftServer server) {
        if (blockableCache == null) {
            Level level = server.overworld();
            blockableCache = Stream.concat(
                    StreamSupport.stream(ForgeRegistries.BLOCKS.spliterator(), false)
                            .filter(block -> isBlockableType(level, block))
                            .map(block -> String.valueOf(ForgeRegistries.BLOCKS.getKey(block))),
                    STORAGE_ENTITIES.stream().map(path -> "minecraft:" + path)).sorted().toList();
        }
        return blockableCache;
    }

    private static boolean isBlockableType(Level level, Block block) {
        if (block instanceof EnderChestBlock)
            return true;
        BlockState defaultState = block.defaultBlockState();
        try {
            if (block instanceof EntityBlock entityBlock) {
                BlockEntity blockEntity = entityBlock.newBlockEntity(BlockPos.ZERO, defaultState);
                return blockEntity != null && isInventoryBlockEntity(blockEntity);
            }
            return defaultState.getMenuProvider(level, BlockPos.ZERO) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean isInventoryBlockEntity(BlockEntity blockEntity) {
        return blockEntity instanceof Container
                || blockEntity instanceof MenuProvider
                || blockEntity instanceof Clearable
                || blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent();
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        RuleData rules = rules(player.server);
        if (!rules.appliesTo(player, MODULE))
            return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (rules.exceptions().contains(ForgeRegistries.BLOCKS.getKey(state.getBlock()))
                || !hasInventoryOrInterface(level, pos, state))
            return;
        event.setUseBlock(Event.Result.DENY);
        notifyLocked(player, event.getHand());
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        RuleData rules = rules(player.server);
        Entity target = event.getTarget();
        if (!rules.appliesTo(player, MODULE) || !opensStorage(target, player)
                || rules.exceptions().contains(ForgeRegistries.ENTITY_TYPES.getKey(target.getType())))
            return;
        event.setCanceled(true);
        notifyLocked(player, event.getHand());
    }

    @SubscribeEvent
    public static void onVehicleInventory(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        Entity vehicle = player.getVehicle();
        AbstractContainerMenu menu = event.getContainer();
        boolean fromVehicle = vehicle != null && (menu instanceof HorseInventoryMenu
                || menu instanceof ChestMenu chest && chest.getContainer() == vehicle);
        RuleData rules = rules(player.server);
        if (!fromVehicle || !rules.appliesTo(player, MODULE) || !isProtected(rules, vehicle))
            return;
        player.closeContainer();
        notifyLocked(player, InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit
                && event.getProjectile().getOwner() instanceof ServerPlayer player && protectsFrom(player)
                && isProtected(rules(player.server), hit.getEntity()))
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !protectsFrom(player)
                || !isProtected(rules(player.server), player.level(), event.getPos()))
            return;
        event.setCanceled(true);
        notifyLocked(player, InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !protectsFrom(player)
                || !isProtected(rules(player.server), event.getTarget()))
            return;
        event.setCanceled(true);
        notifyLocked(player, InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level))
            return;
        RuleData rules = rules(level.getServer());
        if (!rules.isEnabled() || !protection(level.getServer()).isEnabled() || !rules.scope().covers(level))
            return;
        event.getAffectedBlocks().removeIf(pos -> isProtected(rules, level, pos));
        event.getAffectedEntities().removeIf(entity -> isProtected(rules, entity));
    }

    private static boolean protectsFrom(ServerPlayer player) {
        return protection(player.server).isEnabled() && rules(player.server).appliesTo(player, MODULE);
    }

    private static boolean isProtected(RuleData rules, Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null && isInventoryBlockEntity(blockEntity)
                && !rules.exceptions().contains(ForgeRegistries.BLOCKS.getKey(blockEntity.getBlockState().getBlock()));
    }

    private static boolean isProtected(RuleData rules, Entity entity) {
        boolean storage = entity instanceof ContainerEntity
                || entity instanceof AbstractChestedHorse horse && horse.hasChest();
        return storage && !rules.exceptions().contains(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()));
    }

    private static boolean opensStorage(Entity target, Player player) {
        if (target instanceof AbstractChestedHorse horse)
            return horse.isTamed() && horse.hasChest() && player.isSecondaryUseActive();
        if (target instanceof Boat boat)
            return boat instanceof ContainerEntity && (player.isSecondaryUseActive() || boat.isVehicle());
        return target instanceof ContainerEntity;
    }

    private static void notifyLocked(ServerPlayer player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND)
            player.displayClientMessage(Component.translatable("message.iron_ganancioso.block_locked"), true);
    }

    private static boolean hasInventoryOrInterface(Level level, BlockPos pos, BlockState blockState) {
        if (blockState.getBlock() instanceof EnderChestBlock || blockState.getMenuProvider(level, pos) != null)
            return true;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null && isInventoryBlockEntity(blockEntity);
    }
}
