package net.austizz.ultimate_auction_system.client;

import net.austizz.ultimate_auction_system.i18n.UasTranslations;
import net.austizz.ultimate_auction_system.network.DisplayEditTransformPayload;
import net.austizz.ultimate_auction_system.display.AuctionDisplayBlockEntity;
import net.austizz.ultimate_auction_system.network.DisplayEditorPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

import static net.austizz.ultimate_auction_system.client.AuctionTheme.*;

public final class AuctionDisplayEditorScreen extends Screen {
    private final DisplayEditorPayload initial;
    private int left, right, top, bottom;
    private int handleRadius;
    private AuctionButton spinButton;
    private float x, y, z, pitch, yaw, roll, scale;
    private boolean spinning;
    private AuctionEditBox[] fields;
    private boolean orbiting;
    private boolean gizmoDragging;
    private int gizmoAxis;
    private final EditorAxes axes = new EditorAxes();
    private double distance = 3.8;
    private int sidebar;
    private float orbitYaw = 158.0F;
    private float orbitPitch = 21.0F;
    private Entity previousCameraEntity;
    private Entity editorCameraEntity;
    private boolean editorCameraActive;
    private ToolMode mode = ToolMode.MOVE;
    private Axis axis = Axis.X;
    private boolean syncingFields;
    private boolean transformPending;
    private AuctionButton moveButton;
    private AuctionButton rotateButton;
    private AuctionButton scaleButton;
    private AuctionButton axisXButton;
    private AuctionButton axisYButton;
    private AuctionButton axisZButton;

    public AuctionDisplayEditorScreen(DisplayEditorPayload payload) {
        super(UasTranslations.tr("Display model editor"));
        this.initial = payload;
        x = payload.x(); y = payload.y(); z = payload.z(); pitch = payload.pitch(); yaw = payload.yaw();
        roll = payload.roll(); scale = payload.scale(); spinning = payload.spinning();
    }

    @Override protected void init() {
        clearWidgets();
        left = Math.max(6, (width - 780) / 2);
        right = width - left;
        top = Math.max(6, (height - 430) / 2);
        bottom = height - top;
        int panelWidth = right - left;
        int rowHeight = Math.min(24, (bottom - top - 102) / 7);
        int fieldWidth = Math.min(78, panelWidth / 6);
        sidebar = right - fieldWidth - (width < 400 ? 48 : 68);
        handleRadius = Math.min(82, Math.min((height - 140) / 2, sidebar - width / 2 - 12));
        axes.project(orbitYaw, orbitPitch, handleRadius);
        fields = new AuctionEditBox[7];
        Component[] labels = {Component.literal("X"), Component.literal("Y"), Component.literal("Z"),
                UasTranslations.tr("Pitch"), UasTranslations.tr("Yaw"), UasTranslations.tr("Roll"), UasTranslations.tr("Scale")};
        float[] values = {x, y, z, pitch, yaw, roll, scale};
        for (int i = 0; i < fields.length; i++) {
            AuctionEditBox box = new AuctionEditBox(font, right - fieldWidth - 6, top + 68 + i * rowHeight,
                    fieldWidth, rowHeight - 2, labels[i]);
            box.setValue(format(values[i]));
            box.setResponder(ignored -> updateFromFields());
            fields[i] = box;
            addRenderableWidget(box);
        }
        int toolsY = top + 26;
        int axisWidth = Math.min(42, panelWidth / 12);
        int modeWidth = (panelWidth - 3 * axisWidth - 20) / 3;
        moveButton = addRenderableWidget(new AuctionButton(left, toolsY, modeWidth, 20, UasTranslations.tr("Move (W)"), AuctionButton.Style.GRAY, b -> setMode(ToolMode.MOVE)));
        rotateButton = addRenderableWidget(new AuctionButton(left + modeWidth + 4, toolsY, modeWidth, 20, UasTranslations.tr("Rotate (E)"), AuctionButton.Style.GRAY, b -> setMode(ToolMode.ROTATE)));
        scaleButton = addRenderableWidget(new AuctionButton(left + 2 * (modeWidth + 4), toolsY, modeWidth, 20, UasTranslations.tr("Scale (R)"), AuctionButton.Style.GRAY, b -> setMode(ToolMode.SCALE)));
        int axisX = left + 3 * (modeWidth + 4);
        axisXButton = addRenderableWidget(new AuctionButton(axisX, toolsY, axisWidth, 20, labels[0], AuctionButton.Style.RED, b -> setAxis(Axis.X)));
        axisYButton = addRenderableWidget(new AuctionButton(axisX + axisWidth + 4, toolsY, axisWidth, 20, labels[1], AuctionButton.Style.GREEN, b -> setAxis(Axis.Y)));
        axisZButton = addRenderableWidget(new AuctionButton(axisX + 2 * (axisWidth + 4), toolsY, axisWidth, 20, labels[2], AuctionButton.Style.GRAY, b -> setAxis(Axis.Z)));
        int actionWidth = panelWidth / 4;
        int actionY = bottom - 22;
        addRenderableWidget(new AuctionButton(left, actionY, actionWidth - 4, 22, UasTranslations.tr("Revert"), AuctionButton.Style.GRAY, b -> revert()));
        addRenderableWidget(new AuctionButton(left + actionWidth, actionY, actionWidth - 4, 22, UasTranslations.tr("Reset model"), AuctionButton.Style.GRAY, b -> reset()));
        spinButton = addRenderableWidget(new AuctionButton(left + 2 * actionWidth, actionY, actionWidth - 4, 22, spinningLabel(), AuctionButton.Style.GRAY, button -> {
            spinning = !spinning;
            button.setMessage(spinningLabel());
            queueTransform();
        }));
        addRenderableWidget(new AuctionButton(left + 3 * actionWidth, actionY, actionWidth, 22, UasTranslations.tr("Done"), AuctionButton.Style.GREEN, b -> onClose()));
        updateControlState();
        activateEditorCamera();
        updateEditorCamera();
    }

    private Component spinningLabel() { return UasTranslations.tr(spinning ? "Spinning: ON" : "Spinning: OFF"); }

    private void updateFromFields() {
        if (fields == null || syncingFields) return;
        float[] values = new float[7];
        boolean valid = true;
        for (int i = 0; i < fields.length; i++) {
            try { values[i] = Float.parseFloat(fields[i].getValue()); }
            catch (NumberFormatException ignored) { values[i] = Float.NaN; }
            boolean invalid = !Float.isFinite(values[i]) || i < 3 && Math.abs(values[i]) > 2
                    || i == 6 && (values[i] < 0.1F || values[i] > 4);
            fields[i].invalid(invalid);
            valid &= !invalid;
        }
        if (!valid) return;
        x = values[0]; y = values[1]; z = values[2]; pitch = values[3]; yaw = values[4]; roll = values[5]; scale = values[6];
        queueTransform();
    }

    private void setMode(ToolMode next) {
        mode = next;
        updateControlState();
    }

    private void setAxis(Axis next) {
        axis = next;
        updateControlState();
    }

    private void updateControlState() {
        select(moveButton, mode == ToolMode.MOVE);
        select(rotateButton, mode == ToolMode.ROTATE);
        select(scaleButton, mode == ToolMode.SCALE);
        select(axisXButton, axis == Axis.X);
        select(axisYButton, axis == Axis.Y);
        select(axisZButton, axis == Axis.Z);
    }

    private void select(AuctionButton button, boolean selected) {
        button.setButtonStyle(selected ? AuctionButton.Style.TAB_ACTIVE : AuctionButton.Style.DARK);
    }

    private void revert() {
        x = initial.x(); y = initial.y(); z = initial.z();
        pitch = initial.pitch(); yaw = initial.yaw(); roll = initial.roll();
        scale = initial.scale(); spinning = initial.spinning();
        spinButton.setMessage(spinningLabel());
        syncFields();
        queueTransform();
    }

    private void reset() {
        x = y = z = pitch = yaw = roll = 0.0F; scale = 1.0F; spinning = false;
        spinButton.setMessage(spinningLabel());
        syncFields();
        updateControlState();
        queueTransform();
    }

    private void queueTransform() {
        x = Mth.clamp(x, -2, 2);
        y = Mth.clamp(y, -2, 2);
        z = Mth.clamp(z, -2, 2);
        scale = Mth.clamp(scale, 0.1F, 4);
        transformPending = true;
    }

    private void flushTransform() {
        if (!transformPending || minecraft == null || minecraft.getConnection() == null) return;
        transformPending = false;
        PacketDistributor.sendToServer(new DisplayEditTransformPayload(initial.pos(), x, y, z, pitch, yaw, roll, scale, spinning));
    }

    private static String format(float value) { return String.format(Locale.ROOT, "%.2f", value); }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(left, top, right, top + 23, INK);
        graphics.fill(left + 1, top + 1, right - 1, top + 22, HEADER);
        Component title = UasTranslations.tr("DISPLAY MODEL EDITOR").withStyle(net.minecraft.ChatFormatting.BOLD);
        graphics.drawString(font, title, left + 8, top + 8, HEADING, false);
        Component hint = UasTranslations.tr("Middle-drag rotates camera around display");
        if (font.width(hint) + font.width(title) + 32 < right - left) {
            graphics.drawString(font, hint, right - font.width(hint) - 8, top + 8, TEXT, false);
        }
        int end = fields[6].getY() + fields[6].getHeight() + 6;
        graphics.fill(sidebar, top + 49, right, end, INK);
        graphics.fill(sidebar + 2, top + 51, right - 2, end - 2, PANEL);
        graphics.drawString(font, UasTranslations.tr("Transform"), sidebar + 6, top + 55, HEADING, false);
        int selected = mode == ToolMode.SCALE ? 6 : axis.ordinal() + (mode == ToolMode.MOVE ? 0 : 3);
        for (int i = 0; i < fields.length; i++) {
            var field = fields[i];
            if (i == selected) graphics.fill(sidebar + 2, field.getY(), field.getX() - 1, field.getY() + field.getHeight(), CARD);
            String label = font.plainSubstrByWidth(field.getMessage().getString(), field.getX() - sidebar - 8);
            graphics.drawString(font, label, sidebar + 6, field.getY() + (field.getHeight() - 8) / 2,
                    i == selected ? GOLD : TEXT, false);
        }
        Component controls = UasTranslations.tr("Scroll to zoom • Shift for fine adjustments");
        if (font.width(controls) < sidebar - left - 12) {
            graphics.fill(left, top + 51, left + font.width(controls) + 12, top + 67, 0xD01E1E1E);
            graphics.drawString(font, controls, left + 6, top + 55, TEXT, false);
        }
        graphics.drawManaged(() -> renderAxes(graphics, width / 2, height / 2, mouseX, mouseY));
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderAxes(GuiGraphics g, int cx, int cy, int mouseX, int mouseY) {
        int hover = axes.pick(mouseX - cx, mouseY - cy);
        for (int i = 0; i < 3; i++) {
            int dx = axes.x(i), dy = axes.y(i);
            int steps = Math.max(Math.abs(dx), Math.abs(dy));
            int color = i == 0 ? 0xFFFF6262 : i == 1 ? GREEN : 0xFF72AAFF;
            for (int j = 5; j < steps; j++) {
                int px = cx + j * dx / steps, py = cy + j * dy / steps;
                g.fill(px, py, px + 2, py + 2, color);
            }
        }
        for (int i = 0; i < 3; i++) {
            int px = cx + axes.x(i), py = cy + axes.y(i);
            int color = i == 0 ? 0xFFFF6262 : i == 1 ? GREEN : 0xFF72AAFF;
            g.fill(px - 8, py - 8, px + 8, py + 8, i == hover ? TEXT : axis.ordinal() == i ? GOLD : INK);
            g.fill(px - 6, py - 6, px + 6, py + 6, CARD);
            g.drawCenteredString(font, fields[i].getMessage(), px, py - 4, color);
        }
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= sidebar || my < top + 48 || my >= bottom - 24) return super.mouseScrolled(mx, my, sx, sy);
        distance = Mth.clamp(distance * Math.pow(0.88, sy), 1.1, 16);
        updateEditorCamera();
        return true;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 2) { orbiting = true; return true; }
        if (button == 0) {
            int handle = axes.pick(mouseX - width / 2, mouseY - height / 2);
            if (handle >= 0) {
                setFocused(null);
                gizmoDragging = true;
                gizmoAxis = handle;
                setAxis(Axis.values()[handle]);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 2) { orbiting = false; return true; }
        if (button == 0 && gizmoDragging) { gizmoDragging = false; return true; }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (orbiting && button == 2) {
            orbitYaw += (float) dragX;
            orbitPitch = Mth.clamp(orbitPitch - (float) dragY * 0.5F, -55.0F, 55.0F);
            axes.project(orbitYaw, orbitPitch, handleRadius);
            updateEditorCamera();
            return true;
        }
        if (gizmoDragging && button == 0) {
            adjust(gizmoAxis, (float) axes.drag(gizmoAxis, dragX, dragY));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    private void adjust(int index, float pixels) {
        float amount = pixels * (hasShiftDown() ? 0.2F : 1F);
        if (mode == ToolMode.MOVE) {
            float delta = amount * (float) distance / height;
            if (index == 0) x += delta;
            else if (index == 1) y += delta;
            else z += delta;
        } else if (mode == ToolMode.ROTATE) {
            if (index == 0) pitch += amount;
            else if (index == 1) yaw += amount;
            else roll += amount;
        } else {
            scale += amount * 0.01F;
        }
        queueTransform();
        syncFields();
    }

    private void syncFields() {
        if (fields == null) return;
        float[] values = {x, y, z, pitch, yaw, roll, scale};
        syncingFields = true;
        try {
            for (int i = 0; i < fields.length; i++) {
                fields[i].invalid(false);
                fields[i].setValue(format(values[i]));
            }
        } finally {
            syncingFields = false;
        }
    }

    @Override public void tick() {
        super.tick();
        flushTransform();
        updateEditorCamera();
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Keep the real display and the north-facing world view visible behind the editor.
    }

    private void activateEditorCamera() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (editorCameraActive || minecraft.level == null || minecraft.player == null) return;
        previousCameraEntity = minecraft.getCameraEntity();
        editorCameraEntity = EntityType.MARKER.create(minecraft.level);
        if (editorCameraEntity != null) {
            editorCameraEntity.setInvisible(true);
            editorCameraEntity.noPhysics = true;
            minecraft.setCameraEntity(editorCameraEntity);
            editorCameraActive = true;
        }
    }

    private void updateEditorCamera() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (!editorCameraActive || editorCameraEntity == null || minecraft.level == null) return;
        BlockPos pos = initial.pos();
        Vec3 center = minecraft.level.getBlockEntity(pos) instanceof AuctionDisplayBlockEntity display
                ? display.bounds().getCenter() : Vec3.atCenterOf(pos);
        Vec3 target = center.add(x, y, z);
        double yaw = Math.toRadians(orbitYaw);
        double pitchAngle = Math.toRadians(orbitPitch);
        Vec3 camera = target.add(-Math.sin(yaw) * Math.cos(pitchAngle) * distance,
                Math.sin(pitchAngle) * distance,
                Math.cos(yaw) * Math.cos(pitchAngle) * distance);
        Vec3 look = target.subtract(camera);
        double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
        editorCameraEntity.setPos(camera);
        editorCameraEntity.setYRot((float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0D));
        editorCameraEntity.setXRot((float) -Math.toDegrees(Math.atan2(look.y, horizontal)));
        editorCameraEntity.setOldPosAndRot();
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && getFocused() instanceof AuctionEditBox) {
            updateFromFields();
            syncFields();
            setFocused(null);
            return true;
        }
        if (getFocused() instanceof AuctionEditBox) return super.keyPressed(keyCode, scanCode, modifiers);
        if (keyCode == 263 || keyCode == 262) {
            adjust(axis.ordinal(), keyCode == 263 ? -1 : 1);
            return true;
        }
        if (keyCode == 87) { setMode(ToolMode.MOVE); return true; }
        if (keyCode == 69) { setMode(ToolMode.ROTATE); return true; }
        if (keyCode == 82) { setMode(ToolMode.SCALE); return true; }
        if (keyCode == 88) { setAxis(Axis.X); return true; }
        if (keyCode == 89) { setAxis(Axis.Y); return true; }
        if (keyCode == 90) { setAxis(Axis.Z); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void removed() {
        if (editorCameraActive) {
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            if (previousCameraEntity != null && !previousCameraEntity.isRemoved()) minecraft.setCameraEntity(previousCameraEntity);
            editorCameraActive = false;
            editorCameraEntity = null;
            previousCameraEntity = null;
        }
        flushTransform();
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    private enum ToolMode { MOVE, ROTATE, SCALE }
    private enum Axis { X, Y, Z }
}
