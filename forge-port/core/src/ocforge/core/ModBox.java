package ocforge.core;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;

/** One Fabric mod (or a built-in id) as the mods see it. */
public class ModBox implements ModContainer {
    public final String id;
    public final LoaderModMetadata meta;
    private final ModMetadata plain;
    private final Path jar;
    private Path root;
    public ModBox parent;
    public final List<ModContainer> children = new ArrayList<>();

    public ModBox(LoaderModMetadata meta, Path jar) { this.id = meta.getId(); this.meta = meta; this.plain = meta; this.jar = jar; }
    public ModBox(ModMetadata meta) { this.id = meta.getId(); this.meta = null; this.plain = meta; this.jar = null; }

    public String classTweaker() { return meta == null ? null : meta.getClassTweaker(); }
    public ModMetadata getMetadata() { return plain; }
    public synchronized List<Path> getRootPaths() {
        if (jar == null) return Collections.emptyList();
        if (root == null) {
            try {
                FileSystem fs = FileSystems.newFileSystem(jar, (ClassLoader) null);
                root = fs.getRootDirectories().iterator().next();
            } catch (IOException e) { throw new RuntimeException(e); }
        }
        return Collections.singletonList(root);
    }
    public Path getRootPath() { List<Path> l = getRootPaths(); return l.isEmpty() ? null : l.get(0); }
    public Path getPath(String f) { Path r = getRootPath(); return r == null ? null : r.resolve(f); }
    public ModOrigin getOrigin() {
        return new ModOrigin() {
            public Kind getKind() { return parent != null ? Kind.NESTED : jar == null ? Kind.UNKNOWN : Kind.PATH; }
            public List<Path> getPaths() { return jar == null ? Collections.<Path>emptyList() : Collections.singletonList(jar); }
            public String getParentModId() { return parent == null ? null : parent.id; }
            public String getParentSubLocation() { return null; }
        };
    }
    public Optional<ModContainer> getContainingMod() { return Optional.ofNullable((ModContainer) parent); }
    public Collection<ModContainer> getContainedMods() { return children; }
    public String toString() { return id + " " + plain.getVersion(); }
}
