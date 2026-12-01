package ocforge.core;

import java.io.File;
import java.util.Arrays;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixins;

public final class Boot {
    public static final Logger LOG = LogManager.getLogger("OneClientForge");
    private static boolean started;
    private static LaunchClassLoader loader;
    private static File gameDir;

    public static void init(File gameDir, LaunchClassLoader cl) throws Exception {
        File dir = new File(System.getProperty("ocforge.dir", new File(gameDir, "oneclient-forge").getPath()));
        for (String p : new String[] {"kotlin.", "kotlinx.", "net.kyori.", "com.twelvemonkeys.", "net.fabricmc.loader.",
                "org.slf4j.", "com.electronwill.", "it.unimi.", "org.commonmark.", "org.yaml."}) {
            cl.addTransformerExclusion(p);
        }
        File[] jars = new File(dir, "jars").listFiles((d, n) -> n.endsWith(".jar"));
        if (jars == null) throw new IllegalStateException("no jars in " + dir);
        Arrays.sort(jars);
        for (File f : jars) cl.addURL(f.toURI().toURL());
        // Pylon loads org.lwjgl.* in its own loader; the extra LWJGL modules and natives the mods bring must be visible there
        java.lang.reflect.Field pf = LaunchClassLoader.class.getDeclaredField("parent");
        pf.setAccessible(true);
        java.lang.reflect.Method add = java.net.URLClassLoader.class.getDeclaredMethod("addURL", java.net.URL.class);
        add.setAccessible(true);
        Object parent = pf.get(cl);
        cl.addClassLoaderExclusion("xyz.wagyourtail.jvmdg.");
        LOG.info("LWJGL loader: " + parent.getClass().getName());
        if (parent.getClass().getName().startsWith("pl.tomgirl.")) {
            for (File f : jars) {
                try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
                    if (z.stream().anyMatch(e -> e.getName().contains("org/lwjgl/") || e.getName().startsWith("org/apache/lucene/") || e.getName().startsWith("xyz/wagyourtail/"))) add.invoke(parent, f.toURI().toURL());
                }
            }
        }
        FabricLauncherBase.setLauncher(new ForgeLauncher(cl));
        FabricLoaderImpl fl = FabricLoaderImpl.INSTANCE;
        fl.setup(gameDir, jars);
        LOG.info("{} Fabric mods present", fl.getAllMods().size());
        for (ModBox m : fl.boxes()) if (m.classTweaker() != null) Widener.read(m);
        LOG.info("{} classes with widened access", Widener.size());
        loader = cl;
        Boot.gameDir = gameDir;
        if (Boolean.getBoolean("ocforge.collect")) Mixins.registerErrorHandlerClass("ocforge.core.Collect");
        for (ModBox m : fl.boxes()) {
            for (String c : m.meta.getMixinConfigs(EnvType.CLIENT)) {
                if (cl.getResource(c) == null) { LOG.error("{}: missing mixin config {}", m.id, c); continue; }
                try { Mixins.addConfiguration(c); } catch (Throwable t) { LOG.error(m.id + ": mixin config " + c + " rejected", t); }
            }
        }
    }

    /** Runs after FML's renaming transformer is in place, so ours see SRG names. */
    public static void preLaunch() {
        try {
            PreMixin.install(loader, new Widener(), new PreMixin());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        loader.registerTransformer("ocforge.core.StartHook");
        loader.registerTransformer("ocforge.core.HudFix");
        FabricLoaderImpl.INSTANCE.invokeEntrypoints("preLaunch", PreLaunchEntrypoint.class, PreLaunchEntrypoint::onPreLaunch);
    }

    /** Called from Minecraft's constructor once the game directory and session are known. */
    public static void startClient(Object game) {
        if (started) return;
        started = true;
        FabricLoaderImpl fl = FabricLoaderImpl.INSTANCE;
        fl.game = game;
        Accounts.init((net.minecraft.client.Minecraft) game, gameDir);
        fl.invokeEntrypoints("main", ModInitializer.class, ModInitializer::onInitialize);
        fl.invokeEntrypoints("client", ClientModInitializer.class, ClientModInitializer::onInitializeClient);
        LOG.info("entrypoints done");
        // Forge creates these maps when the multiplayer screen opens; OneClient pings servers from the main menu before that
        try {
            Class<?> h = Class.forName("net.minecraftforge.fml.client.FMLClientHandler");
            h.getMethod("setupServerList").invoke(h.getMethod("instance").invoke(null));
            LOG.info("server list ready");
        } catch (Throwable t) {
            LOG.error("server list", t);
        }
        if (System.getProperty("ocforge.drive") != null) DevDrive.start(game);
    }
}
