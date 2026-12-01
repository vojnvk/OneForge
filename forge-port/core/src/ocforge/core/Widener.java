package ocforge.core;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Applies the mods' access wideners (already renamed to SRG). */
public class Widener implements IClassTransformer {
    static final class T { boolean pub, ext; Set<String> acc = new HashSet<>(), mut = new HashSet<>(), over = new HashSet<>(), itf = new java.util.LinkedHashSet<>(); }
    private static final Map<String, T> MAP = new HashMap<>();

    static int size() { return MAP.size(); }

    static void read(ModBox m) throws Exception {
        Path p = m.findPath(m.classTweaker()).orElse(null);
        if (p == null) { Boot.LOG.error("{}: class tweaker missing", m.id); return; }
        try (BufferedReader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            r.readLine();
            for (String l; (l = r.readLine()) != null; ) {
                int c = l.indexOf('#');
                if (c >= 0) l = l.substring(0, c);
                String[] t = l.trim().split("\\s+");
                if (t.length < 3) continue;
                String acc = t[0].replace("transitive-", "");
                if (acc.equals("inject-interface")) {
                    int g = t[2].indexOf('<');
                    MAP.computeIfAbsent((t[1]).replace('/', '.'), k -> new T()).itf.add(g < 0 ? t[2] : t[2].substring(0, g));
                    continue;
                }
                T x = MAP.computeIfAbsent(t[2].replace('/', '.'), k -> new T());
                boolean mutable = acc.equals("mutable"), ext = acc.equals("extendable");
                if (t[1].equals("class")) { if (ext) x.ext = true; x.pub = true; }
                else {
                    String k = t[3] + t[4];
                    if (mutable) x.mut.add(k); else if (ext) { x.over.add(k); x.ext = true; x.pub = true; } else x.acc.add(k);
                }
            }
        }
    }

    private static int pub(int a) { return a & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC; }

    public byte[] transform(String name, String transformed, byte[] b) {
        if (b == null) return null;
        final T own = MAP.get(transformed);
        boolean hit = own != null;
        // the InnerClasses entry of a widened nested class is kept in its outer class too
        if (!hit) for (String k : MAP.keySet()) if (k.startsWith(transformed + "$")) { hit = true; break; }
        if (!hit) return b;
        final T t = own == null ? new T() : own;
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(0);
        final String self = transformed.replace('.', '/');
        r.accept(new ClassVisitor(Opcodes.ASM5, w) {
            public void visit(int v, int a, String n, String s, String sup, String[] i) {
                if (t.pub) a = pub(a);
                if (t.ext) a &= ~Opcodes.ACC_FINAL;
                if (!t.itf.isEmpty()) {
                    Set<String> all = new java.util.LinkedHashSet<>(java.util.Arrays.asList(i));
                    all.addAll(t.itf);
                    i = all.toArray(new String[0]);
                }
                super.visit(v, a, n, s, sup, i);
            }
            public void visitInnerClass(String n, String o, String in, int a) {
                T y = MAP.get(n.replace('/', '.'));
                if (y != null && y.pub) a = pub(a);
                if (y != null && y.ext) a &= ~Opcodes.ACC_FINAL;
                super.visitInnerClass(n, o, in, a);
            }
            public FieldVisitor visitField(int a, String n, String d, String s, Object v) {
                if (t.acc.contains(n + d)) a = pub(a);
                if (t.mut.contains(n + d)) a &= ~Opcodes.ACC_FINAL;
                return super.visitField(a, n, d, s, v);
            }
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                if (t.acc.contains(n + d)) {
                    boolean priv = (a & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == Opcodes.ACC_PRIVATE && !n.equals("<init>");
                    a = pub(a);
                    if (priv) a |= Opcodes.ACC_FINAL;
                }
                if (t.over.contains(n + d)) {
                    if ((a & Opcodes.ACC_PUBLIC) == 0) a = a & ~Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED;
                    a &= ~Opcodes.ACC_FINAL;
                }
                return new MethodVisitor(Opcodes.ASM5, super.visitMethod(a, n, d, s, e)) {
                    // a formerly private method must now be called virtually
                    public void visitMethodInsn(int op, String o, String mn, String md, boolean itf) {
                        if (op == Opcodes.INVOKESPECIAL && o.equals(self) && !mn.equals("<init>") && (t.acc.contains(mn + md) || t.over.contains(mn + md))) op = Opcodes.INVOKEVIRTUAL;
                        super.visitMethodInsn(op, o, mn, md, itf);
                    }
                };
            }
        }, 0);
        return w.toByteArray();
    }
}
