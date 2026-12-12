package me.tochuuu.reactions.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.function.Supplier;

public final class ReactionsConfigScreen extends Screen {
    private static final int FACE_U = 8;
    private static final int FACE_V = 8;
    private static final int FACE_PIXELS = 8;
    private static final int SKIN_SIZE = 64;
    private static final int BASE_FACE_SIZE = 160;
    private static final int DENSE_FACE_SIZE = 128;
    private static final int MIN_FACE_SIZE = 72;
    private static final int COMPACT_FACE_SIZE = 48;
    private static final int PANEL_WIDTH = 224;
    private static final int FACE_PANEL_GAP = 18;
    private static final int GAP = 8;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SIZE_LIMIT_MESSAGE_TICKS = 60;
    private static final int MOUTH_PIXELS = 2;
    private static final int OUTER_LAYER_BASE_DIM = 0xAA000000;

    private final Screen parent;
    private EditMode mode = EditMode.LEFT_EYE;
    private int faceX;
    private int faceY;
    private int faceSize;
    private int pixelSize;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int sizeHeaderY;
    private int eyeWidthRowY;
    private int eyeHeightRowY;
    private int manualWarningX;
    private int manualWarningY;
    private int manualWarningWidth;
    private int manualWarningHeight;
    private int contentTop;
    private int titleY = 12;
    private int layoutButtonHeight = BUTTON_HEIGHT;
    private int sizeLimitMessageTicks;
    private boolean compactLayout;
    private ReactionsClientConfig.EyeSkinLayer previewEyeSkinLayer;
    private GameProfile menuSkinProfile;
    private Supplier<PlayerSkin> menuSkinLookup;

    public ReactionsConfigScreen(Screen parent) {
        super(Component.translatable("screen.reactions.config"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (!ReactionsClientConfig.get().separateEyelidColors && mode == EditMode.RIGHT_EYEDROPPER) {
            mode = EditMode.EYEDROPPER;
        }
        layoutButtonHeight = BUTTON_HEIGHT;
        titleY = this.height < 220 ? 4 : 12;
        int headerGap = this.height < 220 ? 2 : 8;
        contentTop = titleY + this.font.lineHeight + headerGap;
        if (ReactionsClient.manualEyeKeysUnbound()) {
            updateManualWarningBounds(Component.translatable("gui.reactions.manual_eye_keys_unbound"));
            contentTop = manualWarningY + manualWarningHeight + headerGap;
        }
        compactLayout = this.width < PANEL_WIDTH + MIN_FACE_SIZE + 48 || this.height < 220;
        if (compactLayout) {
            initCompact();
            return;
        }

        initSideBySide();
    }

    private void initSideBySide() {
        boolean denseLayout = controlHeight(BUTTON_HEIGHT, GAP, 8, 12) > this.height - contentTop - BUTTON_HEIGHT - 24;
        int buttonHeight = denseLayout ? 16 : BUTTON_HEIGHT;
        int rowGap = denseLayout ? 3 : GAP;
        int sectionGap = denseLayout ? 4 : 8;
        int actionGap = denseLayout ? 6 : 12;
        if (controlHeight(buttonHeight, rowGap, sectionGap, actionGap) > this.height - contentTop - buttonHeight - 24) {
            buttonHeight = 12;
            rowGap = 2;
            sectionGap = 3;
            actionGap = 4;
        }
        int doneY = this.height - buttonHeight - 8;
        int controlHeight = controlHeight(buttonHeight, rowGap, sectionGap, actionGap);

        layoutButtonHeight = buttonHeight;
        panelWidth = Math.min(preferredPanelWidth(), this.width - MIN_FACE_SIZE - FACE_PANEL_GAP - 24);
        int availableFaceWidth = this.width - panelWidth - FACE_PANEL_GAP - 24;
        int maxFaceSize = denseLayout ? DENSE_FACE_SIZE : BASE_FACE_SIZE;
        int captionHeight = this.font.lineHeight + 4 + this.font.split(Component.translatable("gui.reactions.eye_size_limit_reached"), MIN_FACE_SIZE).size() * this.font.lineHeight;
        int availableFaceHeight = doneY - contentTop - captionHeight - 8;
        faceSize = Math.max(8, Math.min(Math.min(maxFaceSize, availableFaceWidth), availableFaceHeight));
        pixelSize = Math.max(1, faceSize / FACE_PIXELS);
        faceSize = pixelSize * FACE_PIXELS;

        int contentWidth = faceSize + FACE_PANEL_GAP + panelWidth;
        faceX = Math.max(12, this.width / 2 - contentWidth / 2);
        panelY = clamp(this.height / 2 - controlHeight / 2, contentTop, Math.max(contentTop, doneY - controlHeight - 8));
        faceY = clamp(panelY + controlHeight / 2 - faceSize / 2, contentTop, Math.max(contentTop, doneY - faceSize - captionHeight - 8));
        panelX = faceX + faceSize + FACE_PANEL_GAP;

        int y = panelY;
        int half = (panelWidth - GAP) / 2;
        addToggle(panelX, y, half, enabledText(), () -> ReactionsClientConfig.get().enabled = !ReactionsClientConfig.get().enabled, buttonHeight);
        addToggle(panelX + half + GAP, y, half, mouthText(), () -> ReactionsClientConfig.get().showMouth = !ReactionsClientConfig.get().showMouth, buttonHeight);

        y += buttonHeight + rowGap;
        addToggle(panelX, y, half, selfAnimationText(), () -> ReactionsClientConfig.get().animateSelf = !ReactionsClientConfig.get().animateSelf, buttonHeight);
        addToggle(panelX + half + GAP, y, half, otherAnimationText(), () -> ReactionsClientConfig.get().animateOthers = !ReactionsClientConfig.get().animateOthers, buttonHeight);

        y += buttonHeight + rowGap;
        addToggle(panelX, y, half, mouthAnimationText(true), () -> ReactionsClientConfig.get().animateMouth = !ReactionsClientConfig.get().animateMouth, buttonHeight);
        addEyelidOptionsButton(panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + rowGap;
        addModeButton(EditMode.LEFT_EYE, panelX, y, half, buttonHeight);
        addModeButton(EditMode.RIGHT_EYE, panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + rowGap;
        addEyeLayerButton(panelX, y, panelWidth, buttonHeight);

        y += buttonHeight + rowGap;
        addModeButton(EditMode.MOUTH, panelX, y, half, buttonHeight);
        addEyelidColorButtons(panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + sectionGap;
        sizeHeaderY = y;
        y += this.font.lineHeight + 6;
        eyeWidthRowY = y;
        addSizeButton(panelX + panelWidth - buttonHeight * 2 - 6, y, true, -1, buttonHeight);
        addSizeButton(panelX + panelWidth - buttonHeight, y, true, 1, buttonHeight);

        y += buttonHeight + rowGap;
        eyeHeightRowY = y;
        addSizeButton(panelX + panelWidth - buttonHeight * 2 - 6, y, false, -1, buttonHeight);
        addSizeButton(panelX + panelWidth - buttonHeight, y, false, 1, buttonHeight);

        int actionY = y + buttonHeight + actionGap;
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.animations"), button -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ReactionsAnimationsScreen(this));
            }
        }).bounds(panelX, actionY, half, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.reset"), button -> {
            ReactionsClientConfig.reset();
            previewEyeSkinLayer = ReactionsClientConfig.get().eyeSkinLayer;
            mode = EditMode.LEFT_EYE;
            rebuildWidgets();
        }).bounds(panelX + half + GAP, actionY, half, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.done"), button -> {
            ReactionsClientConfig.save();
            onClose();
        }).bounds(this.width / 2 - 48, doneY, 96, buttonHeight).build());
    }

    private void initCompact() {
        int buttonHeight = 16;
        int rowGap = 3;
        int faceGap = 8;
        int sizeGap = 4;
        int actionGap = 6;
        if (controlHeight(buttonHeight, rowGap, sizeGap, actionGap) + 32 + faceGap > this.height - contentTop - 8) {
            buttonHeight = 14;
            rowGap = 2;
            sizeGap = 3;
            actionGap = 4;
        }
        if (controlHeight(buttonHeight, rowGap, sizeGap, actionGap) + 24 + faceGap > this.height - contentTop - 8) {
            buttonHeight = 12;
            actionGap = 3;
        }
        if (controlHeight(buttonHeight, rowGap, sizeGap, actionGap) + 24 + faceGap > this.height - contentTop - 8) {
            rowGap = 1;
            faceGap = 4;
            sizeGap = 2;
            actionGap = 1;
        }
        int controlsHeight = controlHeight(buttonHeight, rowGap, sizeGap, actionGap);

        faceSize = Math.max(8, Math.min(COMPACT_FACE_SIZE, Math.min(this.width - 24, this.height - contentTop - faceGap - controlsHeight - 8)));
        pixelSize = Math.max(1, faceSize / FACE_PIXELS);
        faceSize = pixelSize * FACE_PIXELS;
        faceX = Math.max(8, this.width / 2 - faceSize / 2);
        faceY = contentTop;

        panelWidth = Math.min(preferredPanelWidth(), this.width - 16);
        panelX = Math.max(8, this.width / 2 - panelWidth / 2);
        panelY = faceY + faceSize + faceGap;

        layoutButtonHeight = buttonHeight;
        int half = (panelWidth - GAP) / 2;
        int y = panelY;

        addToggle(panelX, y, half, enabledText(), () -> ReactionsClientConfig.get().enabled = !ReactionsClientConfig.get().enabled, buttonHeight);
        addToggle(panelX + half + GAP, y, half, mouthText(), () -> ReactionsClientConfig.get().showMouth = !ReactionsClientConfig.get().showMouth, buttonHeight);

        y += buttonHeight + rowGap;
        addModeButton(EditMode.LEFT_EYE, panelX, y, half, buttonHeight);
        addModeButton(EditMode.RIGHT_EYE, panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + rowGap;
        addEyeLayerButton(panelX, y, panelWidth, buttonHeight);

        y += buttonHeight + rowGap;
        addModeButton(EditMode.MOUTH, panelX, y, half, buttonHeight);
        addEyelidColorButtons(panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + rowGap;
        addToggle(panelX, y, half, selfAnimationText(), () -> ReactionsClientConfig.get().animateSelf = !ReactionsClientConfig.get().animateSelf, buttonHeight);
        addToggle(panelX + half + GAP, y, half, otherAnimationText(), () -> ReactionsClientConfig.get().animateOthers = !ReactionsClientConfig.get().animateOthers, buttonHeight);

        y += buttonHeight + rowGap;
        addToggle(panelX, y, half, mouthAnimationText(true), () -> ReactionsClientConfig.get().animateMouth = !ReactionsClientConfig.get().animateMouth, buttonHeight);
        addEyelidOptionsButton(panelX + half + GAP, y, half, buttonHeight);

        y += buttonHeight + sizeGap;
        sizeHeaderY = y;
        y += this.font.lineHeight + 6;
        eyeWidthRowY = y;
        addSizeButton(panelX + panelWidth - buttonHeight * 2 - 6, y, true, -1, buttonHeight);
        addSizeButton(panelX + panelWidth - buttonHeight, y, true, 1, buttonHeight);

        y += buttonHeight + rowGap;
        eyeHeightRowY = y;
        addSizeButton(panelX + panelWidth - buttonHeight * 2 - 6, y, false, -1, buttonHeight);
        addSizeButton(panelX + panelWidth - buttonHeight, y, false, 1, buttonHeight);

        int bottomY = y + buttonHeight + actionGap;
        int third = Math.max(1, (panelWidth - GAP * 2) / 3);
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.animations"), button -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ReactionsAnimationsScreen(this));
            }
        }).bounds(panelX, bottomY, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.reset"), button -> {
            ReactionsClientConfig.reset();
            previewEyeSkinLayer = ReactionsClientConfig.get().eyeSkinLayer;
            mode = EditMode.LEFT_EYE;
            rebuildWidgets();
        }).bounds(panelX + third + GAP, bottomY, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.button.done"), button -> {
            ReactionsClientConfig.save();
            onClose();
        }).bounds(panelX + (third + GAP) * 2, bottomY, third, buttonHeight).build());
    }

    private int controlHeight(int buttonHeight, int rowGap, int sectionGap, int actionGap) {
        return buttonHeight * 9 + rowGap * 6 + sectionGap + this.font.lineHeight + 6 + actionGap;
    }

    private int preferredPanelWidth() {
        int widest = Math.max(this.font.width(toggleText("gui.reactions.self_anims", false)),
            this.font.width(toggleText("gui.reactions.other_anims", false)));
        return Math.max(PANEL_WIDTH, (widest + 14) * 2 + GAP);
    }

    private void addToggle(int x, int y, int width, Component text, Runnable toggle) {
        addToggle(x, y, width, text, toggle, BUTTON_HEIGHT);
    }

    private void addToggle(int x, int y, int width, Component text, Runnable toggle, int height) {
        addRenderableWidget(Button.builder(text, button -> {
            toggle.run();
            ReactionsClientConfig.save();
            rebuildWidgets();
        }).bounds(x, y, width, height).build());
    }

    private void addModeButton(EditMode targetMode, int x, int y, int width) {
        addModeButton(targetMode, x, y, width, BUTTON_HEIGHT);
    }

    private void addModeButton(EditMode targetMode, int x, int y, int width, int height) {
        addRenderableWidget(Button.builder(modeText(targetMode), button -> {
            mode = targetMode;
            rebuildWidgets();
        }).bounds(x, y, width, height).build());
    }

    private void addEyelidColorButtons(int x, int y, int width, int height) {
        if (!ReactionsClientConfig.get().separateEyelidColors) {
            addModeButton(EditMode.EYEDROPPER, x, y, width, height);
            return;
        }
        int half = (width - 4) / 2;
        addRenderableWidget(Button.builder(modeText(EditMode.EYEDROPPER), button -> {
            mode = EditMode.EYEDROPPER;
            rebuildWidgets();
        }).bounds(x, y, half, height)
            .tooltip(Tooltip.create(Component.translatable("gui.reactions.edit.left_eyelid"))).build());
        addRenderableWidget(Button.builder(modeText(EditMode.RIGHT_EYEDROPPER), button -> {
            mode = EditMode.RIGHT_EYEDROPPER;
            rebuildWidgets();
        }).bounds(x + half + 4, y, width - half - 4, height)
            .tooltip(Tooltip.create(Component.translatable("gui.reactions.edit.right_eyelid"))).build());
    }

    private void addSizeButton(int x, int y, boolean width, int delta) {
        addSizeButton(x, y, width, delta, BUTTON_HEIGHT);
    }

    private void addSizeButton(int x, int y, boolean width, int delta, int size) {
        addRenderableWidget(Button.builder(Component.literal(delta < 0 ? "-" : "+"), button -> {
            ReactionsClientConfig config = ReactionsClientConfig.get();
            int nextEyeWidth = width ? config.eyeWidth + delta : config.eyeWidth;
            int nextEyeHeight = width ? config.eyeHeight : config.eyeHeight + delta;
            if (!ReactionsClientConfig.isAllowedEyeSize(nextEyeWidth, nextEyeHeight)) {
                showSizeLimitMessage();
                return;
            }
            if (width) {
                config.eyeWidth = nextEyeWidth;
            } else {
                config.eyeHeight = nextEyeHeight;
            }
            ReactionsClientConfig.save();
            rebuildWidgets();
        }).bounds(x, y, size, size).build());
    }

    private void addEyelidOptionsButton(int x, int y, int width, int height) {
        addRenderableWidget(Button.builder(Component.translatable("gui.reactions.eyelid_options"), button -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ReactionsEyelidOptionsScreen(this));
            }
        }).bounds(x, y, width, height).build());
    }

    private void addEyeLayerButton(int x, int y, int width, int height) {
        addRenderableWidget(Button.builder(eyeLayerText(), button -> {
            previewEyeSkinLayer = previewEyeSkinLayer().next();
            rebuildWidgets();
        }).bounds(x, y, width, height).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.text(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, titleY, 0xFFFFFFFF);
        if (ReactionsClient.manualEyeKeysUnbound()) {
            Component warning = Component.translatable("gui.reactions.manual_eye_keys_unbound");
            updateManualWarningBounds(warning);
            boolean hovered = isInsideManualWarning(mouseX, mouseY);
            Component renderedWarning = hovered ? warning.copy().withStyle(style -> style.withUnderlined(true)) : warning;
            int warningY = manualWarningY;
            for (var line : this.font.split(renderedWarning, Math.max(1, this.width - 24))) {
                graphics.text(this.font, line, this.width / 2 - this.font.width(line) / 2, warningY, hovered ? 0xFFFFE8A3 : 0xFFFFD45A);
                warningY += this.font.lineHeight;
            }
        }

        ReactionsClientConfig.EyeSkinLayer previewLayer = previewEyeSkinLayer();
        Identifier texture = skinTexture();
        drawSkinPreview(graphics, texture, previewLayer);
        drawGrid(graphics);
        if (selectionPixelsEnabled(config)) {
            drawEyeSelection(graphics, config.leftEyeX, config.leftEyeY, config.eyeWidth, config.eyeHeight, 0xFF43D17C, isLayerVisible(config.leftEyeSkinLayer, previewLayer));
            drawEyeSelection(graphics, config.rightEyeX, config.rightEyeY, config.eyeWidth, config.eyeHeight, 0xFF4AA3FF, isLayerVisible(config.rightEyeSkinLayer, previewLayer));
            drawMouthSelection(graphics, config.leftMouthX, config.leftMouthY, config.rightMouthX, config.rightMouthY, isLayerVisible(config.mouthSkinLayer, previewLayer));
            drawPixelMarker(graphics, config.eyelidColorX, config.eyelidColorY, 0xFFFFC94A, isLayerVisible(config.eyelidColorSkinLayer, previewLayer));
            if (config.separateEyelidColors) {
                drawPixelMarker(graphics, config.rightEyelidColorX, config.rightEyelidColorY, 0xFFFF8AC5, isLayerVisible(config.rightEyelidColorSkinLayer, previewLayer));
            }
        }

        int labelY = faceY + faceSize + 8;
        if (!compactLayout) {
            graphics.text(this.font, Component.translatable("gui.reactions.eye_size_value", config.eyeWidth, config.eyeHeight), faceX, labelY, 0xFFA0A0A0);
            if (sizeLimitMessageTicks > 0) {
                graphics.textWithWordWrap(this.font, Component.translatable("gui.reactions.eye_size_limit_reached"), faceX, labelY + this.font.lineHeight + 4, faceSize, 0xFFFF6060);
            }
        }
        int rowTextOffset = Math.max(2, (layoutButtonHeight - 9) / 2);
        Component eyeSizeText = Component.translatable("gui.reactions.eye_size");
        graphics.text(this.font, eyeSizeText, panelX + panelWidth / 2 - this.font.width(eyeSizeText) / 2, sizeHeaderY + 2, 0xFFA0A0A0);
        graphics.text(this.font, Component.translatable("gui.reactions.eye_width", config.eyeWidth), panelX, eyeWidthRowY + rowTextOffset, 0xFFFFFFFF);
        graphics.text(this.font, Component.translatable("gui.reactions.eye_height", config.eyeHeight), panelX, eyeHeightRowY + rowTextOffset, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (isLeftClick(event) && ReactionsClient.manualEyeKeysUnbound()) {
            updateManualWarningBounds(Component.translatable("gui.reactions.manual_eye_keys_unbound"));
            if (isInsideManualWarning(event.x(), event.y())) {
                ReactionsClientConfig.save();
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new ReactionsKeyBindsScreen(this));
                }
                return true;
            }
        }
        if (isLeftClick(event) && selectionPixelsEnabled(ReactionsClientConfig.get()) && isInsideFace(event.x(), event.y())) {
            int skinX = FACE_U + (int) ((event.x() - faceX) / pixelSize);
            int skinY = FACE_V + (int) ((event.y() - faceY) / pixelSize);
            applyFaceClick(skinX, skinY);
            ReactionsClientConfig.save();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void applyFaceClick(int skinX, int skinY) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        if (mode == EditMode.LEFT_EYE) {
            config.leftEyeSkinLayer = previewEyeSkinLayer();
            config.leftEyeX = skinX;
            config.leftEyeY = skinY;
            syncLegacyEyeLayer(config);
        } else if (mode == EditMode.RIGHT_EYE) {
            config.rightEyeSkinLayer = previewEyeSkinLayer();
            config.rightEyeX = skinX;
            config.rightEyeY = skinY;
            syncLegacyEyeLayer(config);
        } else if (mode == EditMode.MOUTH) {
            config.mouthSkinLayer = previewEyeSkinLayer();
            config.leftMouthX = clamp(skinX, FACE_U, FACE_U + FACE_PIXELS - MOUTH_PIXELS);
            config.leftMouthY = clamp(skinY, FACE_V, FACE_V + FACE_PIXELS - 1);
            config.rightMouthX = config.leftMouthX + 1;
            config.rightMouthY = config.leftMouthY;
        } else if (mode == EditMode.RIGHT_EYEDROPPER && config.separateEyelidColors) {
            config.rightEyelidColorSkinLayer = previewEyeSkinLayer();
            config.rightEyelidColorX = skinX;
            config.rightEyelidColorY = skinY;
        } else {
            config.eyelidColorSkinLayer = previewEyeSkinLayer();
            config.eyelidColorX = skinX;
            config.eyelidColorY = skinY;
        }
    }

    private void drawGrid(GuiGraphicsExtractor graphics) {
        for (int i = 0; i <= FACE_PIXELS; i++) {
            int line = faceX + i * pixelSize;
            graphics.fill(line, faceY, line + 1, faceY + faceSize, 0x66000000);
            line = faceY + i * pixelSize;
            graphics.fill(faceX, line, faceX + faceSize, line + 1, 0x66000000);
        }
        graphics.outline(faceX, faceY, faceSize, faceSize, 0xFFFFFFFF);
    }

    private void drawSkinPreview(GuiGraphicsExtractor graphics, Identifier texture, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, faceX, faceY, FACE_U, FACE_V, faceSize, faceSize, FACE_PIXELS, FACE_PIXELS, SKIN_SIZE, SKIN_SIZE);
        if (eyeSkinLayer == ReactionsClientConfig.EyeSkinLayer.OUTER) {
            graphics.fill(faceX, faceY, faceX + faceSize, faceY + faceSize, OUTER_LAYER_BASE_DIM);
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, faceX, faceY, ReactionsClientConfig.OUTER_FACE_U, FACE_V, faceSize, faceSize, FACE_PIXELS, FACE_PIXELS, SKIN_SIZE, SKIN_SIZE);
        }
    }

    private void drawEyeSelection(GuiGraphicsExtractor graphics, int skinX, int skinY, int width, int height, int color, boolean activeLayer) {
        int x = faceX + (skinX - FACE_U) * pixelSize;
        int y = faceY + (skinY - FACE_V) * pixelSize;
        int w = width * pixelSize;
        int h = height * pixelSize;
        if (activeLayer) {
            graphics.fill(x, y, x + w, y + h, color & 0x55FFFFFF);
            graphics.outline(x, y, w, h, color);
            return;
        }

        graphics.fill(x, y, x + w, y + h, color & 0x22FFFFFF);
        graphics.outline(x, y, w, h, color & 0x99FFFFFF);
        int inset = Math.max(1, pixelSize / 6);
        if (w > inset * 2 && h > inset * 2) {
            graphics.outline(x + inset, y + inset, w - inset * 2, h - inset * 2, 0xAAFFFFFF);
        }
    }

    private void drawMouthSelection(GuiGraphicsExtractor graphics, int leftSkinX, int leftSkinY, int rightSkinX, int rightSkinY, boolean activeLayer) {
        if (!ReactionsClientConfig.get().showMouth) {
            return;
        }
        int color = 0xFFFFD45A;
        drawPixelSelection(graphics, leftSkinX, leftSkinY, color, activeLayer);
        drawPixelSelection(graphics, rightSkinX, rightSkinY, color, activeLayer);
    }

    private void drawPixelSelection(GuiGraphicsExtractor graphics, int skinX, int skinY, int color, boolean activeLayer) {
        int x = faceX + (skinX - FACE_U) * pixelSize;
        int y = faceY + (skinY - FACE_V) * pixelSize;
        if (x < faceX || y < faceY || x >= faceX + faceSize || y >= faceY + faceSize) {
            return;
        }
        graphics.fill(x, y, x + pixelSize, y + pixelSize, color & (activeLayer ? 0x66FFFFFF : 0x22FFFFFF));
        graphics.outline(x, y, pixelSize, pixelSize, color & (activeLayer ? 0xFFFFFFFF : 0x99FFFFFF));
        if (!activeLayer) {
            int inset = Math.max(1, pixelSize / 5);
            if (pixelSize > inset * 2) {
                graphics.outline(x + inset, y + inset, pixelSize - inset * 2, pixelSize - inset * 2, 0xAAFFFFFF);
            }
        }
    }

    private void drawPixelMarker(GuiGraphicsExtractor graphics, int skinX, int skinY, int color, boolean activeLayer) {
        int x = faceX + (skinX - FACE_U) * pixelSize;
        int y = faceY + (skinY - FACE_V) * pixelSize;
        if (x < faceX || y < faceY || x >= faceX + faceSize || y >= faceY + faceSize) {
            return;
        }
        int inset = Math.max(3, pixelSize / 4);
        graphics.fill(x + inset, y + inset, x + pixelSize - inset, y + pixelSize - inset, color & (activeLayer ? 0xFFFFFFFF : 0xAAFFFFFF));
        graphics.outline(x + inset - 1, y + inset - 1, pixelSize - (inset - 1) * 2, pixelSize - (inset - 1) * 2, activeLayer ? 0xFF000000 : 0xAAFFFFFF);
    }

    private Identifier skinTexture() {
        if (this.minecraft != null && this.minecraft.player != null) {
            return this.minecraft.player.getSkin().body().texturePath();
        }
        Supplier<PlayerSkin> lookup = menuSkinLookup();
        if (lookup != null) {
            PlayerSkin skin = lookup.get();
            if (skin != null && skin.body() != null) {
                return skin.body().texturePath();
            }
        }
        return MinecraftFallbacks.DEFAULT_SKIN;
    }

    private Supplier<PlayerSkin> menuSkinLookup() {
        if (this.minecraft == null) {
            return null;
        }
        Minecraft minecraft = this.minecraft;
        GameProfile profile = minecraft.getGameProfile();
        if (profile == null) {
            return null;
        }
        if (menuSkinLookup == null || menuSkinProfile != profile) {
            menuSkinProfile = profile;
            menuSkinLookup = minecraft.getSkinManager().createLookup(profile, false);
        }
        return menuSkinLookup;
    }

    private boolean isInsideFace(double mouseX, double mouseY) {
        return mouseX >= faceX && mouseX < faceX + faceSize && mouseY >= faceY && mouseY < faceY + faceSize;
    }

    private static boolean isLeftClick(MouseButtonEvent event) {
        return event.buttonInfo().button() == InputConstants.MOUSE_BUTTON_LEFT;
    }

    private void updateManualWarningBounds(Component warning) {
        manualWarningWidth = Math.min(Math.max(1, this.width - 24), this.font.width(warning));
        manualWarningHeight = this.font.split(warning, manualWarningWidth).size() * this.font.lineHeight;
        manualWarningX = this.width / 2 - manualWarningWidth / 2;
        manualWarningY = titleY + this.font.lineHeight + (this.height < 220 ? 2 : 6);
    }

    private boolean isInsideManualWarning(double mouseX, double mouseY) {
        return mouseX >= manualWarningX
            && mouseX < manualWarningX + manualWarningWidth
            && mouseY >= manualWarningY
            && mouseY < manualWarningY + manualWarningHeight;
    }

    private static boolean isLayerVisible(ReactionsClientConfig.EyeSkinLayer selectedLayer, ReactionsClientConfig.EyeSkinLayer previewLayer) {
        ReactionsClientConfig.EyeSkinLayer resolvedLayer = selectedLayer == null ? ReactionsClientConfig.EyeSkinLayer.BASE : selectedLayer;
        return resolvedLayer == previewLayer;
    }

    private static boolean selectionPixelsEnabled(ReactionsClientConfig config) {
        return config.enabled && config.animateSelf;
    }

    private static void syncLegacyEyeLayer(ReactionsClientConfig config) {
        ReactionsClientConfig.EyeSkinLayer leftLayer = config.leftEyeSkinLayer == null ? config.eyeSkinLayer : config.leftEyeSkinLayer;
        ReactionsClientConfig.EyeSkinLayer rightLayer = config.rightEyeSkinLayer == null ? config.eyeSkinLayer : config.rightEyeSkinLayer;
        if (leftLayer == rightLayer && leftLayer != null) {
            config.eyeSkinLayer = leftLayer;
        }
    }

    private Component enabledText() {
        return toggleText("gui.reactions.mod", ReactionsClientConfig.get().enabled);
    }

    private Component selfAnimationText() {
        return animationToggleText("gui.reactions.self_anims", ReactionsClientConfig.get().animateSelf);
    }

    private Component otherAnimationText() {
        return animationToggleText("gui.reactions.other_anims", ReactionsClientConfig.get().animateOthers);
    }

    private Component animationToggleText(String labelKey, boolean enabled) {
        Component full = toggleText(labelKey, enabled);
        int availableWidth = (panelWidth - GAP) / 2 - 12;
        if (this.font.width(full) <= availableWidth) {
            return full;
        }
        Component shortState = Component.translatable("gui.reactions.toggle", Component.translatable(labelKey), onOffShort(enabled));
        return this.font.width(shortState) <= availableWidth ? shortState
            : Component.translatable("gui.reactions.toggle", Component.translatable(labelKey + ".short"), onOffShort(enabled));
    }

    private Component mouthText() {
        return toggleText("gui.reactions.mouth", ReactionsClientConfig.get().showMouth);
    }

    private Component mouthAnimationText(boolean shortText) {
        if (shortText) {
            return Component.translatable("gui.reactions.toggle", Component.translatable("gui.reactions.mouth_anims.short"), onOffShort(ReactionsClientConfig.get().animateMouth));
        }
        return toggleText("gui.reactions.mouth_anims", ReactionsClientConfig.get().animateMouth);
    }

    private Component eyeLayerText() {
        return Component.translatable("gui.reactions.toggle", Component.translatable("gui.reactions.eye_layer"), eyeLayerValueText());
    }

    private Component eyeLayerValueText() {
        return Component.translatable(previewEyeSkinLayer() == ReactionsClientConfig.EyeSkinLayer.OUTER
            ? "gui.reactions.eye_layer.outer"
            : "gui.reactions.eye_layer.base");
    }

    private ReactionsClientConfig.EyeSkinLayer previewEyeSkinLayer() {
        if (previewEyeSkinLayer == null) {
            previewEyeSkinLayer = ReactionsClientConfig.get().eyeSkinLayer;
            if (previewEyeSkinLayer == null) {
                previewEyeSkinLayer = ReactionsClientConfig.EyeSkinLayer.BASE;
            }
        }
        return previewEyeSkinLayer;
    }

    private Component modeText(EditMode targetMode) {
        String labelKey = compactLayout ? targetMode.shortLabelKey : targetMode.labelKey;
        if (targetMode == EditMode.EYEDROPPER && ReactionsClientConfig.get().separateEyelidColors) {
            labelKey = "gui.reactions.edit.left_eyelid.short";
        }
        Component label = Component.translatable(labelKey);
        return mode == targetMode ? Component.translatable("gui.reactions.selected", label) : label;
    }

    private static Component toggleText(String labelKey, boolean enabled) {
        return Component.translatable("gui.reactions.toggle", Component.translatable(labelKey), onOff(enabled));
    }

    private static Component onOff(boolean enabled) {
        return Component.translatable(enabled ? "gui.reactions.on" : "gui.reactions.off");
    }

    private static Component onOffShort(boolean enabled) {
        return Component.translatable(enabled ? "gui.reactions.on.short" : "gui.reactions.off.short");
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public void tick() {
        if (sizeLimitMessageTicks > 0) {
            sizeLimitMessageTicks--;
        }
    }

    private void showSizeLimitMessage() {
        sizeLimitMessageTicks = SIZE_LIMIT_MESSAGE_TICKS;
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5F));
        }
    }

    @Override
    public void onClose() {
        ReactionsClientConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    private enum EditMode {
        LEFT_EYE("gui.reactions.edit.left_eye", "gui.reactions.edit.left_eye.short", 0xFF43D17C),
        RIGHT_EYE("gui.reactions.edit.right_eye", "gui.reactions.edit.right_eye.short", 0xFF4AA3FF),
        MOUTH("gui.reactions.edit.mouth", "gui.reactions.edit.mouth", 0xFFFFD45A),
        EYEDROPPER("gui.reactions.edit.eyelid_color", "gui.reactions.edit.eyelid_color.short", 0xFFFFC94A),
        RIGHT_EYEDROPPER("gui.reactions.edit.right_eyelid.short", "gui.reactions.edit.right_eyelid.short", 0xFFFF8AC5);

        private final String labelKey;
        private final String shortLabelKey;
        private final int color;

        EditMode(String labelKey, String shortLabelKey, int color) {
            this.labelKey = labelKey;
            this.shortLabelKey = shortLabelKey;
            this.color = color;
        }
    }

    private static final class MinecraftFallbacks {
        private static final Identifier DEFAULT_SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    }
}
