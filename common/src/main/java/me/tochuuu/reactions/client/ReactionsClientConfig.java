package me.tochuuu.reactions.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.annotations.SerializedName;
import me.tochuuu.reactions.Reactions;
import me.tochuuu.reactions.network.ReactionsNetworking;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

public final class ReactionsClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int MIN_EYE_WIDTH = 1;
    public static final int MAX_EYE_WIDTH = 3;
    public static final int MIN_EYE_HEIGHT = 1;
    public static final int MAX_EYE_HEIGHT = 3;
    public static final int BASE_FACE_U = 8;
    public static final int OUTER_FACE_U = 40;
    public static final int FACE_PIXELS = 8;
    public static final boolean DEFAULT_CLEAN_EYELID_COLOR = false;
    public static final boolean DEFAULT_TEXTURED_EYELIDS = true;
    public static final int DEFAULT_EYELID_TINT_INTENSITY = 50;
    private static ReactionsClientConfig instance;

    public boolean enabled = true;
    public boolean animateSelf = true;
    public boolean animateOthers = true;
    public boolean animateBlinking = true;
    public boolean animateIdleLooking = true;
    public boolean animateIdleLookBlinking = false;
    public boolean animateAfk = false;
    public boolean animateLowHealth = false;
    public boolean animateSleeping = true;
    public boolean animateSpyglass = true;
    public boolean animateSunSquint = false;
    public boolean animateDamage = true;
    public boolean animateFalling = true;
    public boolean animateLanding = true;
    public boolean animateBlockFocus = true;
    public boolean animateVehicleLook = true;
    public boolean animateEating = true;
    public boolean animateDrinking = true;
    public boolean animateHorn = true;
    public boolean animateAdvancements = true;
    public boolean animateManualClosing = true;
    public boolean animateManualSquinting = true;
    public boolean animateManualWidening = true;
    public boolean animateManualLooking = true;
    public boolean animateBowShooting = false;
    public boolean animateSkepticalExpression = false;
    @SerializedName(value = "cleanEyelidColor", alternate = "naturalEyeColors")
    public boolean cleanEyelidColor = DEFAULT_CLEAN_EYELID_COLOR;
    public boolean texturedEyelids = DEFAULT_TEXTURED_EYELIDS;
    public int eyelidTintIntensity = DEFAULT_EYELID_TINT_INTENSITY;
    public boolean showMouth = true;
    public boolean showEyebrows = false;
    public boolean separateEyelidColors = false;
    public boolean rightEyelidIsMain = false;
    public boolean animateMouth = true;
    public DisabledEye disabledEye = DisabledEye.NONE;
    public EyeSkinLayer eyeSkinLayer = EyeSkinLayer.BASE;
    public EyeSkinLayer leftEyeSkinLayer;
    public EyeSkinLayer rightEyeSkinLayer;
    public EyeSkinLayer mouthSkinLayer;
    public EyeSkinLayer eyelidColorSkinLayer;
    public EyeSkinLayer rightEyelidColorSkinLayer;
    public int leftEyeX = 9;
    public int leftEyeY = 12;
    public int rightEyeX = 13;
    public int rightEyeY = 12;
    public int leftMouthX = 11;
    public int leftMouthY = 14;
    public int rightMouthX = 12;
    public int rightMouthY = 14;
    public int eyelidColorX = 10;
    public int eyelidColorY = 11;
    public int rightEyelidColorX = -1;
    public int rightEyelidColorY = -1;
    public int eyeWidth = 2;
    public int eyeHeight = 1;
    public int movementPixels = 1;
    public int blinkIntervalTicks = 90;
    public int blinkDurationTicks = 4;
    public Map<String, PlayerOverride> playerOverrides = new HashMap<>();

    public static ReactionsClientConfig get() {
        if (instance == null) {
            load();
        }
        return instance;
    }

    public static void load() {
        Path path = configPath();
        Path legacyPath = legacyConfigPath();
        if (!Files.exists(path) && Files.exists(legacyPath)) {
            path = legacyPath;
        }
        if (!Files.exists(path)) {
            instance = new ReactionsClientConfig();
            save();
            return;
        }

        try (Reader reader = Files.newBufferedReader(path)) {
            ReactionsClientConfig loaded = GSON.fromJson(reader, ReactionsClientConfig.class);
            instance = loaded == null ? new ReactionsClientConfig() : loaded;
            instance.clamp();
            if (path.equals(legacyPath)) {
                save();
            }
        } catch (IOException | JsonSyntaxException ignored) {
            instance = new ReactionsClientConfig();
        }
    }

    public static void save() {
        ReactionsClientConfig config = get();
        config.clamp();

        Path path = configPath();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(config, writer);
            }
            ReactionsNetworking.sendLocalConfigToServer();
        } catch (IOException ignored) {
        }
    }

    public static void reset() {
        instance = new ReactionsClientConfig();
        save();
    }

    public PlayerOverride playerOverride(String playerName) {
        if (playerName == null || playerOverrides == null) {
            return null;
        }
        return playerOverrides.get(playerKey(playerName));
    }

    public PlayerOverride ensurePlayerOverride(String playerName) {
        if (playerOverrides == null) {
            playerOverrides = new HashMap<>();
        }
        return playerOverrides.computeIfAbsent(playerKey(playerName), ignored -> PlayerOverride.from(this));
    }

    public void removePlayerOverride(String playerName) {
        if (playerOverrides != null) {
            playerOverrides.remove(playerKey(playerName));
        }
    }

    private static Path configPath() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(Reactions.MOD_ID + ".json");
    }

    private static Path legacyConfigPath() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(Reactions.MOD_ID + "-client.json");
    }

    private void clamp() {
        if (playerOverrides == null) {
            playerOverrides = new HashMap<>();
        }
        if (disabledEye == null) {
            disabledEye = DisabledEye.NONE;
        }
        if (eyeSkinLayer == null) {
            eyeSkinLayer = EyeSkinLayer.BASE;
        }
        if (leftEyeSkinLayer == null) {
            leftEyeSkinLayer = eyeSkinLayer;
        }
        if (rightEyeSkinLayer == null) {
            rightEyeSkinLayer = eyeSkinLayer;
        }
        if (mouthSkinLayer == null) {
            mouthSkinLayer = EyeSkinLayer.BASE;
        }
        if (eyelidColorSkinLayer == null) {
            eyelidColorSkinLayer = EyeSkinLayer.BASE;
        }
        eyeWidth = clampEyeWidth(eyeWidth);
        eyeHeight = clampEyeHeight(eyeHeight);
        if (isBlockedEyeSize(eyeWidth, eyeHeight)) {
            eyeHeight = 2;
        }
        leftEyeX = clamp(leftEyeX, 8, 16 - eyeWidth);
        leftEyeY = clamp(leftEyeY, 8, 16 - eyeHeight);
        rightEyeX = clamp(rightEyeX, 8, 16 - eyeWidth);
        rightEyeY = clamp(rightEyeY, 8, 16 - eyeHeight);
        leftMouthX = clamp(leftMouthX, 8, 15);
        leftMouthY = clamp(leftMouthY, 8, 15);
        rightMouthX = clamp(rightMouthX, 8, 15);
        rightMouthY = clamp(rightMouthY, 8, 15);
        eyelidColorX = clamp(eyelidColorX, 0, 63);
        eyelidColorY = clamp(eyelidColorY, 0, 63);
        if (rightEyelidColorSkinLayer == null) {
            rightEyelidColorSkinLayer = eyelidColorSkinLayer;
        }
        rightEyelidColorX = clamp(rightEyelidColorX < 0 ? eyelidColorX : rightEyelidColorX, 0, 63);
        rightEyelidColorY = clamp(rightEyelidColorY < 0 ? eyelidColorY : rightEyelidColorY, 0, 63);
        eyelidTintIntensity = clampEyelidTintIntensity(eyelidTintIntensity);
        movementPixels = clamp(movementPixels, 0, 4);
        blinkIntervalTicks = clamp(blinkIntervalTicks, 20, 400);
        blinkDurationTicks = clamp(blinkDurationTicks, 1, 20);
        playerOverrides.values().forEach(PlayerOverride::clamp);
    }

    public static int clampEyeWidth(int eyeWidth) {
        return clamp(eyeWidth, MIN_EYE_WIDTH, MAX_EYE_WIDTH);
    }

    public static int clampEyeHeight(int eyeHeight) {
        return clamp(eyeHeight, MIN_EYE_HEIGHT, MAX_EYE_HEIGHT);
    }

    public static boolean isBlockedEyeSize(int eyeWidth, int eyeHeight) {
        return eyeWidth == MAX_EYE_WIDTH && eyeHeight == MAX_EYE_HEIGHT;
    }

    public static boolean isAllowedEyeSize(int eyeWidth, int eyeHeight) {
        return eyeWidth >= MIN_EYE_WIDTH && eyeWidth <= MAX_EYE_WIDTH
            && eyeHeight >= MIN_EYE_HEIGHT && eyeHeight <= MAX_EYE_HEIGHT
            && !isBlockedEyeSize(eyeWidth, eyeHeight);
    }

    public static int clampEyelidTintIntensity(int eyelidTintIntensity) {
        return clamp(eyelidTintIntensity, 0, 100);
    }

    public static int eyeSourceX(int skinX, EyeSkinLayer layer) {
        EyeSkinLayer resolvedLayer = layer == null ? EyeSkinLayer.BASE : layer;
        int localX = clamp(skinX - BASE_FACE_U, 0, FACE_PIXELS - 1);
        return resolvedLayer.faceU + localX;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String playerKey(String playerName) {
        return playerName.trim().toLowerCase(Locale.ROOT);
    }

    public AnimationSettings animationSettings() {
        int flags = 0;
        for (Animation animation : Animation.values()) {
            if (animation.setting.test(this)) {
                flags |= animation.mask;
            }
        }
        return new AnimationSettings(flags, blinkIntervalTicks, blinkDurationTicks);
    }

    public AnimationSettings animationSettings(RemoteEyeConfig remote) {
        return remote == null ? animationSettings() : remote.animationSettings();
    }

    // Bit numbers are part of the network format; append new animations without reordering them.
    public enum Animation {
        BLINKING(0, c -> c.animateBlinking),
        IDLE_LOOKING(1, c -> c.animateIdleLooking),
        IDLE_LOOK_BLINKING(2, c -> c.animateIdleLookBlinking),
        TIRED(3, c -> c.animateAfk),
        LOW_HEALTH(4, c -> c.animateLowHealth),
        SLEEPING(5, c -> c.animateSleeping),
        SPYGLASS(6, c -> c.animateSpyglass),
        SUN_SQUINT(7, c -> c.animateSunSquint),
        DAMAGE(8, c -> c.animateDamage),
        FALLING(9, c -> c.animateFalling),
        LANDING(10, c -> c.animateLanding),
        BLOCK_FOCUS(11, c -> c.animateBlockFocus),
        VEHICLE_LOOK(12, c -> c.animateVehicleLook),
        EATING(13, c -> c.animateEating),
        DRINKING(14, c -> c.animateDrinking),
        HORN(15, c -> c.animateHorn),
        ADVANCEMENTS(16, c -> c.animateAdvancements),
        MANUAL_CLOSING(17, c -> c.animateManualClosing),
        MANUAL_SQUINTING(18, c -> c.animateManualSquinting),
        MANUAL_WIDENING(19, c -> c.animateManualWidening),
        MANUAL_LOOKING(20, c -> c.animateManualLooking),
        BOW_SQUINT(21, c -> c.animateBowShooting),
        SKEPTICAL(22, c -> c.animateSkepticalExpression),
        MOUTH(23, c -> c.animateMouth);

        private final int mask;
        private final Predicate<ReactionsClientConfig> setting;

        Animation(int bit, Predicate<ReactionsClientConfig> setting) {
            this.mask = 1 << bit;
            this.setting = setting;
        }
    }

    public record AnimationSettings(int flags, int blinkIntervalTicks, int blinkDurationTicks) {
        private static final int KNOWN_FLAGS = 0x00FFFFFF;
        public static final AnimationSettings DEFAULT = new ReactionsClientConfig().animationSettings();

        public AnimationSettings {
            flags &= KNOWN_FLAGS;
            blinkIntervalTicks = clamp(blinkIntervalTicks, 20, 400);
            blinkDurationTicks = clamp(blinkDurationTicks, 1, 20);
        }

        public boolean enabled(Animation animation) {
            return (flags & animation.mask) != 0;
        }
    }

    public enum DisabledEye {
        NONE,
        LEFT,
        RIGHT;

        public boolean disablesLeftEye() {
            return this == LEFT;
        }

        public boolean disablesRightEye() {
            return this == RIGHT;
        }

        public static DisabledEye fromNetwork(int value) {
            DisabledEye[] values = values();
            return value >= 0 && value < values.length ? values[value] : NONE;
        }
    }

    public enum EyeSkinLayer {
        BASE(BASE_FACE_U),
        OUTER(OUTER_FACE_U);

        private final int faceU;

        EyeSkinLayer(int faceU) {
            this.faceU = faceU;
        }

        public int faceU() {
            return faceU;
        }

        public EyeSkinLayer next() {
            return this == BASE ? OUTER : BASE;
        }

        public static EyeSkinLayer fromNetwork(int value) {
            EyeSkinLayer[] values = values();
            return value >= 0 && value < values.length ? values[value] : BASE;
        }
    }

    public static final class PlayerOverride {
        public boolean enabled = true;
        public int leftEyeX = 9;
        public int leftEyeY = 12;
        public int rightEyeX = 13;
        public int rightEyeY = 12;
        public boolean showMouth = true;
        public boolean showEyebrows = false;
        public boolean separateEyelidColors = false;
        public boolean rightEyelidIsMain = false;
        public int leftMouthX = 11;
        public int leftMouthY = 14;
        public int rightMouthX = 12;
        public int rightMouthY = 14;
        public int eyelidColorX = 10;
        public int eyelidColorY = 11;
        public int rightEyelidColorX = -1;
        public int rightEyelidColorY = -1;
        public int eyeWidth = 2;
        public int eyeHeight = 1;
        public DisabledEye disabledEye = DisabledEye.NONE;
        public EyeSkinLayer eyeSkinLayer = EyeSkinLayer.BASE;
        public EyeSkinLayer leftEyeSkinLayer;
        public EyeSkinLayer rightEyeSkinLayer;
        public EyeSkinLayer mouthSkinLayer;
        public EyeSkinLayer eyelidColorSkinLayer;
        public EyeSkinLayer rightEyelidColorSkinLayer;

        private static PlayerOverride from(ReactionsClientConfig config) {
            PlayerOverride override = new PlayerOverride();
            override.leftEyeX = config.leftEyeX;
            override.leftEyeY = config.leftEyeY;
            override.rightEyeX = config.rightEyeX;
            override.rightEyeY = config.rightEyeY;
            override.showMouth = config.showMouth;
            override.showEyebrows = config.showEyebrows;
            override.leftMouthX = config.leftMouthX;
            override.leftMouthY = config.leftMouthY;
            override.rightMouthX = config.rightMouthX;
            override.rightMouthY = config.rightMouthY;
            override.eyelidColorX = config.eyelidColorX;
            override.eyelidColorY = config.eyelidColorY;
            override.separateEyelidColors = config.separateEyelidColors;
            override.rightEyelidIsMain = config.rightEyelidIsMain;
            override.rightEyelidColorX = config.rightEyelidColorX;
            override.rightEyelidColorY = config.rightEyelidColorY;
            override.rightEyelidColorSkinLayer = config.rightEyelidColorSkinLayer;
            override.eyeWidth = config.eyeWidth;
            override.eyeHeight = config.eyeHeight;
            override.disabledEye = config.disabledEye;
            override.eyeSkinLayer = config.eyeSkinLayer;
            override.leftEyeSkinLayer = config.leftEyeSkinLayer;
            override.rightEyeSkinLayer = config.rightEyeSkinLayer;
            override.mouthSkinLayer = config.mouthSkinLayer;
            override.eyelidColorSkinLayer = config.eyelidColorSkinLayer;
            return override;
        }

        private void clamp() {
            if (disabledEye == null) {
                disabledEye = DisabledEye.NONE;
            }
            if (eyeSkinLayer == null) {
                eyeSkinLayer = EyeSkinLayer.BASE;
            }
            if (leftEyeSkinLayer == null) {
                leftEyeSkinLayer = eyeSkinLayer;
            }
            if (rightEyeSkinLayer == null) {
                rightEyeSkinLayer = eyeSkinLayer;
            }
            if (mouthSkinLayer == null) {
                mouthSkinLayer = EyeSkinLayer.BASE;
            }
            if (eyelidColorSkinLayer == null) {
                eyelidColorSkinLayer = EyeSkinLayer.BASE;
            }
            eyeWidth = ReactionsClientConfig.clampEyeWidth(eyeWidth);
            eyeHeight = ReactionsClientConfig.clampEyeHeight(eyeHeight);
            if (ReactionsClientConfig.isBlockedEyeSize(eyeWidth, eyeHeight)) {
                eyeHeight = 2;
            }
            leftEyeX = ReactionsClientConfig.clamp(leftEyeX, 8, 16 - eyeWidth);
            leftEyeY = ReactionsClientConfig.clamp(leftEyeY, 8, 16 - eyeHeight);
            rightEyeX = ReactionsClientConfig.clamp(rightEyeX, 8, 16 - eyeWidth);
            rightEyeY = ReactionsClientConfig.clamp(rightEyeY, 8, 16 - eyeHeight);
            leftMouthX = ReactionsClientConfig.clamp(leftMouthX, 8, 15);
            leftMouthY = ReactionsClientConfig.clamp(leftMouthY, 8, 15);
            rightMouthX = ReactionsClientConfig.clamp(rightMouthX, 8, 15);
            rightMouthY = ReactionsClientConfig.clamp(rightMouthY, 8, 15);
            eyelidColorX = ReactionsClientConfig.clamp(eyelidColorX, 0, 63);
            eyelidColorY = ReactionsClientConfig.clamp(eyelidColorY, 0, 63);
            if (rightEyelidColorSkinLayer == null) {
                rightEyelidColorSkinLayer = eyelidColorSkinLayer;
            }
            rightEyelidColorX = ReactionsClientConfig.clamp(rightEyelidColorX < 0 ? eyelidColorX : rightEyelidColorX, 0, 63);
            rightEyelidColorY = ReactionsClientConfig.clamp(rightEyelidColorY < 0 ? eyelidColorY : rightEyelidColorY, 0, 63);
        }
    }
}
