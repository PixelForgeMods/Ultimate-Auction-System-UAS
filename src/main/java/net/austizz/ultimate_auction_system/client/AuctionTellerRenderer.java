package net.austizz.ultimate_auction_system.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.austizz.ultimate_auction_system.entity.AuctionTellerEntity;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class AuctionTellerRenderer extends HumanoidMobRenderer<AuctionTellerEntity, PlayerModel<AuctionTellerEntity>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(UltimateAuctionSystem.MODID, "textures/entity/auction_teller.png");

    static final ModelResourceLocation GAVEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(UltimateAuctionSystem.MODID, "item/teller_gavel"));

    public AuctionTellerRenderer(EntityRendererProvider.Context context) {
        super(context, new TellerModel(context), 0.5F);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, AuctionTellerEntity teller,
                               float stride, float speed, float partialTick, float age, float yaw, float pitch) {
                if (teller.isInvisible() || !teller.getMainHandItem().isEmpty()) return;
                Minecraft client = Minecraft.getInstance();
                pose.pushPose();
                getParentModel().translateToHand(HumanoidArm.RIGHT, pose);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate(1 / 16F, 0, -0.5F);
                pose.mulPose(Axis.YP.rotationDegrees(60));
                pose.scale(0.67F, 0.67F, 0.67F);
                pose.translate(-0.5F, -0.27F, -0.5F);
                client.getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                        buffers.getBuffer(Sheets.cutoutBlockSheet()), null, client.getModelManager().getModel(GAVEL),
                        1, 1, 1, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(AuctionTellerEntity entity) {
        return TEXTURE;
    }

    private static final class TellerModel extends PlayerModel<AuctionTellerEntity> {
        TellerModel(EntityRendererProvider.Context context) {
            super(context.bakeLayer(ModelLayers.PLAYER), false);
        }

        @Override
        public void setupAnim(AuctionTellerEntity teller, float stride, float speed, float age, float yaw, float pitch) {
            super.setupAnim(teller, stride, speed, age, yaw, pitch);
            if (teller.getMainHandItem().isEmpty()) {
                rightArm.xRot -= 0.88F;
                rightArm.yRot += 0.32F;
                rightSleeve.copyFrom(rightArm);
            }
        }
    }

    @Override
    protected void scale(AuctionTellerEntity entity, PoseStack poseStack, float partialTickTime) {
        super.scale(entity, poseStack, partialTickTime);
        poseStack.scale(0.98F, 0.98F, 0.98F);
    }
}
