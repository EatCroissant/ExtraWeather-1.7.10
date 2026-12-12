package com.garden.weather.core.transform;

import cpw.mods.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Hooks the Forge chunk display-list renderer used without Celeritas. */
final class ForgeGlassTransformer {
    static final String TARGET = "net.minecraft.client.renderer.WorldRenderer";
    private static final String BLOCK = "net/minecraft/block/Block";
    private static final String RENDERER = "net/minecraft/client/renderer/RenderBlocks";
    private static final String RENDER_DESC = "(L" + BLOCK + ";III)Z";
    private static final String HOOK = "com/garden/weather/client/render/ForgeGlassHooks";

    private ForgeGlassTransformer() {
    }

    static byte[] patch(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        FMLDeobfuscatingRemapper mappings = FMLDeobfuscatingRemapper.INSTANCE;
        int[] hooks = {0};
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                MethodVisitor output = super.visitMethod(access, name, desc, signature, exceptions);
                String method = mappings.mapMethodName(reader.getClassName(), name, desc);
                boolean obfuscated = reader.getClassName().equals("blo") && name.equals("a") && desc.equals("(Lsv;)V");
                if (!method.equals("updateRenderer") && !method.equals("func_147892_a") && !obfuscated) return output;
                return new MethodVisitor(Opcodes.ASM5, output) {
                    private boolean mainRender;

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        String hook = opcode == Opcodes.INVOKEVIRTUAL ? findHook(owner, name, desc) : null;
                        if (hook == null) {
                            super.visitMethodInsn(opcode, owner, name, desc, itf);
                        } else {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, hook,
                                    "(L" + owner + ";" + desc.substring(1), false);
                            hooks[0]++;
                        }
                    }

                    private String findHook(String owner, String name, String desc) {
                        String type = mappings.map(owner);
                        String method = mappings.mapMethodName(owner, name, desc);
                        if (BLOCK.equals(type) || owner.equals("aji")) {
                            if (desc.equals("()I") && (method.equals("getRenderBlockPass")
                                    || method.equals("func_149701_w") || owner.equals("aji") && name.equals("w"))) {
                                return "renderPass";
                            }
                            if (desc.equals("(I)Z") && method.equals("canRenderInPass")) return "canRender";
                        }
                        boolean namedRender = RENDERER.equals(type) && RENDER_DESC.equals(mappings.mapDesc(desc))
                                && (method.equals("renderBlockByRenderType") || method.equals("func_147805_b"));
                        boolean obfuscatedRender = owner.equals("blm") && name.equals("b") && desc.equals("(Laji;III)Z");
                        if (namedRender || obfuscatedRender) {
                            if (mainRender) return "renderFromInside";
                            mainRender = true;
                            return "render";
                        }
                        return null;
                    }
                };
            }
        }, 0);
        if (hooks[0] != 4) {
            System.err.println("[ExtraWeather] Forge glass: found " + hooks[0] + " of 4 chunk render calls");
            return bytes;
        }
        System.out.println("[ExtraWeather] Enabled near and far glass faces for Forge");
        return writer.toByteArray();
    }
}
