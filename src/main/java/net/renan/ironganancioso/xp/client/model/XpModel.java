package net.renan.ironganancioso.xp.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.renan.ironganancioso.Ironganancioso;

public final class XpModel {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(Ironganancioso.MODID, "xp_model"), "main");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Ironganancioso.MODID, "textures/item/xp_model.png");
    private static final long LOOP_MILLIS = 12_000L;
    private static final float TILT_X = 0.6155F;
    private static final float TILT_Z = Mth.PI / 4;
    private static final float ARM_ANGLE = 0.862F;

    private final ModelPart frame, core, glow, orbit;

    public XpModel(ModelPart root) {
        frame = root.getChild("frame");
        core = root.getChild("core");
        glow = root.getChild("glow");
        orbit = root.getChild("orbit");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition frame = root.addOrReplaceChild("frame", CubeListBuilder.create(), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            frame.addOrReplaceChild("bar" + side, cube(16, 0, -0.5F, -3, -0.5F, 1, 6, 1, 0.1F),
                    PartPose.offset(side * 5.5F, 0, 0));
            frame.addOrReplaceChild("stud" + side, cube(24, 0, -1, -1, -1, 2, 2, 2, -0.1F),
                    PartPose.offsetAndRotation(side * 6, 0, 0, 0, 0, TILT_Z));
            for (int end : new int[]{-1, 1})
                frame.addOrReplaceChild("arm" + side + end, cube(20, 0, -0.5F, end < 0 ? -5 : 0, -0.5F, 1, 5, 1, 0.05F),
                        PartPose.offsetAndRotation(side * 5.5F, end * 3, 0, 0, 0, side * end * ARM_ANGLE));
        }
        for (int end : new int[]{-1, 1}) {
            frame.addOrReplaceChild("cap" + end, cube(0, 18, -2.5F, -0.5F, -1, 5, 1, 2, 0.1F),
                    PartPose.offset(0, end * 6, 0));
            frame.addOrReplaceChild("finial" + end, cube(24, 4, -1, -0.5F, -1, 2, 1, 2, -0.05F),
                    PartPose.offset(0, end * 7, 0));
        }

        root.addOrReplaceChild("core", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("gem", cube(0, 0, -2, -2, -2, 4, 4, 4, 0),
                        PartPose.rotation(TILT_X, 0, TILT_Z));
        root.addOrReplaceChild("glow", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("shell", cube(0, 8, -2.5F, -2.5F, -2.5F, 5, 5, 5, 0),
                        PartPose.rotation(TILT_X, 0, TILT_Z));

        PartDefinition spin = root.addOrReplaceChild("orbit", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("spin", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 3; i++) {
            float angle = i * Mth.TWO_PI / 3;
            spin.addOrReplaceChild("shard" + i, cube(20, 18, -0.5F, -0.5F, -0.5F, 1, 1, 1, 0.15F),
                    PartPose.offsetAndRotation(Mth.cos(angle) * 7, 0, Mth.sin(angle) * 7, TILT_X, 0, TILT_Z));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    private static CubeListBuilder cube(int u, int v, float x, float y, float z, int w, int h, int d, float grow) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(grow));
    }

    public void animate(long millis) {
        float turn = (millis % LOOP_MILLIS) * Mth.TWO_PI / LOOP_MILLIS;
        float bob = Mth.sin(turn * 6) * 0.35F;
        float pulse = 1.08F + Mth.sin(turn * 8) * 0.08F;

        frame.yRot = Mth.sin(turn * 2) * 0.45F;
        core.y = glow.y = bob;
        core.yRot = turn * 3;
        glow.yRot = -turn * 2;
        glow.xScale = glow.yScale = glow.zScale = pulse;
        orbit.zRot = 0.35F;
        orbit.xRot = 0.25F;
        orbit.getChild("spin").yRot = turn * 4;
    }

    public void render(PoseStack pose, MultiBufferSource buffer, int light, int overlay, boolean foil) {
        RenderType solid = RenderType.entityCutoutNoCull(TEXTURE);
        frame.render(pose, ItemRenderer.getFoilBufferDirect(buffer, solid, false, foil), light, overlay);

        VertexConsumer bright = buffer.getBuffer(solid);
        core.render(pose, bright, LightTexture.FULL_BRIGHT, overlay);
        orbit.render(pose, bright, LightTexture.FULL_BRIGHT, overlay);

        glow.render(pose, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT, overlay);
    }
}
