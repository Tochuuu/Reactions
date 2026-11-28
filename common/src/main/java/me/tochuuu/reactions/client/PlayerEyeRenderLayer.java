package me.tochuuu.reactions.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import me.tochuuu.reactions.mixin.ModelPartAccessor;
import me.tochuuu.reactions.client.ReactionsClientConfig.Animation;
import me.tochuuu.reactions.client.ReactionsClientConfig.AnimationSettings;
import me.tochuuu.reactions.network.ReactionsNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

@SuppressWarnings({"rawtypes", "unchecked"})
public final class PlayerEyeRenderLayer extends RenderLayer {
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
    private static final int AFK_DELAY_TICKS = 20 * 60;
    private static final float LOW_HEALTH_THRESHOLD = 6.0F;
    private static final Map<AbstractClientPlayer, ActivitySample> ACTIVITY = new WeakHashMap<>();
    private static final int DIRECT_BLOCK_FOCUS_DOWN_SIGNAL = 101;
    private static final int DIRECT_BLOCK_FOCUS_UP_SIGNAL = -101;
    private static final int BOW_FULL_CHARGE_TICKS = 20;
    private static final float SQUINT_VISIBLE_EYE_COVERAGE = 0.5F;
    private static final float SKEPTICAL_LID_OFFSET = 0.25F;
    private static final float HURT_SCLERA_EXTENSION = 0.5F;
    private static final float LOOK_DOWN_SCLERA_BOTTOM_COVERAGE = 0.16F;
    private static final float BLOCK_FOCUS_EYE_THRESHOLD = 0.25F;
    private static final float MOUNTED_BACK_LOOK_THRESHOLD = 75.0F;
    private static final float FALL_SURPRISE_DISTANCE = 3.0F;
    private static final float VISIBLE_FALL_SURPRISE_DISTANCE = 1.2F;
    private static final double FALL_SURPRISE_SPEED = -0.35D;
    private static final int FALL_SURPRISE_MIN_TICKS = 30;
    private static final int LANDING_BLINK_TICKS = 7;
    private static final double SUN_SQUINT_ENTER_DOT = Math.cos(Math.toRadians(12.0D));
    private static final double SUN_SQUINT_EXIT_DOT = Math.cos(Math.toRadians(15.0D));
    private static final double SUN_VISIBILITY_DISTANCE = 256.0D;
    private static final Map<AbstractClientPlayer, SunVisibilitySample> SUN_VISIBILITY = new WeakHashMap<>();
    private static final EyeSettings DEFAULT_EYES = new EyeSettings(9, 12, 13, 12, false, false, 11, 14, 12, 14, 10, 11, 2, 1, ReactionsClientConfig.DisabledEye.NONE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, ReactionsClientConfig.EyeSkinLayer.BASE, false, 10, 11, ReactionsClientConfig.EyeSkinLayer.BASE, false);
    private static final java.util.Map<Integer, Float> IDLE_STARTED_AT = new java.util.HashMap<>();
    private static final java.util.Map<Integer, DamageEyeReaction> DAMAGE_REACTIONS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, DamageEyeReaction> LAST_DAMAGE_REACTIONS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> DAMAGE_REACTION_STREAKS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Float> FALL_DISTANCE_PEAKS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Float> VISIBLE_FALL_DISTANCE_PEAKS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Double> LAST_VISIBLE_Y = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Double> VISIBLE_VERTICAL_SPEEDS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> FALL_SAMPLE_TICKS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> FALL_STARTED_AT = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Float> LANDING_BLINK_UNTIL = new java.util.HashMap<>();

    public PlayerEyeRenderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int light, Entity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }

        ReactionsClientConfig config = ReactionsClientConfig.get();
        if (!config.enabled || player.isInvisible()
            || !((PlayerModel) getParentModel()).head.visible || FirstPersonCompatibility.hidesFace(player)) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        boolean isSelf = minecraft.player != null && minecraft.player.getId() == player.getId();
        RemoteEyeConfig remoteConfig = isSelf ? null : ReactionsNetworking.remoteConfig(player.getId());
        AnimationSettings animations = config.animationSettings(remoteConfig);
        ResourceLocation texture = player.getSkinTextureLocation();
        boolean canSyncWithServer = ReactionsNetworking.canSyncWithServer();
        ReactionsClientConfig.PlayerOverride playerOverride = !isSelf && remoteConfig == null && !canSyncWithServer
            ? config.playerOverride(playerName(player))
            : null;
        boolean useDefaultOfflineEyes = !isSelf && remoteConfig == null && playerOverride == null && !canSyncWithServer && isDefaultPlayerSkin(texture);
        if (!isSelf && remoteConfig == null && !useDefaultOfflineEyes && (playerOverride == null || !playerOverride.enabled)) {
            if (config.showMouth) {
                renderMouthOnly(poseStack, bufferSource, light, player, renderType(texture), config.animateOthers && animations.enabled(Animation.MOUTH), EyeSettings.local(config));
            }
            return;
        }
        EyeSettings eyes = isSelf ? EyeSettings.local(config) : remoteConfig != null ? EyeSettings.remote(remoteConfig) : useDefaultOfflineEyes ? EyeSettings.defaults() : EyeSettings.override(playerOverride);
        EyelidStyle eyelidStyle = isSelf || remoteConfig == null ? EyelidStyle.local(config) : EyelidStyle.remote(remoteConfig);

        RenderType renderType = renderType(texture);
        boolean animationsEnabled = isSelf ? config.animateSelf : config.animateOthers;
        boolean mouthAnimationsEnabled = animationsEnabled && animations.enabled(Animation.MOUTH);
        boolean sleeping = player.isSleeping();
        FallEyeReaction fallReaction = animationsEnabled && (animations.enabled(Animation.FALLING) || animations.enabled(Animation.LANDING)) ? fallReaction(player, ageInTicks) : FallEyeReaction.NONE;
        ReactionsClient.ManualEyeControl manualEyeControl = isSelf
            ? ReactionsClient.manualEyeControl()
            : ReactionsClient.ManualEyeControl.fromNetwork(ReactionsNetworking.remoteManualEyeControl(player.getId())).filtered(animations);
        boolean manualEyeActive = animationsEnabled && !sleeping && manualEyeControl.active();
        boolean manualWideEyes = manualEyeActive && manualEyeControl.surprisesEyes();
        boolean afkEyes = animationsEnabled && animations.enabled(Animation.TIRED) && isAfk(player) && !sleeping && !manualEyeActive
            && !player.isUsingItem() && !(animations.enabled(Animation.FALLING) && fallReaction == FallEyeReaction.SURPRISE)
            && !(animations.enabled(Animation.DAMAGE) && player.hurtTime > 0);
        int blockFocusEye = animationsEnabled && animations.enabled(Animation.BLOCK_FOCUS) ? blockFocusEye(player, isSelf) : 0;
        int mountedBackEye = animationsEnabled && animations.enabled(Animation.VEHICLE_LOOK) ? mountedBackEye(player, partialTick) : 0;
        IdleEyeAnimation idle = IdleEyeAnimation.NONE;
        if (!(animations.enabled(Animation.IDLE_LOOKING) || animations.enabled(Animation.IDLE_LOOK_BLINKING)) || !animationsEnabled || sleeping || afkEyes) {
            IDLE_STARTED_AT.remove(player.getId());
        } else if (blockFocusEye == 0 && mountedBackEye == 0) {
            idle = idleEyeAnimation(player, ageInTicks, animations.enabled(Animation.IDLE_LOOK_BLINKING) ? animations.blinkDurationTicks() : 0);
        }
        boolean idleBlink = animations.enabled(Animation.IDLE_LOOK_BLINKING) && idle.active;
        boolean blinking = !manualEyeActive && !sleeping && animationsEnabled
            && (animations.enabled(Animation.LANDING) && fallReaction == FallEyeReaction.LANDING_BLINK
                || (idleBlink ? idle.blinking : afkEyes ? isAfkBlinking(ageInTicks, player.getId())
                    : animations.enabled(Animation.BLINKING) && isBlinking(player, ageInTicks, animations)));
        int eyeLook = blinking ? 0 : blockFocusEye != 0 ? blockFocusEye : mountedBackEye != 0 ? mountedBackEye : idle.look;
        HumanoidArm spyglassArm = animations.enabled(Animation.SPYGLASS) ? spyglassUseArm(player) : null;
        HumanoidArm bowArm = bowUseArm(player);
        boolean bowSquint = animations.enabled(Animation.BOW_SQUINT) && isBowFullyDrawn(player, bowArm);
        DamageEyeReaction damageReaction = damageReaction(player.getId(), animationsEnabled && animations.enabled(Animation.DAMAGE) && player.hurtTime > 0, ageInTicks);
        boolean fallingSurprise = animationsEnabled && animations.enabled(Animation.FALLING) && fallReaction == FallEyeReaction.SURPRISE || manualWideEyes;
        boolean hurtSclera = damageReaction == DamageEyeReaction.SCLERA || fallingSurprise;
        boolean alive = !player.isDeadOrDying() && !player.isSpectator();
        boolean automaticSquint = animations.enabled(Animation.SUN_SQUINT) && sunSquint(player, partialTick) || afkEyes
            || animations.enabled(Animation.LOW_HEALTH) && alive && player.getHealth() <= LOW_HEALTH_THRESHOLD;
        boolean squinting = bowSquint || animationsEnabled && automaticSquint && !manualEyeActive && !hurtSclera;
        MouthUseAnimation mouthUseAnimation = mouthAnimationsEnabled ? mouthUseAnimation(player) : MouthUseAnimation.NONE;
        EyeExpression leftEye = eyeExpression(animationsEnabled && animations.enabled(Animation.SLEEPING) && sleeping, animationsEnabled, blinking, spyglassArm == HumanoidArm.LEFT, squinting);
        EyeExpression rightEye = eyeExpression(animationsEnabled && animations.enabled(Animation.SLEEPING) && sleeping, animationsEnabled, blinking, spyglassArm == HumanoidArm.RIGHT, squinting);
        if (damageReaction == DamageEyeReaction.CLOSED) {
            leftEye = EyeExpression.CLOSED;
            rightEye = EyeExpression.CLOSED;
        }
        if (manualEyeActive) {
            EyeExpression manualExpression = manualExpression(manualEyeControl);
            int manualLook = manualEyeLook(manualEyeControl);
            boolean manualApplied = false;
            if (manualExpression != null && manualEyeControl.affectsLeftEye() && spyglassArm != HumanoidArm.LEFT) {
                leftEye = manualExpression;
                manualApplied = true;
            }
            if (manualExpression != null && manualEyeControl.affectsRightEye() && spyglassArm != HumanoidArm.RIGHT) {
                rightEye = manualExpression;
                manualApplied = true;
            }
            if (manualLook != 0) {
                eyeLook = manualLook;
                manualApplied = true;
            } else if (manualApplied || manualEyeControl.surprisesEyes()) {
                eyeLook = 0;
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
            if (eyeLook != -1 && eyeLook != 1) {
                eyeLook = 0;
            }
        }

        poseStack.pushPose();
        translateToFacePose(poseStack);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);
        boolean eyelidTintEnabled = !eyelidStyle.cleanEyelidColor && eyelidStyle.eyelidTintIntensity > 0;
        int overlay = eyelidTintEnabled ? LivingEntityRenderer.getOverlayCoords(player, 0.0F) : OverlayTexture.NO_OVERLAY;
        int eyelidColor = eyelidColor(eyelidStyle.cleanEyelidColor, eyelidStyle.eyelidTintIntensity, eyes.eyeHeight);
        if (eyes.eyebrowsEnabled) {
            if (!eyes.disabledEye.disablesLeftEye()) {
                submitAnimatedEyebrow(poseStack, consumer, light, overlay, eyes, eyes.leftEyeX, eyes.leftEyeY, eyes.leftEyeSkinLayer, leftEye, hurtSclera, raiseLeft);
            }
            if (!eyes.disabledEye.disablesRightEye()) {
                submitAnimatedEyebrow(poseStack, consumer, light, overlay, eyes, eyes.rightEyeX, eyes.rightEyeY, eyes.rightEyeSkinLayer, rightEye, hurtSclera, raiseRight);
            }
        }
        if (!eyes.disabledEye.disablesLeftEye()) {
            submitLayeredEye(poseStack, consumer, light, overlay, eyes.leftEyeX, eyes.leftEyeY, eyes.eyelidColorX, eyes.eyelidColorY, eyes.eyeWidth, eyes.eyeHeight, eyes.leftEyeSkinLayer, eyes.eyelidColorSkinLayer, leftEye, eyeLook, EyeSide.LEFT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (!eyes.disabledEye.disablesRightEye()) {
            int colorX = eyes.separateEyelidColors ? eyes.rightEyelidColorX : eyes.eyelidColorX;
            int colorY = eyes.separateEyelidColors ? eyes.rightEyelidColorY : eyes.eyelidColorY;
            ReactionsClientConfig.EyeSkinLayer colorLayer = eyes.separateEyelidColors ? eyes.rightEyelidColorSkinLayer : eyes.eyelidColorSkinLayer;
            submitLayeredEye(poseStack, consumer, light, overlay, eyes.rightEyeX, eyes.rightEyeY, colorX, colorY, eyes.eyeWidth, eyes.eyeHeight, eyes.rightEyeSkinLayer, colorLayer, rightEye, eyeLook, EyeSide.RIGHT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (mouthAnimationsEnabled && animations.enabled(Animation.ADVANCEMENTS) && AdvancementMouthReaction.active(player.getId())) {
            submitAdvancementMouth(poseStack, consumer, light, overlay, eyes);
        } else if (eyes.mouthEnabled || config.showMouth) {
            if (mouthAnimationsEnabled && mouthUseAnimationEnabled(mouthUseAnimation, animations)) {
                submitUseMouth(poseStack, consumer, light, overlay, eyes, mouthUseAnimation, ageInTicks, player.getId());
            } else {
                submitMouth(poseStack, consumer, light, overlay, eyes);
            }
        }
        poseStack.popPose();
    }


    public static void onClientTick(Minecraft client) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        if (client.level == null || !config.enabled) {
            ACTIVITY.clear();
            return;
        }
        for (AbstractClientPlayer player : client.level.players()) {
            if (!animationSettings(player, config).enabled(Animation.TIRED)) {
                ACTIVITY.remove(player);
                continue;
            }
            boolean manual = player == client.player ? ReactionsClient.manualEyeControl().active()
                : ReactionsNetworking.remoteManualEyeControl(player.getId()) != 0;
            boolean input = player == client.player && (client.options.keyUp.isDown() || client.options.keyDown.isDown()
                || client.options.keyLeft.isDown() || client.options.keyRight.isDown() || client.options.keyJump.isDown()
                || client.options.keyShift.isDown() || client.options.keySprint.isDown()
                || client.options.keyAttack.isDown() || client.options.keyUse.isDown());
            updateActivity(player, manual || input);
        }
    }

    private static AnimationSettings animationSettings(AbstractClientPlayer player, ReactionsClientConfig config) {
        boolean isSelf = player == Minecraft.getInstance().player;
        return config.animationSettings(isSelf ? null : ReactionsNetworking.remoteConfig(player.getId()));
    }

    private static void updateActivity(AbstractClientPlayer player, boolean input) {
        int tick = player.tickCount;
        ActivitySample previous = ACTIVITY.get(player);
        if (previous != null && previous.tick == tick) {
            return;
        }
        boolean active = previous == null || tick - previous.tick != 1 || input
            || player.isUsingItem() || player.swinging || player.hurtTime > 0
            || player.isSleeping() || player.isDeadOrDying()
            || player.position().distanceToSqr(previous.position) > 0.0001D
            || Math.abs(Mth.wrapDegrees(player.yHeadRot - previous.headYaw)) > 0.1F
            || Math.abs(player.getXRot() - previous.pitch) > 0.1F;
        ACTIVITY.put(player, active ? new ActivitySample(tick, tick, player.position(), player.yHeadRot, player.getXRot())
            : new ActivitySample(tick, previous.lastActivityTick, previous.position, previous.headYaw, previous.pitch));
    }

    private static boolean isAfk(AbstractClientPlayer player) {
        ActivitySample activity = ACTIVITY.get(player);
        return !player.isSpectator() && !player.isDeadOrDying()
            && activity != null && player.tickCount - activity.lastActivityTick >= AFK_DELAY_TICKS;
    }

    private record ActivitySample(int tick, int lastActivityTick, Vec3 position, float headYaw, float pitch) {}

    private static boolean sunSquint(AbstractClientPlayer player, float partialTick) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        AnimationSettings animations = animationSettings(player, config);
        Level level = player.level();
        if (!config.enabled || !animations.enabled(Animation.SUN_SQUINT) || player.isSleeping() || player.isDeadOrDying()
            || !level.dimensionType().effectsLocation().equals(BuiltinDimensionTypes.OVERWORLD_EFFECTS)
            || level.getRainLevel(partialTick) > 0.2F || level.getThunderLevel(partialTick) > 0.2F
            || player.isEyeInFluid(FluidTags.WATER) || player.isEyeInFluid(FluidTags.LAVA)) {
            SUN_VISIBILITY.remove(player);
            return false;
        }

        Vec3 eyePosition = player.getEyePosition(partialTick);
        float sunAngle = level.getSunAngle(partialTick);
        // Match SkyRenderer's Y(-90 degrees) * X(sunAngle) rotation of the sun.
        Vec3 sunDirection = new Vec3(-Math.sin(sunAngle), Math.cos(sunAngle), 0.0D);
        Vec3 look = Vec3.directionFromRotation(player.getViewXRot(partialTick), Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot));
        SunVisibilitySample previous = SUN_VISIBILITY.get(player);
        double threshold = previous != null && previous.visible ? SUN_SQUINT_EXIT_DOT : SUN_SQUINT_ENTER_DOT;
        if (sunDirection.y <= 0.05D || look.dot(sunDirection) < threshold) {
            SUN_VISIBILITY.remove(player);
            return false;
        }

        // Recheck facing every frame, but raycast at most once per player tick.
        if (previous != null && previous.tick == player.tickCount) {
            return previous.visible;
        }
        boolean visible = level.clip(new ClipContext(eyePosition, eyePosition.add(sunDirection.scale(SUN_VISIBILITY_DISTANCE)),
            ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, player)).getType() == HitResult.Type.MISS;
        SUN_VISIBILITY.put(player, new SunVisibilitySample(player.tickCount, visible));
        return visible;
    }


    private record SunVisibilitySample(int tick, boolean visible) {}

    public enum PreviewAnimation {
        BLINKING, IDLE_LOOKING, IDLE_LOOK_BLINKING, AFK, LOW_HEALTH,
        SLEEPING, SPYGLASS, SUN_SQUINT, DAMAGE, FALLING, LANDING, BLOCK_FOCUS,
        VEHICLE_LOOK, BOW_SQUINT, EYEBROWS, EATING, DRINKING, HORN, ADVANCEMENTS,
        MANUAL_CLOSING, MANUAL_SQUINTING, MANUAL_WIDENING, MANUAL_LOOKING, SKEPTICAL
    }

    // A detached GUI state never reads or writes the live player's animation timers.
    public static final class PreviewState {
        public float ageInTicks;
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

        private int horizontalLook() {
            return phase() < 30 ? -1 : 1;
        }

        private int blockFocus() {
            return is(PreviewAnimation.BLOCK_FOCUS) ? phase() < 30 ? DIRECT_BLOCK_FOCUS_DOWN_SIGNAL : DIRECT_BLOCK_FOCUS_UP_SIGNAL : 0;
        }

        private DamageEyeReaction damage(AnimationSettings animations) {
            return animations.enabled(Animation.DAMAGE) && is(PreviewAnimation.DAMAGE)
                ? phase() < 30 ? DamageEyeReaction.CLOSED : DamageEyeReaction.SCLERA : DamageEyeReaction.NONE;
        }

        private PreviewActions actions() {
            MouthUseAnimation mouth = is(PreviewAnimation.EATING) ? MouthUseAnimation.EATING
                : is(PreviewAnimation.DRINKING) ? MouthUseAnimation.DRINKING
                : is(PreviewAnimation.HORN) ? MouthUseAnimation.WHISTLING : MouthUseAnimation.NONE;
            float yaw = is(PreviewAnimation.VEHICLE_LOOK) ? phase() < 30 ? -90.0F : 90.0F : 0.0F;
            boolean landing = animation == PreviewAnimation.LANDING && phase() >= 12 && phase() < 16;
            return new PreviewActions(mouth, is(PreviewAnimation.FALLING), landing, yaw, is(PreviewAnimation.SUN_SQUINT));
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


    private record PreviewActions(MouthUseAnimation mouthUseAnimation, boolean fallingSurprise, boolean landingBlink, float mountedYawDelta, boolean sunSquint) {}

    private static boolean mouthUseAnimationEnabled(MouthUseAnimation animation, AnimationSettings animations) {
        return switch (animation) {
            case NONE -> false;
            case EATING -> animations.enabled(Animation.EATING);
            case DRINKING -> animations.enabled(Animation.DRINKING);
            case WHISTLING -> animations.enabled(Animation.HORN);
        };
    }

    public void renderPreview(PoseStack poseStack, MultiBufferSource bufferSource, int light, ResourceLocation texture, PreviewState preview) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        AnimationSettings animations = config.animationSettings();
        EyeSettings eyes = EyeSettings.local(config);
        EyelidStyle eyelidStyle = EyelidStyle.local(config);
        RenderType renderType = renderType(texture);
        float ageInTicks = preview.ageInTicks;
        boolean animationsEnabled = true;
        boolean mouthAnimationsEnabled = animationsEnabled && animations.enabled(Animation.MOUTH);
        boolean sleeping = preview.is(PreviewAnimation.SLEEPING);
        FallEyeReaction fallReaction = preview.is(PreviewAnimation.FALLING) ? FallEyeReaction.SURPRISE
            : preview.actions().landingBlink() ? FallEyeReaction.LANDING_BLINK : FallEyeReaction.NONE;
        ReactionsClient.ManualEyeControl manualEyeControl = preview.manualControl().filtered(animations);
        boolean manualEyeActive = animationsEnabled && !sleeping && manualEyeControl.active();
        boolean manualWideEyes = manualEyeActive && manualEyeControl.surprisesEyes();
        boolean afkEyes = animations.enabled(Animation.TIRED) && preview.is(PreviewAnimation.AFK);
        int blockFocusEye = animations.enabled(Animation.BLOCK_FOCUS) ? preview.blockFocus() : 0;
        int mountedBackEye = animations.enabled(Animation.VEHICLE_LOOK) && preview.is(PreviewAnimation.VEHICLE_LOOK) ? preview.phase() < 30 ? 1 : -1 : 0;
        IdleEyeAnimation idle = IdleEyeAnimation.NONE;
        if (animations.enabled(Animation.IDLE_LOOK_BLINKING) && preview.animation == PreviewAnimation.IDLE_LOOK_BLINKING) {
            int cycleLength = Math.max(80, IDLE_LOOK_ANIMATION_TICKS + animations.blinkDurationTicks() * 3 + 24);
            int phase = Math.floorMod((int) preview.ageInTicks, cycleLength);
            idle = idleLookFrame(phase - 12, animations.blinkDurationTicks());
        } else if (animations.enabled(Animation.IDLE_LOOKING) && preview.is(PreviewAnimation.IDLE_LOOKING)) {
            idle = new IdleEyeAnimation(preview.horizontalLook(), false, true);
        }
        boolean idleBlink = animations.enabled(Animation.IDLE_LOOK_BLINKING) && idle.active;
        boolean blinking = !manualEyeActive && !sleeping
            && (animations.enabled(Animation.LANDING) && fallReaction == FallEyeReaction.LANDING_BLINK
                || (idleBlink ? idle.blinking : afkEyes ? preview.phase() >= 20 && preview.phase() < 20 + AFK_BLINK_DURATION_TICKS
                    : animations.enabled(Animation.BLINKING) && preview.blinking()));
        int eyeLook = blinking ? 0 : blockFocusEye != 0 ? blockFocusEye : mountedBackEye != 0 ? mountedBackEye : idle.look;
        HumanoidArm spyglassArm = animations.enabled(Animation.SPYGLASS) && preview.is(PreviewAnimation.SPYGLASS) ? HumanoidArm.LEFT : null;
        boolean bowSquint = animations.enabled(Animation.BOW_SQUINT) && preview.is(PreviewAnimation.BOW_SQUINT);
        DamageEyeReaction damageReaction = preview.damage(animations);
        boolean fallingSurprise = animationsEnabled && animations.enabled(Animation.FALLING) && fallReaction == FallEyeReaction.SURPRISE || manualWideEyes || config.showEyebrows && preview.is(PreviewAnimation.EYEBROWS);
        boolean hurtSclera = damageReaction == DamageEyeReaction.SCLERA || fallingSurprise;
        boolean automaticSquint = animations.enabled(Animation.SUN_SQUINT) && preview.is(PreviewAnimation.SUN_SQUINT) || afkEyes
            || animations.enabled(Animation.LOW_HEALTH) && preview.is(PreviewAnimation.LOW_HEALTH);
        boolean squinting = bowSquint || automaticSquint && !manualEyeActive && !hurtSclera;
        MouthUseAnimation mouthUseAnimation = mouthAnimationsEnabled ? preview.actions().mouthUseAnimation() : MouthUseAnimation.NONE;
        EyeExpression leftEye = eyeExpression(animationsEnabled && animations.enabled(Animation.SLEEPING) && sleeping, animationsEnabled, blinking, spyglassArm == HumanoidArm.LEFT, squinting);
        EyeExpression rightEye = eyeExpression(animationsEnabled && animations.enabled(Animation.SLEEPING) && sleeping, animationsEnabled, blinking, spyglassArm == HumanoidArm.RIGHT, squinting);
        if (damageReaction == DamageEyeReaction.CLOSED) {
            leftEye = EyeExpression.CLOSED;
            rightEye = EyeExpression.CLOSED;
        }
        if (manualEyeActive) {
            EyeExpression manualExpression = manualExpression(manualEyeControl);
            int manualLook = manualEyeLook(manualEyeControl);
            boolean manualApplied = false;
            if (manualExpression != null && manualEyeControl.affectsLeftEye() && spyglassArm != HumanoidArm.LEFT) {
                leftEye = manualExpression;
                manualApplied = true;
            }
            if (manualExpression != null && manualEyeControl.affectsRightEye() && spyglassArm != HumanoidArm.RIGHT) {
                rightEye = manualExpression;
                manualApplied = true;
            }
            if (manualLook != 0) {
                eyeLook = manualLook;
                manualApplied = true;
            } else if (manualApplied || manualEyeControl.surprisesEyes()) {
                eyeLook = 0;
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
            if (eyeLook != -1 && eyeLook != 1) {
                eyeLook = 0;
            }
        }

        poseStack.pushPose();
        translateToFacePose(poseStack);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);
        int overlay = OverlayTexture.NO_OVERLAY;
        int eyelidColor = eyelidColor(eyelidStyle.cleanEyelidColor, eyelidStyle.eyelidTintIntensity, eyes.eyeHeight);
        if (eyes.eyebrowsEnabled) {
            if (!eyes.disabledEye.disablesLeftEye()) {
                submitAnimatedEyebrow(poseStack, consumer, light, overlay, eyes, eyes.leftEyeX, eyes.leftEyeY, eyes.leftEyeSkinLayer, leftEye, hurtSclera, raiseLeft);
            }
            if (!eyes.disabledEye.disablesRightEye()) {
                submitAnimatedEyebrow(poseStack, consumer, light, overlay, eyes, eyes.rightEyeX, eyes.rightEyeY, eyes.rightEyeSkinLayer, rightEye, hurtSclera, raiseRight);
            }
        }
        if (!eyes.disabledEye.disablesLeftEye()) {
            submitLayeredEye(poseStack, consumer, light, overlay, eyes.leftEyeX, eyes.leftEyeY, eyes.eyelidColorX, eyes.eyelidColorY, eyes.eyeWidth, eyes.eyeHeight, eyes.leftEyeSkinLayer, eyes.eyelidColorSkinLayer, leftEye, eyeLook, EyeSide.LEFT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (!eyes.disabledEye.disablesRightEye()) {
            int colorX = eyes.separateEyelidColors ? eyes.rightEyelidColorX : eyes.eyelidColorX;
            int colorY = eyes.separateEyelidColors ? eyes.rightEyelidColorY : eyes.eyelidColorY;
            ReactionsClientConfig.EyeSkinLayer colorLayer = eyes.separateEyelidColors ? eyes.rightEyelidColorSkinLayer : eyes.eyelidColorSkinLayer;
            submitLayeredEye(poseStack, consumer, light, overlay, eyes.rightEyeX, eyes.rightEyeY, colorX, colorY, eyes.eyeWidth, eyes.eyeHeight, eyes.rightEyeSkinLayer, colorLayer, rightEye, eyeLook, EyeSide.RIGHT, hurtSclera, eyelidColor, eyelidStyle.texturedEyelids);
        }
        if (mouthAnimationsEnabled && animations.enabled(Animation.ADVANCEMENTS) && preview.is(PreviewAnimation.ADVANCEMENTS)) {
            submitAdvancementMouth(poseStack, consumer, light, overlay, eyes);
        } else if (eyes.mouthEnabled || config.showMouth) {
            if (mouthAnimationsEnabled && mouthUseAnimationEnabled(mouthUseAnimation, animations)) {
                submitUseMouth(poseStack, consumer, light, overlay, eyes, mouthUseAnimation, ageInTicks, Integer.MIN_VALUE);
            } else {
                submitMouth(poseStack, consumer, light, overlay, eyes);
            }
        }
        poseStack.popPose();
    }

    private void renderMouthOnly(PoseStack poseStack, MultiBufferSource bufferSource, int light, AbstractClientPlayer player, RenderType renderType, boolean animationsEnabled, EyeSettings eyes) {
        ReactionsClientConfig config = ReactionsClientConfig.get();
        AnimationSettings animations = config.animationSettings();
        poseStack.pushPose();
        translateToFacePose(poseStack);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);
        int overlay = ReactionsClientConfig.get().cleanEyelidColor ? OverlayTexture.NO_OVERLAY : LivingEntityRenderer.getOverlayCoords(player, 0.0F);
        if (animationsEnabled && animations.enabled(Animation.ADVANCEMENTS) && AdvancementMouthReaction.active(player.getId())) {
            submitAdvancementMouth(poseStack, consumer, light, overlay, eyes);
        } else {
            MouthUseAnimation mouthUseAnimation = animationsEnabled ? mouthUseAnimation(player) : MouthUseAnimation.NONE;
            if (animationsEnabled && mouthUseAnimationEnabled(mouthUseAnimation, animations)) {
                submitUseMouth(poseStack, consumer, light, overlay, eyes, mouthUseAnimation, player.tickCount, player.getId());
            } else {
                submitMouth(poseStack, consumer, light, overlay, eyes);
            }
        }
        poseStack.popPose();
    }

    private void translateToFacePose(PoseStack poseStack) {
        PlayerModel model = (PlayerModel) getParentModel();
        if (EMFCompatibility.translateToReplacementHeadFace(model, poseStack)) {
            return;
        }
        if (EMFCompatibility.translateToHeadFace(model, poseStack)) {
            return;
        }

        model.head.translateAndRotate(poseStack);
    }

    private static void submitLayeredEye(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, int eyelidColorX, int eyelidColorY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, ReactionsClientConfig.EyeSkinLayer eyelidColorSkinLayer, EyeExpression expression, int eyeLook, EyeSide side, boolean hurtSclera, int eyelidColor, boolean texturedEyelids) {
        if (eyeSkinLayer == ReactionsClientConfig.EyeSkinLayer.OUTER) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, OUTER_HEAD_LAYER_Z_OFFSET);
            if (expression == EyeExpression.CLOSED) {
                submitEye(poseStack, consumer, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
                poseStack.popPose();
                return;
            }

            submitEye(poseStack, consumer, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, ReactionsClientConfig.EyeSkinLayer.BASE, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
            poseStack.translate(0.0F, 0.0F, OUTER_EYE_LAYER_Z_OFFSET);
            submitEye(poseStack, consumer, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
            poseStack.popPose();
            return;
        }

        submitEye(poseStack, consumer, light, overlay, skinX, skinY, eyelidColorX, eyelidColorY, eyeWidth, eyeHeight, eyeSkinLayer, eyelidColorSkinLayer, expression, eyeLook, side, hurtSclera, eyelidColor, texturedEyelids);
    }

    private static void submitEye(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, int eyelidColorX, int eyelidColorY, int eyeWidth, int eyeHeight, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, ReactionsClientConfig.EyeSkinLayer eyelidColorSkinLayer, EyeExpression expression, int eyeLook, EyeSide side, boolean hurtSclera, int eyelidColor, boolean texturedEyelids) {
        int clampedSkinX = clamp(skinX, (int) HEAD_FRONT_U, (int) (HEAD_FRONT_U + 8.0F) - eyeWidth);
        int clampedSkinY = clamp(skinY, (int) HEAD_FRONT_V, (int) (HEAD_FRONT_V + 8.0F) - eyeHeight);
        int sourceSkinX = ReactionsClientConfig.eyeSourceX(clampedSkinX, eyeSkinLayer);
        float dstX1 = clampedSkinX - HEAD_FRONT_U - 4.0F;
        float dstY1 = clampedSkinY - HEAD_FRONT_V - 8.0F;
        float dstY2 = dstY1 + eyeHeight;
        float dstX2 = dstX1 + eyeWidth;

        if (expression == EyeExpression.CLOSED) {
            submitEyelidTexture(poseStack, consumer, light, overlay, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, eyeHeight, dstX1, dstY1, dstX2, dstY2, eyelidColor, texturedEyelids);
            return;
        }

        float skepticalLidOffset = eyeHeight == 1 ? 0.5F : SKEPTICAL_LID_OFFSET;
        if (expression == EyeExpression.RAISED_LID) {
            if (clampedSkinY > HEAD_FRONT_V) {
                submitEyelidTexture(poseStack, consumer, light, overlay, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, 1, dstX1, dstY1 - skepticalLidOffset, dstX2, dstY1, eyelidColor, texturedEyelids);
            }
            expression = EyeExpression.OPEN;
        }

        if (expression == EyeExpression.OPEN && canUseBlockEyeAnimation(eyeWidth, eyeHeight)) {
            submitBlockEye(poseStack, consumer, light, overlay, sourceSkinX, clampedSkinY, eyeWidth, eyeHeight, dstX1, dstY1, side, eyeLook, hurtSclera);
            return;
        }

        if (expression == EyeExpression.SQUINT || expression == EyeExpression.SOFT_SQUINT) {
            float visibleCoverage = expression == EyeExpression.SOFT_SQUINT ? 1.0F - skepticalLidOffset / eyeHeight : SQUINT_VISIBLE_EYE_COVERAGE;
            submitSquintEye(poseStack, consumer, light, overlay, sourceSkinX, clampedSkinY, eyelidColorX, eyelidColorY, eyelidColorSkinLayer, eyeWidth, eyeHeight, dstX1, dstY1, dstY2, eyeLook, side, eyelidColor, texturedEyelids, visibleCoverage);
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
                quad(consumer, poseStack.last(), columnDstX1, dstY1, columnDstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
            }
            return;
        }

        int sourceX = sourceSkinX;
        int sourceY = clampedSkinY;

        float u1 = sourceX / SKIN_SIZE;
        float v1 = sourceY / SKIN_SIZE;
        float u2 = (sourceX + eyeWidth) / SKIN_SIZE;
        float v2 = (sourceY + eyeHeight) / SKIN_SIZE;

        quad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
    }

    private static void submitAnimatedEyebrow(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, EyeSettings eyes, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer layer, EyeExpression expression, boolean widened, boolean raisedManually) {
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
            submitEyePiece(poseStack, consumer, light, overlay, sourceX, clamp(colorY, 0, (int) SKIN_SIZE - 1), 1.0F, 1.0F, x, y, x + eyes.eyeWidth, coverBottom, NORMAL_COLOR);
        }
        submitEyebrowAboveEye(poseStack, consumer, light, overlay, skinX, skinY, eyes.eyeWidth, layer, offset);
        poseStack.popPose();
    }

    private static void submitEyebrowAboveEye(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, int eyebrowWidth, ReactionsClientConfig.EyeSkinLayer eyeSkinLayer, float dstYOffset) {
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
        eyebrowQuad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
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

    private enum DamageEyeReaction {
        NONE,
        SCLERA,
        CLOSED
    }

    private enum FallEyeReaction {
        NONE,
        SURPRISE,
        LANDING_BLINK
    }

    private enum MouthUseAnimation {
        NONE,
        EATING,
        DRINKING,
        WHISTLING
    }

    private enum EyeSide {
        LEFT,
        RIGHT
    }

    private static final class FirstPersonCompatibility {
        private static final Method RENDERING_PLAYER = optionalMethod("dev.tr7zw.firstperson.api.FirstPersonAPI", "isRenderingPlayer");

        private static boolean hidesFace(AbstractClientPlayer player) {
            Minecraft minecraft = Minecraft.getInstance();
            if (RENDERING_PLAYER == null || minecraft.getCameraEntity() != player) {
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
                float width = cube.maxX - cube.minX;
                float height = cube.maxY - cube.minY;
                if (width < 4.0F || height < 4.0F) {
                    return null;
                }
                return new FaceBounds(cube.minX, cube.minY, cube.minZ, cube.maxX, cube.maxY);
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
        consumer.vertex(pose.pose(), x / 16.0F, y / 16.0F, HEAD_FACE_Z)
            .color(red(color), green(color), blue(color), alpha(color))
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(light)
            .normal(pose.normal(), 0.0F, 0.0F, -1.0F)
            .endVertex();
    }

    private static void pupilQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        pupilVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        pupilVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        pupilVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        pupilVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void pupilVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.vertex(pose.pose(), x / 16.0F, y / 16.0F, PUPIL_FACE_Z)
            .color(red(color), green(color), blue(color), alpha(color))
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(light)
            .normal(pose.normal(), 0.0F, 0.0F, -1.0F)
            .endVertex();
    }

    private static void eyebrowQuad(VertexConsumer consumer, PoseStack.Pose pose, float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int light, int overlay, int color) {
        eyebrowVertex(consumer, pose, x1, y2, u1, v2, light, overlay, color);
        eyebrowVertex(consumer, pose, x2, y2, u2, v2, light, overlay, color);
        eyebrowVertex(consumer, pose, x2, y1, u2, v1, light, overlay, color);
        eyebrowVertex(consumer, pose, x1, y1, u1, v1, light, overlay, color);
    }

    private static void eyebrowVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.vertex(pose.pose(), x / 16.0F, y / 16.0F, EYEBROW_FACE_Z)
            .color(red(color), green(color), blue(color), alpha(color))
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(light)
            .normal(pose.normal(), 0.0F, 0.0F, -1.0F)
            .endVertex();
    }

    private static void submitMouth(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, EyeSettings eyes) {
        float dstX1 = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float dstY1 = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, dstX1, dstY1, dstX1 + 1.0F, dstY1 + 1.0F);
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, dstX1 + 1.0F, dstY1, dstX1 + 2.0F, dstY1 + 1.0F);
    }

    private static void submitAdvancementMouth(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, EyeSettings eyes) {
        float coverX = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float coverY = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthCover(poseStack, consumer, light, overlay, eyes, coverX, coverY, 2.0F, 1.0F);

        float centerX = ((eyes.leftMouthX + 0.5F) + (eyes.rightMouthX + 0.5F)) * 0.5F;
        float centerY = ((eyes.leftMouthY + 0.5F) + (eyes.rightMouthY + 0.5F)) * 0.5F;
        float width = 1.25F;
        float height = 1.25F;
        float dstX1 = centerX - HEAD_FRONT_U - 4.0F - width * 0.5F;
        float dstY1 = centerY - HEAD_FRONT_V - 8.0F - 0.5F - ADVANCEMENT_MOUTH_TOP_EXTENSION;
        float splitX = dstX1 + width * 0.5F;
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, 1.25F, dstX1, dstY1, splitX, dstY1 + height + ADVANCEMENT_MOUTH_TOP_EXTENSION);
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, 1.25F, splitX, dstY1, dstX1 + width, dstY1 + height + ADVANCEMENT_MOUTH_TOP_EXTENSION);
    }

    private static void submitUseMouth(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, EyeSettings eyes, MouthUseAnimation animation, float ageInTicks, int entityId) {
        float coverX = eyes.leftMouthX - HEAD_FRONT_U - 4.0F;
        float coverY = eyes.leftMouthY - HEAD_FRONT_V - 8.0F;
        submitMouthCover(poseStack, consumer, light, overlay, eyes, coverX, coverY, 2.0F, 1.0F);

        float width;
        float height;
        float offsetTicks = ageInTicks + seededOffset(entityId, 41, 6);
        if (animation == MouthUseAnimation.WHISTLING) {
            width = 1.0F;
            height = 1.0F;
        } else if (animation == MouthUseAnimation.EATING) {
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
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.leftMouthX, eyes.leftMouthY, eyes.mouthSkinLayer, 1.0F, dstX1, dstY1, splitX, dstY1 + height);
        submitMouthPixel(poseStack, consumer, light, overlay, eyes.rightMouthX, eyes.rightMouthY, eyes.mouthSkinLayer, 1.0F, splitX, dstY1, dstX1 + width, dstY1 + height);
    }

    private static void submitMouthCover(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, EyeSettings eyes, float dstX1, float dstY1, float width, float height) {
        int sourceX = ReactionsClientConfig.eyeSourceX(eyes.leftMouthX - 1, eyes.mouthSkinLayer);
        int sourceY = clamp(eyes.leftMouthY, 0, (int) SKIN_SIZE - 1);
        float u1 = (sourceX + MOUTH_UV_INSET) / SKIN_SIZE;
        float v1 = (sourceY + MOUTH_UV_INSET) / SKIN_SIZE;
        float u2 = (sourceX + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        float v2 = (sourceY + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        mouthCoverQuad(consumer, poseStack.last(), dstX1, dstY1, dstX1 + width, dstY1 + height, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
    }

    private static void submitMouthPixel(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer skinLayer, float dstX1, float dstY1, float dstX2, float dstY2) {
        submitMouthPixel(poseStack, consumer, light, overlay, skinX, skinY, skinLayer, 1.0F, dstX1, dstY1, dstX2, dstY2);
    }

    private static void submitMouthPixel(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, ReactionsClientConfig.EyeSkinLayer skinLayer, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2) {
        int sourceX = ReactionsClientConfig.eyeSourceX(skinX, skinLayer);
        int sourceY = clamp(skinY, 0, (int) SKIN_SIZE - 1);
        float clampedSourceHeight = Math.min(sourceHeight, SKIN_SIZE - sourceY);
        float u1 = (sourceX + MOUTH_UV_INSET) / SKIN_SIZE;
        float v1 = (sourceY + MOUTH_UV_INSET) / SKIN_SIZE;
        float u2 = (sourceX + 1.0F - MOUTH_UV_INSET) / SKIN_SIZE;
        float v2 = (sourceY + clampedSourceHeight - MOUTH_UV_INSET) / SKIN_SIZE;
        mouthQuad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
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
        consumer.vertex(pose.pose(), x / 16.0F, y / 16.0F, MOUTH_FACE_Z)
            .color(red(color), green(color), blue(color), alpha(color))
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(light)
            .normal(pose.normal(), 0.0F, 0.0F, -1.0F)
            .endVertex();
    }

    private static void mouthCoverVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v, int light, int overlay, int color) {
        consumer.vertex(pose.pose(), x / 16.0F, y / 16.0F, MOUTH_COVER_FACE_Z)
            .color(red(color), green(color), blue(color), alpha(color))
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(light)
            .normal(pose.normal(), 0.0F, 0.0F, -1.0F)
            .endVertex();
    }

    private static boolean canUseBlockEyeAnimation(int eyeWidth, int eyeHeight) {
        return eyeWidth == 2 && eyeHeight >= 1 && eyeHeight <= 3 || eyeWidth == 3 && eyeHeight >= 1 && eyeHeight <= 2;
    }

    private static void submitBlockEye(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, int eyeWidth, int eyeHeight, float dstX1, float dstY1, EyeSide side, int eyeLook, boolean hurtSclera) {
        float eyeDstY1 = dstY1;
        float eyeDstY2 = dstY1 + eyeHeight;

        if (hurtSclera) {
            int externalColumn = externalScleraColumn(side, eyeWidth);
            // Gaze moves the pupil, not the source pixel used for the upper sclera strip.
            submitEyePiece(poseStack, consumer, light, overlay, skinX + externalColumn, skinY, 1.0F, 1.0F, dstX1, eyeDstY1 - HURT_SCLERA_EXTENSION, dstX1 + eyeWidth, eyeDstY1, NORMAL_COLOR);
        }

        submitBlockEyeRow(poseStack, consumer, light, overlay, skinX, skinY, eyeWidth, eyeHeight, eyeHeight, dstX1, eyeDstY1, eyeDstY2, side, eyeLook);
    }

    private static void submitBlockEyeRow(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, float sourceY, int eyeWidth, int eyeHeight, float sourceHeight, float dstX1, float dstY1, float dstY2, EyeSide side, int eyeLook) {
        int scleraSourceColumn = externalScleraColumn(side, eyeWidth);
        for (int column = 0; column < eyeWidth; column++) {
            submitEyePiece(poseStack, consumer, light, overlay, skinX + scleraSourceColumn, sourceY, 1.0F, sourceHeight, dstX1 + column, dstY1, dstX1 + column + 1.0F, dstY2, NORMAL_COLOR);
        }

        int pupilWidth = pupilWidth(eyeWidth, eyeHeight, eyeLook);
        int pupilColumn = pupilDestinationColumn(side, eyeLook, eyeWidth, eyeHeight, pupilWidth);
        int pupilSourceColumn = internalPupilColumn(side, eyeWidth, eyeHeight, pupilWidth);
        float rowHeight = dstY2 - dstY1;
        if (eyeLook == DIRECT_BLOCK_FOCUS_UP_SIGNAL || eyeLook == DIRECT_BLOCK_FOCUS_DOWN_SIGNAL) {
            float verticalSclera = rowHeight * LOOK_DOWN_SCLERA_BOTTOM_COVERAGE;
            float visibleRowHeight = rowHeight - verticalSclera;
            float visibleSourceHeight = sourceHeight * visibleRowHeight / rowHeight;
            float pupilSourceY = eyeLook == DIRECT_BLOCK_FOCUS_UP_SIGNAL ? sourceY + sourceHeight - visibleSourceHeight : sourceY;
            float pupilDstY1 = eyeLook == DIRECT_BLOCK_FOCUS_DOWN_SIGNAL ? dstY1 + verticalSclera : dstY1;
            float pupilDstY2 = pupilDstY1 + visibleRowHeight;
            submitPupilPiece(poseStack, consumer, light, overlay, skinX + pupilSourceColumn, pupilSourceY, pupilWidth, visibleSourceHeight, dstX1 + pupilColumn, pupilDstY1, dstX1 + pupilColumn + pupilWidth, pupilDstY2, NORMAL_COLOR);
            return;
        }

        submitPupilPiece(poseStack, consumer, light, overlay, skinX + pupilSourceColumn, sourceY, pupilWidth, sourceHeight, dstX1 + pupilColumn, dstY1, dstX1 + pupilColumn + pupilWidth, dstY2, NORMAL_COLOR);
    }

    private static void submitEyePiece(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, float sourceX, float sourceY, float sourceWidth, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float insetX = Math.min(EYE_UV_INSET, sourceWidth * 0.25F);
        float insetY = Math.min(EYE_UV_INSET, sourceHeight * 0.25F);
        float u1 = (sourceX + insetX) / SKIN_SIZE;
        float v1 = (sourceY + insetY) / SKIN_SIZE;
        float u2 = (sourceX + sourceWidth - insetX) / SKIN_SIZE;
        float v2 = (sourceY + sourceHeight - insetY) / SKIN_SIZE;
        quad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color);
    }

    private static void submitPupilPiece(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, float sourceX, float sourceY, float sourceWidth, float sourceHeight, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float insetX = Math.min(EYE_UV_INSET, sourceWidth * 0.25F);
        float insetY = Math.min(EYE_UV_INSET, sourceHeight * 0.25F);
        float u1 = (sourceX + insetX) / SKIN_SIZE;
        float v1 = (sourceY + insetY) / SKIN_SIZE;
        float u2 = (sourceX + sourceWidth - insetX) / SKIN_SIZE;
        float v2 = (sourceY + sourceHeight - insetY) / SKIN_SIZE;
        pupilQuad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color);
    }

    private static void submitEyelidTexture(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int eyelidX, int eyelidY, ReactionsClientConfig.EyeSkinLayer eyelidSkinLayer, int tileColumns, int tileRows, float dstX1, float dstY1, float dstX2, float dstY2, int color, boolean texturedEyelids) {
        int sourceX = ReactionsClientConfig.eyeSourceX(eyelidX, eyelidSkinLayer);
        int sourceY = clamp(eyelidY, 0, (int) SKIN_SIZE - 1);
        int columns = Math.max(1, tileColumns);
        int rows = Math.max(1, tileRows);
        if (rows == 1) {
            submitStretchedEyelidPixel(poseStack, consumer, light, overlay, sourceX, sourceY, dstX1, dstY1, dstX2, dstY2, color);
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
                submitEyePiece(poseStack, consumer, light, overlay, sourceX, sourceY, 1.0F, 1.0F, tileDstX1, tileDstY1, tileDstX2, tileDstY2, tileColor);
            }
        }
    }

    private static void submitStretchedEyelidPixel(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int sourceX, int sourceY, float dstX1, float dstY1, float dstX2, float dstY2, int color) {
        float u1 = sourceX / SKIN_SIZE;
        float v1 = sourceY / SKIN_SIZE;
        float u2 = (sourceX + 1) / SKIN_SIZE;
        float v2 = (sourceY + 1) / SKIN_SIZE;
        quad(consumer, poseStack.last(), dstX1, dstY1, dstX2, dstY2, u1, v1, u2, v2, light, overlay, color);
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

    private static int alpha(int color) {
        return color >>> 24 & 0xFF;
    }

    private static int red(int color) {
        return color >>> 16 & 0xFF;
    }

    private static int green(int color) {
        return color >>> 8 & 0xFF;
    }

    private static int blue(int color) {
        return color & 0xFF;
    }

    private static int pupilWidth(int eyeWidth, int eyeHeight, int eyeLook) {
        if (eyeWidth == 3 && eyeHeight == 1) {
            return 1;
        }
        if (eyeWidth == 3 && eyeHeight == 2 && eyeLook != 0) {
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

    private static int pupilDestinationColumn(EyeSide side, int eyeLook, int eyeWidth, int eyeHeight, int pupilWidth) {
        if (eyeLook == -1) {
            return 0;
        }
        if (eyeLook == 1) {
            return eyeWidth - pupilWidth;
        }
        return internalPupilColumn(side, eyeWidth, eyeHeight, pupilWidth);
    }

    private static boolean shouldMirrorEyeColumns(int eyeLook, EyeSide side) {
        return eyeLook == -1 && side == EyeSide.LEFT || eyeLook == 1 && side == EyeSide.RIGHT;
    }

    private static void submitSquintEye(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int skinX, int skinY, int eyelidX, int eyelidY, ReactionsClientConfig.EyeSkinLayer eyelidSkinLayer, int eyeWidth, int eyeHeight, float dstX1, float dstY1, float dstY2, int eyeLook, EyeSide side, int eyelidColor, boolean texturedEyelids, float visibleEyeCoverage) {
        float visibleHeight = Math.max(0.333F, (dstY2 - dstY1) * visibleEyeCoverage);
        float splitY = Math.max(dstY1, dstY2 - visibleHeight);
        float dstX2 = dstX1 + eyeWidth;
        int eyelidSourceHeight = Math.max(1, Math.round(splitY - dstY1));
        submitEyelidTexture(poseStack, consumer, light, overlay, eyelidX, eyelidY, eyelidSkinLayer, eyeWidth, eyelidSourceHeight, dstX1, dstY1, dstX2, splitY, eyelidColor, texturedEyelids);

        float sourceVisibleHeight = eyeHeight * visibleEyeCoverage;
        float sourceY1 = skinY + eyeHeight - sourceVisibleHeight;
        if (canUseBlockEyeAnimation(eyeWidth, eyeHeight)) {
            submitBlockEyeRow(poseStack, consumer, light, overlay, skinX, sourceY1, eyeWidth, eyeHeight, sourceVisibleHeight, dstX1, splitY, dstY2, side, eyeLook);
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
                quad(consumer, poseStack.last(), columnDstX1, splitY, columnDstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
            }
            return;
        }

        float u1 = skinX / SKIN_SIZE;
        float v1 = sourceY1 / SKIN_SIZE;
        float u2 = (skinX + eyeWidth) / SKIN_SIZE;
        float v2 = (skinY + eyeHeight) / SKIN_SIZE;
        quad(consumer, poseStack.last(), dstX1, splitY, dstX2, dstY2, u1, v1, u2, v2, light, overlay, NORMAL_COLOR);
    }

    private static FallEyeReaction fallReaction(AbstractClientPlayer player, float ageInTicks) {
        int entityId = player.getId();
        updateVisibleFallState(player);

        boolean onGround = isFallInterrupted(player);
        float previousPeak = Math.max(
            FALL_DISTANCE_PEAKS.getOrDefault(entityId, 0.0F),
            VISIBLE_FALL_DISTANCE_PEAKS.getOrDefault(entityId, 0.0F)
        );
        int fallingTicks = 0;
        if (onGround) {
            if (previousPeak >= FALL_SURPRISE_DISTANCE) {
                LANDING_BLINK_UNTIL.put(entityId, ageInTicks + LANDING_BLINK_TICKS);
            }
            FALL_DISTANCE_PEAKS.remove(entityId);
            VISIBLE_FALL_DISTANCE_PEAKS.remove(entityId);
            FALL_STARTED_AT.remove(entityId);
        } else {
            int fallStartedAt = FALL_STARTED_AT.computeIfAbsent(entityId, ignored -> player.tickCount);
            fallingTicks = Math.max(0, player.tickCount - fallStartedAt);
            FALL_DISTANCE_PEAKS.put(entityId, Math.max(previousPeak, player.fallDistance));
        }

        Float blinkUntil = LANDING_BLINK_UNTIL.get(entityId);
        if (blinkUntil != null) {
            if (ageInTicks < blinkUntil) {
                return FallEyeReaction.LANDING_BLINK;
            }
            LANDING_BLINK_UNTIL.remove(entityId);
        }

        if (!onGround && fallingTicks >= FALL_SURPRISE_MIN_TICKS && isFallingFastEnough(player)) {
            return FallEyeReaction.SURPRISE;
        }
        return FallEyeReaction.NONE;
    }

    private static void updateVisibleFallState(AbstractClientPlayer player) {
        int entityId = player.getId();
        int tick = player.tickCount;
        Integer lastTick = FALL_SAMPLE_TICKS.put(entityId, tick);
        Double lastY = LAST_VISIBLE_Y.put(entityId, player.getY());
        if (lastTick == null || lastY == null || lastTick == tick) {
            return;
        }

        int elapsedTicks = Math.max(1, tick - lastTick);
        double visibleSpeed = (player.getY() - lastY) / elapsedTicks;
        VISIBLE_VERTICAL_SPEEDS.put(entityId, visibleSpeed);
        if (isFallInterrupted(player)) {
            return;
        }

        if (visibleSpeed < -0.01D) {
            float visibleDrop = (float) -visibleSpeed * elapsedTicks;
            float previousPeak = VISIBLE_FALL_DISTANCE_PEAKS.getOrDefault(entityId, 0.0F);
            VISIBLE_FALL_DISTANCE_PEAKS.put(entityId, previousPeak + visibleDrop);
        }
    }

    private static boolean isFallInterrupted(AbstractClientPlayer player) {
        return player.onGround()
            || player.isInWater()
            || player.isPassenger()
            || player.isFallFlying();
    }

    private static boolean isFallingFastEnough(AbstractClientPlayer player) {
        int entityId = player.getId();
        return player.fallDistance >= FALL_SURPRISE_DISTANCE
            || VISIBLE_FALL_DISTANCE_PEAKS.getOrDefault(entityId, 0.0F) >= VISIBLE_FALL_SURPRISE_DISTANCE
            || player.getDeltaMovement().y <= FALL_SURPRISE_SPEED
            || VISIBLE_VERTICAL_SPEEDS.getOrDefault(entityId, 0.0D) <= FALL_SURPRISE_SPEED;
    }

    private static MouthUseAnimation mouthUseAnimation(AbstractClientPlayer player) {
        if (!player.isUsingItem()) {
            return MouthUseAnimation.NONE;
        }

        String animation = player.getUseItem().getUseAnimation().name();
        if ("EAT".equals(animation)) {
            return MouthUseAnimation.EATING;
        }
        if ("DRINK".equals(animation)) {
            return MouthUseAnimation.DRINKING;
        }
        if ("TOOT_HORN".equals(animation)) {
            return MouthUseAnimation.WHISTLING;
        }
        return MouthUseAnimation.NONE;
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

    private static EyeExpression manualExpression(ReactionsClient.ManualEyeControl control) {
        if (control.closesEyes()) {
            return EyeExpression.CLOSED;
        }
        if (control.squintsEyes()) {
            return EyeExpression.SQUINT;
        }
        return null;
    }

    private static int manualEyeLook(ReactionsClient.ManualEyeControl control) {
        if (control.looksLeft()) {
            return -1;
        }
        if (control.looksRight()) {
            return 1;
        }
        return 0;
    }

    private static EyeExpression eyeExpression(boolean sleeping, boolean animationsEnabled, boolean blinking, boolean spyglassClosed, boolean bowSquint) {
        if (sleeping || animationsEnabled && (blinking || spyglassClosed)) {
            return EyeExpression.CLOSED;
        }
        if (animationsEnabled && bowSquint) {
            return EyeExpression.SQUINT;
        }
        return EyeExpression.OPEN;
    }

    private static boolean isAfkBlinking(float ageInTicks, int entityId) {
        int offset = seededOffset(entityId, 53, AFK_BLINK_INTERVAL_TICKS);
        int phase = Math.floorMod((int) ageInTicks - offset, AFK_BLINK_INTERVAL_TICKS);
        return phase < AFK_BLINK_DURATION_TICKS;
    }

    private static boolean isBlinking(AbstractClientPlayer player, float ageInTicks, AnimationSettings animations) {
        int baseInterval = Math.max(20, animations.blinkIntervalTicks());
        int randomWindow = Math.max(20, baseInterval / 2);
        int blinkIndex = Math.max(0, (int) ageInTicks / baseInterval);
        int interval = baseInterval + seededOffset(player.getId(), blinkIndex, randomWindow);
        int phase = Math.floorMod((int) ageInTicks + seededOffset(player.getId(), blinkIndex + 31, randomWindow), interval);
        return phase < animations.blinkDurationTicks();
    }

    private static HumanoidArm spyglassUseArm(AbstractClientPlayer player) {
        if (!player.isUsingItem()) {
            return null;
        }

        HumanoidArm useArm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        ItemStack useStack = player.getUseItem();
        if (useStack.is(Items.SPYGLASS)) {
            return useArm;
        }
        return null;
    }

    private static HumanoidArm bowUseArm(AbstractClientPlayer player) {
        if (!player.isUsingItem()) {
            return null;
        }

        HumanoidArm useArm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        ItemStack useStack = player.getUseItem();
        if (useStack.is(Items.BOW)) {
            return useArm;
        }
        return null;
    }

    private static boolean isBowFullyDrawn(AbstractClientPlayer player, HumanoidArm bowArm) {
        return bowArm != null && player.getTicksUsingItem() >= BOW_FULL_CHARGE_TICKS;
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

    private static IdleEyeAnimation idleEyeAnimation(AbstractClientPlayer player, float ageInTicks, int blinkTicks) {
        if (player.walkAnimation.speed() > 0.01F) {
            IDLE_STARTED_AT.remove(player.getId());
            return IdleEyeAnimation.NONE;
        }

        float idleStartedAt = IDLE_STARTED_AT.computeIfAbsent(player.getId(), id -> ageInTicks);
        int idleTicks = (int) (ageInTicks - idleStartedAt);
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
            int look = blink ? 0 : segment == 0 ? -1 : segment == 1 ? 1 : 0;
            return new IdleEyeAnimation(look, blink, true);
        }
        if (phase < IDLE_LOOK_STEP_TICKS) {
            return new IdleEyeAnimation(-1, false, true);
        }
        if (phase < IDLE_LOOK_STEP_TICKS * 2) {
            return new IdleEyeAnimation(1, false, true);
        }
        return new IdleEyeAnimation(0, false, true);
    }

    private record IdleEyeAnimation(int look, boolean blinking, boolean active) {
        private static final IdleEyeAnimation NONE = new IdleEyeAnimation(0, false, false);
    }

    private static int mountedBackEye(AbstractClientPlayer player, float partialTick) {
        if (!player.isPassenger()) {
            return 0;
        }

        Entity vehicle = player.getVehicle();
        // Being rideable via /ride alone does not make an entity a constrained mount.
        if (vehicle == null || !(vehicle instanceof Boat) && vehicle.getControllingPassenger() == null) {
            return 0;
        }
        float referenceYaw = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
        float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float yawDelta = Mth.wrapDegrees(headYaw - referenceYaw);
        if (yawDelta <= -MOUNTED_BACK_LOOK_THRESHOLD) {
            return 1;
        }
        if (yawDelta >= MOUNTED_BACK_LOOK_THRESHOLD) {
            return -1;
        }
        return 0;
    }

    private static int blockFocusEye(AbstractClientPlayer player, boolean isSelf) {
        int directFocus = isSelf ? BlockInteractionEyeFocus.localDirectFocusSignal() : ReactionsNetworking.remoteEyeFocus(player.getId());
        if (directFocus == DIRECT_BLOCK_FOCUS_DOWN_SIGNAL) {
            return DIRECT_BLOCK_FOCUS_DOWN_SIGNAL;
        }
        if (directFocus == DIRECT_BLOCK_FOCUS_UP_SIGNAL) {
            return DIRECT_BLOCK_FOCUS_UP_SIGNAL;
        }

        float focus = isSelf ? BlockInteractionEyeFocus.localFocusAmount() : directFocus / 100.0F;
        if (focus <= -BLOCK_FOCUS_EYE_THRESHOLD) {
            return -1;
        }
        if (focus >= BLOCK_FOCUS_EYE_THRESHOLD) {
            return 1;
        }
        return 0;
    }

    private static RenderType renderType(ResourceLocation texture) {
        return RenderType.entityCutout(texture);
    }

    private static String playerName(AbstractClientPlayer player) {
        return player.getName().getString();
    }

    private static boolean isDefaultPlayerSkin(ResourceLocation texture) {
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
