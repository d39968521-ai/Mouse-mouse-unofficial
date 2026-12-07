package cn.kafei.mouse;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class InjectedKeyboardState {
    private static final Set<Integer> PRESSED_GLFW_KEYS = ConcurrentHashMap.newKeySet();
    // Timestamps of the last injected press/release per GLFW key. Used by
    // NativeCharFilter to attribute native CHAR events to the keyboard that is
    // actually routed to this instance through the splitter IPC.
    private static final Map<Integer, Long> RECENT_INJECTED = new ConcurrentHashMap<>();
    private static final int[] INJECTED_MOUSE_BUTTONS = {
        GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_MOUSE_BUTTON_MIDDLE
    };

    private InjectedKeyboardState() {
    }

    public static void setKeyPressed(int glfwKey, boolean pressed) {
        if (pressed) {
            PRESSED_GLFW_KEYS.add(glfwKey);
        } else {
            PRESSED_GLFW_KEYS.remove(glfwKey);
        }
        RECENT_INJECTED.put(glfwKey, System.currentTimeMillis());
    }

    /** True when the key was injected (pressed or released) within the last {@code windowMs} milliseconds. */
    public static boolean isRecentlyInjected(int glfwKey, long windowMs) {
        Long at = RECENT_INJECTED.get(glfwKey);
        return at != null && System.currentTimeMillis() - at <= windowMs;
    }

    public static boolean isKeyPressed(int glfwKey) {
        return PRESSED_GLFW_KEYS.contains(glfwKey);
    }

    public static int getModifierMask(int glfwKey, boolean pressed) {
        boolean shift = isModifierPressed(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT)
            || (pressed && isShiftKey(glfwKey));
        boolean control = isModifierPressed(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL)
            || (pressed && isControlKey(glfwKey));
        boolean alt = isModifierPressed(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT)
            || (pressed && isAltKey(glfwKey));
        boolean superKey = isModifierPressed(GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER)
            || (pressed && isSuperKey(glfwKey));

        int modifiers = 0;
        if (shift) modifiers |= GLFW.GLFW_MOD_SHIFT;
        if (control) modifiers |= GLFW.GLFW_MOD_CONTROL;
        if (alt) modifiers |= GLFW.GLFW_MOD_ALT;
        if (superKey) modifiers |= GLFW.GLFW_MOD_SUPER;
        return modifiers;
    }

    public static boolean isSafetyChordPressed() {
        return (isKeyPressed(GLFW.GLFW_KEY_LEFT_ALT) || isKeyPressed(GLFW.GLFW_KEY_RIGHT_ALT))
            && isKeyPressed(GLFW.GLFW_KEY_F8);
    }

    public static void clear() {
        PRESSED_GLFW_KEYS.clear();
        RECENT_INJECTED.clear();
    }

    /**
     * Releases every injected key and mouse button and clears tracked state.
     * Called on screen changes, device re-selection and shutdown so that no
     * injected input ever stays stuck when routing stops.
     */
    public static void releaseAllInjected() {
        for (int key : new ArrayList<>(PRESSED_GLFW_KEYS)) {
            KeyMapping.set(InputConstants.Type.KEYSYM.getOrCreate(key), false);
        }
        PRESSED_GLFW_KEYS.clear();
        RECENT_INJECTED.clear();
        releaseInjectedMouseButtons();
    }

    /**
     * Releases the world KeyMappings for all injected mouse buttons.
     * Used when release events arrive while input is not being accepted
     * (loading overlay, device menu, isolation disabled), so buttons never stick.
     */
    public static void releaseInjectedMouseButtons() {
        for (int button : INJECTED_MOUSE_BUTTONS) {
            KeyMapping.set(InputConstants.Type.MOUSE.getOrCreate(button), false);
        }
    }

    private static boolean isModifierPressed(int leftKey, int rightKey) {
        return isKeyPressed(leftKey) || isKeyPressed(rightKey);
    }

    private static boolean isShiftKey(int glfwKey) {
        return glfwKey == GLFW.GLFW_KEY_LEFT_SHIFT || glfwKey == GLFW.GLFW_KEY_RIGHT_SHIFT;
    }

    private static boolean isControlKey(int glfwKey) {
        return glfwKey == GLFW.GLFW_KEY_LEFT_CONTROL || glfwKey == GLFW.GLFW_KEY_RIGHT_CONTROL;
    }

    private static boolean isAltKey(int glfwKey) {
        return glfwKey == GLFW.GLFW_KEY_LEFT_ALT || glfwKey == GLFW.GLFW_KEY_RIGHT_ALT;
    }

    private static boolean isSuperKey(int glfwKey) {
        return glfwKey == GLFW.GLFW_KEY_LEFT_SUPER || glfwKey == GLFW.GLFW_KEY_RIGHT_SUPER;
    }
}
