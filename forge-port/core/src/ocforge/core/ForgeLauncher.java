package ocforge.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.jar.Manifest;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.minecraft.launchwrapper.LaunchClassLoader;

public class ForgeLauncher extends FabricLauncherBase {
    private final LaunchClassLoader cl;
    ForgeLauncher(LaunchClassLoader cl) { this.cl = cl; }
    public void addToClassPath(Path path, String... prefixes) {
        try { cl.addURL(path.toUri().toURL()); } catch (MalformedURLException e) { throw new RuntimeException(e); }
    }
    public void setAllowedPrefixes(Path path, String... prefixes) {}
    public void setValidParentClassPath(Collection<Path> paths) {}
    public EnvType getEnvironmentType() { return EnvType.CLIENT; }
    public boolean isClassLoaded(String name) {
        try {
            java.lang.reflect.Method m = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
            m.setAccessible(true);
            return m.invoke(cl, name) != null;
        } catch (Exception e) { return false; }
    }
    public Class<?> loadIntoTarget(String name) throws ClassNotFoundException { return cl.loadClass(name); }
    public InputStream getResourceAsStream(String name) { return cl.getResourceAsStream(name); }
    public ClassLoader getTargetClassLoader() { return cl; }
    public byte[] getClassByteArray(String name, boolean transform) throws IOException { return cl.getClassBytes(name.replace('/', '.')); }
    public Manifest getManifest(Path p) { return null; }
    public String getEntrypoint() { return "net.minecraft.client.main.Main"; }
    public List<Path> getClassPath() { return Collections.emptyList(); }
}
