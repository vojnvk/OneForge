package ocforge.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Minecraft.<init>: once the session is set (the mods' workers read it at once) call Boot.startClient(this). */
public class StartHook implements IClassTransformer {
    public byte[] transform(String name, String transformed, byte[] b) {
        if (b == null) return null;
        if (!"net.minecraft.client.Minecraft".equals(transformed)) return b;
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(r, ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(Opcodes.ASM5, w) {
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                MethodVisitor mv = super.visitMethod(a, n, d, s, e);
                if (n.equals("func_71407_l") && d.equals("()V")) return new MethodVisitor(Opcodes.ASM5, mv) {
                    public void visitCode() {
                        super.visitCode();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "ocforge/core/Accounts", "tick", "()V", false);
                    }
                };
                if (!n.equals("<init>")) return mv;
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    public void visitFieldInsn(int op, String o, String f, String fd) {
                        super.visitFieldInsn(op, o, f, fd);
                        if (op == Opcodes.PUTFIELD && fd.equals("Lnet/minecraft/util/Session;") && f.equals("field_71449_j")) {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "ocforge/core/Boot", "startClient", "(Ljava/lang/Object;)V", false);
                            Boot.LOG.info("start hook installed");
                        }
                    }
                };
            }
        }, 0);
        return w.toByteArray();
    }
}
