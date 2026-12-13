package net.tracen.umapyoi.client.camera;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.item.PonyCameraItem;

/**
 * Looking through a Pony camera, on the holder's own client: a fixed lens zoomed with the wheel, the mouse slowed to
 * match, no hand or HUD but the viewfinder, first person, and a left click that takes an F2 screenshot without the
 * viewfinder in it.
 */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT)
public final class PonyCameraClient implements LayeredDraw.Layer {
    public static final PonyCameraClient VIEWFINDER = new PonyCameraClient();
    public static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "pony_camera");
    /** The lens at 1.0x, in vertical degrees: the same picture for everyone, whatever their FOV setting. */
    static final double BASE_FOV = 70;
    /** Wheel notches to double the zoom. */
    private static final double NOTCHES_PER_DOUBLING = 4;
    private static final int FLASH_TICKS = 4;
    /** Marks on the zoom scale (those inside the camera's range). */
    private static final float[] MARKS = { 0.8F, 1, 2, 4, 6, 8, 16 };
    /** What stays on screen while looking through it. */
    private static final Set<ResourceLocation> SHOWN = Set.of(LAYER, VanillaGuiLayers.CHAT, VanillaGuiLayers.DEBUG_OVERLAY,
            VanillaGuiLayers.SUBTITLE_OVERLAY);
    private static final int WHITE = 0xE0FFFFFF, MARKER = 0xFFFFD84A;

    /** The last zoom of each kind of camera, kept while the game runs. */
    private static final Map<Item, Float> ZOOM = new HashMap<>();
    /** The view to go back to: third person switches to first while looking through it. */
    @Nullable
    private static CameraType restoreView;
    private static boolean shotPending, hideGuiBefore;
    private static int flash;

    private PonyCameraClient() {
    }

    /** The camera the local player is looking through, or null. */
    @Nullable
    static PonyCameraItem viewing(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof PonyCameraItem camera))
            return null;
        return camera;
    }

    static float zoom(PonyCameraItem camera) {
        return Mth.clamp(ZOOM.getOrDefault(camera, 1.0F), camera.minZoom(), camera.maxZoom());
    }

    /** The vertical field of view at this zoom. */
    static double fovAt(float zoom) {
        return 2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(BASE_FOV / 2)) / zoom));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean looking = viewing(minecraft) != null;
        if (looking && !minecraft.options.getCameraType().isFirstPerson()) {
            if (restoreView == null)
                restoreView = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (!looking && restoreView != null) {
            minecraft.options.setCameraType(restoreView);
            restoreView = null;
        }
        if (flash > 0)
            flash--;
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft minecraft = Minecraft.getInstance();
        PonyCameraItem camera = viewing(minecraft);
        if (camera != null && event.usedConfiguredFov() && minecraft.options.getCameraType().isFirstPerson())
            event.setFOV(fovAt(zoom(camera)));
    }

    /** The picture moves as fast under the mouse at 16x as without the camera: turning is slowed to match the lens. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        PonyCameraItem camera = viewing(minecraft);
        if (camera == null)
            return;
        double normal = Math.toRadians(minecraft.options.fov().get()) / 2;
        double ratio = Math.tan(Math.toRadians(fovAt(zoom(camera))) / 2) / Math.tan(normal);
        // Vanilla turns by (0.6 s + 0.2)^3 per pixel, s being the sensitivity.
        double speed = (event.getMouseSensitivity() * 0.6 + 0.2) * Math.cbrt(ratio);
        event.setMouseSensitivity((speed - 0.2) / 0.6);
    }

    /** The wheel zooms: four notches double it. A wider lens below 1.0x is one notch from 1.0x, like switching lenses. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        PonyCameraItem camera = viewing(minecraft);
        double notches = event.getScrollDeltaY();
        if (camera == null || minecraft.screen != null || notches == 0)
            return;
        event.setCanceled(true);
        float zoom = zoom(camera), next;
        boolean wide = camera.minZoom() < 1;
        if (wide && zoom < 1)
            next = notches > 0 ? 1.0F : zoom;
        else if (wide && notches < 0 && zoom <= 1.0001F)
            next = camera.minZoom();
        else
            next = Mth.clamp((float) (zoom * Math.pow(2, notches / NOTCHES_PER_DOUBLING)), 1.0F, camera.maxZoom());
        ZOOM.put(camera, next);
    }

    /** The shutter: hide the viewfinder for one frame and take that frame as an F2 screenshot (onFrameEnd). */
    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS || minecraft.screen != null || viewing(minecraft) == null
                || !minecraft.options.keyAttack.matchesMouse(event.getButton()))
            return;
        event.setCanceled(true);
        if (shotPending)
            return;
        shotPending = true;
        hideGuiBefore = minecraft.options.hideGui;
        minecraft.options.hideGui = true;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.6F));
    }

    @SubscribeEvent
    public static void onFrameEnd(RenderFrameEvent.Post event) {
        if (!shotPending)
            return;
        Minecraft minecraft = Minecraft.getInstance();
        shotPending = false;
        Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                message -> minecraft.execute(() -> minecraft.gui.getChat().addMessage(message)));
        minecraft.options.hideGui = hideGuiBefore;
        flash = FLASH_TICKS;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (viewing(Minecraft.getInstance()) != null)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (!SHOWN.contains(event.getName()) && viewing(Minecraft.getInstance()) != null)
            event.setCanceled(true);
    }

    /** Corner marks, a focus frame in the middle, the zoom and its scale, and the flash after a shot. */
    @Override
    public void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft minecraft = Minecraft.getInstance();
        PonyCameraItem camera = viewing(minecraft);
        if (camera == null || minecraft.options.hideGui)
            return;
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        int inset = Math.max(10, Math.min(w, h) / 12), len = Math.max(12, Math.min(w, h) / 10);
        corners(graphics, inset, inset, w - inset, h - inset, len);
        corners(graphics, w / 2 - 12, h / 2 - 8, w / 2 + 12, h / 2 + 8, 4);
        float zoom = zoom(camera);
        graphics.drawCenteredString(minecraft.font, PonyCameraItem.zoomText(zoom), w / 2, h - inset - 24, 0xFFFFFFFF);
        scale(graphics, camera, zoom, w / 2, h - inset - 10);
        if (flash > 0) {
            float left = (flash - tracker.getGameTimeDeltaPartialTick(false)) / FLASH_TICKS;
            graphics.fill(0, 0, w, h, (int) (Mth.clamp(left, 0, 1) * 200) << 24 | 0xFFFFFF);
        }
    }

    /** The four corners of a rectangle, each line this long. */
    private static void corners(GuiGraphics graphics, int left, int top, int right, int bottom, int len) {
        graphics.fill(left, top, left + len, top + 1, WHITE);
        graphics.fill(left, top, left + 1, top + len, WHITE);
        graphics.fill(right - len, top, right, top + 1, WHITE);
        graphics.fill(right - 1, top, right, top + len, WHITE);
        graphics.fill(left, bottom - 1, left + len, bottom, WHITE);
        graphics.fill(left, bottom - len, left + 1, bottom, WHITE);
        graphics.fill(right - len, bottom - 1, right, bottom, WHITE);
        graphics.fill(right - 1, bottom - len, right, bottom, WHITE);
    }

    /** A log scale of the camera's range with its marks, and a marker under the zoom. */
    private static void scale(GuiGraphics graphics, PonyCameraItem camera, float zoom, int centre, int y) {
        int half = 60;
        double lo = Math.log(camera.minZoom()), span = Math.log(camera.maxZoom()) - lo;
        graphics.fill(centre - half, y, centre + half + 1, y + 1, WHITE);
        for (float mark : MARKS) {
            if (mark < camera.minZoom() - 1e-3 || mark > camera.maxZoom() + 1e-3)
                continue;
            int x = centre - half + (int) Math.round((Math.log(mark) - lo) / span * 2 * half);
            graphics.fill(x, y - 3, x + 1, y, WHITE);
        }
        int x = centre - half + (int) Math.round((Math.log(zoom) - lo) / span * 2 * half);
        graphics.fill(x - 1, y + 2, x + 2, y + 5, MARKER);
    }
}
