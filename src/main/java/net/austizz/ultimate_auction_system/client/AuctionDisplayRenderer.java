package net.austizz.ultimate_auction_system.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.austizz.ultimate_auction_system.display.AuctionDisplayBlockEntity;
import net.austizz.ultimate_auction_system.i18n.UasTranslations;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

public final class AuctionDisplayRenderer implements BlockEntityRenderer<AuctionDisplayBlockEntity> {
    private static final DisplayMeshBatch<ItemKey> ITEMS = new DisplayMeshBatch<>();
    private static final DisplayMeshBatch<Label> LABELS = new DisplayMeshBatch<>();
    private static boolean renderingWorld;
    private final Minecraft minecraft = Minecraft.getInstance();

    private final Map<Label, List<Component>> fallbackLines = new WeakHashMap<>();
    private final Map<AuctionDisplayBlockEntity, Label> labels = new WeakHashMap<>();

    private final Map<BakedModel, Boolean> simpleModels = new IdentityHashMap<>();

    public AuctionDisplayRenderer(BlockEntityRendererProvider.Context context) {
        // Renderer recreation follows font and texture reloads.
        clearBatches();
    }

    static void beginWorldPass() {
        renderingWorld = true;
    }

    static void endWorldPass() {
        renderingWorld = false;
        ITEMS.flush();
        LABELS.flush();
    }

    static void clearBatches() {
        renderingWorld = false;
        ITEMS.clear();
        LABELS.clear();
    }

    @Override
    public AABB getRenderBoundingBox(AuctionDisplayBlockEntity display) {
        // Include the billboard above the volume and transformed models outside its edges.
        return display.bounds().inflate(Math.max(4, 2 + 1.5 * display.modelScale()));
    }

    @Override
    public void render(AuctionDisplayBlockEntity display, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!(minecraft.screen instanceof AuctionDisplayEditorScreen)) renderLabel(display, pose, buffers);
        if (display.displayedItem().isEmpty()) return;
        int largestDimension = Math.max(display.sizeX(), Math.max(display.sizeY(), display.sizeZ()));
        float scale = Math.min(2.8F, 0.55F + largestDimension * 0.28F);
        pose.pushPose();
        // Keep the item centred in the display volume, including non-cubic displays.
        pose.translate(display.sizeX() * 0.5D + display.modelX(), display.sizeY() * 0.5D + display.modelY(), display.sizeZ() * 0.5D + display.modelZ());
        if (display.modelPitch() != 0) pose.mulPose(Axis.XP.rotationDegrees(display.modelPitch()));
        float spinDegrees = display.spinning() && display.getLevel() != null
                ? DisplaySpinMath.degrees(display.getLevel().getGameTime(), partialTick)
                : 0.0F;
        pose.mulPose(Axis.YP.rotationDegrees(display.modelYaw() + spinDegrees));
        if (display.modelRoll() != 0) pose.mulPose(Axis.ZP.rotationDegrees(display.modelRoll()));
        scale *= display.modelScale();
        pose.scale(scale, scale, scale);
        ItemStack stack = display.displayedItem();
        var renderer = minecraft.getItemRenderer();
        if (canBatch(pose.last().pose(), buffers, scale * 2) && canReuseModel(stack)) {
            var key = new ItemKey(stack.getItem(), packedLight, minecraft.getItemColors().getColor(stack, 0));
            ITEMS.submit(key, pose.last(), target -> renderer.renderStatic(stack, ItemDisplayContext.GROUND,
                    packedLight, OverlayTexture.NO_OVERLAY, new PoseStack(), target, display.getLevel(), 0));
        } else {
            renderer.renderStatic(stack, ItemDisplayContext.GROUND, packedLight, OverlayTexture.NO_OVERLAY,
                    pose, buffers, display.getLevel(), 0);
        }
        pose.popPose();
    }

    private record ItemKey(Item item, int light, int tint) {}

    private boolean canReuseModel(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem || stack.hasFoil() || stack.is(Items.TRIDENT) || stack.is(Items.SPYGLASS)
                || !stack.getItemHolder().getKey().location().getNamespace().equals("minecraft")) return false;
        BakedModel model = minecraft.getItemRenderer().getItemModelShaper().getItemModel(stack);
        Boolean eligible = simpleModels.get(model);
        if (eligible == null) {
            eligible = isSingleLayer(model, stack);
            simpleModels.put(model, eligible);
        }
        return eligible;
    }

    // Only cache vanilla-style single-layer generated items. Leave overrides, translucent
    // textures, layered tints and custom renderers to Minecraft's normal sorted pipeline.
    private static boolean isSingleLayer(BakedModel model, ItemStack stack) {
        if (model == null || model.getClass() != SimpleBakedModel.class || model.isGui3d()
                || !model.getOverrides().getOverrides().isEmpty()
                || !model.getRenderTypes(stack, true).equals(List.of(Sheets.translucentCullBlockSheet()))) return false;
        var random = RandomSource.create(42);
        for (var face : Direction.values()) {
            if (!model.getQuads(null, face, random).isEmpty()) return false;
        }
        var sprite = model.getParticleIcon();
        for (var quad : model.getQuads(null, null, random)) {
            if (quad.getSprite() != sprite || quad.getTintIndex() > 0) return false;
        }
        var pixels = sprite.contents().getOriginalImage();
        if (pixels.format() != NativeImage.Format.RGBA) return false;
        if (pixels.getWidth() > 256 || pixels.getHeight() > 256) return false;
        for (int y = 0; y < pixels.getHeight(); y++) {
            for (int x = 0; x < pixels.getWidth(); x++) {
                int alpha = pixels.getPixelRGBA(x, y) >>> 24;
                if (alpha != 0 && alpha != 255) return false;
            }
        }
        return true;
    }

    // Fog uses positions before the model-view transform. Fall back near its boundary
    // and for special buffer sources such as the block-breaking overlay.
    private boolean canBatch(Matrix4f matrix, MultiBufferSource buffers, float radius) {
        float limit = RenderSystem.getShaderFogStart() - radius;
        return renderingWorld && buffers == minecraft.renderBuffers().bufferSource() && limit > 0
                && Vector3f.lengthSquared(matrix.m30(), matrix.m31(), matrix.m32()) < limit * limit;
    }

    private void renderLabel(AuctionDisplayBlockEntity display, PoseStack pose, MultiBufferSource buffers) {
        long seconds = Math.max(0, display.endEpochSecond() - System.currentTimeMillis() / 1000L);
        Label label = labels.get(display);
        if (label == null || !label.matches(display, seconds)) {
            label = new Label(display, seconds);
            labels.put(display, label);
        }
        pose.pushPose();
        pose.translate(display.sizeX() * 0.5, display.sizeY() + 0.65, display.sizeZ() * 0.5);
        pose.mulPose(minecraft.getEntityRenderDispatcher().cameraOrientation());
        Matrix4f matrix = pose.last().pose();
        if (canBatch(matrix, buffers, 8)) {
            LABELS.submit(label, pose.last(), label::bake);
        } else {
            List<Component> lines = fallbackLines.computeIfAbsent(label, Label::lines);
            label.draw(matrix, buffers, lines);
        }
        pose.popPose();
    }

    private record Label(String name, String price, String formattedPrice, String bidder, long seconds, boolean empty) {
        void bake(MultiBufferSource buffers) {
            draw(new Matrix4f(), buffers, lines());
        }

        void draw(Matrix4f matrix, MultiBufferSource buffers, List<Component> lines) {
            Font font = Minecraft.getInstance().font;
            matrix.scale(0.018F, -0.018F, 0.018F);
            int y = empty ? -11 : -35;
            int width = 0;
            for (Component line : lines) width = Math.max(width, font.width(line));
            // An empty run gives us the font's own 2 x 10 background quad. Bake it
            // first so the panel shares the glyph batch and never darkens the text.
            float half = width * 0.5F + 6;
            panel(font, matrix, buffers, half, y - 4, lines.size() * 12 + 5, 0xD51E1E1E);
            panel(font, matrix, buffers, half, y - 5, 1, 0xFFFFAA00);
            for (Component line : lines) {
                font.drawInBatch(line, -font.width(line) * 0.5F, y, 0xFFFFFFFF, true,
                        matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                y += 12;
            }
        }

        private static void panel(Font font, Matrix4f matrix, MultiBufferSource buffers,
                                  float half, int top, int height, int color) {
            Matrix4f background = new Matrix4f(matrix).translate(0, top, -0.5F).scale(half, height / 10F, 1);
            font.drawInBatch("", 0, 1, 0xFFFFFFFF, false, background, buffers, Font.DisplayMode.NORMAL,
                    color, LightTexture.FULL_BRIGHT);
        }

        Label(AuctionDisplayBlockEntity display, long seconds) {
            this(display.displayedName(), display.displayedPrice(), display.formattedDisplayedPrice(), display.displayedBidder(), seconds,
                    display.selectedAuction() == null);
        }

        boolean matches(AuctionDisplayBlockEntity display, long remaining) {
            return remaining == seconds && name.equals(display.displayedName()) && price.equals(display.displayedPrice())
                    && bidder.equals(display.displayedBidder()) && empty == (display.selectedAuction() == null);
        }

        private List<Component> lines() {
            if (empty) {
                return List.of(UasTranslations.tr("No Auction currently Displayed.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
            Font font = Minecraft.getInstance().font;
            String title = font.width(name) <= 165 ? name : font.plainSubstrByWidth(name, 155) + "...";
            Component bidderName = Component.literal(bidder);
            String time = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
            Component bid = bidder.isBlank() ? UasTranslations.tr("Starting Bid").append("  " + formattedPrice)
                    : UasTranslations.tr("Highest bid: {0}: {1}", bidderName, formattedPrice);
            return List.of(Component.literal(title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    bid.copy().withStyle(ChatFormatting.GREEN),
                    UasTranslations.tr("Ends in: {0}", time).withStyle(seconds <= 300 ? ChatFormatting.RED : ChatFormatting.WHITE));
        }
    }
}
