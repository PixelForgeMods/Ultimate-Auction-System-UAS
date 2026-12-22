package net.austizz.ultimate_auction_system.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;

public class AuctionButton extends AbstractButton {
    public enum Style {
        GRAY,
        GREEN,
        RED,
        DARK,
        TAB_ACTIVE,
        CLAIMED
    }

    private final Consumer<AuctionButton> onPress;
    private Style style;
    private Icon icon;
    private Component label;

    AuctionButton icon(Icon value, boolean only) {
        if (only) {
            icon = value;
            setTooltip(Tooltip.create(getMessage()));
        }
        return this;
    }

    public AuctionButton(int x, int y, int width, int height, Component message, Style style, Consumer<AuctionButton> onPress) {
        super(x, y, width, height, message);
        this.style = style == null ? Style.GRAY : style;
        this.onPress = onPress;
    }

    public AuctionButton setButtonStyle(Style style) {
        this.style = style == null ? Style.GRAY : style;
        label = null;
        return this;
    }

    @Override
    public void onPress() {
        if (onPress != null) {
            onPress.accept(this);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x1 = getX();
        int y1 = getY();
        int x2 = x1 + width;
        int y2 = y1 + height;
        boolean hovered = isHoveredOrFocused();

        boolean selected = style == Style.TAB_ACTIVE;
        int border = active && hovered ? TEXT : INK;
        int highlight = selected ? HEADING : active ? 0xFFE6E6E6 : 0xFF777777;
        int shadow = 0xFF202020;
        int fill = fillColor(hovered);

        graphics.fill(x1, y1, x2, y2, border);
        graphics.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, fill);
        graphics.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, highlight);
        graphics.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, shadow);

        Font font = Minecraft.getInstance().font;
        int color = selected ? GOLD : active ? textColor() : disabledTextColor();
        if (icon != null) {
            icon.draw(graphics, x1 + width / 2, y1 + height / 2, icon == Icon.SAVED ? GOLD : color);
            return;
        }
        if (label == null) label = fitLabel(font);
        if (active && style == Style.GREEN) {
            graphics.drawString(font, label, x1 + (width - font.width(label)) / 2, y1 + (height - 8) / 2, 0xFF102810, false);
        } else {
            graphics.drawCenteredString(font, label, x1 + width / 2, y1 + (height - 8) / 2, color);
        }
    }

    @Override
    public void setMessage(Component message) {
        super.setMessage(message);
        label = null;
    }

    private Component fitLabel(Font font) {
        boolean bold = style == Style.GREEN || style == Style.CLAIMED;
        Component full = bold ? getMessage().copy().withStyle(ChatFormatting.BOLD) : getMessage();
        int max = width - (width < 21 ? 3 : 6);
        if (font.width(full) <= max) return full;
        Component suffix = Component.literal("...").withStyle(full.getStyle());
        String prefix = font.substrByWidth(full, Math.max(0, max - font.width(suffix))).getString();
        if (getTooltip() == null) setTooltip(Tooltip.create(getMessage()));
        return Component.literal(prefix).withStyle(full.getStyle()).append(suffix);
    }

    private int fillColor(boolean hovered) {
        if (!active && style != Style.TAB_ACTIVE) {
            if (style == Style.CLAIMED) {
                return 0xFF314135;
            }
            return 0xFF2F2F2F;
        }
        return switch (style) {
            case GREEN -> hovered ? 0xFF85FF85 : 0xFF3EFF47;
            case RED -> hovered ? 0xFFFF6666 : 0xFFFF4545;
            case DARK -> hovered ? 0xFF4B4B4B : 0xFF2A2A2A;
            case TAB_ACTIVE -> active && hovered ? HEADER : 0xFF383838;
            case CLAIMED -> hovered ? 0xFF516755 : 0xFF455A49;
            case GRAY -> hovered ? 0xFF747474 : 0xFF5B5B5B;
        };
    }

    private int textColor() {
        return switch (style) {
            case GREEN -> 0xFFFFFFFF;
            case RED -> 0xFFFFFFFF;
            case CLAIMED -> 0xFFE8FFE8;
            default -> 0xFFFFFFFF;
        };
    }

    private int disabledTextColor() {
        return style == Style.CLAIMED ? 0xFF9DDBA2 : 0xFF8E8E8E;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
        defaultButtonNarrationText(narrationElementOutput);
    }
}
