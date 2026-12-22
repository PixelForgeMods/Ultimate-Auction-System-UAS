package net.austizz.ultimate_auction_system.client;

import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.austizz.ultimate_auction_system.display.AuctionDisplayBlockEntity;
import net.austizz.ultimate_auction_system.display.DisplayTargets;
import net.austizz.ultimate_auction_system.i18n.UasTranslations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;
import java.util.List;

@EventBusSubscriber(modid = UltimateAuctionSystem.MODID, value = Dist.CLIENT)
public final class AuctionDisplayClientEvents {
    private static boolean editMode;
    private static boolean shiftDown;
    private static int lastShiftTick = -100;
    private static int clientTick;
    private static HitResult lastHit;
    private static AuctionDisplayBlockEntity lastTarget;
    private AuctionDisplayClientEvents() {
    }

    public static void setEditMode(boolean enabled) { editMode = enabled; }

    @SubscribeEvent
    public static void handleInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || event.getKeyMapping() != minecraft.options.keyUse) return;
        AuctionDisplayBlockEntity display = hoveredDisplay(minecraft);
        if (display != null) {
            if (editMode) {
                PacketDistributor.sendToServer(new net.austizz.ultimate_auction_system.network.DisplayEditSelectPayload(display.getBlockPos()));
            } else {
                PacketDistributor.sendToServer(new net.austizz.ultimate_auction_system.network.DisplayOpenPayload(
                        display.getBlockPos(), minecraft.options.keyShift.isDown()));
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void handleShiftExit(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        clientTick++;
        lastHit = null;
        lastTarget = null;
        boolean down = minecraft.options.keyShift.isDown();
        if (down && !shiftDown && editMode) {
            if (clientTick - lastShiftTick <= 20) {
                editMode = false;
                if (minecraft.player != null) minecraft.player.sendSystemMessage(UasTranslations.tr("Display edit mode disabled.").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            lastShiftTick = clientTick;
        }
        shiftDown = down;
    }

    @SubscribeEvent
    public static void renderHover(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.hitResult == null || minecraft.screen != null || minecraft.options.hideGui) return;
        GuiGraphics g = event.getGuiGraphics();
        Font font = minecraft.font;
        int screenWidth = g.guiWidth();
        if (editMode) {
            int w = Math.min(screenWidth - 12, 330);
            int x = (screenWidth - w) / 2;
            g.fill(x, 6, x + w, 38, INK);
            g.fill(x + 1, 7, x + w - 1, 37, PANEL);
            drawFitted(g, font, UasTranslations.tr("DISPLAY EDIT MODE"), x + 8, 11, w - 16, HEADING);
            drawFitted(g, font, UasTranslations.tr("Right-click a display • Shift twice to exit"), x + 8, 24, w - 16, TEXT);
            return;
        }
        AuctionDisplayBlockEntity display = hoveredDisplay(minecraft);
        if (display == null || display.selectedAuction() == null) return;
        int w = Math.min(196, screenWidth / 2 - 14);
        int x = 6, y = 8, left = x + 10;
        List<Component> details = List.of();
        if (minecraft.options.keyShift.isDown() && !display.displayedItem().isEmpty()) {
            details = display.displayedItem().getTooltipLines(Item.TooltipContext.of(minecraft.level),
                    minecraft.player, TooltipFlag.Default.NORMAL);
        }
        int count = Math.min(Math.max(0, details.size() - 1), Math.max(0, (g.guiHeight() - 160) / 11));
        int h = 108 + count * 11;
        g.fill(x, y, x + w, y + h, 0xF01E1E1E);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
        g.fill(x + 4, y + 4, x + w - 4, y + 21, HEADER);
        drawFitted(g, font, UasTranslations.tr("AUCTION DISPLAY"), left, y + 9, w - 20, HEADING);
        itemSlot(g, left, y + 26, 24, GOLD);
        g.renderItem(display.displayedItem(), left + 4, y + 30);
        String title = display.displayedName();
        int room = w - 50;
        if (font.width(title) > room) title = font.plainSubstrByWidth(title, room - font.width("...")) + "...";
        g.drawString(font, title, left + 30, y + 28, TEXT, false);
        drawFitted(g, font, UasTranslations.tr("Items: {0}", display.displayedCount()), left + 30, y + 40, room, MUTED);
        for (int i = 0; i < count; i++) {
            drawFitted(g, font, details.get(i + 1), left, y + 54 + 11 * i, w - 20, MUTED);
        }
        int row = y + 54 + count * 11;
        g.fill(x + 6, row, x + w - 6, row + 33, CARD);
        String price = display.formattedDisplayedPrice();
        Component bid = UasTranslations.tr(display.displayedBidder().isBlank() ? "Starting Bid" : "Current Bid");
        drawFitted(g, font, bid, left, row + 5, (w - 24) / 2, MUTED);
        int priceW = Math.min(font.width(price), (w - 24) / 2);
        drawFitted(g, font, Component.literal(price), x + w - 10 - priceW, row + 5, priceW, GOLD);
        String end = display.displayedEnd().replace('T', ' ');
        drawFitted(g, font, UasTranslations.tr("Ends: {0}", end.substring(0, Math.min(16, end.length()))),
                left, row + 19, w - 20, TIME);
        drawFitted(g, font, UasTranslations.tr("Right-click to open auction"), left, row + 39, w - 20, GREEN);
    }

    private static void drawFitted(GuiGraphics graphics, Font font, Component text, int x, int y, int width, int color) {
        float scale = Math.min(1, width / (float) Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @SubscribeEvent
    public static void renderDisplays(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) AuctionDisplayRenderer.beginWorldPass();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) AuctionDisplayRenderer.endWorldPass();
    }

    @SubscribeEvent
    public static void clearDisplays(ClientPlayerNetworkEvent.LoggingOut event) {
        AuctionDisplayRenderer.clearBatches();
    }

    @SubscribeEvent
    public static void renderDisplayOutline(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft minecraft = Minecraft.getInstance();
        AuctionDisplayBlockEntity display = hoveredDisplay(minecraft);
        if (display == null || minecraft.options.hideGui) return;
        Vec3 camera = event.getCamera().getPosition();
        AABB box = display.bounds();
        LevelRenderer.renderLineBox(event.getPoseStack(), minecraft.renderBuffers().bufferSource().getBuffer(RenderType.lines()),
                box.minX - camera.x, box.minY - camera.y, box.minZ - camera.z,
                box.maxX - camera.x, box.maxY - camera.y, box.maxZ - camera.z,
                editMode ? 1F : 0F, editMode ? 0.72F : 0F, 0F, editMode ? 1F : 0.32F);
    }

    @SubscribeEvent
    public static void suppressNativeDisplayOutline(RenderHighlightEvent.Block event) {
        if (hoveredDisplay(Minecraft.getInstance()) != null) event.setCanceled(true);
    }

    private static AuctionDisplayBlockEntity hoveredDisplay(Minecraft minecraft) {
        var player = minecraft.player;
        if (minecraft.level == null || minecraft.hitResult == null || minecraft.screen != null
                || player == null || minecraft.getCameraEntity() != player) return null;
        if (lastHit != minecraft.hitResult) {
            lastHit = minecraft.hitResult;
            float partial = minecraft.getTimer().getGameTimeDeltaPartialTick(true);
            lastTarget = DisplayTargets.of(minecraft.level).pick(player.getEyePosition(partial),
                    player.getViewVector(partial), player.blockInteractionRange(), lastHit);
        }
        return lastTarget != null && !lastTarget.isRemoved() && lastTarget.getLevel() == minecraft.level ? lastTarget : null;
    }
}
