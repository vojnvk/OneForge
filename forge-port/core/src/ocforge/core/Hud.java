package ocforge.core;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

/** Sends Forge's text event around the vanilla HUD, so Forge HUD mods keep drawing. */
public final class Hud {
    private static Constructor<?> text;
    private static Object bus;
    private static Method post;
    private static Field font, res;
    private static Method draw, width, scaledW;
    private static boolean broken;

    public static void text(Object parent) {
        if (broken) return;
        try {
            if (text == null) {
                Class<?> ev = Class.forName("net.minecraftforge.client.event.RenderGameOverlayEvent");
                text = Class.forName("net.minecraftforge.client.event.RenderGameOverlayEvent$Text").getConstructor(ev, ArrayList.class, ArrayList.class);
                bus = Class.forName("net.minecraftforge.common.MinecraftForge").getField("EVENT_BUS").get(null);
                post = bus.getClass().getMethod("post", Class.forName("net.minecraftforge.fml.common.eventhandler.Event"));
                Class<?> mc = Class.forName("net.minecraft.client.Minecraft");
                font = mc.getField("field_71466_p");
                res = ev.getField("resolution");
                Class<?> fr = Class.forName("net.minecraft.client.gui.FontRenderer");
                draw = fr.getMethod("func_175063_a", String.class, float.class, float.class, int.class);
                width = fr.getMethod("func_78256_a", String.class);
                scaledW = Class.forName("net.minecraft.client.gui.ScaledResolution").getMethod("func_78326_a");
            }
            ArrayList<String> l = new ArrayList<>(), r = new ArrayList<>();
            if ((Boolean) post.invoke(bus, text.newInstance(parent, l, r)) || l.isEmpty() && r.isEmpty()) return;
            Object f = font.get(FabricHolder.mc());
            int w = (Integer) scaledW.invoke(res.get(parent)), y = 2;
            for (String s : l) { if (s != null && !s.isEmpty()) draw.invoke(f, s, 2f, (float) y, 14737632); y += 9; }
            y = 2;
            for (String s : r) { if (s != null && !s.isEmpty()) draw.invoke(f, s, (float) (w - 2 - (Integer) width.invoke(f, s)), (float) y, 14737632); y += 9; }
        } catch (Throwable t) {
            broken = true;
            Boot.LOG.error("HUD text event", t);
        }
    }

    private static final class FabricHolder {
        static Object mc() { return net.fabricmc.loader.impl.FabricLoaderImpl.INSTANCE.game; }
    }
}
