package ocforge.core;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.Session;
import org.lwjgl.input.Keyboard;

/**
 * F9 in the menus: switch between the account the launcher started the game with and offline names.
 * Only names are stored. Offline names need a game started with a Microsoft account, as in the launcher.
 */
public final class Accounts extends GuiScreen {
    private static final int MAX = 8, KEY = 67; // F9
    private static final List<String> names = new ArrayList<>();
    private static Session original;
    private static boolean down;
    private static File file;

    private final GuiScreen back;
    private GuiTextField input;
    private String note = "";

    private Accounts(GuiScreen back) { this.back = back; }

    static void init(Minecraft mc, File gameDir) {
        original = mc.func_110432_I();
        file = new File(gameDir, "config/oneclient-accounts.txt");
        try {
            if (file.isFile()) for (String n : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) if (valid(n) && names.size() < MAX) names.add(n);
        } catch (Exception e) {
            Boot.LOG.warn("account names", e);
        }
    }

    /** Start of every client tick. */
    public static void tick() {
        if (!Keyboard.isCreated()) return;
        boolean k = Keyboard.isKeyDown(KEY);
        boolean press = k && !down;
        down = k;
        Minecraft mc = Minecraft.func_71410_x();
        if (press && mc.field_71441_e == null && mc.field_71462_r != null && !(mc.field_71462_r instanceof Accounts)) open();
    }

    static void open() {
        Minecraft mc = Minecraft.func_71410_x();
        mc.func_147108_a(new Accounts(mc.field_71462_r));
    }

    static boolean valid(String n) { return n.matches("[A-Za-z0-9_]{3,16}"); }

    /** The launcher only starts the game without a real token for an offline account. */
    static boolean premium() { return original != null && original.func_148254_d() != null && original.func_148254_d().length() > 32; }

    static String current() { return Minecraft.func_71410_x().func_110432_I().func_111285_a(); }

    static boolean isOriginal() { return Minecraft.func_71410_x().func_110432_I() == original; }

    /** null = the account the game was started with. Returns a message for the screen. */
    static String use(String name) {
        Minecraft mc = Minecraft.func_71410_x();
        if (mc.field_71441_e != null) return "Leave the world first";
        if (name != null && !premium()) return "Start the game with a Microsoft account to use offline names";
        if (name != null && !valid(name)) return "3-16 letters, digits or _";
        Session s = original;
        if (name != null) {
            String id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
            s = new Session(name, id, "0", "legacy");
        }
        try {
            Field f = Minecraft.class.getDeclaredField("field_71449_j");
            f.setAccessible(true);
            f.set(mc, s);
        } catch (Exception e) {
            Boot.LOG.error("account switch", e);
            return "Switch failed, see the log";
        }
        Boot.LOG.info("account: {} ({})", s.func_111285_a(), name == null ? "original" : "offline");
        return "Playing as " + s.func_111285_a();
    }

    static String add(String name) {
        if (!valid(name)) return "3-16 letters, digits or _";
        for (String n : names) if (n.equalsIgnoreCase(name)) return "Already in the list";
        if (names.size() >= MAX) return "The list is full (" + MAX + ")";
        names.add(name);
        save();
        return "Added " + name;
    }

    private static void save() {
        try {
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), names, StandardCharsets.UTF_8);
        } catch (Exception e) {
            Boot.LOG.error("account names", e);
        }
    }

    @Override public void func_73866_w_() {
        Keyboard.enableRepeatEvents(true);
        String typed = input == null ? "" : input.func_146179_b();
        field_146292_n.clear();
        int x = field_146294_l / 2 - 100, y = 44;
        field_146292_n.add(new GuiButton(0, x, y, 200, 20, (isOriginal() ? "> " : "") + (premium() ? "Premium: " : "Launcher: ") + original.func_111285_a()));
        for (int i = 0; i < names.size(); i++) {
            y += 22;
            String n = names.get(i);
            field_146292_n.add(new GuiButton(10 + i, x, y, 178, 20, (!isOriginal() && n.equals(current()) ? "> " : "") + "Offline: " + n));
            field_146292_n.add(new GuiButton(30 + i, x + 180, y, 20, 20, "x"));
        }
        y += 30;
        input = new GuiTextField(1, field_146289_q, x + 1, y + 1, 138, 18);
        input.func_146203_f(16);
        input.func_146180_a(typed);
        input.func_146195_b(true);
        field_146292_n.add(new GuiButton(1, x + 144, y, 56, 20, "Add"));
        field_146292_n.add(new GuiButton(2, x, y + 26, 200, 20, "Back"));
    }

    @Override public void func_146281_b() { Keyboard.enableRepeatEvents(false); }

    @Override protected void func_146284_a(GuiButton b) {
        int id = b.field_146127_k;
        if (id == 2) { field_146297_k.func_147108_a(back); return; }
        if (id == 0) note = use(null);
        else if (id == 1) {
            note = add(input.func_146179_b().trim());
            if (note.startsWith("Added")) input.func_146180_a("");
        } else if (id >= 30) {
            String n = names.remove(id - 30);
            save();
            if (!isOriginal() && n.equals(current())) use(null);
            note = "Removed " + n;
        } else note = use(names.get(id - 10));
        func_73866_w_();
    }

    @Override protected void func_73869_a(char c, int key) {
        if (key == 1) { field_146297_k.func_147108_a(back); return; }
        if (key == 28) {
            note = add(input.func_146179_b().trim());
            if (note.startsWith("Added")) input.func_146180_a("");
            func_73866_w_();
            return;
        }
        input.func_146201_a(c, key);
    }

    @Override protected void func_73864_a(int mx, int my, int b) {
        super.func_73864_a(mx, my, b);
        input.func_146192_a(mx, my, b);
    }

    @Override public void func_73876_c() { input.func_146178_a(); }

    @Override public void func_73863_a(int mx, int my, float f) {
        func_146276_q_();
        func_73732_a(field_146289_q, "Accounts", field_146294_l / 2, 14, 0xFFFFFF);
        func_73732_a(field_146289_q, note.isEmpty() ? "Playing as " + current() + (isOriginal() ? "" : " (offline servers only)") : note, field_146294_l / 2, 28, 0xA0A0A0);
        input.func_146194_f();
        super.func_73863_a(mx, my, f);
    }
}
