import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/** Adds LWJGL 2's internal Display fields to Pylon's Display: other programs read them, and Pylon has none. */
public class PylonDisplay implements Opcodes {
    static final String D = "org/lwjgl/opengl/Display";
    static final Set<String> SYNC = new HashSet<>(Arrays.asList("update", "processMessages", "create", "setDisplayMode", "setFullscreen", "setLocation", "setTitle", "destroy"));
    static int hooks;

    static byte[] patch(byte[] b) {
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(r, ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(ASM5, w) {
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                MethodVisitor m = super.visitMethod(a, n, d, s, e);
                if (!SYNC.contains(n) || !d.endsWith(")V")) return m;
                return new MethodVisitor(ASM5, m) {
                    public void visitInsn(int op) {
                        if (op == RETURN) { hooks++; super.visitMethodInsn(INVOKESTATIC, D, "lwjgl2Fields", "()V", false); }
                        super.visitInsn(op);
                    }
                };
            }
            public void visitEnd() {
                for (String f : new String[] {"x", "y", "width", "height"}) super.visitField(ACC_PRIVATE | ACC_STATIC, f, "I", null, null).visitEnd();
                for (String f : new String[] {"fullscreen", "window_created", "window_resized", "window_resizable"}) super.visitField(ACC_PRIVATE | ACC_STATIC, f, "Z", null, null).visitEnd();
                super.visitField(ACC_PRIVATE | ACC_STATIC, "title", "Ljava/lang/String;", null, null).visitEnd();
                MethodVisitor m = super.visitMethod(ACC_PRIVATE | ACC_STATIC, "lwjgl2Fields", "()V", null, null);
                m.visitCode();
                call(m, "isCreated", "Z", "window_created");
                call(m, "getTitle", "Ljava/lang/String;", "title");
                Label out = new Label();
                m.visitFieldInsn(GETSTATIC, D, "window_created", "Z");
                m.visitJumpInsn(IFEQ, out);
                call(m, "getX", "I", "x");
                call(m, "getY", "I", "y");
                call(m, "getWidth", "I", "width");
                call(m, "getHeight", "I", "height");
                call(m, "isFullscreen", "Z", "fullscreen");
                m.visitLabel(out);
                m.visitFrame(F_SAME, 0, null, 0, null);
                m.visitInsn(RETURN);
                m.visitMaxs(1, 0);
                m.visitEnd();
                super.visitEnd();
            }
        }, 0);
        return w.toByteArray();
    }

    static void call(MethodVisitor m, String n, String d, String f) {
        m.visitMethodInsn(INVOKESTATIC, D, n, "()" + d, false);
        m.visitFieldInsn(PUTSTATIC, D, f, d);
    }

    public static void main(String[] a) throws Exception {
        try (ZipFile z = new ZipFile(a[0]); ZipOutputStream o = new ZipOutputStream(new FileOutputStream(a[1]))) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                ByteArrayOutputStream c = new ByteArrayOutputStream();
                byte[] k = new byte[65536];
                try (InputStream in = z.getInputStream(x)) { for (int n; (n = in.read(k)) > 0; ) c.write(k, 0, n); }
                byte[] b = c.toByteArray();
                if (x.getName().equals(D + ".class")) b = patch(b);
                ZipEntry y = new ZipEntry(x.getName());
                y.setTime(0);
                o.putNextEntry(y);
                o.write(b);
                o.closeEntry();
            }
        }
        System.out.println("hooks " + hooks);
    }
}
