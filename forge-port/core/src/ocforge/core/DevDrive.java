package ocforge.core;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

/** Test aid: runs "step@seconds" commands on the game thread and saves frames as PNG. */
final class DevDrive {
    static Object mc;

    static void start(Object game) {
        mc = game;
        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            for (String s : System.getProperty("ocforge.drive").split(",")) {
                String[] p = s.split("@");
                long at = t0 + Long.parseLong(p[1]) * 1000;
                try { Thread.sleep(Math.max(0, at - System.currentTimeMillis())); } catch (InterruptedException e) { return; }
                try {
                    java.lang.reflect.Method m = mc.getClass().getMethod("func_152344_a", Runnable.class);
                    m.invoke(mc, (Runnable) () -> step(p[0]));
                } catch (Throwable e) { Boot.LOG.error("drive", e); }
            }
        }, "OC drive");
        t.setDaemon(true);
        t.start();
    }

    private static void step(String s) {
        try {
            if (s.equals("ui")) Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI").getMethod("open").invoke(null);
            else if (s.equals("world")) {
                Class<?> ws = Class.forName("net.minecraft.world.WorldSettings"), gt = Class.forName("net.minecraft.world.WorldSettings$GameType"), wt = Class.forName("net.minecraft.world.WorldType");
                Object o = ws.getConstructor(long.class, gt, boolean.class, boolean.class, wt).newInstance(1L, gt.getEnumConstants()[2], false, false, wt.getField("field_77138_c").get(null));
                mc.getClass().getMethod("func_71371_a", String.class, String.class, ws).invoke(mc, "dev", "dev", o);
            } else if (s.equals("close")) mc.getClass().getMethod("func_147108_a", Class.forName("net.minecraft.client.gui.GuiScreen")).invoke(mc, (Object) null);
            else if (s.startsWith("shot")) shot(s);
            else if (s.equals("acc")) Accounts.open();
            else if (s.startsWith("accadd:")) Boot.LOG.info("ACC " + Accounts.add(s.substring(7)));
            else if (s.startsWith("accuse:")) { Boot.LOG.info("ACC " + Accounts.use(s.length() > 7 ? s.substring(7) : null) + " | session=" + Accounts.current() + " id=" + net.minecraft.client.Minecraft.func_71410_x().func_110432_I().func_148255_b() + " premium=" + Accounts.premium()); }
            else if (s.equals("display")) {
                Class<?> d = Class.forName("org.lwjgl.opengl.Display");
                StringBuilder o = new StringBuilder(d.getClassLoader().getClass().getSimpleName());
                for (String f : new String[] {"x", "y", "width", "height", "fullscreen", "window_created", "title"}) {
                    java.lang.reflect.Field k = d.getDeclaredField(f);
                    k.setAccessible(true);
                    o.append(' ').append(f).append('=').append(k.get(null));
                }
                Boot.LOG.info("DISPLAY " + o + " | getWidth=" + d.getMethod("getWidth").invoke(null) + " getHeight=" + d.getMethod("getHeight").invoke(null));
            }
            Object scr = mc.getClass().getField("field_71462_r").get(mc);
            Boot.LOG.info("DRIVE " + s + " ok, screen=" + (scr == null ? "none" : scr.getClass().getName()));
        } catch (Throwable e) {
            Boot.LOG.error("DRIVE " + s + " failed", e);
        }
    }

    private static void shot(String name) throws Exception {
        int w = mc.getClass().getField("field_71443_c").getInt(mc), h = mc.getClass().getField("field_71440_d").getInt(mc);
        ByteBuffer b = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
        gl.getMethod("glReadBuffer", int.class).invoke(null, 0x0404); // front
        gl.getMethod("glPixelStorei", int.class, int.class).invoke(null, 0x0D05, 1);
        gl.getMethod("glReadPixels", int.class, int.class, int.class, int.class, int.class, int.class, ByteBuffer.class).invoke(null, 0, 0, w, h, 0x1908, 0x1401, b);
        gl.getMethod("glReadBuffer", int.class).invoke(null, 0x0405);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = (y * w + x) * 4;
            img.setRGB(x, h - 1 - y, (b.get(i) & 255) << 16 | (b.get(i + 1) & 255) << 8 | b.get(i + 2) & 255);
        }
        ImageIO.write(img, "png", new File(name + ".png"));
    }
}
