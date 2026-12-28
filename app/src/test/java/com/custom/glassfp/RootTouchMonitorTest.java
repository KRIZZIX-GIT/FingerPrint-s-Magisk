package com.custom.glassfp;

import android.view.Surface;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class RootTouchMonitorTest {

    @Test
    public void parseGeteventP_selectsPixel8Touchscreen() {
        String sample =
            "add device 1: /dev/input/event0\n" +
            "  name:     \"gpio_keys\"\n" +
            "  events:\n" +
            "    KEY (0001): 0072 0073\n" +
            "add device 2: /dev/input/event2\n" +
            "  name:     \"goog_touch_interface\"\n" +
            "  events:\n" +
            "    KEY (0001): 014a\n" +
            "    ABS (0003): 002f  : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0\n" +
            "                0035  : value 0, min 0, max 10799, fuzz 0, flat 0, resolution 0\n" +
            "                0036  : value 0, min 0, max 23999, fuzz 0, flat 0, resolution 0\n" +
            "                0039  : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0\n" +
            "  input props:\n" +
            "    INPUT_PROP_DIRECT\n" +
            "add device 3: /dev/input/event4\n" +
            "  name:     \"uinput-stylus\"\n" +
            "  events:\n" +
            "    ABS (0003): 0035  : value 0, min 0, max 1079, fuzz 0, flat 0, resolution 0\n" +
            "                0036  : value 0, min 0, max 2399, fuzz 0, flat 0, resolution 0\n";

        RootTouchMonitor.TouchDeviceInfo dev = RootTouchMonitor.parseGeteventP(sample);
        assertNotNull(dev);
        assertEquals("/dev/input/event2", dev.path);
        assertEquals("goog_touch_interface", dev.name);
        assertEquals(0, dev.minX);
        assertEquals(10799, dev.maxX);
        assertEquals(0, dev.minY);
        assertEquals(23999, dev.maxY);
        assertTrue(dev.directProp);
    }

    @Test
    public void mapRawToScreen_scalesSubpixelAndRotations() {
        RootTouchMonitor.TouchDeviceInfo dev =
            new RootTouchMonitor.TouchDeviceInfo("/dev/input/event2", "fts", 0, 10799, 0, 23999, true);

        // Center-bottom UDFPS on Pixel 8 (540, 1800) in portrait
        float[] pt0 = RootTouchMonitor.mapRawToScreen(dev, 5400, 18000, 1080, 2400, Surface.ROTATION_0);
        assertEquals(540f, pt0[0], 1.5f);
        assertEquals(1800f, pt0[1], 1.5f);

        // 180-degree rotation
        float[] pt180 = RootTouchMonitor.mapRawToScreen(dev, 5400, 18000, 1080, 2400, Surface.ROTATION_180);
        assertEquals(540f, pt180[0], 1.5f);
        assertEquals(600f, pt180[1], 1.5f);
    }

    @Test
    public void mtEventParser_handlesTypeBAndRetainedAxis() {
        RootTouchMonitor.MtEventParser parser = new RootTouchMonitor.MtEventParser();
        List<int[]> touches = new ArrayList<>();
        RootTouchMonitor.MtEventParser.RawTouchCallback cb = (x, y) -> touches.add(new int[]{x, y});

        // First touch down at (5400, 18000)
        parser.feedLine("0003 0039 00000001", cb);
        parser.feedLine("0003 0035 00001518", cb); // 5400
        parser.feedLine("0003 0036 00004650", cb); // 18000
        parser.feedLine("0001 014a 00000001", cb);
        parser.feedLine("0000 0000 00000000", cb);

        assertEquals(1, touches.size());
        assertEquals(5400, touches.get(0)[0]);
        assertEquals(18000, touches.get(0)[1]);

        // Move while still down — should NOT emit a second touch down
        parser.feedLine("0003 0035 00001520", cb);
        parser.feedLine("0000 0000 00000000", cb);
        assertEquals(1, touches.size());

        // Finger up
        parser.feedLine("0003 0039 ffffffff", cb);
        parser.feedLine("0001 014a 00000000", cb);
        parser.feedLine("0000 0000 00000000", cb);
        assertEquals(1, touches.size());

        // Second touch down at exact same X (only Y re-emitted by Type B driver)
        parser.feedLine("0003 0039 00000002", cb);
        parser.feedLine("0003 0036 00004652", cb); // 18002
        parser.feedLine("0001 014a 00000001", cb);
        parser.feedLine("0000 0000 00000000", cb);

        assertEquals(2, touches.size());
        assertEquals(0x1520, touches.get(1)[0]);
        assertEquals(0x4652, touches.get(1)[1]);
    }

    private static void putU16(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xff);
        b[off + 1] = (byte) ((v >> 8) & 0xff);
    }

    private static void putI32(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xff);
        b[off + 1] = (byte) ((v >> 8) & 0xff);
        b[off + 2] = (byte) ((v >> 16) & 0xff);
        b[off + 3] = (byte) ((v >> 24) & 0xff);
    }

    private static byte[] encode(int eventSize, int type, int code, int value) {
        byte[] b = new byte[eventSize];
        int hdr = eventSize == 24 ? 16 : 8;
        // timeval left as arbitrary non-zero bytes to ensure it is skipped
        for (int i = 0; i < hdr; i++) b[i] = (byte) (0xA0 + i);
        putU16(b, hdr, type);
        putU16(b, hdr + 2, code);
        putI32(b, hdr + 4, value);
        return b;
    }

    private static void checkBinaryStream(int eventSize) throws Exception {
        int[][] seq = {
            {0x0003, 0x0039, 0x0000002a},       // ABS_MT_TRACKING_ID = 42
            {0x0003, 0x0035, 555},              // X (Pixel 8 goodix_ts0 is 1:1)
            {0x0003, 0x0036, 1754},             // Y
            {0x0001, 0x014a, 1},                // BTN_TOUCH down
            {0x0000, 0x0000, 0},                // SYN_REPORT
            {0x0003, 0x0039, 0xffffffff},       // tracking id -1 (finger up)
            {0x0001, 0x014a, 0},
            {0x0000, 0x0000, 0},
            {0x0003, 0x0039, 0x0000002b},       // second touch, X retained
            {0x0003, 0x0036, 1760},
            {0x0000, 0x0000, 0},
        };
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        for (int[] e : seq) bos.write(encode(eventSize, e[0], e[1], e[2]));
        // Deliver in odd-sized chunks to exercise partial reads
        java.io.InputStream in = new java.io.ByteArrayInputStream(bos.toByteArray()) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(len, 5));
            }
        };

        RootTouchMonitor.MtEventParser parser = new RootTouchMonitor.MtEventParser();
        List<int[]> touches = new ArrayList<>();
        RootTouchMonitor.MtEventParser.RawTouchCallback cb = (x, y) -> touches.add(new int[]{x, y});
        byte[] buf = new byte[eventSize];
        int[] ev = new int[3];
        int count = 0;
        while (RootTouchMonitor.readFully(in, buf, eventSize)) {
            assertTrue(RootTouchMonitor.decodeInputEvent(buf, 0, eventSize, ev));
            assertEquals(seq[count][0], ev[0]);
            assertEquals(seq[count][1], ev[1]);
            assertEquals(seq[count][2], ev[2]);
            parser.feedEvent(ev[0], ev[1], ev[2], cb);
            count++;
        }
        assertEquals(seq.length, count);
        assertEquals(2, touches.size());
        assertEquals(555, touches.get(0)[0]);
        assertEquals(1754, touches.get(0)[1]);
        assertEquals(555, touches.get(1)[0]);
        assertEquals(1760, touches.get(1)[1]);
    }

    @Test
    public void binaryInputEvent_64bit_24bytes() throws Exception {
        checkBinaryStream(24);
    }

    @Test
    public void binaryInputEvent_32bit_16bytes() throws Exception {
        checkBinaryStream(16);
    }

    @Test
    public void decodeInputEvent_rejectsUnknownSizeAndShortBuffer() {
        int[] out = new int[3];
        assertFalse(RootTouchMonitor.decodeInputEvent(new byte[24], 0, 20, out));
        assertFalse(RootTouchMonitor.decodeInputEvent(new byte[10], 0, 16, out));
    }

    @Test
    public void parseGeteventP_selectsPixel8GoodixTouchscreen() {
        String sample =
            "add device 1: /dev/input/event2\n" +
            "  name:     \"goodix_fingerprint\"\n" +
            "  events:\n" +
            "    KEY (0001): 0074\n" +
            "add device 2: /dev/input/event3\n" +
            "  name:     \"goodix_ts0\"\n" +
            "  events:\n" +
            "    KEY (0001): 014a\n" +
            "    ABS (0003): 002f  : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0\n" +
            "                0035  : value 0, min 0, max 1079, fuzz 0, flat 0, resolution 0\n" +
            "                0036  : value 0, min 0, max 2399, fuzz 0, flat 0, resolution 0\n" +
            "  input props:\n" +
            "    INPUT_PROP_DIRECT\n";
        RootTouchMonitor.TouchDeviceInfo dev = RootTouchMonitor.parseGeteventP(sample);
        assertNotNull(dev);
        assertEquals("/dev/input/event3", dev.path);
        assertEquals(1079, dev.maxX);
        assertEquals(2399, dev.maxY);
        float[] pt = RootTouchMonitor.mapRawToScreen(dev, 555, 1754, 1080, 2400, Surface.ROTATION_0);
        assertEquals(555f, pt[0], 1.0f);
        assertEquals(1754f, pt[1], 1.0f);
    }
}
