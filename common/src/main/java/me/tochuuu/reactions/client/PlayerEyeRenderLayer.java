package me.tochuuu.reactions.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.tochuuu.reactions.client.ReactionsClientConfig.Animation;
import me.tochuuu.reactions.client.ReactionsClientConfig.AnimationSettings;
import me.tochuuu.reactions.mixin.ModelPartAccessor;
import me.tochuuu.reactions.network.ReactionsNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class PlayerEyeRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final float SKIN_SIZE = 64.0F;
    private static final float HEAD_FRONT_U = 8.0F;
    private static final float HEAD_FRONT_V = 8.0F;
    private static final float HEAD_FACE_Z = -4.004F / 16.0F;
    private static final float PUPIL_FACE_Z = -4.010F / 16.0F;
    private static final float EYEBROW_FACE_Z = -4.014F / 16.0F;
    private static final float MOUTH_COVER_FACE_Z = -4.018F / 16.0F;
    private static final float MOUTH_FACE_Z = -4.026F / 16.0F;
    private static final float OUTER_HEAD_LAYER_Z_OFFSET = -0.55F / 16.0F;
    private static final float OUTER_EYE_LAYER_Z_OFFSET = -0.0002F;
    private static final float EYE_UV_INSET = 0.24F;
    private static final float MOUTH_UV_INSET = 0.125F;
    private static final float ADVANCEMENT_MOUTH_TOP_EXTENSION = 0.001F;
    private static final int EATING_STOP_MOTION_STEP_TICKS = 3;
    private static final float[][] EATING_STOP_MOTION_FRAMES = {
        {1.35F, 1.00F},
        {1.75F, 1.45F},
        {1.60F, 1.25F},
        {1.45F, 1.05F}
    };
    private static final int DRINKING_STOP_MOTION_STEP_TICKS = 3;
    private static final float[][] DRINKING_STOP_MOTION_FRAMES = {
        {1.15F, 1.15F},
        {1.25F, 1.35F},
        {1.20F, 1.25F},
        {1.30F, 1.40F},
        {1.18F, 1.20F}
    };
    private static final int NORMAL_COLOR = 0xFFFFFFFF;
    private static final int EYELID_DARKEN_COLOR = 0xFFB0B0B0;
    private static final int LARGE_EYELID_DARKEN_COLOR = 0xFFD0D0D0;
    private static final float EYELID_COLUMN_SHADE_RANGE = 0.08F;
    private static final float EYELID_TOP_SUBTLE_DARK_FACTOR = 0.97F;
    private static final int IDLE_LOOK_DELAY_TICKS = 240;
    private static final int IDLE_LOOK_STEP_TICKS = 14;
    private static final int IDLE_LOOK_ANIMATION_TICKS = IDLE_LOOK_STEP_TICKS * 3;
    private static final int IDLE_LOOK_CYCLE_TICKS = IDLE_LOOK_DELAY_TICKS + IDLE_LOOK_ANIMATION_TICKS;
    private static final int AFK_BLINK_INTERVAL_TICKS = 140;
    private static final int AFK_BLINK_DURATION_TICKS = 10;
    private static final int DIRECT_BLOCK_FOCUS_DOWN_SIGNAL = 101;
    private static final int DIRECT_BLOCK_FOCUS_UP_SIGNAL = -101;
    private static final float BOW_FULL_CHARGE_TICKS = 20.0F;
    private static final float SQUINT_VISIBLE_EYE_COVERAGE = 0.5F;
    private static final float SKEPTICAL_LID_OFFSET = 0.25F;
    private static final float HURT_SCLERA_EXTENSION = 0.5F;
    private static final float LOOK_DOWN_SCLERA_BOTTOM_COVERAGE = 0.16F;
    private static final float BLOCK_FOCUS_EYE_THRESHOLD = 0.25F;
    private static final float MOUNTED_BACK_LOOK_THRESHOLD = 75.0F;
    private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;
    private static final EyeSettings DEFAULT_EYES = new EyeSettings(9, 12, 13, 12, false, false, 11, 14, 12, 14, 10, 11, 2, 1, ReactionsClientConfig.DisabledEye.NONE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, false, 10, 11, ReactionsClientConfig.EyeSkinLayer.BASE, false);
    private static final java.util.Map<Integer, Float> IDLE_STARTED_AT = new java.util.HashMap<>();
    private static final java.util.Map<Integer, DamageEyeReaction> DAMAGE_REACTIONS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, DamageEyeReaction> LAST_DAMAGE_REACTIONS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> DAMAGE_REACTION_STREAKS = new java.util.HashMap<>();

    public PlayerEyeRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float limbSwing, float limbSwingAmount) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        PreviewState preview = state instanceof PreviewState sample ? sample : null;
        if ((!config.enabled && preview == null) || state.skin == null || state.isInvisible
            || !getParentModel().head.visible || preview == null && FirstPersonCompatibility.hidesFace(state)) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        boolean isSelf = preview != null || minecraft.player != null && minecraft.player.getId() == state.id;
        RemoteEyeConfig remoteConfig = isSelf ? null : ReactionsNetworking.remoteConfig(state.id);
        AnimationSettings animations = config.animationSettings(remoteConfig);
        Identifier texture = state.skin.body().texturePath();
        boolean canSyncWithServer = preview == null && ReactionsNetworking.canSyncWithServer();
        ReactionsClientConfig.PlayerOverride playerOverride = !isSelf && remoteConfig == null && !canSyncWithServer
            ? config.playerOverride(playerName(state))
            : null;
        boolean useDefaultOfflineEyes = !isSelf && remoteConfig == null && playerOverride == null && !canSyncWithServer && isDefaultPlayerSkin(texture);
        if (!isSelf && remoteConfig == null && !useDefaultOfflineEyes && (playerOverride == null || !playerOverride.enabled)) {
            if (config.showMouth) {
                submitMouthOnly(poseStack, collector, light, state, renderType(texture), config.animateOthers && config.animateMouth, EyeSettings.local(config));
            }
            return;
        }
        EyeSettings eyes = isSelf ? EyeSettings.local(config) : remoteConfig != null ? EyeSettings.remote(remoteConfig) : useDefaultOfflineEyes ? EyeSettings.defaults() : EyeSettings.override(playerOverride);
        EyelidStyle eyelidStyle = isSelf || remoteConfig == null ? EyelidStyle.local(config) : EyelidStyle.remote(remoteConfig);

        RenderType renderType = renderType(texture);
        RenderType emissiveRenderType = emissiveRenderType(texture);
        boolean animationsEnabled = preview != null || (isSelf ? config.animateSelf : config.animateOthers);
        boolean mouthAnimationsEnabled = animationsEnabled && animations.enabled(Animation.MOUTH);
        boolean sleeping = preview != null ? preview.is(PreviewAnimation.SLEEPING) : state.hasPose(Pose.SLEEPING);
        PlayerActionAnimationState.Snapshot actionState = preview != null ? preview.actions() : PlayerActionAnimationState.snapshot(state.id);
        ReactionsClient.ManualEyeControl manualEyeControl = preview != null ? preview.manualControl().filtered(animations) : isSelf
            ? ReactionsClient.manualEyeControl()
            : ReactionsClient.ManualEyeControl.fromNetwork(ReactionsNetworking.remoteManualEyeControl(state.id)).filtered(animations);
        boolean manualEyeActive = animationsEnabled && !sleeping && manualEyeControl.active();
        boolean manualWideEyes = manualEyeActive && manualEyeControl.surprisesEyes();
        boolean afkEyes = animationsEnabled && animations.enabled(Animation.TIRED) && actionState.afk() && !sleeping && !manualEyeActive
            && !state.isUsingItem && !(animations.enabled(Animation.FALLING) && actionState.fallingSurprise())
            && !(animations.enabled(Animation.DAMAGE) && state.hasRedOverlay);
        EyeLook blockFocusEye = animationsEnabled && animations.enabled(Animation.BLOCK_FOCUS)
            ? preview != null ? preview.blockFocus() : blockFocusEye(state.id, isSelf) : EyeLook.CENTER;
        EyeLook mountedEyeLook = animationsEnabled && animations.enabled(Animation.VEHICLE_LOOK) ? mountedBackLook(actionState) : EyeLook.CENTER;
        IdleEyeAnimation idle = IdleEyeAnimation.NONE;
        if (preview != null) {
            if (animations.enabled(Animation.IDLE_LOOK_BLINKING) && preview.animation == PreviewAnimation.IDLE_LOOK_BLINKING) {
                int cycleLength = Math.max(80, IDLE_LOOK_ANIMATION_TICKS + animations.blinkDurationTicks() * 3 + 24);
                int phase = Math.floorMod((int) preview.ageInTicks, cycleLength);
                idle = idleLookFrame(phase - 12, animations.blinkDurationTicks());
            } else if (animations.enabled(Animation.IDLE_LOOKING) && preview.is(PreviewAnimation.IDLE_LOOKING)) {
                idle = new IdleEyeAnimation(preview.horizontalLook(), false, true);
            }
        } else if (!(animations.enabled(Animation.IDLE_LOOKING) || animations.enabled(Animation.IDLE_LOOK_BLINKING)) || !animationsEnabled || sleeping || afkEyes) {
            IDLE_STARTED_AT.remove(state.id);
        } else if (blockFocusEye == EyeLook.CENTER && mountedEyeLook == EyeLook.CENTER) {
            idle = idleEyeAnimation(state, animations.enabled(Animation.IDLE_LOOK_BLINKING) ? animations.blinkDurationTicks() : 0);
        }
        boolean idleBlink = animations.enabled(Animation.IDLE_LOOK_BLINKING) && idle.active;
        boolean blinking = !manualEyeActive && !sleeping && animationsEnabled
            && (animations.enabled(Animation.LANDING) && actionState.landingBlink()
                || (idleBlink ? idle.blinking : afkEyes ? isAfkBlinking(state)
                    : animations.enabled(Animation.BLINKING) && (preview != null ? preview.blinking() : isBlinking(state, animations))));
        EyeLook eyeLook = blinking ? EyeLook.CENTER
            : blockFocusEye != EyeLook.CENTER ? blockFocusEye : mountedEyeLook != EyeLook.CENTER ? mountedEyeLook : idle.look;
        HumanoidArm spyglassArm = animations.enabled(Animation.SPYGLASS)
            ? preview != null ? preview.is(PreviewAnimation.SPYGLASS) ? HumanoidArm.LEFT : null : spyglassUseArm(state) : null;
        HumanoidArm bowArm = bowUseArm(state);
        boolean bowSquint = animations.enabled(Animation.BOW_SQUINT) && (preview != null ? preview.is(PreviewAnimation.BOW_SQUINT) : isBowFullyDrawn(state, bowArm));
        DamageEyeReaction damageReaction = preview != null ? preview.damage(animations)
            : damageReaction(state.id, animationsEnabled && animations.enabled(Animation.DAMAGE) && state.hasRedOverlay, state.ageInTicks);
        boolean fallingSurprise = animationsEnabled && animations.enabled(Animation.FALLING) && actionState.fallingSurprise() || manualWideEyes
            || preview != null && config.showEyebrows && preview.is(PreviewAnimation.EYEBROWS);
        boolean hurtSclera = damageReaction == DamageEyeReaction.SCLERA || fallingSurprise;
        boolean automaticSquint = animations.enabled(Animation.SUN_SQUINT) && actionState.sunSquint() || afkEyes
            || animations.enabled(Animation.LOW_HEALTH) && actionState.lowHealth();
        boolean squinting = bowSquint || animationsEnabled && automaticSquint && !manualEyeActive && !hurtSclera;
        boolean sleepingEyes = animationsEnabled && animations.enabled(Animation.SLEEPING) && sleeping;
        EyeExpression leftEye = eyeExpression(sleepingEyes, animationsEnabled, blinking, spyglassArm == HumanoidArm.LEFT, squinting);
        EyeExpression rightEye = eyeExpression(sleepingEyes, animationsEnabled, blinking, spyglassArm == HumanoidArm.RIGHT, squinting);
        if (damageReaction == DamageEyeReaction.CLOSED) {
            leftEye = EyeExpression.CLOSED;
            rightEye = EyeExpression.CLOSED;
        }
        if (manualEyeActive) {
            EyeExpression manualExpression = manualExpression(manualEyeControl);
            EyeLook manualLook = manualEyeLook(manualEyeControl);
            boolean manualApplied = false;
            if (manualExpression != null && manualEyeControl.affectsLeftEye() && spyglassArm != HumanoidArm.LEFT) {
                leftEye = manualExpression;
                manualApplied = true;
            }
            if (manualExpression != null && manualEyeControl.affectsRightEye() && spyglassArm != HumanoidArm.RIGHT) {
                rightEye = manualExpression;
                manualApplied = true;
            }
            if (manualLook != EyeLook.CENTER) {
                eyeLook = manualLook;
                manualApplied = true;
            } else if (manualApplied || manualEyeControl.surprisesEyes()) {
                eyeLook = EyeLook.CENTER;
            }
        }

        boolean skepticalActive = manualEyeActive && animationsEnabled && !hurtSclera
            && damageReaction != DamageEyeReaction.CLOSED && spyglassArm == null && !bowSquint;
        boolean raiseLeft = skepticalActive && manualEyeControl.raisesLeftEyebrow() && !eyes.disabledEye.disablesLeftEye();
        boolean raiseRight = skepticalActive && manualEyeControl.raisesRightEyebrow() && !eyes.disabledEye.disablesRightEye();
        if (raiseLeft || raiseRight) {
            EyeExpression raisedEye = eyes.eyebrowsEnabled ? EyeExpression.OPEN : EyeExpression.RAISED_LID;
            if (leftEye != EyeExpression.CLOSED && !manualEyeControl.squintsEyes()) {
                leftEye = raiseLeft ? raisedEye : EyeExpression.SOFT_SQUINT;
            }
            if (rightEye != EyeExpression.CLOSED && !manualEyeControl.squintsEyes()) {
                rightEye = raiseRight ? raisedEye : EyeExpression.SOFT_SQUINT;
            }
            // Keep horizontal gaze, but let the manual expression control eye height.
            if (eyeLook != EyeLook.LEFT && eyeLook != EyeLook.RIGHT) {
                eyeLook = EyeLook.CENTER;
            }
        }

        poseStack.pushPose();
        translateToFacePose(poseStack);
        boolean eyelidTintEnabled = !eyelidStyle.cleanEyelidColor && eyelidStyle.eyelidTintIntensity > 0;
        int overlay = eyelidTintEnabled ? OverlayTexture.pack(0.0F, state.hasRedOverlay) : OverlayTexture.NO_OVERLAY;
        int eyelidColor = eyelidColor(eyelidStyle.cleanEyelidColor, eyelidStyle.eyelidTintIntensity, eyes.eyeHeight);
        if (eyes.eyebrowsEnabled) {
            if (!eyes.disabledEye.disablesLeftEye()) {
                submitAnimatedEyebrow(poseStack, collector, renderType, light, overlay, eyes, eyes.leftEyeX, eyes.leftEyeY, eyes.leftEyeSkinLayer, leftEye, hurtSclera, raiseLeft);
            }
            if (!eyes.disabledEye.disablesRightEye()) {
                submitAnimatedEyebrow(poseStack, collector, renderType, light, overlay, eyes, eyes.rightEyeX, eyes.rightEyeY, eyes.rightEyeSkinLayer, rightEye, hurtSclera, raiseRight);
            }
        }
        if (!eyes.disabledEye.disablesLeftEye()) {
            submitLayeredEye(poseStack, collector, renderType, light, overlay, eyes.leftEyeX, eyes.leftEyeY, eyes.eyelidColorX, eyes.eyelidColorY, eyes.eyeWidth, eyes.eyeHeight, eyes.leftEyeSkinLayer, eyes.eyelidColorSkinLayer, leftEye, eyeLook, EyeSide.LEFT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (!eyes.disabledEye.disablesRightEye()) {
            int colorX = eyes.separateEyelidColors ? eyes.rightEyelidColorX : eyes.eyelidColorX;
            int colorY = eyes.separateEyelidColors ? eyes.rightEyelidColorY : eyes.eyelidColorY;
            ReactionsClientConfig.EyeSkinLayer colorLayer = eyes.separateEyelidColors ? eyes.rightEyelidColorSkinLayer : eyes.eyelidColorSkinLayer;
            submitLayeredEye(poseStack, collector, renderType, light, overlay, eyes.rightEyeX, eyes.rightEyeY, colorX, colorY, eyes.eyeWidth, eyes.eyeHeight, eyes.rightEyeSkinLayer, colorLayer, rightEye, eyeLook, EyeSide.RIGHT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (emissiveRenderType != null) {
            if (!eyes.disabledEye.disablesLeftEye()) {
                submitLayeredEmissiveEye(poseStack, collector, emissiveRenderType, eyes.leftEyeX, eyes.leftEyeY, eyes.eyeWidth, eyes.eyeHeight, eyes.leftEyeSkinLayer, leftEye, eyeLook, EyeSide.LEFT, hurtSclera, fallingSurprise);
            }
            if (!eyes.disabledEye.disablesRightEye()) {
                submitLayeredEmissiveEye(poseStack, collector, emissiveRenderType, eyes.rightEyeX, eyes.rightEyeY, eyes.eyeWidth, eyes.eyeHeight, eyes.rightEyeSkinLayer, rightEye, eyeLook, EyeSide.RIGHT, hurtSclera, fallingSurprise);
            }
        }
        if (mouthAnimationsEnabled && animations.enabled(Animation.ADVANCEMENTS)
            && (preview != null ? preview.is(PreviewAnimation.ADVANCEMENTS) : AdvancementMouthReaction.active(state.id))) {
            submitAdvancementMouth(poseStack, collector, renderType, light, overlay, eyes);
        } else if (eyes.mouthEnabled || config.showMouth) {
            if (mouthAnimationsEnabled && mouthUseAnimationEnabled(actionState.mouthUseAnimation(), animations)) {
                submitUseMouth(poseStack, collector, renderType, light, overlay, eyes, actionState.mouthUseAnimation(), state.ageInTicks, state.id);
            } else {
                submitMouth(poseStack, collector, renderType, light, overlay, eyes);
            }
        }
        poseStack.popPose();
    }

    private void submitMouthOnly(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, RenderType renderType, boolean animationsEnabled, EyeSettings eyes) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        AnimationSettings animations = config.animationSettings();
        poseStack.pushPose();
        translateToFacePose(poseStack);
        int overlay = ReactionsClientConfig.get().cleanEyelidColor ? OverlayTexture.NO_OVERLAY : OverlayTexture.pack(0.0F, state.hasRedOverlay);
        if (animationsEnabled && animations.enabled(Animation.ADVANCEMENTS) && AdvancementMouthReaction.active(state.id)) {
            submitAdvancementMouth(poseStack, collector, renderType, light, overlay, eyes);
        } else {
            PlayerActionAnimationState.Snapshot actionState = PlayerActionAnimationState.snapshot(state.id);
            if (animationsEnabled && mouthUseAnimationEnabled(actionState.mouthUseAnimation(), animations)) {
                submitUseMouth(poseStack, collector, renderType, light, overlay, eyes, actionState.mouthUseAnimation(), state.ageInTicks, state.id);
            } else {
                submitMouth(poseStack, collector, renderType, light, overlay, eyes);
            }
        }
        poseStack.popPose();
    }

    public enum PreviewAnimation {
        BLINKING, IDLE_LOOKING, IDLE_LOOK_BLINKING, AFK, LOW_HEALTH,
        SLEEPING, SPYGLASS, SUN_SQUINT, DAMAGE, FALLING, LANDING, BLOCK_FOCUS,
        VEHICLE_LOOK, BOW_SQUINT, EYEBROWS, EATING, DRINKING, HORN, ADVANCEMENTS,
        MANUAL_CLOSING, MANUAL_SQUINTING, MANUAL_WIDENING, MANUAL_LOOKING, SKEPTICAL
    }

    // A detached GUI state never reads or writes the live player's animation timers.
    public static final class PreviewState extends AvatarRenderState {
        private final PreviewAnimation animation;

        public PreviewState(PreviewAnimation animation) {
            this.animation = animation;
        }

        private int phase() {
            return Math.floorMod((int) ageInTicks, 80);
        }

        private boolean is(PreviewAnimation animation) {
            return this.animation == animation && phase() < 60;
        }

        private boolean blinking() {
            return animation == PreviewAnimation.BLINKING && (phase() >= 12 && phase() < 16 || phase() >= 40 && phase() < 44);
        }

        private EyeLook horizontalLook() {
            return phase() < 30 ? EyeLook.LEFT : EyeLook.RIGHT;
        }

        private EyeLook blockFocus() {
            return is(PreviewAnimation.BLOCK_FOCUS) ? phase() < 30 ? EyeLook.DOWN : EyeLook.UP : EyeLook.CENTER;
        }

        private DamageEyeReaction damage(AnimationSettings animations) {
            return animations.enabled(Animation.DAMAGE) && is(PreviewAnimation.DAMAGE)
                ? phase() < 30 ? DamageEyeReaction.CLOSED : DamageEyeReaction.SCLERA : DamageEyeReaction.NONE;
        }

        private PlayerActionAnimationState.Snapshot actions() {
            PlayerActionAnimationState.MouthUseAnimation mouth = is(PreviewAnimation.EATING) ? PlayerActionAnimationState.MouthUseAnimation.EATING
                : is(PreviewAnimation.DRINKING) ? PlayerActionAnimationState.MouthUseAnimation.DRINKING
                : is(PreviewAnimation.HORN) ? PlayerActionAnimationState.MouthUseAnimation.WHISTLING : PlayerActionAnimationState.MouthUseAnimation.NONE;
            float yaw = is(PreviewAnimation.VEHICLE_LOOK) ? phase() < 30 ? -90.0F : 90.0F : 0.0F;
            boolean landing = animation == PreviewAnimation.LANDING && phase() >= 12 && phase() < 16;
            return new PlayerActionAnimationState.Snapshot(mouth, is(PreviewAnimation.FALLING), landing, yaw,
                is(PreviewAnimation.SUN_SQUINT), is(PreviewAnimation.AFK), is(PreviewAnimation.LOW_HEALTH));
        }

        private ReactionsClient.ManualEyeControl manualControl() {
            ReactionsClient.ManualEyeControl.Pose pose = ReactionsClient.ManualEyeControl.Pose.OPEN;
            if (is(PreviewAnimation.MANUAL_CLOSING)) {
                pose = phase() < 20 ? ReactionsClient.ManualEyeControl.Pose.CLOSE_BOTH
                    : phase() < 40 ? ReactionsClient.ManualEyeControl.Pose.CLOSE_RIGHT : ReactionsClient.ManualEyeControl.Pose.CLOSE_LEFT;
            } else if (is(PreviewAnimation.MANUAL_SQUINTING)) {
                pose = ReactionsClient.ManualEyeControl.Pose.SQUINT;
            } else if (is(PreviewAnimation.MANUAL_WIDENING)) {
                pose = ReactionsClient.ManualEyeControl.Pose.WIDEN;
            }
            int look = is(PreviewAnimation.MANUAL_LOOKING) ? phase() < 30 ? -1 : 1 : 0;
            int brow = is(PreviewAnimation.SKEPTICAL) ? phase() < 30 ? -1 : 1 : 0;
            return new ReactionsClient.ManualEyeControl(pose, look, brow);
        }
    }

    private static boolean mouthUseAnimationEnabled(PlayerActionAnimationState.MouthUseAnimation animation, AnimationSettings animations) {
        return switch (animation) {
            case NONE -> false;
            case EATING -> animations.enabled(Animation.EATING);
            case DRINKING -> animations.enabled(Animation.DRINKING);
            case WHISTLING -> animations.enabled(Animation.HORN);
        };
    }

    private void translateToFacePose(PoseStack poseStack) {
        PlayerModel model = getParentModel();
        if (EMFCompatibility.translateToReplacementHeadFace(model, poseStack)) {
            return;
        }
        if (EMFCompatibility.translateToHeadFace(model, poseStack)) {
            return;
        }

        model.head.translateAndRotate(poseStack);
    }

    private static void submitLayeredEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyelidColorX, int eyelidColorY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, ReactionsClientConfig.EyeSkinLayer eyelidColorSkinLayer, EyeExpression expression, EyeLook eyeLook, EyeSide side, boolean hurtSclera, int eyelidColor, boolean texturedEyelids) {
        if (eyeSkinLayer == ReactionsClientConfig.EyeSkinLayer.OUTER) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, OUTER_HEAD_LAYER_Z_OFFSET);
            if (expression == EyeExpression.CLOSED) {
                submitEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
                poseStack.popPose();
                return;
            }

            submitEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, ReactionsClientConfig.EyeSkinLayer.BASE, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
            poseStack.translate(0.0F, 0.0F, OUTER_EYE_LAYER_Z_OFFSET);
            submitEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
            poseStack.popPose();
            return;
        }

        submitEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
    }

    private static void submitEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyelidColorX, int eyelidColorY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, ReactionsClientConfig.EyeSkinLayer eyelidColorSkinLayer, EyeExpression expression, EyeLook eyeLook, EyeSide side, boolean hurtSclera, int eyelidColor, boolean texturedEyelids) {
        int clampedSkinX = clamp(skinX, (int) HEAD_FRONT_U, (int) (HEAD_FRONT_U + 8.0F) - eyeWidth);
        int clampedSkinY = clamp(skinY, (int) HEAD_FRONT_V, (int) (HEAD_FRONT_V + 8.0F) - eyeHeight);
        int sourceSkinX = ReactionsClientConfig.eyeSourceX(clampedSkinX, eyeSkinLayer);
        float dstX1 = clampedSkinX - HEAD_FRONT_U - 4.0F;
        float dstY1 = clampedSkinY - HEAD_FRONT_V - 8.0F;
        float dstY2 = dstY1 + eyeHeight;
        float dstX2 = dstX1 + eyeWidth;

        if (expression == EyeExpression.CLOSED) {
            submitEyelidTexture(poseStack, collector, renderType, light, overlay, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, eyeHeight, dstX1, dstY1, dstX2, dstY2, eyelidColor, texturedEyelids);
            return;
        }

        float skepticalLidOffset = eyeHeight == 1 ? 0.5F : SKEPTICAL_LID_OFFSET;
        if (expression == EyeExpression.RAISED_LID) {
            if (clampedSkinY > HEAD_FRONT_V) {
                submitEyelidTexture(poseStack, collector, renderType, light, overlay, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, 1, dstX1, dstY1 - skepticalLidOffset, dstX2, dstY1, eyelidColor, texturedEyelids);
            }
            expression = EyeExpression.OPEN;
        }

        if (expression == EyeExpression.OPEN && canUseBlockEyeAnimation(eyeWidth, eyeHeight)) {
            submitBlockEye(poseStack, collector, renderType, light, overlay, sourceSkinX, clampedSkinY, eyeWidth, eyeHeight, dstX1, dstY1, side, eyeLook, hurtSclera);
            return;
        }

        if (expression == EyeExpression.SQUINT || expression == EyeExpression.SOFT_SQUINT) {
            float visibleCoverage = expression == EyeExpression.SOFT_SQUINT ? 1.0F - skepticalLidOffset / eyeHeight : SQUINT_VISIBLE_EYE_COVERAGE;
            submitSquintEye(poseStack, collector, renderType, light, overlay, sourceSkinX, clampedSkinY, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, eyeHeight, dstX1, dstY1, dstY2, eyeLook, side, eyelidColor, texturedEyelids, visibleCoverage);
            return;
        }

        boolean mirrored = shouldMirrorEyeColumns(eyeLook, side);
        if (mirrored && expression != EyeExpression.CLOSED) {
            for (int column = 0; column < eyeWidth; column++) {
                int sourceX = sourceSkinX + eyeWidth - 1 - column;
                int sourceY = clampedSkinY;
                float columnDstX1 = dstX1 + column;
                float columnDstX2 = columnDstX1 + 1.0F;
                float u1 = sourceX / SKIN_SIZE;
                float v1 = sourceY / SKIN_SIZE;
                float u2 = (sourceX + 1) / SKIN_SIZE;
                float v2 = (sourceY + eyeHeight) / SKIN_SIZE;
                collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, columnDstX1, dstY1, columnDstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
            }
            return;
        }

        int sourceX = sourceSkinX;
        int sourceY = clampedSkinY;

        float u1 = sourceX / SKIN_SIZE;
        float v1 = sourceY / SKIN_SIZE;
        float u2 = (sourceX + eyeWidth) / SKIN_SIZE;
        float v2 = (sourceY + eyeHeight) / SKIN_SIZE;

        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
    }

    private static void submitLayeredEmissiveEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int skinX, int skinY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, EyeExpression expression, EyeLook eyeLook, EyeSide side, boolean hurtSclera, boolean fallingSurprise) {
        if (eyeSkinLayer == ReactionsClientConfig.EyeSkinLayer.OUTER && expression != EyeExpression.CLOSED) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, OUTER_HEAD_LAYER_Z_OFFSET);
            submitEmissiveEye(poseStack, collector, renderType, skinX, skinY, eyeWidth, eyeHeight, ReactionsClientConfig.EyeSkinLayer.BASE, expression, eyeLook, side, hurtSclera, fallingSurprise);
            poseStack.translate(0.0F, 0.0F, OUTER_EYE_LAYER_Z_OFFSET);
            submitEmissiveEye(poseStack, collector, renderType, skinX, skinY, eyeWidth, eyeHeight, eyeSkinLayer, expression, eyeLook, side, hurtSclera, fallingSurprise);
            poseStack.popPose();
            return;
        }

        submitEmissiveEye(poseStack, collector, renderType, skinX, skinY, eyeWidth, eyeHeight, eyeSkinLayer, expression, eyeLook, side, hurtSclera, fallingSurprise);
    }

    private static void submitEmissiveEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int skinX, int skinY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, EyeExpression expression, EyeLook eyeLook, EyeSide side, boolean hurtSclera, boolean fallingSurprise) {
        if (expression == EyeExpression.CLOSED) {
            return;
        }

        int clampedSkinX = clamp(skinX, (int) HEAD_FRONT_U, (int) (HEAD_FRONT_U + 8.0F) - eyeWidth);
        int clampedSkinY = clamp(skinY, (int) HEAD_FRONT_V, (int) (HEAD_FRONT_V + 8.0F) - eyeHeight);
        int sourceSkinX = ReactionsClientConfig.eyeSourceX(clampedSkinX, eyeSkinLayer);
        float dstX1 = clampedSkinX - HEAD_FRONT_U - 4.0F;
        float dstY1 = clampedSkinY - HEAD_FRONT_V - 8.0F;
        float dstY2 = dstY1 + eyeHeight;
        float dstX2 = dstX1 + eyeWidth;

        if (expression == EyeExpression.RAISED_LID) {
            expression = EyeExpression.OPEN;
        }

        if (expression == EyeExpression.OPEN && canUseBlockEyeAnimation(eyeWidth, eyeHeight)) {
            submitBlockEye(poseStack, collector, renderType, FULL_BRIGHT_LIGHT, OverlayTexture.NO_OVERLAY, sourceSkinX, clampedSkinY, eyeWidth, eyeHeight, dstX1, dstY1, side, eyeLook, hurtSclera);
            return;
        }

        if (expression == EyeExpression.SQUINT || expression == EyeExpression.SOFT_SQUINT) {
            float visibleCoverage = expression == EyeExpression.SOFT_SQUINT ? 1.0F - (eyeHeight == 1 ? 0.5F : SKEPTICAL_LID_OFFSET) / eyeHeight : SQUINT_VISIBLE_EYE_COVERAGE;
            submitSquintVisibleEye(poseStack, collector, renderType, FULL_BRIGHT_LIGHT, OverlayTexture.NO_OVERLAY, sourceSkinX, clampedSkinY, eyeWidth, eyeHeight, dstX1, dstY1, dstY2, eyeLook, side, visibleCoverage);
            return;
        }

        boolean mirrored = shouldMirrorEyeColumns(eyeLook, side);
        if (mirrored) {
            for (int column = 0; column < eyeWidth; column++) {
                int sourceX = sourceSkinX + eyeWidth - 1 - column;
                float columnDstX1 = dstX1 + column;
                float columnDstX2 = columnDstX1 + 1.0F;
                float u1 = sourceX / SKIN_SIZE;
                float v1 = clampedSkinY / SKIN_SIZE;
                float u2 = (sourceX + 1) / SKIN_SIZE;
                float v2 = (clampedSkinY + eyeHeight) / SKIN_SIZE;
                collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, columnDstX1, dstY1, columnDstX2, dstY2, u1, v1, u2, v2, FULL_BRIGHT_LIGHT, OverlayTexture.NO_OVERLAY, NORMAL_COLOR));
            }
            return;
        }

        float u1 = sourceSkinX / SKIN_SIZE;
        float v1 = clampedSkinY / SKIN_SIZE;
        float u2 = (sourceSkinX + eyeWidth) / SKIN_SIZE;
        float v2 = (clampedSkinY + eyeHeight) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, FULL_BRIGHT_LIGHT, OverlayTexture.NO_OVERLAY, NORMAL_COLOR));
    }

    private static void submitAnimatedEyebrow(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, EyeSettings eyes, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer layer, EyeExpression expression, boolean widened, boolean raisedManually) {
        float offset = raisedManually ? -1.0F : eyebrowVerticalOffset(expression, eyes.eyeWidth, eyes.eyeHeight, widened);
        if (offset == 0.0F || skinY < HEAD_FRONT_V + 2.0F) {
            return;
        }
        poseStack.pushPose();
        if (layer == ReactionsClientConfig.EyeSkinLayer.OUTER) {
            poseStack.translate(0.0F, 0.0F, OUTER_HEAD_LAYER_Z_OFFSET);
        }
        float x = skinX - HEAD_FRONT_U - 4.0F;
        float y = skinY - 1.0F - HEAD_FRONT_V - 8.0F;
        // Covers use the chosen main skin color, not each eye's eyelid color.
        boolean useRightColor = eyes.separateEyelidColors && eyes.rightEyelidIsMain;
        int colorX = useRightColor ? eyes.rightEyelidColorX : eyes.eyelidColorX;
        int colorY = useRightColor ? eyes.rightEyelidColorY : eyes.eyelidColorY;
        ReactionsClientConfig.EyeSkinLayer colorLayer = useRightColor ? eyes.rightEyelidColorSkinLayer : eyes.eyelidColorSkinLayer;
        // The widened sclera already covers the bottom of the original eyebrow row.
        float coverBottom = y + 1.0F - (widened ? HURT_SCLERA_EXTENSION : 0.0F);
        if (coverBottom > y) {
            int sourceX = ReactionsClientConfig.eyeSourceX(colorX, colorLayer);
            submitEyePiece(poseStack, collector, renderType, light, overlay, sourceX, clamp(colorY, 0, (int) SKIN_SIZE - 1), 1.0F, 1.0F, x, y, x + eyes.eyeWidth, coverBottom, NORMAL_COLOR);
        }
        submitEyebrowAboveEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyes.eyeWidth, layer, offset);
        poseStack.popPose();
    }

    private static void submitEyebrowAboveEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyebrowWidth, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, float dstYOffset) {
        int clampedWidth = ReactionsClientConfig.clampEyeWidth(eyebrowWidth);
        int baseSkinX = clamp(skinX, (int) HEAD_FRONT_U, (int) (HEAD_FRONT_U + 8.0F) - clampedWidth);
        int sourceX = ReactionsClientConfig.eyeSourceX(baseSkinX, eyeSkinLayer);
        int sourceY = clamp(skinY - 1, (int) HEAD_FRONT_V, (int) (HEAD_FRONT_V + 7.0F));
        float dstX1 = baseSkinX - HEAD_FRONT_U - 4.0F;
        float dstY1 = sourceY - HEAD_FRONT_V - 8.0F + dstYOffset;
        float dstX2 = dstX1 + clampedWidth;
        float dstY2 = dstY1 + 1.0F;
        float insetX = Math.min(EYE_UV_INSET, clampedWidth * 0.25F);
        float insetY = Math.min(EYE_UV_INSET, 0.25F);
        float u1 = (sourceX + insetX) / SKIN_SIZE;
        float v1 = (sourceY + insetY) / SKIN_SIZE;
        float u2 = (sourceX + clampedWidth - insetX) / SKIN_SIZE;
        float v2 = (sourceY + 1.0F - insetY) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> eyebrowQuad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
    }

    private static float eyebrowVerticalOffset(EyeExpression expression, int eyeWidth, int eyeHeight, boolean hurtSclera) {
        if (expression != EyeExpression.OPEN || !hurtSclera) {
            return 0.0F;
        }
        return canUseBlockEyeAnimation(eyeWidth, eyeHeight) ? -1.0F : 0.0F;
    }

    private record EyeSettings(int leftEyeX, int leftEyeY, int rightEyeX, int rightEyeY, boolean mouthEnabled, boolean eyebrowsEnabled, int leftMouthX, int leftMouthY, int rightMouthX, int rightMouthY, int eyelidColorX, int eyelidColorY, int eyeWidth, int eyeHeight, ReactionsClientConfig.DisabledEye disabledEye, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, ReactionsClientConfig.EyeSkinLayer leftEyeSkinLayer, ReactionsClientConfig.EyeSkinLayer rightEyeSkinLayer, ReactionsClientConfig.EyeSkinLayer mouthSkinLayer, ReactionsClientConfig.EyeSkinLayer eyelidColorSkinLayer, boolean separateEyelidColors, int rightEyelidColorX, int rightEyelidColorY, ReactionsClientConfig.EyeSkinLayer rightEyelidColorSkinLayer, boolean rightEyelidIsMain) {
        private static EyeSettings local(ReactionsClientConfig config) {
            return new EyeSettings(config.leftEyeX, config.leftEyeY, config.rightEyeX, config.rightEyeY, config.showMouth, config.showEyebrows, config.leftMouthX, config.leftMouthY, config.rightMouthX, config.rightMouthY, config.eyelidColorX, config.eyelidColorY, config.eyeWidth, config.eyeHeight, config.disabledEye, config.eyeSkinLayer, config.leftEyeSkinLayer, config.rightEyeSkinLayer, config.mouthSkinLayer, config.eyelidColorSkinLayer, config.separateEyelidColors, config.rightEyelidColorX, config.rightEyelidColorY, config.rightEyelidColorSkinLayer, config.rightEyelidIsMain);
        }

        private static EyeSettings remote(RemoteEyeConfig config) {
            return new EyeSettings(config.leftEyeX(), config.leftEyeY(), config.rightEyeX(), config.rightEyeY(), config.mouthEnabled(), config.eyebrowsEnabled(), config.leftMouthX(), config.leftMouthY(), config.rightMouthX(), config.rightMouthY(), config.eyelidColorX(), config.eyelidColorY(), config.eyeWidth(), config.eyeHeight(), config.disabledEye(), config.eyeSkinLayer(), config.leftEyeSkinLayer(), config.rightEyeSkinLayer(), config.mouthSkinLayer(), config.eyelidColorSkinLayer(), config.separateEyelidColors(), config.rightEyelidColorX(), config.rightEyelidColorY(), config.rightEyelidColorSkinLayer(), config.rightEyelidIsMain());
        }

        private static EyeSettings override(ReactionsClientConfig.PlayerOverride config) {
            return new EyeSettings(config.leftEyeX, config.leftEyeY, config.rightEyeX, config.rightEyeY, config.showMouth, config.showEyebrows, config.leftMouthX, config.leftMouthY, config.rightMouthX, config.rightMouthY, config.eyelidColorX, config.eyelidColorY, config.eyeWidth, config.eyeHeight, config.disabledEye, config.eyeSkinLayer, config.leftEyeSkinLayer, config.rightEyeSkinLayer, config.mouthSkinLayer, config.eyelidColorSkinLayer, config.separateEyelidColors, config.rightEyelidColorX, config.rightEyelidColorY, config.rightEyelidColorSkinLayer, config.rightEyelidIsMain);
        }

        private static EyeSettings defaults() {
            return DEFAULT_EYES;
        }
    }

    private record EyelidStyle(boolean cleanEyelidColor, boolean texturedEyelids, int eyelidTintIntensity) {
        private static EyelidStyle local(ReactionsClientConfig config) {
            return new EyelidStyle(config.cleanEyelidColor, config.texturedEyelids, config.eyelidTintIntensity);
        }

        private static EyelidStyle remote(RemoteEyeConfig config) {
            return new EyelidStyle(config.cleanEyelidColor(), config.texturedEyelids(), config.eyelidTintIntensity());
        }
    }

    private enum EyeExpression {
        OPEN,
        SQUINT,
        SOFT_SQUINT,
        RAISED_LID,
        CLOSED
    }

    private enum EyeLook {
        LEFT,
        CENTER,
        RIGHT,
        UP,
        DOWN
    }

    private enum DamageEyeReaction {
        NONE,
        SCLERA,
        CLOSED
    }

    private enum EyeSide {
        LEFT,
        RIGHT
    }

    private static final class FirstPersonCompatibility {
        private static final Method CAMERA_ENTITY = optionalMethod("dev.tr7zw.firstperson.access.LivingEntityRenderStateAccess", "isCameraEntity");
        private static final Method RENDERING_PLAYER = optionalMethod("dev.tr7zw.firstperson.api.FirstPersonAPI", "isRenderingPlayer");

        private static boolean hidesFace(AvatarRenderState state) {
            // The per-state flag survives deferred rendering and distinguishes GUI previews.
            if (CAMERA_ENTITY != null && CAMERA_ENTITY.getDeclaringClass().isInstance(state)) {
                try {
                    return Boolean.TRUE.equals(CAMERA_ENTITY.invoke(state));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
            }

            Minecraft minecraft = Minecraft.getInstance();
            if (RENDERING_PLAYER == null || minecraft.getCameraEntity() == null
                || minecraft.getCameraEntity().getId() != state.id) {
                return false;
            }
            try {
                return Boolean.TRUE.equals(RENDERING_PLAYER.invoke(null));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                return false;
            }
        }

        private static Method optionalMethod(String className, String methodName) {
            try {
                return Class.forName(className, false, PlayerEyeRenderLayer.class.getClassLoader()).getMethod(methodName);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                return null;
            }
        }
    }

    private static final class EMFCompatibility {
        private static final String EMF_MODEL_CLASS = "traben.entity_model_features.models.IEMFModel";
        private static final String EMF_CUSTOM_PART_CLASS = "traben.entity_model_features.models.parts.EMFModelPartCustom";

        private static Method isEmfModelMethod;
        private static Method rootModelMethod;
        private static Method allVanillaPartsMethod;
        private static Field nameField;
        private static Field idField;
        private static Field attachField;
        private static Field partToBeAttachedField;
        private static boolean methodsUnavailable;

        private static ModelPart headPart(Object root, ModelPart fallback) throws ReflectiveOperationException {
            Method partsMethod = allVanillaPartsMethod;
            if (partsMethod == null) {
                partsMethod = root.getClass().getMethod("getAllVanillaPartsEMF");
                allVanillaPartsMethod = partsMethod;
            }
            Object parts = partsMethod.invoke(root);
            if (!(parts instanceof Collection<?> collection)) {
                return fallback;
            }

            for (Object part : collection) {
                if (part instanceof ModelPart modelPart && "head".equals(partName(part))) {
                    return modelPart;
                }
            }
            return fallback;
        }

        private static boolean translateToReplacementHeadFace(PlayerModel model, PoseStack poseStack) {
            try {
                ModelPart rootPart = rootPart(model);
                if (rootPart == null) {
                    return false;
                }

                ModelPart headPart = headPart(rootPart, null);
                if (headPart == null) {
                    return false;
                }

                FaceAnchor faceAnchor = replacementHeadFaceAnchor(headPart);
                if (faceAnchor == null) {
                    return false;
                }

                rootPart.translateAndRotate(poseStack);
                headPart.translateAndRotate(poseStack);
                for (ModelPart part : faceAnchor.path()) {
                    part.translateAndRotate(poseStack);
                }
                faceAnchor.bounds().applyToVanillaFace(poseStack);
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
            return false;
        }

        private static boolean translateToHeadFace(PlayerModel model, PoseStack poseStack) {
            try {
                ModelPart rootPart = rootPart(model);
                if (rootPart == null) {
                    return false;
                }

                ModelPart headPart = headPart(rootPart, null);
                if (headPart == null) {
                    return false;
                }

                rootPart.translateAndRotate(poseStack);
                headPart.translateAndRotate(poseStack);
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
            return false;
        }

        private static ModelPart rootPart(PlayerModel model) throws ReflectiveOperationException {
            Object root = rootModel(model);
            return root instanceof ModelPart modelPart ? modelPart : null;
        }

        private static FaceAnchor replacementHeadFaceAnchor(ModelPart headPart) throws ReflectiveOperationException {
            Map<?, ?> children = ((ModelPartAccessor) (Object) headPart).reactions$children();
            if (children == null || children.isEmpty()) {
                return null;
            }

            FaceAnchor best = null;
            for (Object child : children.values()) {
                if (!(child instanceof ModelPart modelPart) || !isReplacementHeadChild(child)) {
                    continue;
                }

                FaceAnchor anchor = FaceAnchor.find(modelPart);
                if (anchor == null && "head".equals(customPartId(child))) {
                    anchor = FaceAnchor.virtualHead(modelPart);
                }
                best = FaceAnchor.better(best, anchor);
            }
            return best;
        }

        private static boolean isReplacementHeadChild(Object child) throws ReflectiveOperationException {
            Class<?> customPartClass;
            try {
                customPartClass = Class.forName(EMF_CUSTOM_PART_CLASS, false, child.getClass().getClassLoader());
            } catch (ClassNotFoundException ignored) {
                return false;
            }
            if (!customPartClass.isInstance(child)) {
                return false;
            }

            Field attach = attachField;
            if (attach == null) {
                attach = findField(customPartClass, "attach");
                attach.setAccessible(true);
                attachField = attach;
            }
            if (Boolean.TRUE.equals(attach.get(child))) {
                return false;
            }

            Field partToBeAttached = partToBeAttachedField;
            if (partToBeAttached == null) {
                partToBeAttached = findField(customPartClass, "partToBeAttached");
                partToBeAttached.setAccessible(true);
                partToBeAttachedField = partToBeAttached;
            }
            return "head".equals(partToBeAttached.get(child));
        }

        private static String customPartId(Object part) throws ReflectiveOperationException {
            Field field = idField;
            if (field == null) {
                field = findField(part.getClass(), "id");
                field.setAccessible(true);
                idField = field;
            }
            Object value = field.get(part);
            return value instanceof String id ? id : null;
        }

        private static Object rootModel(PlayerModel model) throws ReflectiveOperationException {
            if (methodsUnavailable) {
                return null;
            }

            Class<?> emfModelClass;
            try {
                emfModelClass = Class.forName(EMF_MODEL_CLASS, false, model.getClass().getClassLoader());
            } catch (ClassNotFoundException ignored) {
                methodsUnavailable = true;
                return null;
            }
            if (!emfModelClass.isInstance(model)) {
                return null;
            }

            Method isMethod = isEmfModelMethod;
            if (isMethod == null) {
                isMethod = emfModelClass.getMethod("emf$isEMFModel");
                isEmfModelMethod = isMethod;
            }
            if (!Boolean.TRUE.equals(isMethod.invoke(model))) {
                return null;
            }

            Method rootMethod = rootModelMethod;
            if (rootMethod == null) {
                rootMethod = emfModelClass.getMethod("emf$getEMFRootModel");
                rootModelMethod = rootMethod;
            }
            return rootMethod.invoke(model);
        }

        private static String partName(Object part) throws ReflectiveOperationException {
            Field field = nameField;
            if (field == null) {
                field = findField(part.getClass(), "name");
                field.setAccessible(true);
                nameField = field;
            }
            Object value = field.get(part);
            return value instanceof String name ? name : null;
        }

        private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
            Class<?> current = type;
            while (current != null) {
                try {
                    return current.getDeclaredField(name);
                } catch (NoSuchFieldException ignored) {
                    current = current.getSuperclass();
                }
            }
            throw new NoSuchFieldException(name);
        }

        private record FaceAnchor(List<ModelPart> path, FaceBounds bounds, float score) {
            private static FaceAnchor find(ModelPart root) {
                return find(root, new ArrayList<>(), 0);
            }

            private static FaceAnchor virtualHead(ModelPart root) {
                return new FaceAnchor(List.of(root), FaceBounds.VIRTUAL_HEAD, 100.0F);
            }

            private static FaceAnchor find(ModelPart part, List<ModelPart> path, int depth) {
                path.add(part);
                FaceAnchor best = null;

                List<ModelPart.Cube> cubes = ((ModelPartAccessor) (Object) part).reactions$cubes();
                if (cubes != null) {
                    for (ModelPart.Cube cube : cubes) {
                        FaceBounds bounds = FaceBounds.fromNorthFace(cube);
                        if (bounds != null) {
                            best = better(best, new FaceAnchor(List.copyOf(path), bounds, bounds.score(depth)));
                        }
                    }
                }

                Map<?, ?> children = ((ModelPartAccessor) (Object) part).reactions$children();
                if (children != null) {
                    for (Object child : children.values()) {
                        if (child instanceof ModelPart childPart) {
                            best = better(best, find(childPart, path, depth + 1));
                        }
                    }
                }

                path.remove(path.size() - 1);
                return best;
            }

            private static FaceAnchor better(FaceAnchor current, FaceAnchor candidate) {
                if (candidate == null) {
                    return current;
                }
                return current == null || candidate.score < current.score ? candidate : current;
            }
        }

        private record FaceBounds(float minX, float minY, float minZ, float maxX, float maxY) {
            private static FaceBounds fromNorthFace(ModelPart.Cube cube) {
                float minX = Math.min(cube.minX, cube.maxX);
                float minY = Math.min(cube.minY, cube.maxY);
                float minZ = Math.min(cube.minZ, cube.maxZ);
                float maxX = Math.max(cube.minX, cube.maxX);
                float maxY = Math.max(cube.minY, cube.maxY);
                float width = maxX - minX;
                float height = maxY - minY;
                if (width < 4.0F || height < 4.0F) {
                    return null;
                }
                return new FaceBounds(minX, minY, minZ, maxX, maxY);
            }

            private float score(int depth) {
                float width = maxX - minX;
                float height = maxY - minY;
                float centerX = (minX + maxX) * 0.5F;
                float centerY = (minY + maxY) * 0.5F;
                return Math.abs(width - 8.0F) * 4.0F
                    + Math.abs(height - 8.0F) * 4.0F
                    + Math.abs(centerX) * 1.5F
                    + Math.abs(centerY + 4.0F) * 1.5F
                    + Math.max(0.0F, 6.0F - width) * 8.0F
                    + Math.max(0.0F, 6.0F - height) * 8.0F
                    + depth * 0.25F;
            }

            private void applyToVanillaFace(PoseStack poseStack) {
                float xScale = Math.max((maxX - minX) / 8.0F, 1.0E-4F);
                float yScale = Math.max((maxY - minY) / 8.0F, 1.0E-4F);
                float xOffset = minX + 4.0F * xScale;
                float yOffset = minY + 8.0F * yScale;
                float zOffset = minZ + 4.0F;
                poseStack.translate(xOffset / 16.0F, yOffset / 16.0F, zOffset / 16.0F);
                poseStack.scale(xScale, yScale, 1.0F);
            }

            private static final FaceBounds VIRTUAL_HEAD = new FaceBounds(-4.0F, -32.0F, -4.0F, 4.0F, -24.0F);
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        vertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        vertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        vertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        vertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.addVertex(pose, x / 16.0F, y / 16.0F, HEAD_FACE_Z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static void pupilQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        pupilVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        pupilVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        pupilVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        pupilVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void pupilVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.addVertex(pose, x / 16.0F, y / 16.0F, PUPIL_FACE_Z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static void eyebrowQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        eyebrowVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        eyebrowVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        eyebrowVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        eyebrowVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void eyebrowVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.addVertex(pose, x / 16.0F, y / 16.0F, EYEBROW_FACE_Z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static void submitMouth(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, EyeSettings eyes) {
        float dstX1 = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float dstY1 = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, dstX1, dstY1, dstX1 + 1.0F, dstY1 + 1.0F);
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, dstX1 + 1.0F, dstY1, dstX1 + 2.0F, dstY1 + 1.0F);
    }

    private static void submitAdvancementMouth(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, EyeSettings eyes) {
        float coverX = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float coverY = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthCover(poseStack, collector, renderType, light, overlay, eyes, coverX, coverY, 2.0F, 1.0F);

        float centerX = ((eyes.leftMouthX + 0.5F) + (eyes.rightMouthX + 0.5F)) * 0.5F;
        float centerY = ((eyes.leftMouthY + 0.5F) + (eyes.rightMouthY + 0.5F)) * 0.5F;
        float width = 1.25F;
        float height = 1.25F;
        float dstX1 = centerX - HEAD_FRONT_U - 4.0F - width * 0.5F;
        float dstY1 = centerY - HEAD_FRONT_V - 8.0F - 0.5F - ADVANCEMENT_MOUTH_TOP_EXTENSION;
        float splitX = dstX1 + width * 0.5F;
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, 1.25F, dstX1, dstY1, splitX, dstY1 + height + ADVANCEMENT_MOUTH_TOP_EXTENSION);
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, 1.25F, splitX, dstY1, dstX1 + width, dstY1 + height + ADVANCEMENT_MOUTH_TOP_EXTENSION);
    }

    private static void submitUseMouth(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, EyeSettings eyes, PlayerActionAnimationState.MouthUseAnimation animation, float ageInTicks, int entityId) {
        float coverX = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float coverY = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthCover(poseStack, collector, renderType, light, overlay, eyes, coverX, coverY, 2.0F, 1.0F);

        float width;
        float height;
        float offsetTicks = ageInTicks + seededOffset(entityId, 41, 6);
        if (animation == PlayerActionAnimationState.MouthUseAnimation.WHISTLING) {
            width = 1.0F;
            height = 1.0F;
        } else if (animation == PlayerActionAnimationState.MouthUseAnimation.EATING) {
            int frame = Math.floorMod((int) offsetTicks / EATING_STOP_MOTION_STEP_TICKS, EATING_STOP_MOTION_FRAMES.length);
            width = EATING_STOP_MOTION_FRAMES[frame][0];
            height = EATING_STOP_MOTION_FRAMES[frame][1];
        } else {
            int frame = Math.floorMod((int) offsetTicks / DRINKING_STOP_MOTION_STEP_TICKS, DRINKING_STOP_MOTION_FRAMES.length);
            width = DRINKING_STOP_MOTION_FRAMES[frame][0];
            height = DRINKING_STOP_MOTION_FRAMES[frame][1];
        }
        float centerX = ((eyes.leftMouthX + 0.5F) + (eyes.rightMouthX + 0.5F)) * 0.5F;
        float dstX1 = centerX - HEAD_FRONT_U - 4.0F - width * 0.5F;
        float dstY1 = coverY + 0.05F;
        float splitX = dstX1 + width * 0.5F;
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, 1.0F, dstX1, dstY1, splitX, dstY1 + height);
        submitMouthPixel(poseStack, collector, renderType, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, 1.0F, splitX, dstY1, dstX1 + width, dstY1 + height);
    }

    private static void submitMouthCover(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, EyeSettings eyes, float dstX1, float dstY1, float width, float height) {
        int sourceX = ReactionsClientConfig.eyeSourceX(eyes.leftMouthX - 1, eyes.mouthSkinLayer);
        int sourceY = clamp(eyes.leftMouthY, 0, (int) SKIN_SIZE - 1);
        float u1 = (sourceX + MOUTH_UV_INSET) / SKIN_SIZE;
        float v1 = (sourceY + MOUTH_UV_INSET) / SKIN_SIZE;
        float u2 = (sourceX + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        float v2 = (sourceY + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> mouthCoverQuad(vertexConsumer, pose, dstX1, dstY1, dstX1 + width, dstY1 + height, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
    }

    private static void submitMouthPixel(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer skinLayer, float dstX1, float dstY1, float dstX2, float dstY2) {
        submitMouthPixel(poseStack, collector, renderType, light, overlay, skinX, skinY, skinLayer, 1.0F, dstX1, dstY1, dstX2, dstY2);
    }

    private static void submitMouthPixel(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer skinLayer, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2) {
        int sourceX = ReactionsClientConfig.eyeSourceX(skinX, skinLayer);
        int sourceY = clamp(skinY, 0, (int) SKIN_SIZE - 1);
        float clampedSourceHeight = Math.min(sourceHeight, SKIN_SIZE - sourceY);
        float u1 = (sourceX + MOUTH_UV_INSET) / SKIN_SIZE;
        float v1 = (sourceY + MOUTH_UV_INSET) / SKIN_SIZE;
        float u2 = (sourceX + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        float v2 = (sourceY + clampedSourceHeight - MOUTH_UV_INSET) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> mouthQuad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
    }

    private static void mouthQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        mouthVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        mouthVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        mouthVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        mouthVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void mouthCoverQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        mouthCoverVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        mouthCoverVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        mouthCoverVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        mouthCoverVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void mouthVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.addVertex(pose, x / 16.0F, y / 16.0F, MOUTH_FACE_Z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static void mouthCoverVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.addVertex(pose, x / 16.0F, y / 16.0F, MOUTH_COVER_FACE_Z)
            .setColor(color)
            .setUv(u, v)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static boolean canUseBlockEyeAnimation(int eyeWidth, int eyeHeight) {
        return eyeWidth == 2 && eyeHeight >= 1 && eyeHeight <= 3 || eyeWidth == 3 && eyeHeight >= 1 && eyeHeight <= 2;
    }

    private static void submitBlockEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyeWidth, int eyeHeight, float dstX1, float dstY1, EyeSide side, EyeLook eyeLook, boolean hurtSclera) {
        float eyeDstY1 = dstY1;
        float eyeDstY2 = dstY1 + eyeHeight;

        if (hurtSclera) {
            int externalColumn = externalScleraColumn(side, eyeWidth);
            // Gaze moves the pupil, not the source pixel used for the upper sclera strip.
            submitEyePiece(poseStack, collector, renderType, light, overlay, skinX + externalColumn, skinY, 1.0F, 1.0F, dstX1, eyeDstY1 - HURT_SCLERA_EXTENSION, dstX1 + eyeWidth, eyeDstY1, NORMAL_COLOR);
        }

        submitBlockEyeRow(poseStack, collector, renderType, light, overlay, skinX, skinY, eyeWidth, eyeHeight, eyeHeight, dstX1, eyeDstY1, eyeDstY2, side, eyeLook);
    }

    private static void submitBlockEyeRow(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, float sourceY, int eyeWidth, int eyeHeight, float sourceHeight, float dstX1, float dstY1, float dstY2, EyeSide side, EyeLook eyeLook) {
        int scleraSourceColumn = externalScleraColumn(side, eyeWidth);
        for (int column = 0; column < eyeWidth; column++) {
            submitEyePiece(poseStack, collector, renderType, light, overlay, skinX + scleraSourceColumn, sourceY, 1.0F, sourceHeight, dstX1 + column, dstY1, dstX1 + column + 1.0F, dstY2, NORMAL_COLOR);
        }

        int pupilWidth = pupilWidth(eyeWidth, eyeHeight, eyeLook);
        int pupilColumn = pupilDestinationColumn(side, eyeLook, eyeWidth, eyeHeight, pupilWidth);
        int pupilSourceColumn = internalPupilColumn(side, eyeWidth, eyeHeight, pupilWidth);
        float rowHeight = dstY2 - dstY1;
        if (eyeLook == EyeLook.UP || eyeLook == EyeLook.DOWN) {
            float verticalSclera = rowHeight * LOOK_DOWN_SCLERA_BOTTOM_COVERAGE;
            float visibleRowHeight = rowHeight - verticalSclera;
            float visibleSourceHeight = sourceHeight * visibleRowHeight / rowHeight;
            float pupilSourceY = eyeLook == EyeLook.UP ? sourceY + sourceHeight - visibleSourceHeight : sourceY;
            float pupilDstY1 = eyeLook == EyeLook.DOWN ? dstY1 + verticalSclera : dstY1;
            float pupilDstY2 = pupilDstY1 + visibleRowHeight;
            submitPupilPiece(poseStack, collector, renderType, light, overlay, skinX + pupilSourceColumn, pupilSourceY, pupilWidth, visibleSourceHeight, dstX1 + pupilColumn, pupilDstY1, dstX1 + pupilColumn + pupilWidth, pupilDstY2, NORMAL_COLOR);
            return;
        }

        submitPupilPiece(poseStack, collector, renderType, light, overlay, skinX + pupilSourceColumn, sourceY, pupilWidth, sourceHeight, dstX1 + pupilColumn, dstY1, dstX1 + pupilColumn + pupilWidth, dstY2, NORMAL_COLOR);
    }

    private static void submitEyePiece(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, float sourceX, float sourceY, float sourceWidth, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float insetX = Math.min(EYE_UV_INSET, sourceWidth * 0.25F);
        float insetY = Math.min(EYE_UV_INSET, sourceHeight * 0.25F);
        float u1 = (sourceX + insetX) / SKIN_SIZE;
        float v1 = (sourceY + insetY) / SKIN_SIZE;
        float u2 = (sourceX + sourceWidth - insetX) / SKIN_SIZE;
        float v2 = (sourceY + sourceHeight - insetY) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color));
    }

    private static void submitPupilPiece(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, float sourceX, float sourceY, float sourceWidth, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float insetX = Math.min(EYE_UV_INSET, sourceWidth * 0.25F);
        float insetY = Math.min(EYE_UV_INSET, sourceHeight * 0.25F);
        float u1 = (sourceX + insetX) / SKIN_SIZE;
        float v1 = (sourceY + insetY) / SKIN_SIZE;
        float u2 = (sourceX + sourceWidth - insetX) / SKIN_SIZE;
        float v2 = (sourceY + sourceHeight - insetY) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> pupilQuad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color));
    }

    private static void submitEyelidTexture(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int eyelidX, int eyelidY, ReactionsClientConfig.EyeSkinLayer eyelidSkinLayer, int tileColumns, int tileRows, float dstX1, float dstY1, float dstX2, float dstY2, int color, boolean texturedEyelids) {
        int sourceX = ReactionsClientConfig.eyeSourceX(eyelidX, eyelidSkinLayer);
        int sourceY = clamp(eyelidY, 0, (int) SKIN_SIZE - 1);
        int columns = Math.max(1, tileColumns);
        int rows = Math.max(1, tileRows);
        if (rows == 1) {
            submitStretchedEyelidPixel(poseStack, collector, renderType, light, overlay, sourceX, sourceY, dstX1, dstY1, dstX2, dstY2, color);
            return;
        }

        float tileWidth = (dstX2 - dstX1) / columns;
        float tileHeight = (dstY2 - dstY1) / rows;

        for (int row = 0; row < rows; row++) {
            float tileDstY1 = dstY1 + row * tileHeight;
            float tileDstY2 = row == rows - 1 ? dstY2 : tileDstY1 + tileHeight;
            for (int column = 0; column < columns; column++) {
                int tileColor = eyelidTileColor(color, row, rows, column, columns, texturedEyelids);
                float tileDstX1 = dstX1 + column * tileWidth;
                float tileDstX2 = column == columns - 1 ? dstX2 : tileDstX1 + tileWidth;
                submitEyePiece(poseStack, collector, renderType, light, overlay, sourceX, sourceY, 1.0F, 1.0F, tileDstX1, tileDstY1, tileDstX2, tileDstY2, tileColor);
            }
        }
    }

    private static void submitStretchedEyelidPixel(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int sourceX, int sourceY, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float u1 = sourceX / SKIN_SIZE;
        float v1 = sourceY / SKIN_SIZE;
        float u2 = (sourceX + 1) / SKIN_SIZE;
        float v2 = (sourceY + 1) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color));
    }

    private static int eyelidColor(boolean cleanEyelidColor, int tintIntensity, int eyeHeight) {
        if (cleanEyelidColor) {
            return NORMAL_COLOR;
        }
        int targetColor = eyeHeight > 1 ? LARGE_EYELID_DARKEN_COLOR : EYELID_DARKEN_COLOR;
        float intensity = clamp(tintIntensity, 0, 100) / 100.0F;
        int red = Math.round(255 + (((targetColor >>> 16) & 0xFF) - 255) * intensity);
        int green = Math.round(255 + (((targetColor >>> 8) & 0xFF) - 255) * intensity);
        int blue = Math.round(255 + ((targetColor & 0xFF) - 255) * intensity);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int eyelidTileColor(int color, int row, int rows, int column, int columns, boolean texturedEyelids) {
        if (color == NORMAL_COLOR || !texturedEyelids) {
            return color;
        }
        float rowFactor = 1.0F;
        if (rows > 1) {
            float rowProgress = row / (float) (rows - 1);
            rowFactor = EYELID_TOP_SUBTLE_DARK_FACTOR + (1.0F - EYELID_TOP_SUBTLE_DARK_FACTOR) * rowProgress;
        }
        float columnFactor = 1.0F;
        if (columns > 1) {
            float columnProgress = column / (float) (columns - 1);
            columnFactor += (0.5F - Math.abs(columnProgress - 0.5F)) * EYELID_COLUMN_SHADE_RANGE;
            columnFactor -= columnProgress * EYELID_COLUMN_SHADE_RANGE * 0.5F;
        }
        return multiplyColor(color, rowFactor * columnFactor);
    }

    private static int multiplyColor(int color, float factor) {
        int alpha = color & 0xFF000000;
        int red = clamp(Math.round(((color >>> 16) & 0xFF) * factor), 0, 255);
        int green = clamp(Math.round(((color >>> 8) & 0xFF) * factor), 0, 255);
        int blue = clamp(Math.round((color & 0xFF) * factor), 0, 255);
        return alpha | red << 16 | green << 8 | blue;
    }

    private static int pupilWidth(int eyeWidth, int eyeHeight, EyeLook eyeLook) {
        if (eyeWidth == 3 && eyeHeight == 1) {
            return 1;
        }
        if (eyeWidth == 3 && eyeHeight == 2 && eyeLook != EyeLook.CENTER) {
            return 1;
        }
        return Math.max(1, eyeWidth - 1);
    }

    private static int internalPupilColumn(EyeSide side, int eyeWidth, int eyeHeight, int pupilWidth) {
        if (eyeWidth == 3 && eyeHeight == 1) {
            return 1;
        }
        if (eyeWidth == 3 && eyeHeight == 2 && pupilWidth == 1) {
            return side == EyeSide.LEFT ? eyeWidth - 1 : 0;
        }
        return side == EyeSide.LEFT ? eyeWidth - pupilWidth : 0;
    }

    private static int externalScleraColumn(EyeSide side, int eyeWidth) {
        return side == EyeSide.LEFT ? 0 : eyeWidth - 1;
    }

    private static int pupilDestinationColumn(EyeSide side, EyeLook eyeLook, int eyeWidth, int eyeHeight, int pupilWidth) {
        if (eyeLook == EyeLook.LEFT) {
            return 0;
        }
        if (eyeLook == EyeLook.RIGHT) {
            return eyeWidth - pupilWidth;
        }
        return internalPupilColumn(side, eyeWidth, eyeHeight, pupilWidth);
    }

    private static boolean shouldMirrorEyeColumns(EyeLook eyeLook, EyeSide side) {
        return eyeLook == EyeLook.LEFT && side == EyeSide.LEFT || eyeLook == EyeLook.RIGHT && side == EyeSide.RIGHT;
    }

    private static void submitSquintEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyelidX, int eyelidY, ReactionsClientConfig.EyeSkinLayer eyelidSkinLayer, int eyeWidth, int eyeHeight, float dstX1, float dstY1, float dstY2, EyeLook eyeLook, EyeSide side, int eyelidColor, boolean texturedEyelids, float visibleEyeCoverage) {
        float visibleHeight = Math.max(0.333F, (dstY2 - dstY1) * visibleEyeCoverage);
        float splitY = Math.max(dstY1, dstY2 - visibleHeight);
        float dstX2 = dstX1 + eyeWidth;
        int eyelidSourceHeight = Math.max(1, Math.round(splitY - dstY1));
        submitEyelidTexture(poseStack, collector, renderType, light, overlay, eyelidX, eyelidY, eyelidSkinLayer, eyeWidth, eyelidSourceHeight, dstX1, dstY1, dstX2, splitY, eyelidColor, texturedEyelids);
        submitSquintVisibleEye(poseStack, collector, renderType, light, overlay, skinX, skinY, eyeWidth, eyeHeight, dstX1, dstY1, dstY2, eyeLook, side, visibleEyeCoverage);
    }

    private static void submitSquintVisibleEye(PoseStack poseStack, SubmitNodeCollector collector, RenderType renderType, int light, int overlay, int skinX, int skinY, int eyeWidth, int eyeHeight, float dstX1, float dstY1, float dstY2, EyeLook eyeLook, EyeSide side, float visibleEyeCoverage) {
        float visibleHeight = Math.max(0.333F, (dstY2 - dstY1) * visibleEyeCoverage);
        float splitY = Math.max(dstY1, dstY2 - visibleHeight);
        float dstX2 = dstX1 + eyeWidth;
        float sourceVisibleHeight = eyeHeight * visibleEyeCoverage;
        float sourceY1 = skinY + eyeHeight - sourceVisibleHeight;
        if (canUseBlockEyeAnimation(eyeWidth, eyeHeight)) {
            submitBlockEyeRow(poseStack, collector, renderType, light, overlay, skinX, sourceY1, eyeWidth, eyeHeight, sourceVisibleHeight, dstX1, splitY, dstY2, side, eyeLook);
            return;
        }

        boolean mirrored = shouldMirrorEyeColumns(eyeLook, side);
        if (mirrored) {
            for (int column = 0; column < eyeWidth; column++) {
                int sourceX = skinX + eyeWidth - 1 - column;
                float columnDstX1 = dstX1 + column;
                float columnDstX2 = columnDstX1 + 1.0F;
                float u1 = sourceX / SKIN_SIZE;
                float v1 = sourceY1 / SKIN_SIZE;
                float u2 = (sourceX + 1) / SKIN_SIZE;
                float v2 = (skinY + eyeHeight) / SKIN_SIZE;
                collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, columnDstX1, splitY, columnDstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
            }
            return;
        }

        float u1 = skinX / SKIN_SIZE;
        float v1 = sourceY1 / SKIN_SIZE;
        float u2 = (skinX + eyeWidth) / SKIN_SIZE;
        float v2 = (skinY + eyeHeight) / SKIN_SIZE;
        collector.submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> quad(vertexConsumer, pose, dstX1, splitY, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR));
    }

    private static DamageEyeReaction damageReaction(int entityId, boolean hurt, float ageInTicks) {
        if (!hurt) {
            DAMAGE_REACTIONS.remove(entityId);
            return DamageEyeReaction.NONE;
        }

        return DAMAGE_REACTIONS.computeIfAbsent(entityId, id -> chooseDamageReaction(id, ageInTicks));
    }

    private static DamageEyeReaction chooseDamageReaction(int entityId, float ageInTicks) {
        DamageEyeReaction reaction = randomDamageReaction(entityId, ageInTicks);
        DamageEyeReaction lastReaction = LAST_DAMAGE_REACTIONS.get(entityId);
        int streak = DAMAGE_REACTION_STREAKS.getOrDefault(entityId, 0);
        if (reaction != DamageEyeReaction.NONE && reaction == lastReaction && streak >= 2) {
            reaction = oppositeDamageReaction(reaction);
        }

        if (reaction == DamageEyeReaction.NONE) {
            DAMAGE_REACTION_STREAKS.put(entityId, 0);
        } else if (reaction == lastReaction) {
            DAMAGE_REACTION_STREAKS.put(entityId, streak + 1);
        } else {
            DAMAGE_REACTION_STREAKS.put(entityId, 1);
        }
        LAST_DAMAGE_REACTIONS.put(entityId, reaction);
        return reaction;
    }

    private static DamageEyeReaction randomDamageReaction(int entityId, float ageInTicks) {
        int roll = seededOffset(entityId, (int) ageInTicks + 97, 100);
        if (roll < 48) {
            return DamageEyeReaction.CLOSED;
        }
        if (roll < 96) {
            return DamageEyeReaction.SCLERA;
        }
        return DamageEyeReaction.NONE;
    }

    private static DamageEyeReaction oppositeDamageReaction(DamageEyeReaction reaction) {
        return reaction == DamageEyeReaction.CLOSED ? DamageEyeReaction.SCLERA : DamageEyeReaction.CLOSED;
    }

    private static EyeExpression eyeExpression(boolean sleeping, boolean animationsEnabled, boolean blinking, boolean spyglassClosed, boolean squinting) {
        if (sleeping || animationsEnabled && (blinking || spyglassClosed)) {
            return EyeExpression.CLOSED;
        }
        if (animationsEnabled && squinting) {
            return EyeExpression.SQUINT;
        }
        return EyeExpression.OPEN;
    }

    private static EyeExpression manualExpression(ReactionsClient.ManualEyeControl control) {
        if (control.closesEyes()) {
            return EyeExpression.CLOSED;
        }
        if (control.squintsEyes()) {
            return EyeExpression.SQUINT;
        }
        return null;
    }

    private static EyeLook manualEyeLook(ReactionsClient.ManualEyeControl control) {
        if (control.looksLeft()) {
            return EyeLook.LEFT;
        }
        if (control.looksRight()) {
            return EyeLook.RIGHT;
        }
        return EyeLook.CENTER;
    }

    private static boolean isBlinking(AvatarRenderState state, AnimationSettings animations) {
        int baseInterval = animations.blinkIntervalTicks();
        int randomWindow = Math.max(20, baseInterval / 2);
        int blinkIndex = Math.max(0, (int) state.ageInTicks / baseInterval);
        int interval = baseInterval + seededOffset(state.id, blinkIndex, randomWindow);
        int phase = Math.floorMod((int) state.ageInTicks + seededOffset(state.id, blinkIndex + 31, randomWindow), interval);
        return phase < animations.blinkDurationTicks();
    }

    private static boolean isAfkBlinking(AvatarRenderState state) {
        if (state instanceof PreviewState preview) {
            return preview.phase() >= 20 && preview.phase() < 20 + AFK_BLINK_DURATION_TICKS;
        }
        int offset = seededOffset(state.id, 53, AFK_BLINK_INTERVAL_TICKS);
        int phase = Math.floorMod((int) state.ageInTicks - offset, AFK_BLINK_INTERVAL_TICKS);
        return phase < AFK_BLINK_DURATION_TICKS;
    }

    private static HumanoidArm spyglassUseArm(AvatarRenderState state) {
        if (!state.isUsingItem || state.useItemHand == null || state.mainArm == null) {
            return null;
        }

        HumanoidArm useArm = state.useItemHand == InteractionHand.MAIN_HAND ? state.mainArm : state.mainArm.getOpposite();
        ItemStack useStack = state.getUseItemStackForArm(useArm);
        if (useStack.is(Items.SPYGLASS)) {
            return useArm;
        }

        if (state.rightHandItemStack.is(Items.SPYGLASS) && state.ticksUsingItem(HumanoidArm.RIGHT) > 0.0F) {
            return HumanoidArm.RIGHT;
        }
        if (state.leftHandItemStack.is(Items.SPYGLASS) && state.ticksUsingItem(HumanoidArm.LEFT) > 0.0F) {
            return HumanoidArm.LEFT;
        }
        return null;
    }

    private static HumanoidArm bowUseArm(AvatarRenderState state) {
        if (!state.isUsingItem || state.useItemHand == null || state.mainArm == null) {
            return null;
        }

        HumanoidArm useArm = state.useItemHand == InteractionHand.MAIN_HAND ? state.mainArm : state.mainArm.getOpposite();
        ItemStack useStack = state.getUseItemStackForArm(useArm);
        if (useStack.is(Items.BOW)) {
            return useArm;
        }

        if (state.rightHandItemStack.is(Items.BOW) && state.ticksUsingItem(HumanoidArm.RIGHT) > 0.0F) {
            return HumanoidArm.RIGHT;
        }
        if (state.leftHandItemStack.is(Items.BOW) && state.ticksUsingItem(HumanoidArm.LEFT) > 0.0F) {
            return HumanoidArm.LEFT;
        }
        return null;
    }

    private static boolean isBowFullyDrawn(AvatarRenderState state, HumanoidArm bowArm) {
        return bowArm != null && state.ticksUsingItem(bowArm) >= BOW_FULL_CHARGE_TICKS;
    }

    private static int seededOffset(int entityId, int index, int maxExclusive) {
        int value = entityId * 73428767 ^ index * 912931;
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        value ^= value >>> 16;
        return Math.floorMod(value, maxExclusive);
    }

    private static IdleEyeAnimation idleEyeAnimation(AvatarRenderState state, int blinkTicks) {
        if (state.walkAnimationSpeed > 0.01F) {
            IDLE_STARTED_AT.remove(state.id);
            return IdleEyeAnimation.NONE;
        }

        float idleStartedAt = IDLE_STARTED_AT.computeIfAbsent(state.id, id -> state.ageInTicks);
        int idleTicks = (int) (state.ageInTicks - idleStartedAt);
        int cycleLength = IDLE_LOOK_CYCLE_TICKS + blinkTicks * 3;
        int cycleTick = Math.floorMod(idleTicks, cycleLength);
        return idleLookFrame(cycleTick - IDLE_LOOK_DELAY_TICKS, blinkTicks);
    }

    private static IdleEyeAnimation idleLookFrame(int phase, int blinkTicks) {
        int step = IDLE_LOOK_STEP_TICKS + blinkTicks;
        if (phase < 0 || phase >= step * 3) {
            return IdleEyeAnimation.NONE;
        }
        if (blinkTicks > 0) {
            int segment = phase / step;
            boolean blink = phase % step < blinkTicks;
            EyeLook look = blink ? EyeLook.CENTER : segment == 0 ? EyeLook.LEFT : segment == 1 ? EyeLook.RIGHT : EyeLook.CENTER;
            return new IdleEyeAnimation(look, blink, true);
        }
        if (phase < IDLE_LOOK_STEP_TICKS) {
            return new IdleEyeAnimation(EyeLook.LEFT, false, true);
        }
        if (phase < IDLE_LOOK_STEP_TICKS * 2) {
            return new IdleEyeAnimation(EyeLook.RIGHT, false, true);
        }
        return new IdleEyeAnimation(EyeLook.CENTER, false, true);
    }

    private record IdleEyeAnimation(EyeLook look, boolean blinking, boolean active) {
        private static final IdleEyeAnimation NONE = new IdleEyeAnimation(EyeLook.CENTER, false, false);
    }

    private static EyeLook mountedBackLook(PlayerActionAnimationState.Snapshot actionState) {
        float yawDelta = actionState.mountedYawDelta();
        if (yawDelta <= -MOUNTED_BACK_LOOK_THRESHOLD) {
            return EyeLook.RIGHT;
        }
        if (yawDelta >= MOUNTED_BACK_LOOK_THRESHOLD) {
            return EyeLook.LEFT;
        }
        return EyeLook.CENTER;
    }

    private static EyeLook blockFocusEye(int entityId, boolean isSelf) {
        int directFocus = isSelf ? BlockInteractionEyeFocus.localDirectFocusSignal() : ReactionsNetworking.remoteEyeFocus(entityId);
        if (directFocus == DIRECT_BLOCK_FOCUS_DOWN_SIGNAL) {
            return EyeLook.DOWN;
        }
        if (directFocus == DIRECT_BLOCK_FOCUS_UP_SIGNAL) {
            return EyeLook.UP;
        }

        float focus = isSelf ? BlockInteractionEyeFocus.localFocusAmount() : directFocus / 100.0F;
        if (focus <= -BLOCK_FOCUS_EYE_THRESHOLD) {
            return EyeLook.LEFT;
        }
        if (focus >= BLOCK_FOCUS_EYE_THRESHOLD) {
            return EyeLook.RIGHT;
        }
        return EyeLook.CENTER;
    }

    private static RenderType renderType(Identifier texture) {
        return RenderTypes.entityCutout(texture);
    }

    private static RenderType emissiveRenderType(Identifier texture) {
        Identifier emissiveTexture = emissiveTexture(texture);
        return emissiveTexture == null ? null : RenderTypes.entityTranslucentEmissive(emissiveTexture);
    }

    private static Identifier emissiveTexture(Identifier texture) {
        String path = texture.getPath();
        if (!path.endsWith(".png")) {
            return null;
        }

        Identifier emissiveTexture = Identifier.fromNamespaceAndPath(texture.getNamespace(), path.substring(0, path.length() - 4) + "_e.png");
        return Minecraft.getInstance().getResourceManager().getResource(emissiveTexture).isPresent() ? emissiveTexture : null;
    }

    private static String playerName(AvatarRenderState state) {
        return state.nameTag == null ? null : state.nameTag.getString();
    }

    private static boolean isDefaultPlayerSkin(Identifier texture) {
        String value = texture.toString();
        return value.equals("minecraft:textures/entity/player/wide/steve.png")
            || value.equals("minecraft:textures/entity/player/slim/alex.png")
            || value.startsWith("minecraft:textures/entity/player/wide/")
            || value.startsWith("minecraft:textures/entity/player/slim/");
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
