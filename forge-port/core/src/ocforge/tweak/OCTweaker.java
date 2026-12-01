package ocforge.tweak;

import java.io.File;
import java.util.List;
import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;

/** Loaded outside the game's class loader, so it only forwards into it. */
public class OCTweaker implements ITweaker {
    private File gameDir;
    private Class<?> boot;

    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        this.gameDir = gameDir == null ? new File(".") : gameDir;
    }

    public void injectIntoClassLoader(LaunchClassLoader cl) {
        try {
            boot = Class.forName("ocforge.core.Boot", true, cl);
            boot.getMethod("init", File.class, LaunchClassLoader.class).invoke(null, gameDir, cl);
        } catch (Throwable t) {
            throw new RuntimeException("OneClient on Forge: start failed", t);
        }
    }

    public String getLaunchTarget() { return null; }

    public String[] getLaunchArguments() {
        try {
            boot.getMethod("preLaunch").invoke(null);
        } catch (Throwable t) {
            throw new RuntimeException("OneClient on Forge: preLaunch failed", t);
        }
        return new String[0];
    }
}
