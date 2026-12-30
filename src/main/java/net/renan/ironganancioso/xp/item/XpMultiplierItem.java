package net.renan.ironganancioso.xp.item;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.xp.XpBoost;
import net.renan.ironganancioso.xp.client.render.XpMultiplierItemRenderer;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class XpMultiplierItem extends Item {
    public static final int DEFAULT_SECONDS = 10 * 60;
    private static final String TAG_MULTIPLIER = "Multiplier";
    private static final String TAG_DURATION = "Duration";

    public XpMultiplierItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(int percent, int seconds) {
        ItemStack stack = new ItemStack(ModItems.XP_MULTIPLIER.get());
        configure(stack, percent, seconds);
        return stack;
    }

    public static void configure(ItemStack stack, int percent, int seconds) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putDouble(TAG_MULTIPLIER, percent / 100.0);
        tag.putInt(TAG_DURATION, seconds);
    }

    public static String describe(ItemStack stack) {
        return XpBoost.label(percent(stack)) + " por " + TimeFormatUtil.format(seconds(stack));
    }

    private static int percent(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_MULTIPLIER)
                ? XpBoost.clamp((int) Math.round(tag.getDouble(TAG_MULTIPLIER) * 100))
                : XpBoost.DEFAULT_PERCENT;
    }

    private static int seconds(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        int seconds = tag == null ? 0 : tag.getInt(TAG_DURATION);
        return seconds > 0 ? seconds : DEFAULT_SECONDS;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide)
            return;
        CompoundTag tag = stack.getTag();
        if (tag == null || (!tag.contains(TAG_MULTIPLIER) && !tag.contains(TAG_DURATION)))
            XpBoost.applyItemDefaults(level.getServer(), stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().append(" (" + XpBoost.label(percent(stack)) + ")");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer))
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);

        Optional<String> refusal = XpBoost.redeem(serverPlayer, percent(stack), seconds(stack));
        if (refusal.isPresent()) {
            serverPlayer.displayClientMessage(Component.translatable(refusal.get()), true);
            return InteractionResultHolder.fail(stack);
        }

        level.playSound(null, serverPlayer.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.0F);
        if (!player.getAbilities().instabuild)
            stack.shrink(1);
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.iron_ganancioso.xp_multiplier.tooltip",
                        XpBoost.label(percent(stack)), TimeFormatUtil.format(seconds(stack)))
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return XpMultiplierItemRenderer.getInstance();
            }
        });
    }
}
