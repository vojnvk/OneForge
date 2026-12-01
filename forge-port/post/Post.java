import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/** Redirects calls that Forge's older libraries do not have. args: in.jar out.jar parentId|- */
public class Post {
    static final Set<String> LV = new HashSet<>(Arrays.asList("trace", "debug", "info", "warn", "error", "fatal"));
    static int hits, patched;
    static final Map<String, Map<String, String>> PATCH = new HashMap<>();
    static AnnotationVisitor ann(AnnotationVisitor av, final Map<String, String> m) {
        if (av == null || m == null) return av;
        return new AnnotationVisitor(Opcodes.ASM5, av) {
            public void visit(String n, Object v) {
                if (v instanceof String && m.containsKey(v)) { v = m.get(v); patched++; }
                super.visit(n, v);
            }
            public AnnotationVisitor visitAnnotation(String n, String d) { return ann(super.visitAnnotation(n, d), m); }
            public AnnotationVisitor visitArray(String n) { return ann(super.visitArray(n), m); }
        };
    }
    static final Set<String> SOFT = new HashSet<>();
    /** Makes one injector optional (require = 0). */
    static AnnotationVisitor soft(AnnotationVisitor av, String d) {
        if (!d.contains("/injection/Inject;") && !d.contains("/injection/Redirect;") && !d.contains("/injection/Modify") && !d.contains("/mixinextras/injector/")) return av;
        patched++;
        return new AnnotationVisitor(Opcodes.ASM5, av) {
            public void visit(String n, Object v) { if (!n.equals("require")) super.visit(n, v); }
            public void visitEnd() { super.visit("require", 0); super.visitEnd(); }
        };
    }
    public static void main(String[] a) throws Exception {
        for (String l : Files.readAllLines(Paths.get(System.getProperty("patches")))) {
            String[] p = l.split("[|]");
            if (p.length == 3) PATCH.computeIfAbsent(p[0], k -> new HashMap<>()).put(p[1], p[2]);
        }
        for (String l : Files.readAllLines(Paths.get(System.getProperty("soft")))) if (l.indexOf('#') > 0) { SOFT.add(l.trim()); SOFT.add(l.trim().split("#")[0].replace("!", "")); }
        for (int i = 0; i + 2 < a.length; i += 3) one(a[i], a[i + 1], a[i + 2]);
        System.out.println("redirected calls " + hits + ", patched targets " + patched);
    }
    static void one(String in, String out, String parent) throws Exception {
        try (ZipFile z = new ZipFile(in); ZipOutputStream o = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            o.setLevel(1);
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements();) {
                ZipEntry x = e.nextElement();
                if (x.isDirectory() || x.getName().equals("META-INF/ocforge.properties")) continue;
                byte[] b = z.getInputStream(x).readAllBytes();
                if (x.getName().endsWith(".class") && b.length > 8 && b[0] == (byte) 0xCA) b = fix(b);
                o.putNextEntry(new ZipEntry(x.getName())); o.write(b); o.closeEntry();
            }
            if (!parent.equals("-")) {
                o.putNextEntry(new ZipEntry("META-INF/ocforge.properties"));
                o.write(("parent=" + parent + "\n").getBytes("UTF-8")); o.closeEntry();
            }
        }
    }
    static boolean has(byte[] b, String s) {
        byte[] k = s.getBytes();
        outer: for (int i = 0; i <= b.length - k.length; i++) { for (int j = 0; j < k.length; j++) if (b[i + j] != k[j]) continue outer; return true; }
        return false;
    }
    static byte[] fix(byte[] b) {
        final String self = new ClassReader(b).getClassName();
        if (!PATCH.containsKey(self) && !SOFT.contains(self) && !has(b, "org/apache/logging/log4j/Logger") && !has(b, "com/google/gson/stream/Json") && !has(b, "com/sun/jna/Native")) return b;
        ClassReader r = new ClassReader(b);
        final Map<String, String> pm = PATCH.get(r.getClassName());
        ClassWriter w = new ClassWriter(r, 0);
        final int before = hits + patched;
        r.accept(new ClassVisitor(Opcodes.ASM5, w) {
            public MethodVisitor visitMethod(int acc, String n, String d, String s, String[] ex) {
                return new MethodVisitor(Opcodes.ASM5, super.visitMethod(acc, n, d, s, ex)) {
                    public AnnotationVisitor visitAnnotation(String dd, boolean vis) { if (SOFT.contains("!" + self + "#" + n) && (dd.contains("/injection/") || dd.contains("/mixinextras/injector/"))) { patched++; return null; } AnnotationVisitor v0 = ann(super.visitAnnotation(dd, vis), pm); return SOFT.contains(self + "#" + n) ? soft(v0, dd) : v0; }
                    public void visitMethodInsn(int op, String o, String m, String md, boolean itf) {
                        if (op == Opcodes.INVOKEINTERFACE && o.equals("org/apache/logging/log4j/Logger") && LV.contains(m)
                                && md.startsWith("(Ljava/lang/String;Ljava/lang/Object;")) {
                            hits++;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "ocforge/core/LogX", m, "(L" + o + ";" + md.substring(1), false);
                            return;
                        }
                        // JNA 5 "load" is JNA 3 "loadLibrary"
                        if (op == Opcodes.INVOKESTATIC && o.equals("com/sun/jna/Native") && m.equals("load") && md.endsWith(")Lcom/sun/jna/Library;")) {
                            hits++;
                            super.visitMethodInsn(op, o, "loadLibrary", md.replace(")Lcom/sun/jna/Library;", ")Ljava/lang/Object;"), false);
                            super.visitTypeInsn(Opcodes.CHECKCAST, "com/sun/jna/Library");
                            return;
                        }
                        if (op == Opcodes.INVOKEVIRTUAL && o.equals("com/google/gson/stream/JsonReader") && m.equals("getPath")) {
                            hits++;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "ocforge/core/LogX", "getPath", "(Lcom/google/gson/stream/JsonReader;)Ljava/lang/String;", false);
                            return;
                        }
                        if (op == Opcodes.INVOKEVIRTUAL && o.equals("com/google/gson/stream/JsonWriter") && m.equals("value") && md.startsWith("(Ljava/lang/Boolean;)")) {
                            hits++;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "ocforge/core/LogX", "value", "(Lcom/google/gson/stream/JsonWriter;Ljava/lang/Boolean;)Lcom/google/gson/stream/JsonWriter;", false);
                            return;
                        }
                        super.visitMethodInsn(op, o, m, md, itf);
                    }
                };
            }
        }, 0);
        return hits + patched == before ? b : w.toByteArray();
    }
}
