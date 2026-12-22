package net.austizz.ultimate_auction_system.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class AuctionEditBox extends EditBox {
    private static final int PADDING = 5;
    private boolean search;
    private boolean invalid;

    void invalid(boolean value) { invalid = value; }

    public AuctionEditBox search() {
        search = true;
        return this;
    }

    private boolean canClear() { return search && !getValue().isEmpty(); }

    private int inset() { return search ? 20 : PADDING; }

    @Override
    public int getInnerWidth() {
        return Math.max(1, width - inset() - PADDING - (canClear() ? 14 : 0));
    }

    @Override
    public void onClick(double x, double y) {
        if (canClear() && x >= getX() + width - 16) {
            setValue("");
            return;
        }
        super.onClick(x - inset(), y);
    }


    public AuctionEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        setBordered(false);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x1 = getX();
        int y1 = getY();
        int x2 = x1 + width;
        int y2 = y1 + height;
        int border = invalid ? AuctionTheme.RED : isFocused() ? AuctionTheme.TEXT : AuctionTheme.MUTED;

        graphics.fill(x1, y1, x2, y2, border);
        graphics.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, AuctionTheme.INK);

        if (search) AuctionTheme.Icon.LENS.draw(graphics, x1 + 10, y1 + height / 2, AuctionTheme.MUTED);
        if (canClear()) {
            boolean over = isMouseOver(mouseX, mouseY) && mouseX >= x2 - 16;
            AuctionTheme.Icon.CLOSE.draw(graphics, x2 - 9, y1 + height / 2, over ? AuctionTheme.GOLD : AuctionTheme.MUTED);
            if (over) net.minecraft.client.Minecraft.getInstance().screen.setTooltipForNextRenderPass(Component.translatable("Clear search"));
        }
        int originalX = getX();
        int originalY = getY();
        graphics.enableScissor(x1 + 1, y1 + 1, x2 - (canClear() ? 16 : 2), y2 - 1);
        try {
            setX(originalX + inset());
            setY(originalY + Math.max(0, (height - 8) / 2));
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
        } finally {
            setX(originalX);
            setY(originalY);
            graphics.disableScissor();
        }
    }
}
