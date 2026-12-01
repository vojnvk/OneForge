package net.fabricmc.loader.impl;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.ObjectShare;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.impl.metadata.BuiltinModMetadata;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.ModMetadataParser;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import net.fabricmc.loader.impl.util.DefaultLanguageAdapter;
import ocforge.core.Boot;
import ocforge.core.ModBox;

/** Stands in for Fabric Loader's own implementation; the game underneath is Forge. */
public final class FabricLoaderImpl extends net.fabricmc.loader.FabricLoader {
    public static final FabricLoaderImpl INSTANCE = InitHelper.get();
    public static final class InitHelper {
        private static FabricLoaderImpl instance;
        public static FabricLoaderImpl get() { return instance == null ? instance = new FabricLoaderImpl() : instance; }
    }

    private final Map<String, ModBox> mods = new LinkedHashMap<>();
    private final List<ModBox> order = new ArrayList<>();
    private final Map<String, List<Entry>> entries = new HashMap<>();
    private final Map<String, LanguageAdapter> adapters = new HashMap<>();
    private final Map<String, String> adapterClasses = new HashMap<>();
    private final ObjectShare share = new ObjectShareImpl();
    private Path gameDir;
    public Object game;

    private final class Entry {
        final ModBox mod;
        final String adapter, value;
        final Map<Class<?>, Object> made = new HashMap<>();
        Entry(ModBox mod, String adapter, String value) { this.mod = mod; this.adapter = adapter; this.value = value; }
        synchronized <T> T get(Class<T> type) throws Exception {
            Object o = made.get(type);
            if (o == null) {
                LanguageAdapter a = adapter(adapter);
                if (a == null) throw new IllegalStateException("no language adapter " + adapter);
                made.put(type, o = a.create(mod, value, type));
            }
            return type.cast(o);
        }
    }

    private LanguageAdapter adapter(String n) throws Exception {
        if (n == null || n.isEmpty() || n.equals("default")) return DefaultLanguageAdapter.INSTANCE;
        LanguageAdapter a = adapters.get(n);
        if (a == null && adapterClasses.containsKey(n)) {
            a = (LanguageAdapter) Class.forName(adapterClasses.get(n), true, getClass().getClassLoader()).getDeclaredConstructor().newInstance();
            adapters.put(n, a);
        }
        return a;
    }

    public void setup(File dir, File[] jars) throws Exception {
        gameDir = dir.getCanonicalFile().toPath();
        builtin("minecraft", "1.8.9", "Minecraft");
        builtin("java", System.getProperty("java.specification.version").replaceFirst("^1\\.", ""), "Java");
        builtin("fabricloader", "0.20.1", "Fabric Loader");
        builtin("pylon", "0.3.0", "Pylon");
        builtin("mixinextras", "0.5.6", "MixinExtras");
        VersionOverrides vo = new VersionOverrides();
        DependencyOverrides dep = new DependencyOverrides(gameDir.resolve("config"));
        Map<String, String> parents = new HashMap<>();
        for (File f : jars) {
            try (ZipFile z = new ZipFile(f)) {
                ZipEntry e = z.getEntry("fabric.mod.json");
                if (e == null) continue;
                LoaderModMetadata m;
                try (InputStream in = z.getInputStream(e)) {
                    m = ModMetadataParser.parseMetadata(in, f.getPath(), Collections.<String>emptyList(), vo, dep, false);
                }
                ModBox b = new ModBox(m, f.toPath());
                mods.put(m.getId(), b);
                order.add(b);
                ZipEntry pe = z.getEntry("META-INF/ocforge.properties");
                if (pe != null) {
                    Properties pr = new Properties();
                    try (InputStream in = z.getInputStream(pe)) { pr.load(in); }
                    if (pr.getProperty("parent") != null) parents.put(m.getId(), pr.getProperty("parent"));
                }
            } catch (Exception x) {
                Boot.LOG.error("cannot read " + f, x);
            }
        }
        for (Map.Entry<String, String> e : parents.entrySet()) {
            ModBox c = mods.get(e.getKey()), p = mods.get(e.getValue());
            if (c != null && p != null) { c.parent = p; p.children.add(c); }
        }
        for (ModBox b : order) {
            adapterClasses.putAll(b.meta.getLanguageAdapterDefinitions());
            for (String k : b.meta.getEntrypointKeys())
                for (EntrypointMetadata em : b.meta.getEntrypoints(k))
                    entries.computeIfAbsent(k, q -> new ArrayList<>()).add(new Entry(b, em.getAdapter(), em.getValue()));
        }
    }

    private void builtin(String id, String v, String name) {
        mods.put(id, new ModBox(new BuiltinModMetadata.Builder(id, v).setName(name).build()));
    }

    public Collection<ModBox> boxes() { return order; }

    private List<Entry> list(String key) {
        List<Entry> l = entries.get(key);
        return l == null ? Collections.<Entry>emptyList() : l;
    }

    public <T> List<T> getEntrypoints(String key, Class<T> type) {
        List<T> r = new ArrayList<>();
        for (Entry e : list(key)) {
            try { r.add(e.get(type)); } catch (Throwable t) { Boot.LOG.error("entrypoint " + key + " of " + e.mod.id, t); }
        }
        return r;
    }

    public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
        List<EntrypointContainer<T>> r = new ArrayList<>();
        for (final Entry e : list(key)) {
            r.add(new EntrypointContainer<T>() {
                public T getEntrypoint() { try { return e.get(type); } catch (Exception x) { throw new RuntimeException(x); } }
                public ModContainer getProvider() { return e.mod; }
                public String getDefinition() { return e.value; }
            });
        }
        return r;
    }

    public <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker) {
        for (Entry e : list(key)) {
            long t = System.nanoTime();
            try {
                invoker.accept(e.get(type));
                Boot.LOG.info(key + " " + e.mod.id + " ok (" + (System.nanoTime() - t) / 1000000 + " ms)");
            } catch (Throwable x) {
                Boot.LOG.error(key + " entrypoint failed: " + e.mod.id, x);
            }
        }
    }

    public ObjectShare getObjectShare() { return share; }

    public MappingResolver getMappingResolver() {
        // names were converted at build time, so every namespace is the running one
        return new MappingResolver() {
            public Collection<String> getNamespaces() { return Arrays.asList("official", "intermediary"); }
            public String getCurrentRuntimeNamespace() { return "intermediary"; }
            public String mapClassName(String ns, String n) { return n; }
            public String unmapClassName(String ns, String n) { return n; }
            public String mapFieldName(String ns, String o, String n, String d) { return n; }
            public String mapMethodName(String ns, String o, String n, String d) { return n; }
        };
    }

    public Optional<ModContainer> getModContainer(String id) { return Optional.ofNullable((ModContainer) mods.get(id)); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Collection<ModContainer> getAllMods() { return (Collection) Collections.unmodifiableCollection(mods.values()); }
    public boolean isModLoaded(String id) { return mods.containsKey(id); }
    public boolean isDevelopmentEnvironment() { return false; }
    public EnvType getEnvironmentType() { return EnvType.CLIENT; }
    public String getRawGameVersion() { return "1.8.9"; }
    public Object getGameInstance() { return game; }
    public Path getGameDir() { return gameDir; }
    public File getGameDirectory() { return gameDir.toFile(); }
    public Path getConfigDir() { Path p = gameDir.resolve("config"); p.toFile().mkdirs(); return p; }
    public File getConfigDirectory() { return getConfigDir().toFile(); }
    public String[] getLaunchArguments(boolean sanitize) { return new String[0]; }
    public Path getModsDirectory0() { return gameDir.resolve("mods"); }
    public net.fabricmc.loader.impl.game.GameProvider getGameProvider() { return null; }
}
