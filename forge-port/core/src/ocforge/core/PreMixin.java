package ocforge.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** Runs before the mixins: puts back vanilla shapes that Forge moved elsewhere and the mods expect. */
@SuppressWarnings({"unchecked", "rawtypes"})
public class PreMixin implements IClassTransformer, Opcodes {
    static final String GS = "net/minecraft/client/gui/GuiScreen", FR = "Lnet/minecraft/client/gui/FontRenderer;";
    static final String RI = "net/minecraft/client/renderer/entity/RenderItem";
    static final String CT = "net/minecraft/client/renderer/block/model/ItemCameraTransforms", BM = "net/minecraft/client/resources/model/IBakedModel";

    public byte[] transform(String name, String transformed, byte[] b) {
        if (b == null) return null;
        boolean gs = transformed.equals("net.minecraft.client.gui.GuiScreen"), ri = transformed.equals("net.minecraft.client.renderer.entity.RenderItem"), fr = transformed.equals("net.minecraft.client.gui.FontRenderer");
        String[] back = VANILLA.get(transformed);
        if (!gs && !ri && !fr && back == null) return b;
        try {
            ClassNode c = new ClassNode();
            new ClassReader(b).accept(c, ClassReader.EXPAND_FRAMES);
            boolean done = back != null ? restore(c, vanilla(name, transformed), back) : gs ? tooltip(c, vanilla(name, transformed)) : fr ? fontColor(c) : camera(c);
            Boot.LOG.info("pre-mixin " + transformed + (done ? " ok" : " NOT APPLIED"));
            if (!done) return b;
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            c.accept(w);
            return w.toByteArray();
        } catch (Throwable t) {
            Boot.LOG.error("pre-mixin " + transformed, t);
            return b;
        }
    }

    /** Forge moved the tooltip body into drawHoveringText(.., font); vanilla has it in func_146283_a. */
    private static boolean tooltip(ClassNode c, ClassNode v) {
        MethodNode three = null, four = null;
        for (Object mo : c.methods) { MethodNode m = (MethodNode) mo;
            if (m.name.equals("func_146283_a") && m.desc.equals("(Ljava/util/List;II)V")) three = m;
            if (m.name.equals("drawHoveringText") && m.desc.equals("(Ljava/util/List;II" + FR + ")V")) four = m;
        }
        if (three == null || four == null) return false;
        MethodNode body = null;
        for (Object o : v.methods) if (((MethodNode) o).name.equals(three.name) && ((MethodNode) o).desc.equals(three.desc)) body = (MethodNode) o;
        if (body == null) return false;
        c.methods.remove(three);
        c.methods.add(body);
        InsnList go = new InsnList();
        LabelNode own = new LabelNode(new Label());
        go.add(new VarInsnNode(ALOAD, 4));
        go.add(new VarInsnNode(ALOAD, 0));
        go.add(new FieldInsnNode(GETFIELD, GS, "field_146289_q", FR));
        go.add(new JumpInsnNode(IF_ACMPNE, own));
        go.add(new VarInsnNode(ALOAD, 0));
        go.add(new VarInsnNode(ALOAD, 1));
        go.add(new VarInsnNode(ILOAD, 2));
        go.add(new VarInsnNode(ILOAD, 3));
        go.add(new MethodInsnNode(INVOKEVIRTUAL, GS, "func_146283_a", "(Ljava/util/List;II)V", false));
        go.add(new InsnNode(RETURN));
        go.add(own);
        go.add(new FrameNode(F_NEW, 5, new Object[] {GS, "java/util/List", INTEGER, INTEGER, "net/minecraft/client/gui/FontRenderer"}, 0, new Object[0]));
        four.instructions.insert(go);
        return true;
    }

    /** Methods whose Mojang body is used, because Forge's edit breaks a mod and only adds a hook we can do without. */
    private static final java.util.Map<String, String[]> VANILLA = new java.util.HashMap<>();
    static {
    }
    private static boolean restore(ClassNode c, ClassNode v, String[] names) {
        int n = 0;
        for (String k : names)
            for (Object o : v.methods) {
                MethodNode vm = (MethodNode) o;
                if (!(vm.name + vm.desc).equals(k)) continue;
                for (int i = 0; i < c.methods.size(); i++) {
                    MethodNode cm = (MethodNode) c.methods.get(i);
                    if (cm.name.equals(vm.name) && cm.desc.equals(vm.desc)) { vm.access = cm.access; c.methods.set(i, vm); n++; }
                }
            }
        return n == names.length;
    }

    /** Forge routes the text colour through its own setColor; vanilla calls GlStateManager. */
    private static boolean fontColor(ClassNode c) {
        boolean hit = false;
        for (Object mo : c.methods) {
            MethodNode m = (MethodNode) mo;
            if (m.name.equals("setColor")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof MethodInsnNode) || !((MethodInsnNode) i).name.equals("setColor") || !((MethodInsnNode) i).desc.equals("(FFFF)V")) continue;
                m.instructions.insert(i, new InsnNode(POP));
                m.instructions.set(i, new MethodInsnNode(INVOKESTATIC, "net/minecraft/client/renderer/GlStateManager", "func_179131_c", "(FFFF)V", false));
                hit = true;
            }
        }
        return hit;
    }

    /** Forge calls ForgeHooksClient.handleCameraTransforms(model, type); vanilla applies the model's transforms here. */
    private static boolean camera(ClassNode c) {
        boolean hit = false;
        for (Object mo : c.methods) { MethodNode m = (MethodNode) mo;
            if (!m.name.equals("func_175040_a")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof MethodInsnNode) || !((MethodInsnNode) i).name.equals("handleCameraTransforms")) continue;
                InsnList l = new InsnList(); // model, type
                l.add(new InsnNode(DUP2));
                l.add(new InsnNode(SWAP));
                l.add(new MethodInsnNode(INVOKEINTERFACE, BM, "func_177552_f", "()L" + CT + ";", true));
                l.add(new InsnNode(SWAP));
                l.add(new MethodInsnNode(INVOKEVIRTUAL, CT, "func_181689_a", "(L" + CT + "$TransformType;)V", false));
                l.add(new InsnNode(POP));
                m.instructions.insert(i, l);
                m.instructions.remove(i);
                hit = true;
            }
        }
        return hit;
    }

    /** The class as Mojang shipped it, only renamed. */
    private static ClassNode vanilla(String obf, String transformed) throws Exception {
        byte[] raw;
        try (java.io.InputStream in = loader.getResourceAsStream(obf.replace('.', '/') + ".class")) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] k = new byte[8192];
            for (int n; (n = in.read(k)) > 0; ) o.write(k, 0, n);
            raw = o.toByteArray();
        }
        for (Object t : loader.getTransformers())
            if (t.getClass().getName().endsWith("DeobfuscationTransformer")) raw = ((IClassTransformer) t).transform(obf, transformed, raw);
        ClassNode c = new ClassNode();
        new ClassReader(raw).accept(c, ClassReader.EXPAND_FRAMES);
        return c;
    }
    static net.minecraft.launchwrapper.LaunchClassLoader loader;

    /** Puts ours right before the first mixin proxy. */
    static void install(net.minecraft.launchwrapper.LaunchClassLoader cl, IClassTransformer... ts) throws Exception {
        loader = cl;
        java.lang.reflect.Field f = net.minecraft.launchwrapper.LaunchClassLoader.class.getDeclaredField("transformers");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.List<IClassTransformer> l = (java.util.List<IClassTransformer>) f.get(cl);
        int at = l.size(), deobf = -1;
        StringBuilder s = new StringBuilder();
        for (int i = l.size() - 1; i >= 0; i--) {
            String n = l.get(i).getClass().getName();
            s.insert(0, n.substring(n.lastIndexOf('.') + 1) + " ");
            if (n.endsWith("mixin.transformer.Proxy")) at = i;
            if (n.endsWith("DeobfuscationTransformer")) deobf = i;
        }
        Boot.LOG.info("transformers: " + s + "| ours at " + at + ", deobf " + deobf);
        if (at <= deobf) at = deobf + 1;
        l.addAll(at, java.util.Arrays.asList(ts));
    }
}
