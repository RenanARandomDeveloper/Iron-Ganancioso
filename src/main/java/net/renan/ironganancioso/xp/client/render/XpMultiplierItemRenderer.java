package net.renan.ironganancioso.xp.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.xp.client.model.XpModel;

public class XpMultiplierItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static XpMultiplierItemRenderer instance;

    private XpModel model;

    private XpMultiplierItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static XpMultiplierItemRenderer getInstance() {
        if (instance == null) {
            instance = new XpMultiplierItemRenderer();
        }
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (model == null)
            model = new XpModel(Minecraft.getInstance().getEntityModels().bakeLayer(XpModel.LAYER_LOCATION));

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.scale(1.0F, -1.0F, -1.0F);
        model.animate(Util.getMillis());
        model.render(poseStack, buffer, packedLight, packedOverlay, stack.hasFoil());
        poseStack.popPose();
    }
}
