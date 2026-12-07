package cn.kafei.mouse;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Filters native (OS-delivered) character events so that only text typed on
 * the keyboard assigned to <b>this</b> instance reaches the focused client's
 * text fields (chat, crafting search, world name inputs, ...).
 *
 * <p>Every physical keyboard delivers its input to the OS-focused window twice:
 * once natively (GLFW key/char callbacks) and once through the splitter, which
 * routes the device to the instance that claimed it. Native {@code keyPress}
 * events were already blocked by {@code KeyboardHandlerMixin}, but vanilla
 * builds text input from the native CHAR callback, so the other player's keys
 * (WASD, space, ...) used to be typed straight into this client's chat while
 * the first player was typing.</p>
 *
 * <p>A native char is allowed only when the matching key was recently injected
 * through the splitter IPC (i.e. it was produced by the keyboard actually bound
 * to this instance). Because the native CHAR callback of a key press usually
 * arrives before the IPC event of the same press is processed, undecided chars
 * are buffered for one tick and re-checked afterwards, so the player's own
 * typing is never lost.</p>
 *
 * <p>Chars that cannot be mapped back to a GLFW key (IME, exotic layouts) are
 * allowed through: blocking them would break typing there, and those layouts
 * are outside the mod's split-keyboard scope.</p>
 */
public final class NativeCharFilter {
    private static final long FLUSH_DELAY_MS = 50;
    private static final long INJECTION_GRACE_MS = 350;
    private static final int MAX_PENDING = 128;
    private static final ArrayDeque<PendingChar> PENDING = new ArrayDeque<>();

    private record PendingChar(int codePoint, long arrivalMs) {
    }

    private NativeCharFilter() {
    }

    /**
     * Decides whether the native CHAR event may reach the screen right now.
     * Chars that are not allowed (yet) must be queued via {@link #queuePending}.
     */
    public static boolean allowNativeChar(long windowPointer, int codePoint) {
        if (InputIsolationService.isInjectedKeyboardEvent() || InputIsolationService.isReplayedCharEvent()) {
            return true;
        }
        if (!IPCClient.getInstance().hasConnections()) {
            // No devices claimed: this instance does not use routed input at all.
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!InputIsolationService.shouldIsolateKeyboard(windowPointer)) {
            return true;
        }
        int[] keys = codePointToGlfwKeys(codePoint);
        if (keys.length == 0) {
            return true;
        }
        for (int key : keys) {
            if (InjectedKeyboardState.isKeyPressed(key)) {
                return true;
            }
            if (InjectedKeyboardState.isRecentlyInjected(key, INJECTION_GRACE_MS)) {
                return true;
            }
        }
        return false;
    }

    /** Buffers a native char until the matching IPC injection had time to arrive. */
    public static void queuePending(int codePoint) {
        if (PENDING.size() >= MAX_PENDING) {
            PENDING.poll();
        }
        PENDING.add(new PendingChar(codePoint, System.currentTimeMillis()));
    }

    /** Called every client tick: delivers or drops buffered chars once they can be attributed. */
    public static void tick() {
        if (PENDING.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        Iterator<PendingChar> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingChar pending = it.next();
            if (now - pending.arrivalMs() < FLUSH_DELAY_MS) {
                continue;
            }
            it.remove();
            if (!allowNativeChar(mc.getWindow().getWindow(), pending.codePoint())) {
                continue;
            }
            Screen screen = mc.screen;
            if (screen == null || mc.getOverlay() != null) {
                continue;
            }
            InputIsolationService.beginReplayedCharEvent();
            try {
                Screen.wrapScreenError(
                    () -> screen.charTyped((char) pending.codePoint(), 0),
                    "charTyped event handler",
                    screen.getClass().getCanonicalName()
                );
            } finally {
                InputIsolationService.endReplayedCharEvent();
            }
        }
    }

    /** Drops buffered chars (screen change, routing reset) so stale text never spills into a new screen. */
    public static void clearPending() {
        PENDING.clear();
    }

    private static int[] codePointToGlfwKeys(int codePoint) {
        if (codePoint < 0 || codePoint > 0xFFFF) {
            return new int[0];
        }
        char ch = (char) codePoint;
        char lower = Character.toLowerCase(ch);

        int base = latinCharToGlfwKey(lower);
        if (base == GLFW.GLFW_KEY_UNKNOWN) {
            base = russianCharToGlfwKey(lower);
            if (base == GLFW.GLFW_KEY_UNKNOWN) {
                return new int[0];
            }
            return new int[]{base};
        }
        if (ch >= '0' && ch <= '9') {
            // Digits exist on the number row and on the keypad.
            return new int[]{base, GLFW.GLFW_KEY_KP_0 + (ch - '0')};
        }
        return new int[]{base};
    }

    private static int latinCharToGlfwKey(char ch) {
        if (ch >= 'a' && ch <= 'z') {
            return GLFW.GLFW_KEY_A + (ch - 'a');
        }
        if (ch >= '0' && ch <= '9') {
            return GLFW.GLFW_KEY_0 + (ch - '0');
        }
        return switch (ch) {
            case ' ' -> GLFW.GLFW_KEY_SPACE;
            case ',' -> GLFW.GLFW_KEY_COMMA;
            case '.' -> GLFW.GLFW_KEY_PERIOD;
            case '/' -> GLFW.GLFW_KEY_SLASH;
            case ';' -> GLFW.GLFW_KEY_SEMICOLON;
            case '\'' -> GLFW.GLFW_KEY_APOSTROPHE;
            case '[' -> GLFW.GLFW_KEY_LEFT_BRACKET;
            case ']' -> GLFW.GLFW_KEY_RIGHT_BRACKET;
            case '\\' -> GLFW.GLFW_KEY_BACKSLASH;
            case '-' -> GLFW.GLFW_KEY_MINUS;
            case '=' -> GLFW.GLFW_KEY_EQUAL;
            case '`' -> GLFW.GLFW_KEY_GRAVE_ACCENT;
            // Shifted punctuation maps back to its base key (US layout).
            case '!' -> GLFW.GLFW_KEY_1;
            case '@' -> GLFW.GLFW_KEY_2;
            case '#' -> GLFW.GLFW_KEY_3;
            case '$' -> GLFW.GLFW_KEY_4;
            case '%' -> GLFW.GLFW_KEY_5;
            case '^' -> GLFW.GLFW_KEY_6;
            case '&' -> GLFW.GLFW_KEY_7;
            case '*' -> GLFW.GLFW_KEY_8;
            case '(' -> GLFW.GLFW_KEY_9;
            case ')' -> GLFW.GLFW_KEY_0;
            case '"' -> GLFW.GLFW_KEY_APOSTROPHE;
            case ':' -> GLFW.GLFW_KEY_SEMICOLON;
            case '<' -> GLFW.GLFW_KEY_COMMA;
            case '>' -> GLFW.GLFW_KEY_PERIOD;
            case '?' -> GLFW.GLFW_KEY_SLASH;
            case '{' -> GLFW.GLFW_KEY_LEFT_BRACKET;
            case '}' -> GLFW.GLFW_KEY_RIGHT_BRACKET;
            case '|' -> GLFW.GLFW_KEY_BACKSLASH;
            case '~' -> GLFW.GLFW_KEY_GRAVE_ACCENT;
            default -> GLFW.GLFW_KEY_UNKNOWN;
        };
    }

    // Standard Russian ЙЦУКЕН layout: characters map back to their physical QWERTY key.
    private static int russianCharToGlfwKey(char ch) {
        return switch (ch) {
            case 'й' -> GLFW.GLFW_KEY_Q;
            case 'ц' -> GLFW.GLFW_KEY_W;
            case 'у' -> GLFW.GLFW_KEY_E;
            case 'к' -> GLFW.GLFW_KEY_R;
            case 'е' -> GLFW.GLFW_KEY_T;
            case 'н' -> GLFW.GLFW_KEY_Y;
            case 'г' -> GLFW.GLFW_KEY_U;
            case 'ш' -> GLFW.GLFW_KEY_I;
            case 'щ' -> GLFW.GLFW_KEY_O;
            case 'з' -> GLFW.GLFW_KEY_P;
            case 'х' -> GLFW.GLFW_KEY_LEFT_BRACKET;
            case 'ъ' -> GLFW.GLFW_KEY_RIGHT_BRACKET;
            case 'ф' -> GLFW.GLFW_KEY_A;
            case 'ы' -> GLFW.GLFW_KEY_S;
            case 'в' -> GLFW.GLFW_KEY_D;
            case 'а' -> GLFW.GLFW_KEY_F;
            case 'п' -> GLFW.GLFW_KEY_G;
            case 'р' -> GLFW.GLFW_KEY_H;
            case 'о' -> GLFW.GLFW_KEY_J;
            case 'л' -> GLFW.GLFW_KEY_K;
            case 'д' -> GLFW.GLFW_KEY_L;
            case 'ж' -> GLFW.GLFW_KEY_SEMICOLON;
            case 'э' -> GLFW.GLFW_KEY_APOSTROPHE;
            case 'я' -> GLFW.GLFW_KEY_Z;
            case 'ч' -> GLFW.GLFW_KEY_X;
            case 'с' -> GLFW.GLFW_KEY_C;
            case 'м' -> GLFW.GLFW_KEY_V;
            case 'и' -> GLFW.GLFW_KEY_B;
            case 'т' -> GLFW.GLFW_KEY_N;
            case 'ь' -> GLFW.GLFW_KEY_M;
            case 'б' -> GLFW.GLFW_KEY_COMMA;
            case 'ю' -> GLFW.GLFW_KEY_PERIOD;
            case 'ё' -> GLFW.GLFW_KEY_GRAVE_ACCENT;
            default -> GLFW.GLFW_KEY_UNKNOWN;
        };
    }
}
