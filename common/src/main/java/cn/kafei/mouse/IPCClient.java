package cn.kafei.mouse;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class IPCClient {
    private static final int PORT = 19091;
    private static final IPCClient INSTANCE = new IPCClient();
    private final List<Connection> connections = new CopyOnWriteArrayList<>();

    public static volatile int lastActiveDeviceId = -1;

    public static IPCClient getInstance() { return INSTANCE; }

    public synchronized void connect(List<Integer> deviceIds) {
        for (int id : deviceIds) {
            Connection c = new Connection(id);
            connections.add(c);
            new Thread(c::run, "ipc-" + id).start();
        }
    }

    public synchronized void reconnect(List<Integer> deviceIds) {
        connections.forEach(Connection::close);
        connections.clear();
        connect(deviceIds);
    }

    public synchronized void disconnect() {
        connections.forEach(Connection::close);
        connections.clear();
    }

    /** True while at least one device is claimed from the splitter (routed input is configured). */
    public synchronized boolean hasConnections() {
        return !connections.isEmpty();
    }

    private static class Connection {
        private final int deviceId;
        private volatile boolean running = true;
        private Socket socket;

        Connection(int deviceId) { this.deviceId = deviceId; }

        void run() {
            // Reconnect forever while running: if the splitter is restarted by the
            // second instance (or crashes and is relaunched), held keys would
            // otherwise never receive a release until the device is re-selected.
            // (The old 400-attempt cap silently gave up after ~5 minutes.)
            while (running) {
                try {
                    socket = new Socket();
                    socket.connect(new InetSocketAddress("127.0.0.1", PORT), 1000);
                    DataInputStream in = new DataInputStream(socket.getInputStream());
                    PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

                    out.println("CLAIM:" + deviceId);
                    String ack = readLine(in);
                    if (!ack.startsWith("ACK:")) {
                        MousemouseCommon.LOGGER.warn("Device {} rejected: {}", deviceId, ack);
                        socket.close();
                        return;
                    }
                    MousemouseCommon.LOGGER.info("Claimed device {}", deviceId);
                    receiveLoop(in);
                    return;
                } catch (ConnectException e) {
                    if (!running) return;
                    try { Thread.sleep(250); } catch (InterruptedException ie) { return; }
                } catch (IOException e) {
                    if (!running) return;
                    MousemouseCommon.LOGGER.warn("IPC error device {}: {} - reconnecting", deviceId, e.getMessage());
                    accumulatedScroll = 0.0;
                    try { Thread.sleep(500); } catch (InterruptedException ie) { return; }
                }
            }
        }

        private void receiveLoop(DataInputStream in) throws IOException {
            // Packet layout (must match splitter.cpp sendKeyboardPacket / sendMousePacket):
            //   keyboard: 0x01 | u8 vk | u8 state (0x01 = release, bit0) | u8 flags
            //   mouse:    0x02 | i16 state | i16 flags | i16 wheelDelta | i32 dx | i32 dy  (14 bytes payload)
            // An unknown packet type must abort the connection: the byte stream has
            // no length field, so silently skipping an unknown type would desync the
            // stream forever (stuck keys, phantom clicks). Throwing triggers the
            // reconnect loop in run().
            while (running) {
                int type = in.readUnsignedByte();
                IPCClient.lastActiveDeviceId = deviceId;
                if (type == 0x01) {
                    int vk = in.readUnsignedByte();
                    int state    = in.readUnsignedByte();
                    in.readUnsignedByte(); // flags
                    handleKey(vk, (state & 0x01) == 0);
                } else if (type == 0x02) {
                    short mouseState = readLittleShort(in);
                    short flags      = readLittleShort(in);
                    short rolling    = readLittleShort(in);
                    int   dx         = readLittleInt(in);
                    int   dy         = readLittleInt(in);
                    handleMouse(mouseState, flags, rolling, dx, dy);
                } else {
                    throw new IOException("Unknown IPC packet type 0x"
                        + Integer.toHexString(type) + " - reconnecting to resync the stream");
                }
            }
        }

        private static String readLine(DataInputStream in) throws IOException {
            StringBuilder sb = new StringBuilder();
            int b;
            while ((b = in.read()) != -1 && b != '\n')
                if (b != '\r') sb.append((char) b);
            return sb.toString();
        }

        private static short readLittleShort(DataInputStream in) throws IOException {
            int b0 = in.readUnsignedByte();
            int b1 = in.readUnsignedByte();
            return (short) ((b1 << 8) | b0);
        }

        private static int readLittleInt(DataInputStream in) throws IOException {
            int b0 = in.readUnsignedByte();
            int b1 = in.readUnsignedByte();
            int b2 = in.readUnsignedByte();
            int b3 = in.readUnsignedByte();
            return (b3 << 24) | (b2 << 16) | (b1 << 8) | b0;
        }

        void close() {
            running = false;
            try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        }
    }

    private static void handleKey(int windowsVk, boolean pressed) {
        KeyboardInjectionService.handleKey(windowsVk, pressed);
    }

    private static void handleMouse(short state, short flags, short rolling, int dx, int dy) {
        Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            InputIsolationService.RoutedInputMode routedInputMode = InputIsolationService.getRoutedInputMode(mc);
            boolean acceptingInput = routedInputMode.isWorld() || routedInputMode.isScreen();
            if (!acceptingInput) {
                // Input is not accepted (loading overlay, exiting world, isolation off).
                // Release events must still be processed, otherwise injected buttons stay
                // pressed and the player keeps walking / clicking after control returns.
                clearWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_LEFT, (state & 0x0002) != 0);
                clearWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT, (state & 0x0008) != 0);
                clearWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_MIDDLE, (state & 0x0020) != 0);
                return;
            }
            if (routedInputMode.isScreen()) {
                VirtualMouseService.enqueueRelativeMove(dx, dy);
                handleVirtualMouseButtons(mc, state);
                VirtualMouseService.handleScroll(mc, rolling);
                return;
            }

            if (routedInputMode.isWorld() && (flags & 0x0001) == 0) {
                WorldMouseService.handleRelativeLook(mc, dx, dy);
            }
            setMouseButton(GLFW.GLFW_MOUSE_BUTTON_LEFT, (state & 0x0001) != 0, (state & 0x0002) != 0);
            setMouseButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT, (state & 0x0004) != 0, (state & 0x0008) != 0);
            setMouseButton(GLFW.GLFW_MOUSE_BUTTON_MIDDLE, (state & 0x0010) != 0, (state & 0x0020) != 0);
            if (routedInputMode.isWorld() && rolling != 0 && mc.player != null) {
                handleHotbarScroll(mc, rolling);
            }
        });
    }

    // Mirror of vanilla MouseHandler.onScroll -> Inventory.swapPaint: respects
    // discreteMouseScroll and mouseWheelSensitivity, accumulates partial wheel
    // deltas and keeps the vanilla direction (wheel up -> previous slot). The
    // splitter sends raw wheel deltas (+120 per notch, like WHEEL_DELTA).
    private static double accumulatedScroll;

    private static void handleHotbarScroll(Minecraft mc, short rolling) {
        double notches = rolling / 120.0;
        boolean discrete = mc.options.discreteMouseScroll().get();
        double sensitivity = mc.options.mouseWheelSensitivity().get();
        double amount = (discrete ? Math.signum(notches) : notches) * sensitivity;
        if (accumulatedScroll != 0.0 && Math.signum(amount) != Math.signum(accumulatedScroll)) {
            accumulatedScroll = 0.0;
        }
        accumulatedScroll += amount;
        int steps = (int) accumulatedScroll;
        if (steps != 0) {
            accumulatedScroll -= steps;
            mc.player.getInventory().swapPaint(steps);
        }
    }

    private static void handleVirtualMouseButtons(Minecraft mc, short state) {
        VirtualMouseService.handleButtonState(mc, GLFW.GLFW_MOUSE_BUTTON_LEFT,
            (state & 0x0001) != 0, (state & 0x0002) != 0);
        VirtualMouseService.handleButtonState(mc, GLFW.GLFW_MOUSE_BUTTON_RIGHT,
            (state & 0x0004) != 0, (state & 0x0008) != 0);
        VirtualMouseService.handleButtonState(mc, GLFW.GLFW_MOUSE_BUTTON_MIDDLE,
            (state & 0x0010) != 0, (state & 0x0020) != 0);
        // Screen-mode releases must also clear world KeyMappings: a button pressed
        // in the world and released over a screen would otherwise stay held.
        releaseWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_LEFT, (state & 0x0002) != 0);
        releaseWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT, (state & 0x0008) != 0);
        releaseWorldMouseButton(GLFW.GLFW_MOUSE_BUTTON_MIDDLE, (state & 0x0020) != 0);
    }

    private static void releaseWorldMouseButton(int btn, boolean up) {
        if (up) {
            KeyMapping.set(InputConstants.Type.MOUSE.getOrCreate(btn), false);
        }
    }

    private static void clearWorldMouseButton(int btn, boolean up) {
        releaseWorldMouseButton(btn, up);
    }

    private static void setMouseButton(int btn, boolean down, boolean up) {
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(btn);
        if (down) { KeyMapping.set(key, true);  KeyMapping.click(key); }
        if (up)   { KeyMapping.set(key, false); }
    }
}
