package cn.kafei.mouse;

import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.util.List;

public class MousemouseCommon {
    public static final String MODID = "mouse";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static KeyMapping CONFIG_KEY;
    private static boolean safetyChordHeld = false;
    private static Screen lastSeenScreen;

    public static void initClient() {
        MinecraftPauseSupport.configure();
        SplitterLauncher.start(Minecraft.getInstance().gameDirectory.toPath());
        InstanceDeviceSelectionService.setSelectedDeviceIds(List.of());
        InputIsolationService.setIsolationEnabled(false);
    }

    public static void onTickStart() {
        VirtualMouseService.savePrevPosition();
    }

    public static void onTickEnd() {
        Minecraft mc = Minecraft.getInstance();
        NativeCharFilter.tick();
        releaseStaleInjectedInputOnScreenChange(mc);
        pollConfigKey(mc);
        boolean chordDown = consumeSafetyConfigChord();
        WindowFocusService.updateNativeMouseCapture(mc, chordDown);
        VirtualMouseService.refreshForCurrentScreen(mc);
        if (chordDown && !safetyChordHeld) {
            mc.setScreen(new DeviceSelectScreen(mc.screen));
        }
        safetyChordHeld = chordDown;
    }

    /**
     * The configurable "open device menu" binding is registered on both loaders
     * but was never polled, so assigning a key in Controls did nothing. Both
     * injected (splitter) and native presses end up as KeyMapping clicks.
     */
    private static void pollConfigKey(Minecraft mc) {
        if (CONFIG_KEY == null) return;
        while (CONFIG_KEY.consumeClick()) {
            if (mc.screen == null || mc.screen instanceof DeviceSelectScreen) {
                mc.setScreen(new DeviceSelectScreen(mc.screen));
            }
        }
    }

    /**
     * Whenever the open screen changes (any screen opens or closes), release all
     * injected input. Vanilla calls KeyMapping.releaseAll() in setScreen; without
     * this reset an injected button pressed in the world would stay held and
     * instantly re-open containers (the "ESC loop" bug).
     */
    private static void releaseStaleInjectedInputOnScreenChange(Minecraft mc) {
        if (mc != null && mc.screen != lastSeenScreen) {
            lastSeenScreen = mc.screen;
            NativeCharFilter.clearPending();
            InjectedKeyboardState.releaseAllInjected();
        }
    }

    public static void onShutdown() {
        InjectedKeyboardState.releaseAllInjected();
        IPCClient.getInstance().disconnect();
        SplitterLauncher.stop();
    }

    public static boolean consumeSafetyConfigChord() {
        return InjectedKeyboardState.isSafetyChordPressed() || isNativeSafetyConfigChordPressed();
    }

    private static boolean isNativeSafetyConfigChordPressed() {
        long window = Minecraft.getInstance().getWindow().getWindow();
        boolean altDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_ALT) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_ALT) == GLFW.GLFW_PRESS;
        boolean f8Down = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_F8) == GLFW.GLFW_PRESS;
        return altDown && f8Down;
    }
}
