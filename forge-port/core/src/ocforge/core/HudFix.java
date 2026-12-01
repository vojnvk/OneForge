package ocforge.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * GuiIngameForge re-implements the vanilla HUD, which the mods' mixins into GuiIngame never see.
 * Here it draws the vanilla HUD (with those mixins) between Forge's own overlay events instead.
 */
public class HudFix implements IClassTransformer, Opcodes {
    static final String F = "net/minecraftforge/client/GuiIngameForge", G = "net/minecraft/client/gui/GuiIngame";
    static final String EV = "net/minecraftforge/client/event/RenderGameOverlayEvent", TY = EV + "$ElementType";
    static final String SR = "net/minecraft/client/gui/ScaledResolution", MC = "net/minecraft/client/Minecraft";

    public byte[] transform(String name, String transformed, byte[] b) {
        if (b == null || !"net.minecraftforge.client.GuiIngameForge".equals(transformed)) return b;
        ClassReader r = new ClassReader(b);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(ASM5, w) {
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                if (n.equals("func_175180_a") && d.equals("(F)V")) return null;
                return super.visitMethod(a, n, d, s, e);
            }
            public void visitEnd() {
                MethodVisitor m = super.visitMethod(ACC_PUBLIC, "func_175180_a", "(F)V", null, null);
                m.visitCode();
                m.visitVarInsn(ALOAD, 0);
                m.visitTypeInsn(NEW, SR); m.visitInsn(DUP);
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, G, "field_73839_d", "L" + MC + ";");
                m.visitMethodInsn(INVOKESPECIAL, SR, "<init>", "(L" + MC + ";)V", false);
                m.visitFieldInsn(PUTFIELD, F, "res", "L" + SR + ";");
                m.visitVarInsn(ALOAD, 0);
                m.visitTypeInsn(NEW, EV); m.visitInsn(DUP);
                m.visitVarInsn(FLOAD, 1);
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, F, "res", "L" + SR + ";");
                m.visitMethodInsn(INVOKESPECIAL, EV, "<init>", "(FL" + SR + ";)V", false);
                m.visitFieldInsn(PUTFIELD, F, "eventParent", "L" + EV + ";");
                m.visitIntInsn(BIPUSH, 39); m.visitFieldInsn(PUTSTATIC, F, "left_height", "I");
                m.visitIntInsn(BIPUSH, 39); m.visitFieldInsn(PUTSTATIC, F, "right_height", "I");
                Label out = new Label();
                m.visitVarInsn(ALOAD, 0);
                m.visitFieldInsn(GETSTATIC, TY, "ALL", "L" + TY + ";");
                m.visitMethodInsn(INVOKESPECIAL, F, "pre", "(L" + TY + ";)Z", false);
                m.visitJumpInsn(IFNE, out);
                m.visitVarInsn(ALOAD, 0); m.visitVarInsn(FLOAD, 1);
                m.visitMethodInsn(INVOKESPECIAL, G, "func_175180_a", "(F)V", false);
                m.visitVarInsn(ALOAD, 0); m.visitFieldInsn(GETFIELD, F, "eventParent", "L" + EV + ";");
                m.visitMethodInsn(INVOKESTATIC, "ocforge/core/Hud", "text", "(Ljava/lang/Object;)V", false);
                m.visitVarInsn(ALOAD, 0);
                m.visitFieldInsn(GETSTATIC, TY, "ALL", "L" + TY + ";");
                m.visitMethodInsn(INVOKESPECIAL, F, "post", "(L" + TY + ";)V", false);
                m.visitLabel(out);
                m.visitFrame(F_SAME, 0, null, 0, null);
                m.visitInsn(RETURN);
                m.visitMaxs(6, 2);
                m.visitEnd();

                m = super.visitMethod(ACC_PROTECTED, "func_175183_b", "()Z", null, null);
                m.visitCode();
                Label no = new Label();
                m.visitVarInsn(ALOAD, 0);
                m.visitMethodInsn(INVOKESPECIAL, G, "func_175183_b", "()Z", false);
                m.visitJumpInsn(IFEQ, no);
                m.visitVarInsn(ALOAD, 0);
                m.visitFieldInsn(GETSTATIC, TY, "CROSSHAIRS", "L" + TY + ";");
                m.visitMethodInsn(INVOKESPECIAL, F, "pre", "(L" + TY + ";)Z", false);
                m.visitJumpInsn(IFNE, no);
                m.visitInsn(ICONST_1); m.visitInsn(IRETURN);
                m.visitLabel(no);
                m.visitFrame(F_SAME, 0, null, 0, null);
                m.visitInsn(ICONST_0); m.visitInsn(IRETURN);
                m.visitMaxs(2, 1);
                m.visitEnd();
                Boot.LOG.info("HUD: vanilla drawing inside Forge events");
                super.visitEnd();
            }
        }, 0);
        return w.toByteArray();
    }
}
