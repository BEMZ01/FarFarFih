package info.bemz.farfarfih;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.mojang.math.Axis;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.Random;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

public final class FishingMinigameScreen extends Screen {
    private static final double MAX_WAYPOINT_TURN = Math.toRadians(65);
    private static final double DEFAULT_SPRITE_ANGLE_OFFSET = -83.0;
    private static final double DEFAULT_ANGLE_SMOOTHING = 12.0;
    private static final double DEFAULT_SWIM_WIGGLE_DEGREES = 14.0;
    private static final double DEFAULT_SWIM_WIGGLE_FREQUENCY = 9.0;
    private static final Map<Item, SpriteOrientation> SPRITE_ORIENTATIONS = new ConcurrentHashMap<>();
    private final Config.Difficulty difficulty;
    private final ItemStack previewStack;
    private final Random random = new Random();
    private final List<Waypoint> waypoints = new ArrayList<>(3);
    private double progress;
    private double targetX;
    private double targetY;
    private double velocityX;
    private double velocityY;
    private double control1X;
    private double control1Y;
    private double control2X;
    private double control2Y;
    private double curveProgress;
    private double curveDuration;
    private double curveEndAngle;
    private double previewItemAngle;
    private double mouseX;
    private double mouseY;
    private double burstTimer;
    private double pulseTime;
    private double itemFloatTime;
    private double spriteAngleOffset = DEFAULT_SPRITE_ANGLE_OFFSET;
    private double angleSmoothing = DEFAULT_ANGLE_SMOOTHING;
    private double swimWiggleDegrees = DEFAULT_SWIM_WIGGLE_DEGREES;
    private double swimWiggleFrequency = DEFAULT_SWIM_WIGGLE_FREQUENCY;
    private double debugGreenAngle;
    private double debugRedAngle;
    private int soundTickCounter;
    private boolean cursorInside;
    private boolean rotationDebugMenuOpen;
    private boolean resolved;
    private boolean openSoundPlayed;
    private boolean previewItemAngleInitialized;
    private boolean initialized;
    private int previousWidth;
    private int previousHeight;

    private FishingMinigameScreen(int difficultyTier, ItemStack previewStack) {
        super(Component.translatable("screen.farfarfih.fishing.title"));
        this.difficulty = Config.difficulty(difficultyTier);
        this.progress = Config.startingProgress();
        this.previewStack = previewStack.copy();
    }

    public static void open(int difficultyTier, ItemStack previewStack) {
        Minecraft.getInstance().setScreen(new FishingMinigameScreen(difficultyTier, previewStack));
    }

    public static void closeFromServer() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof FishingMinigameScreen screen) {
            screen.resolved = true;
            minecraft.setScreen(null);
        }
    }

    @Override
    protected void init() {
        if (!initialized) {
            targetX = width / 2.0;
            targetY = height / 2.0;
            mouseX = targetX;
            mouseY = targetY;
            cursorInside = true;
            double initialAngle = random.nextDouble() * Math.PI * 2.0;
            waypoints.clear();
            waypoints.add(new Waypoint(targetX, targetY));
            waypoints.add(generateWaypoint(waypoints.get(0), initialAngle));
            initialAngle = angleBetween(waypoints.get(0), waypoints.get(1));
            velocityX = Math.cos(initialAngle) * difficulty.speed();
            velocityY = Math.sin(initialAngle) * difficulty.speed();
            waypoints.add(generateWaypoint(waypoints.get(1), initialAngle));
            startCurve();
            initialized = true;
            playClientSound(SoundEvents.FISHING_BOBBER_RETRIEVE, 1.2F);
            openSoundPlayed = true;
        } else if (previousWidth > 0 && previousHeight > 0) {
            resizePlayArea();
        }
        previousWidth = width;
        previousHeight = height;

        if (Config.debugPath()) {
            addRenderableWidget(Button.builder(
                            Component.literal(rotationDebugMenuOpen ? "Close tuning" : "Rotation tuning"),
                            button -> {
                                rotationDebugMenuOpen = !rotationDebugMenuOpen;
                                if (rotationDebugMenuOpen) {
                                    debugGreenAngle = Math.toDegrees(previewItemAngle);
                                    debugRedAngle = Math.toDegrees(Math.atan2(
                                            waypoints.get(1).y() - targetY,
                                            waypoints.get(1).x() - targetX));
                                }
                                PacketDistributor.sendToServer(
                                        new FishingNetwork.DebugMenuPayload(rotationDebugMenuOpen));
                                rebuildWidgets();
                            })
                    .bounds(width - 128, 8, 120, 20).build());
            if (rotationDebugMenuOpen) {
                int x = 8;
                int y = 91;
                addDebugSlider(x, y, "Sprite angle offset (deg)", spriteAngleOffset, -180, 180, 1,
                        value -> spriteAngleOffset = value, () -> spriteAngleOffset, "%.0f");
                addDebugSlider(x, y += 23, "Green line angle (deg)", debugGreenAngle, -180, 180, 1,
                        value -> {
                            debugGreenAngle = value;
                            previewItemAngle = Math.toRadians(value);
                        }, () -> debugGreenAngle, "%.0f");
                addDebugSlider(x, y += 23, "Red line angle (deg)", debugRedAngle, -180, 180, 1,
                        value -> debugRedAngle = value, () -> debugRedAngle, "%.0f");
                addDebugSlider(x, y += 23, "Target X (%)", positionPercent(targetX, width), 0, 100, 1,
                        value -> targetX = width * value / 100.0,
                        () -> positionPercent(targetX, width), "%.0f");
                addDebugSlider(x, y += 23, "Target Y (%)", positionPercent(targetY, height), 0, 100, 1,
                        value -> targetY = height * value / 100.0,
                        () -> positionPercent(targetY, height), "%.0f");
                addDebugSlider(x, y += 23, "Next dot X (%)", positionPercent(waypoints.get(1).x(), width), 0, 100, 1,
                        value -> setNextWaypointPosition(width * value / 100.0, waypoints.get(1).y()),
                        () -> positionPercent(waypoints.get(1).x(), width), "%.0f");
                addDebugSlider(x, y += 23, "Next dot Y (%)", positionPercent(waypoints.get(1).y(), height), 0, 100, 1,
                        value -> setNextWaypointPosition(waypoints.get(1).x(), height * value / 100.0),
                        () -> positionPercent(waypoints.get(1).y(), height), "%.0f");
                addDebugSlider(x, y += 23, "Turn smoothing", angleSmoothing, 0.5, 30, 0.5,
                        value -> angleSmoothing = value, () -> angleSmoothing, "%.1f");
                addDebugSlider(x, y += 23, "Swim wiggle (deg)", swimWiggleDegrees, 0, 45, 1,
                        value -> swimWiggleDegrees = value, () -> swimWiggleDegrees, "%.0f");
                addDebugSlider(x, y += 23, "Wiggle frequency", swimWiggleFrequency, 0, 20, 0.5,
                        value -> swimWiggleFrequency = value, () -> swimWiggleFrequency, "%.1f");
            }
        }
    }

    private void resizePlayArea() {
        double scaleX = width / (double) previousWidth;
        double scaleY = height / (double) previousHeight;
        targetX *= scaleX;
        targetY *= scaleY;
        mouseX *= scaleX;
        mouseY *= scaleY;
        double[] bounds = waypointBounds();
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            waypoints.set(index, new Waypoint(
                    clamp(waypoint.x() * scaleX, bounds[0], bounds[1]),
                    clamp(waypoint.y() * scaleY, bounds[2], bounds[3])));
        }
        control1X = clamp(control1X * scaleX, bounds[0], bounds[1]);
        control1Y = clamp(control1Y * scaleY, bounds[2], bounds[3]);
        control2X = clamp(control2X * scaleX, bounds[0], bounds[1]);
        control2Y = clamp(control2Y * scaleY, bounds[2], bounds[3]);
        updateCurvePosition();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void tick() {
        super.tick();
        if (rotationDebugMenuOpen) {
            return;
        }
        pulseTime += 0.05;
        soundTickCounter++;

        if (cursorInside) {
            progress = Math.min(1.0, progress + Config.catchRate());
            if (soundTickCounter % 3 == 0) {
                float pitch = (float) (0.8 + 1.0 * progress);
                playClientSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, pitch, 0.35F);
            }
        } else {
            progress = Math.max(0.0, progress - Config.escapeRate());
            if (progress < 0.25 && soundTickCounter % 6 == 0) {
                playClientSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.55F, 0.1F);
            }
        }

        if (progress >= 1.0) {
            resolve(true);
        } else if (progress <= 0.0) {
            resolve(false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.flush();
        renderBlurredBackground(partialTick);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        float deltaSeconds = Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() / 20.0F;
        if (!rotationDebugMenuOpen) {
            updateTarget(deltaSeconds);
            updatePreviewItemAngle(deltaSeconds);
            updateCursorState(mouseX, mouseY);
        }
        itemFloatTime += Math.max(0.0F, deltaSeconds);

        int radius = difficulty.radius();

        boolean inside = cursorInside;
        int tint = inside ? 0x26FFFFFF : 0x26FF4545;
        int ringColor = inside ? 0xFFE8FFF0 : 0xFFFFAAA5;
        int centerX = (int) Math.round(targetX);
        int centerY = (int) Math.round(targetY);
        drawCircle(graphics, centerX, centerY, Math.max(3, radius - 4), tint);
        drawRing(graphics, centerX, centerY, radius + 2, 7, 0x88000000);
        drawProgressArc(graphics, centerX, centerY, radius + 1, 5, 1.0, 0x88000000);
        drawRing(graphics, centerX, centerY, radius, 3, ringColor);
        drawProgressArc(graphics, centerX, centerY, radius + 1, 3, 1.0, 0x663FFFFF);
        drawProgressArc(graphics, centerX, centerY, radius + 1, 3, progress, 0xFFF6D77A);
        if (Config.debugPath()) {
            for (Waypoint waypoint : waypoints) {
                drawCircle(graphics, (int) Math.round(waypoint.x()), (int) Math.round(waypoint.y()), 4, 0xFFFF0000);
            }
        }
        drawPreviewItem(graphics);
        drawCursorReticle(graphics, mouseX, mouseY, inside, partialTick);
        if (Config.debugPath() && !previewStack.isEmpty()) {
            drawFishOrientationDebug(graphics);
        }
        if (rotationDebugMenuOpen && Config.debugPath()) {
            graphics.fill(4, 72, 236, 328, 0xCC101820);
            graphics.drawString(font, "Icon rotation tuning", 8, 77, 0xFFFFFFFF, true);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void addDebugSlider(int x, int y, String label, double initial, double min, double max, double step,
                                DoubleConsumer setter, DoubleSupplier getter, String format) {
        addRenderableWidget(new DebugSlider(x, y, label, initial, min, max, step, setter, getter, format));
    }

    private void setNextWaypointPosition(double x, double y) {
        waypoints.set(1, new Waypoint(x, y));
    }

    private static double positionPercent(double position, int dimension) {
        return dimension <= 0 ? 0 : position * 100.0 / dimension;
    }

    private void updateCursorState(double cursorX, double cursorY) {
        boolean inside = squaredDistance(cursorX, cursorY, targetX, targetY)
                <= (double) difficulty.radius() * difficulty.radius();
        if (inside != cursorInside) {
            if (inside) {
                playClientSound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.6F, 0.4F);
            } else {
                playClientSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.4F);
            }
            cursorInside = inside;
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        super.mouseClicked(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            if (rotationDebugMenuOpen) {
                rotationDebugMenuOpen = false;
                PacketDistributor.sendToServer(new FishingNetwork.DebugMenuPayload(false));
                rebuildWidgets();
            } else {
                resolve(false);
            }
        }
        return true;
    }

    @Override
    public void onClose() {
        resolve(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void updateTarget(float deltaSeconds) {
        double remaining = Math.max(0, deltaSeconds);
        while (remaining > 0) {
            double step = Math.min(remaining, 0.05);
            if (difficulty.speedBursts() && burstTimer <= 0 && random.nextDouble() < step * 0.3) {
                burstTimer = 0.45;
            }
            burstTimer = Math.max(0, burstTimer - step);

            double speedMultiplier = burstTimer > 0 ? 1.5 : 1.0;
            double secondsToCurveEnd = (1.0 - curveProgress) * curveDuration / speedMultiplier;
            double movementTime = Math.min(step, secondsToCurveEnd);
            curveProgress = Math.min(1.0, curveProgress + movementTime * speedMultiplier / curveDuration);
            updateCurvePosition();
            remaining -= movementTime;

            if (curveProgress >= 1.0) {
                advanceWaypoint();
            }
        }
    }

    private void startCurve() {
        Waypoint start = waypoints.get(0);
        Waypoint end = waypoints.get(1);
        Waypoint next = waypoints.get(2);
        double distance = Math.hypot(end.x() - start.x(), end.y() - start.y());
        double startAngle = Math.atan2(velocityY, velocityX);
        curveEndAngle = angleBetween(start, next);
        double handle = distance / 3.0;
        control1X = start.x() + Math.cos(startAngle) * handle;
        control1Y = start.y() + Math.sin(startAngle) * handle;
        control2X = end.x() - Math.cos(curveEndAngle) * handle;
        control2Y = end.y() - Math.sin(curveEndAngle) * handle;
        clampCurveControls();
        curveDuration = Math.max(0.05, distance / difficulty.speed());
        curveProgress = 0;
        updateCurvePosition();
    }

    private void advanceWaypoint() {
        targetX = waypoints.get(1).x();
        targetY = waypoints.get(1).y();
        velocityX = Math.cos(curveEndAngle) * difficulty.speed();
        velocityY = Math.sin(curveEndAngle) * difficulty.speed();
        waypoints.remove(0);
        double forwardAngle = angleBetween(waypoints.get(0), waypoints.get(1));
        waypoints.add(generateWaypoint(waypoints.get(1), forwardAngle));
        startCurve();
    }

    private Waypoint generateWaypoint(Waypoint origin, double forwardAngle) {
        double desiredDistance = Math.max(60, Math.min(260,
                difficulty.speed() * difficulty.directionChangeSeconds()
                        * (1.0 + random.nextDouble() * 0.4)));
        Waypoint candidate = tryGenerateWaypoint(origin, forwardAngle, desiredDistance);
        if (candidate != null) {
            return candidate;
        }

        double inwardAngle = Math.atan2(height / 2.0 - origin.y(), width / 2.0 - origin.x());
        candidate = tryGenerateWaypoint(origin, inwardAngle, desiredDistance);
        if (candidate != null) {
            return candidate;
        }

        double[] bounds = waypointBounds();
        double maxDistance = Math.max(
                Math.max(Math.abs(bounds[0] - origin.x()), Math.abs(bounds[1] - origin.x())),
                Math.max(Math.abs(bounds[2] - origin.y()), Math.abs(bounds[3] - origin.y())));
        double fallbackDistance = Math.min(desiredDistance, Math.max(1, maxDistance));
        double x = clamp(origin.x() + Math.cos(inwardAngle) * fallbackDistance, bounds[0], bounds[1]);
        double y = clamp(origin.y() + Math.sin(inwardAngle) * fallbackDistance, bounds[2], bounds[3]);
        if (Math.hypot(x - origin.x(), y - origin.y()) < 1) {
            x = clamp(origin.x() + Math.cos(forwardAngle) * fallbackDistance, bounds[0], bounds[1]);
            y = clamp(origin.y() + Math.sin(forwardAngle) * fallbackDistance, bounds[2], bounds[3]);
        }
        return new Waypoint(x, y);
    }

    private Waypoint tryGenerateWaypoint(Waypoint origin, double baseAngle, double desiredDistance) {
        double[] bounds = waypointBounds();
        double minDistance = Math.min(60, desiredDistance * 0.5);
        for (int attempt = 0; attempt < 96; attempt++) {
            double angle = baseAngle + (random.nextDouble() * 2.0 - 1.0) * MAX_WAYPOINT_TURN;
            double distance = desiredDistance * (0.9 + random.nextDouble() * 0.3);
            double x = origin.x() + Math.cos(angle) * distance;
            double y = origin.y() + Math.sin(angle) * distance;
            if (x >= bounds[0] && x <= bounds[1] && y >= bounds[2] && y <= bounds[3]
                    && Math.hypot(x - origin.x(), y - origin.y()) >= minDistance) {
                return new Waypoint(x, y);
            }
        }
        return null;
    }

    private double[] waypointBounds() {
        double halfWidth = Math.max(0, Math.min(220, (width - difficulty.radius() * 2.0 - 20) / 2.0));
        double halfHeight = Math.max(0, Math.min(140, (height - difficulty.radius() * 2.0 - 20) / 2.0));
        return new double[] {
                width / 2.0 - halfWidth, width / 2.0 + halfWidth,
                height / 2.0 - halfHeight, height / 2.0 + halfHeight
        };
    }

    private void clampCurveControls() {
        double[] bounds = waypointBounds();
        control1X = clamp(control1X, bounds[0], bounds[1]);
        control1Y = clamp(control1Y, bounds[2], bounds[3]);
        control2X = clamp(control2X, bounds[0], bounds[1]);
        control2Y = clamp(control2Y, bounds[2], bounds[3]);
    }

    private void updateCurvePosition() {
        double inverseProgress = 1.0 - curveProgress;
        Waypoint start = waypoints.get(0);
        Waypoint end = waypoints.get(1);
        targetX = inverseProgress * inverseProgress * inverseProgress * start.x()
                + 3.0 * inverseProgress * inverseProgress * curveProgress * control1X
                + 3.0 * inverseProgress * curveProgress * curveProgress * control2X
                + curveProgress * curveProgress * curveProgress * end.x();
        targetY = inverseProgress * inverseProgress * inverseProgress * start.y()
                + 3.0 * inverseProgress * inverseProgress * curveProgress * control1Y
                + 3.0 * inverseProgress * curveProgress * curveProgress * control2Y
                + curveProgress * curveProgress * curveProgress * end.y();

        velocityX = (3.0 * inverseProgress * inverseProgress * (control1X - start.x())
                + 6.0 * inverseProgress * curveProgress * (control2X - control1X)
                + 3.0 * curveProgress * curveProgress * (end.x() - control2X)) / curveDuration;
        velocityY = (3.0 * inverseProgress * inverseProgress * (control1Y - start.y())
                + 6.0 * inverseProgress * curveProgress * (control2Y - control1Y)
                + 3.0 * curveProgress * curveProgress * (end.y() - control2Y)) / curveDuration;
    }

    private void drawPreviewItem(GuiGraphics graphics) {
        ItemStack stackToRender = getPreviewItemStack();
        Minecraft minecraft = Minecraft.getInstance();
        float bob = (float) Math.sin(itemFloatTime * 3.2) * 1.2F;
        float scale = difficulty.radius() * 1.25F;
        SpriteOrientation orientation = SPRITE_ORIENTATIONS.computeIfAbsent(
                stackToRender.getItem(), item -> detectSpriteOrientationSafely(minecraft, stackToRender));

        double mathAngle = previewItemAngle;
        boolean movingLeft = Math.cos(previewItemAngle) < 0;
        float swimWiggle = (float) (Math.sin(itemFloatTime * swimWiggleFrequency)
                * Math.toRadians(swimWiggleDegrees));

        if (Config.debugPath()) {
            graphics.drawString(minecraft.font, String.format(Locale.ROOT, "baseAngle=%.0f deg",
                            spriteBaseAngleDegrees(orientation.baseAngle())),
                    10, 10, 0xFFFFFFFF);
            graphics.drawString(minecraft.font, String.format("previewItemAngle=%.2f", previewItemAngle),
                    10, 22, 0xFFFFFFFF);
            graphics.drawString(minecraft.font, String.format("mathAngle=%.2f", mathAngle),
                    10, 34, 0xFFFFFFFF);
            graphics.drawString(minecraft.font, String.format("swimWiggle=%.2f", swimWiggle),
                    10, 46, 0xFFFFFFFF);
        }

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(targetX, targetY + bob, 100);

        if (orientation.roundSprite()) {
            pose.scale(scale, -scale, scale);
            double flipAmount = smoothFacingFlip(previewItemAngle);
            pose.mulPose(Axis.YP.rotation((float) (Math.PI * flipAmount)));
            double tilt = Math.clamp(Math.sin(mathAngle), -0.35, 0.35) * 0.4;
            pose.mulPose(Axis.ZP.rotation((float) (movingLeft ? -tilt : tilt)));
            pose.mulPose(Axis.YP.rotation(swimWiggle));
        } else {
            pose.scale(scale, -scale, scale);
            double baseAngle = orientation.baseAngle() + Math.toRadians(spriteAngleOffset);
            double flipAmount = smoothFacingFlip(previewItemAngle);
            pose.mulPose(Axis.YP.rotation((float) (Math.PI * flipAmount)));
            double rightRotation = baseAngle - previewItemAngle;
            double leftRotation = previewItemAngle - Math.PI + baseAngle;
            double rotationDifference = Math.atan2(
                    Math.sin(leftRotation - rightRotation), Math.cos(leftRotation - rightRotation));
            double targetRotation = rightRotation + rotationDifference * flipAmount;
            pose.mulPose(Axis.ZP.rotation((float) targetRotation));
            pose.mulPose(Axis.YP.rotation(swimWiggle));
        }



        var buffers = minecraft.renderBuffers().bufferSource();
        minecraft.getItemRenderer().renderStatic(
                stackToRender, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, pose, buffers, minecraft.level, 0);
        buffers.endBatch();
        pose.popPose();
    }

    private static SpriteOrientation detectSpriteOrientation(Minecraft minecraft, ItemStack stack) {
        TextureAtlasSprite sprite = minecraft.getItemRenderer()
                .getModel(stack, null, null, 0)
                .getParticleIcon();
        SpriteContents contents = sprite.contents();
        var image = contents.getOriginalImage();
        int width = contents.width();
        int height = contents.height();
        double sumX = 0;
        double sumY = 0;
        int opaquePixels = 0;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if ((image.getPixelRGBA(x, y) >>> 24) == 0) {
                    continue;
                }
                sumX += x;
                sumY += y;
                opaquePixels++;
            }
        }
        if (opaquePixels == 0) {
            return new SpriteOrientation(0.0F, true);
        }

        double centerX = sumX / opaquePixels;
        double centerY = sumY / opaquePixels;
        double xx = 0;
        double yy = 0;
        double xy = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if ((image.getPixelRGBA(x, y) >>> 24) == 0) {
                    continue;
                }
                double dx = x - centerX;
                double dy = y - centerY;
                xx += dx * dx;
                yy += dy * dy;
                xy += dx * dy;
            }
        }

        double axisAngle = 0.5 * Math.atan2(2.0 * xy, xx - yy);
        double anisotropy = Math.hypot(xx - yy, 2.0 * xy) / Math.max(1.0, xx + yy);
        if (anisotropy < 0.25) {
            return new SpriteOrientation(0.0F, true);
        }

        if (Math.cos(axisAngle) - Math.sin(axisAngle) > 0) {
            axisAngle += Math.PI;
        }
        return new SpriteOrientation((float) axisAngle, false);
    }

    private static SpriteOrientation detectSpriteOrientationSafely(Minecraft minecraft, ItemStack stack) {
        try {
            return detectSpriteOrientation(minecraft, stack);
        } catch (RuntimeException exception) {
            return new SpriteOrientation((float) (-3.0 * Math.PI / 4.0), false);
        }
    }

    private record SpriteOrientation(float baseAngle, boolean roundSprite) {}

    private static double spriteBaseAngleDegrees(float baseAngle) {
        return Math.toDegrees(Math.atan2(-Math.sin(baseAngle), Math.cos(baseAngle)));
    }

    private static double smoothFacingFlip(double angle) {
        double normalizedAngle = Math.atan2(Math.sin(angle), Math.cos(angle));
        double transitionStart = Math.toRadians(45.0);
        double transitionEnd = Math.toRadians(130.0);
        double transition = Math.clamp(
                (Math.abs(normalizedAngle) - transitionStart) / (transitionEnd - transitionStart),
                0.0, 1.0);
        return transition * transition * (3.0 - 2.0 * transition);
    }

    private static final class DebugSlider extends AbstractSliderButton {
        private final String label;
        private final double min;
        private final double max;
        private final double step;
        private final DoubleConsumer setter;
        private final DoubleSupplier getter;
        private final String format;

        private DebugSlider(int x, int y, String label, double initial, double min, double max, double step,
                            DoubleConsumer setter, DoubleSupplier getter, String format) {
            super(x, y, 220, 20, Component.empty(), (initial - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.setter = setter;
            this.getter = getter;
            this.format = format;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(Locale.ROOT, format, getter.getAsDouble())));
        }

        @Override
        protected void applyValue() {
            double raw = min + value * (max - min);
            double adjusted = min + Math.round((raw - min) / step) * step;
            adjusted = Math.max(min, Math.min(max, adjusted));
            setter.accept(adjusted);
            value = (adjusted - min) / (max - min);
            updateMessage();
        }
    }

    private void updatePreviewItemAngle(float deltaSeconds) {
        Waypoint nextWaypoint = waypoints.get(1);
        double dx = nextWaypoint.x() - targetX;
        double dy = nextWaypoint.y() - targetY;
        ItemStack stackToRender = getPreviewItemStack();
        SpriteOrientation orientation = SPRITE_ORIENTATIONS.computeIfAbsent(
                stackToRender.getItem(),
                item -> detectSpriteOrientationSafely(Minecraft.getInstance(), stackToRender));
        double targetAngle = Math.atan2(dy, dx);
        if (!previewItemAngleInitialized) {
            previewItemAngle = targetAngle;
            previewItemAngleInitialized = true;
            return;
        }

        double angleDifference = Math.atan2(
                Math.sin(targetAngle - previewItemAngle),
                Math.cos(targetAngle - previewItemAngle));
        double smoothing = 1.0 - Math.exp(-angleSmoothing * Math.max(0.0, deltaSeconds));
        previewItemAngle += angleDifference * smoothing;
    }

    private ItemStack getPreviewItemStack() {
        return previewStack.isEmpty() ? Items.COD.getDefaultInstance() : previewStack;
    }

    private void drawFishOrientationDebug(GuiGraphics graphics) {
        ItemStack stack = getPreviewItemStack();
        SpriteOrientation orientation = SPRITE_ORIENTATIONS.get(stack.getItem());
        double directionX = Math.cos(previewItemAngle);
        double directionY = Math.sin(previewItemAngle);
        double arrowLength = Math.max(20.0, difficulty.radius() * 0.8);
        int centerX = (int) Math.round(targetX);
        int centerY = (int) Math.round(targetY);
        int headX = (int) Math.round(targetX + directionX * arrowLength);
        int headY = (int) Math.round(targetY + directionY * arrowLength);

        drawDebugLine(graphics, centerX, centerY, headX, headY, 0xFF40FF80);
        drawCircle(graphics, headX, headY, 4, 0xFF40FF80);
        double redAngle = rotationDebugMenuOpen ? Math.toRadians(debugRedAngle)
                : Math.atan2(waypoints.get(1).y() - targetY, waypoints.get(1).x() - targetX);
        int redHeadX = (int) Math.round(targetX + Math.cos(redAngle) * arrowLength);
        int redHeadY = (int) Math.round(targetY + Math.sin(redAngle) * arrowLength);
        drawDebugLine(graphics, centerX, centerY, redHeadX, redHeadY, 0xFFFF4040);

        String shape = orientation != null && orientation.roundSprite() ? "round" : "elongated";
        float baseAngle = orientation == null ? 0.0F : orientation.baseAngle();
        String diagnostic = String.format(java.util.Locale.ROOT,
                "Head: %.0f deg | Sprite base: %.0f deg | %s",
                Math.toDegrees(previewItemAngle), spriteBaseAngleDegrees(baseAngle), shape);
        graphics.drawString(font, diagnostic, 8, 58, 0xFFFFFFFF, true);
    }

    private static void drawDebugLine(
            GuiGraphics graphics, int startX, int startY, int endX, int endY, int color) {
        int segments = Math.max(Math.abs(endX - startX), Math.abs(endY - startY));
        if (segments == 0) {
            graphics.fill(startX, startY, startX + 1, startY + 1, color);
            return;
        }
        for (int step = 0; step <= segments; step++) {
            int x = startX + (endX - startX) * step / segments;
            int y = startY + (endY - startY) * step / segments;
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static double angleBetween(Waypoint from, Waypoint to) {
        return Math.atan2(to.y() - from.y(), to.x() - from.x());
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private void drawCursorReticle(GuiGraphics graphics, int cursorX, int cursorY, boolean inside, float partialTick) {
        double wave = 0.5 + 0.5 * Math.sin((pulseTime + partialTick / 20.0) * 7.0);
        int radius = inside ? 3 + (int) Math.round(wave) : 2;
        int glow = inside ? 0x667CFFB1 : 0x66FF7770;
        int color = inside ? 0xFFE8FFF0 : 0xFFFFC2BE;
        drawCircle(graphics, cursorX, cursorY, radius + 3, glow);
        drawCircle(graphics, cursorX, cursorY, radius, color);
        drawCircle(graphics, cursorX, cursorY, 1, 0xFFFFFFFF);
    }

    private static void drawProgressArc(
            GuiGraphics graphics, int centerX, int centerY, int radius,
            int thickness, double progress, int color) {
        int segments = 120;
        int filledSegments = (int) Math.ceil(segments * progress);
        for (int index = 0; index < filledSegments; index++) {
            double angle = -Math.PI / 2.0 + Math.PI * 2.0 * index / segments;
            int x = centerX + (int) Math.round(Math.cos(angle) * radius);
            int y = centerY + (int) Math.round(Math.sin(angle) * radius);
            graphics.fill(x - thickness / 2, y - thickness / 2,
                    x + (thickness + 1) / 2, y + (thickness + 1) / 2, color);
        }
    }

    private static void drawRing(
            GuiGraphics graphics, int centerX, int centerY, int radius, int thickness, int color) {
        int innerRadius = Math.max(0, radius - thickness);
        for (int y = -radius; y <= radius; y++) {
            int outerHalfWidth = (int) Math.sqrt(Math.max(0, radius * radius - y * y));
            int innerHalfWidth = Math.abs(y) < innerRadius
                    ? (int) Math.sqrt(innerRadius * innerRadius - y * y)
                    : 0;
            if (Math.abs(y) >= innerRadius) {
                graphics.fill(centerX - outerHalfWidth, centerY + y,
                        centerX + outerHalfWidth + 1, centerY + y + 1, color);
            } else {
                graphics.fill(centerX - outerHalfWidth, centerY + y,
                        centerX - innerHalfWidth, centerY + y + 1, color);
                graphics.fill(centerX + innerHalfWidth + 1, centerY + y,
                        centerX + outerHalfWidth + 1, centerY + y + 1, color);
            }
        }
    }

    private static void drawCircle(GuiGraphics graphics, int centerX, int centerY, int radius, int color) {
        for (int y = -radius; y <= radius; y++) {
            int halfWidth = (int) Math.sqrt(radius * radius - y * y);
            graphics.fill(centerX - halfWidth, centerY + y,
                    centerX + halfWidth + 1, centerY + y + 1, color);
        }
    }

    private record Waypoint(double x, double y) {}

    private static void playClientSound(net.minecraft.sounds.SoundEvent sound, float pitch) {
        playClientSound(sound, pitch, 1.0F);
    }

    private static void playClientSound(net.minecraft.sounds.SoundEvent sound, float pitch, float volumeMultiplier) {
        Minecraft minecraft = Minecraft.getInstance();
        if (Config.soundsEnabled()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    sound, pitch, Config.soundVolume() * volumeMultiplier));
        }
    }

    private static double squaredDistance(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    private void resolve(boolean won) {
        if (resolved) {
            return;
        }
        resolved = true;
        if (rotationDebugMenuOpen) {
            PacketDistributor.sendToServer(new FishingNetwork.DebugMenuPayload(false));
        }
        if (won) {
            playClientSound(SoundEvents.FISHING_BOBBER_SPLASH, 1.1F);
        } else {
            playClientSound(SoundEvents.ITEM_BREAK, 0.85F);
        }
        PacketDistributor.sendToServer(new FishingNetwork.FinishPayload(won));
        Minecraft.getInstance().setScreen(null);
    }
}
