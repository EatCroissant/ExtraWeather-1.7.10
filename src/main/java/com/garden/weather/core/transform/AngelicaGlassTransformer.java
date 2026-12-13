package com.garden.weather.core.transform;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Routes each winding of cube glass to its material before Celeritas groups quads by facing. */
final class AngelicaGlassTransformer extends ClassVisitor {
    static final String TARGET = "com.gtnewhorizons.angelica.rendering.celeritas.AngelicaChunkBuilderMeshingTask";
    static final String SHADER_TARGET = "org.embeddedt.embeddium.impl.render.shader.ShaderLoader";
    static final String CTM_TARGET = "com.prupe.mcpatcher.ctm.TileOverride";
    private static final String CONTEXT =
            "com/gtnewhorizons/angelica/rendering/celeritas/AngelicaChunkBuildContext";
    static final String CONTEXT_TARGET = CONTEXT.replace('/', '.');
    private static final String COPY = "copyRawBuffer";
    private static final String BRIDGE = "extraWeather$copyGlassBuffer";
    private static final String BLOCK = "Lnet/minecraft/block/Block;";
    private static final String HOOK = "com/garden/weather/core/hooks/GlassFaceHooks";
    private static final String CHUNK = "com/garden/weather/core/hooks/GlassOutline$Chunk";
    private static final String CHUNK_FIELD = "extraWeather$outlineChunk";
    private static final String SNAPSHOT_INPUT = "(Lnet/minecraft/world/IBlockAccess;III)V";
    private static final String SHADER_HOOK = "com/garden/weather/core/hooks/AngelicaGlassShaders";
    private static final String TERRAIN = "org/embeddedt/embeddium/impl/render/chunk/";
    private static final String BUFFERS = TERRAIN + "compile/ChunkBuildBuffers";
    private static final String MODEL = TERRAIN + "compile/buffers/ChunkModelBuilder";
    private static final String MATERIAL_TYPE = TERRAIN + "terrain/material/Material";
    private static final String MATERIAL = "L" + MATERIAL_TYPE + ";";
    private static final String ENCODER = TERRAIN + "vertex/format/ChunkVertexEncoder";
    private static final String ANGELICA = "com/gtnewhorizons/angelica/rendering/celeritas/";
    private static final String IRIS_ENCODER = ANGELICA + "iris/IrisExtendedChunkVertexEncoder";
    private static final String BLOCK_CONTEXT = ANGELICA + "iris/BlockRenderContext";
    // Angelica 2.x runs with modern ASM. Keep the optional visitor off Forge's ASM 5 path.
    private static final int ASM9 = 9 << 16;
    private static final String BUFFER_TAIL = "[I[IL" + BUFFERS + ";" + MATERIAL + "ZZ)V";

    private String owner;
    private String copyDescriptor;

    static byte[] patch(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            AngelicaGlassTransformer visitor = new AngelicaGlassTransformer(writer);
            reader.accept(visitor, 0);
            if (visitor.copyDescriptor != null) {
                System.out.println("[ExtraWeather] Enabled near and far faces for Angelica cube glass");
                return writer.toByteArray();
            }
            System.err.println("[ExtraWeather] Angelica glass: unrecognized terrain mesh layout");
        } catch (RuntimeException error) {
            System.err.println("[ExtraWeather] Angelica glass: " + error);
        }
        return bytes;
    }

    static byte[] patchShaderLoader(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                        String[] exceptions) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                    if (!name.equals("getShaderSource") || !desc.equals("(Ljava/lang/String;)Ljava/lang/String;")
                            || (access & Opcodes.ACC_STATIC) == 0) return mv;
                    return new MethodVisitor(ASM9, mv) {
                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.ARETURN) {
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, SHADER_HOOK, "applyOpacity",
                                        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        } catch (RuntimeException error) {
            System.err.println("[ExtraWeather] Angelica glass shader loader: " + error);
            return bytes;
        }
    }

    static byte[] patchCtmRuleLoader(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                        String[] exceptions) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                    if (!name.equals("create") || (access & Opcodes.ACC_STATIC) == 0
                            || !desc.equals("(Lnet/minecraft/util/ResourceLocation;"
                                + "Lcom/prupe/mcpatcher/mal/tile/TileLoader;)Lcom/prupe/mcpatcher/ctm/TileOverride;")) {
                        return mv;
                    }
                    return new MethodVisitor(ASM9, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            Label load = new Label();
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC,
                                    "com/garden/weather/client/render/GlassCtmCompatibility", "skipBundledRule",
                                    "(Lnet/minecraft/util/ResourceLocation;)Z", false);
                            super.visitJumpInsn(Opcodes.IFEQ, load);
                            super.visitInsn(Opcodes.ACONST_NULL);
                            super.visitInsn(Opcodes.ARETURN);
                            super.visitLabel(load);
                            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        } catch (RuntimeException error) {
            System.err.println("[ExtraWeather] Angelica glass CTM rules: " + error);
            return bytes;
        }
    }

    static byte[] patchBuildContext(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (!name.equals("setupLightPipeline") || !desc.equals(SNAPSHOT_INPUT)) return mv;
                return new MethodVisitor(ASM9, mv) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitTypeInsn(Opcodes.NEW, CHUNK);
                        super.visitInsn(Opcodes.DUP);
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitVarInsn(Opcodes.ILOAD, 2);
                        super.visitVarInsn(Opcodes.ILOAD, 3);
                        super.visitVarInsn(Opcodes.ILOAD, 4);
                        super.visitMethodInsn(Opcodes.INVOKESPECIAL, CHUNK, "<init>", SNAPSHOT_INPUT, false);
                        super.visitFieldInsn(Opcodes.PUTFIELD, CONTEXT, CHUNK_FIELD, "L" + CHUNK + ";");
                    }
                };
            }

            @Override
            public void visitEnd() {
                super.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, CHUNK_FIELD, "L" + CHUNK + ";",
                        null, null).visitEnd();
                super.visitEnd();
            }
        }, 0);
        return writer.toByteArray();
    }

    private AngelicaGlassTransformer(ClassVisitor output) {
        super(ASM9, output);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName,
            String[] interfaces) {
        owner = name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor output = super.visitMethod(access, name, desc, signature, exceptions);
        boolean wholeBuffer = name.equals("renderBlock") && desc.startsWith("(" + BLOCK)
                && (access & Opcodes.ACC_STATIC) == 0;
        boolean bufferSlice = name.equals("encodeTessellated") && desc.startsWith("([III[I[I" + BLOCK)
                && (access & Opcodes.ACC_STATIC) != 0;
        if (!wholeBuffer && !bufferSlice) return output;
        String expected = (bufferSlice ? "([III" : "([II") + BUFFER_TAIL;
        int blockSlot = bufferSlice ? 5 : 1;
        return new MethodVisitor(ASM9, output) {
            @Override
            public void visitMethodInsn(int opcode, String target, String method, String descriptor, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && CONTEXT.equals(target) && COPY.equals(method)
                        && expected.equals(descriptor) && (copyDescriptor == null || copyDescriptor.equals(descriptor))) {
                    copyDescriptor = descriptor;
                    super.visitVarInsn(Opcodes.ALOAD, blockSlot);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, owner, BRIDGE, bridgeDescriptor(), false);
                } else {
                    super.visitMethodInsn(opcode, target, method, descriptor, itf);
                }
            }
        };
    }

    private String bridgeDescriptor() {
        return "(L" + CONTEXT + ";" + copyDescriptor.substring(1, copyDescriptor.length() - 2) + BLOCK + ")V";
    }

    @Override
    public void visitEnd() {
        if (copyDescriptor != null) writeBridge();
        super.visitEnd();
    }

    private void writeBridge() {
        String desc = bridgeDescriptor();
        MethodVisitor mv = super.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                BRIDGE, desc, null, null);
        Type[] parameters = Type.getArgumentTypes(desc);
        boolean sliced = copyDescriptor.startsWith("([III");
        int countSlot = sliced ? 3 : 2;
        int blockSlot = parameters.length - 1;
        int scratchSlot = parameters.length;
        int contextSlot = scratchSlot + 1;
        int shaderIdSlot = scratchSlot + 2;
        int materialSlot = scratchSlot + 3;
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, blockSlot);
        loadInput(mv, countSlot);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "far", "(" + BLOCK + "[III[I[I)L" + HOOK + ";", false);
        mv.visitVarInsn(Opcodes.ASTORE, scratchSlot);
        mv.visitVarInsn(Opcodes.ALOAD, scratchSlot);
        Label glass = new Label();
        mv.visitJumpInsn(Opcodes.IFNONNULL, glass);
        Label copyOriginal = new Label();
        mv.visitVarInsn(Opcodes.ALOAD, blockSlot);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "supportsPane", "(" + BLOCK + ")Z", false);
        mv.visitJumpInsn(Opcodes.IFEQ, copyOriginal);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CONTEXT, "getBlockRenderContext", "()L" + BLOCK_CONTEXT + ";", false);
        mv.visitVarInsn(Opcodes.ASTORE, contextSlot);
        mv.visitVarInsn(Opcodes.ALOAD, blockSlot);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        if (sliced) mv.visitVarInsn(Opcodes.ILOAD, 2);
        else mv.visitInsn(Opcodes.ICONST_0);
        mv.visitVarInsn(Opcodes.ILOAD, countSlot);
        loadBlockPosition(mv, contextSlot);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "frostPane",
                "(" + BLOCK + "[IIIL" + CHUNK + ";III)V", false);
        mv.visitLabel(copyOriginal);
        mv.visitFrame(Opcodes.F_APPEND, 1, new Object[]{HOOK}, 0, null);
        for (int slot = 0; slot < blockSlot; slot++) {
            mv.visitVarInsn(parameters[slot].getOpcode(Opcodes.ILOAD), slot);
        }
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CONTEXT, COPY, copyDescriptor, false);
        mv.visitInsn(Opcodes.RETURN);

        mv.visitLabel(glass);
        mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CONTEXT, "getBlockRenderContext", "()L" + BLOCK_CONTEXT + ";", false);
        mv.visitInsn(Opcodes.DUP);
        mv.visitVarInsn(Opcodes.ASTORE, contextSlot);
        mv.visitFieldInsn(Opcodes.GETFIELD, BLOCK_CONTEXT, "blockId", "S");
        mv.visitVarInsn(Opcodes.ISTORE, shaderIdSlot);
        mv.visitVarInsn(Opcodes.ALOAD, scratchSlot);
        mv.visitVarInsn(Opcodes.ALOAD, blockSlot);
        loadBlockPosition(mv, contextSlot);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, HOOK, "frostFar", "(" + BLOCK + "L" + CHUNK + ";III)V", false);
        loadGlassMaterial(mv, false);
        mv.visitVarInsn(Opcodes.ASTORE, materialSlot);
        writeTranslucentShaderContext(mv, countSlot + 3, contextSlot, materialSlot, materialSlot + 1);
        writeCopy(mv, scratchSlot, countSlot, materialSlot);

        mv.visitVarInsn(Opcodes.ALOAD, contextSlot);
        mv.visitVarInsn(Opcodes.ILOAD, shaderIdSlot);
        mv.visitFieldInsn(Opcodes.PUTFIELD, BLOCK_CONTEXT, "blockId", "S");
        mv.visitVarInsn(Opcodes.ALOAD, scratchSlot);
        loadInput(mv, countSlot);
        mv.visitVarInsn(Opcodes.ALOAD, blockSlot);
        loadBlockPosition(mv, contextSlot);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, HOOK, "near", "([III[I[I" + BLOCK + "L" + CHUNK + ";III)V", false);
        loadGlassMaterial(mv, true);
        mv.visitVarInsn(Opcodes.ASTORE, materialSlot);
        writeCopy(mv, scratchSlot, countSlot, materialSlot);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    private static void loadBlockPosition(MethodVisitor mv, int contextSlot) {
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, CONTEXT, CHUNK_FIELD, "L" + CHUNK + ";");
        for (String axis : new String[]{"X", "Y", "Z"}) {
            mv.visitVarInsn(Opcodes.ALOAD, contextSlot);
            mv.visitFieldInsn(Opcodes.GETFIELD, BLOCK_CONTEXT, "localPos" + axis, "I");
        }
    }

    private static void loadGlassMaterial(MethodVisitor mv, boolean near) {
        mv.visitFieldInsn(Opcodes.GETSTATIC, ANGELICA + "AngelicaRenderPassConfiguration",
                "TRANSLUCENT_MATERIAL", MATERIAL);
        mv.visitInsn(near ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHADER_HOOK, "glassMaterial", "(Ljava/lang/Object;Z)Ljava/lang/Object;",
                false);
        mv.visitTypeInsn(Opcodes.CHECKCAST, MATERIAL_TYPE);
    }

    private static void loadInput(MethodVisitor mv, int countSlot) {
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        if (countSlot == 3) mv.visitVarInsn(Opcodes.ILOAD, 2);
        else mv.visitInsn(Opcodes.ICONST_0);
        mv.visitVarInsn(Opcodes.ILOAD, countSlot);
        mv.visitVarInsn(Opcodes.ALOAD, countSlot + 1);
        mv.visitVarInsn(Opcodes.ALOAD, countSlot + 2);
    }

    private void writeCopy(MethodVisitor mv, int scratchSlot, int countSlot, int materialSlot) {
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        loadArray(mv, scratchSlot, "vertices");
        if (countSlot == 3) mv.visitInsn(Opcodes.ICONST_0);
        mv.visitVarInsn(Opcodes.ALOAD, scratchSlot);
        mv.visitFieldInsn(Opcodes.GETFIELD, HOOK, "count", "I");
        loadArray(mv, scratchSlot, "states");
        loadArray(mv, scratchSlot, "shaderIds");
        mv.visitVarInsn(Opcodes.ALOAD, countSlot + 3);
        mv.visitVarInsn(Opcodes.ALOAD, materialSlot);
        mv.visitVarInsn(Opcodes.ILOAD, countSlot + 5);
        mv.visitVarInsn(Opcodes.ILOAD, countSlot + 6);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CONTEXT, COPY, copyDescriptor, false);
    }

    /** The translucent encoder can differ from the encoder that Angelica prepared for the block. */
    private static void writeTranslucentShaderContext(MethodVisitor mv, int buffersSlot, int contextSlot,
            int materialSlot, int encoderSlot) {
        mv.visitVarInsn(Opcodes.ALOAD, buffersSlot);
        mv.visitVarInsn(Opcodes.ALOAD, materialSlot);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BUFFERS, "get", "(" + MATERIAL + ")L" + MODEL + ";", false);
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, MODEL, "getEncoder", "()L" + ENCODER + ";", true);
        mv.visitVarInsn(Opcodes.ASTORE, encoderSlot);
        mv.visitVarInsn(Opcodes.ALOAD, encoderSlot);
        mv.visitTypeInsn(Opcodes.INSTANCEOF, IRIS_ENCODER);
        Label ready = new Label();
        mv.visitJumpInsn(Opcodes.IFEQ, ready);
        mv.visitVarInsn(Opcodes.ALOAD, encoderSlot);
        mv.visitTypeInsn(Opcodes.CHECKCAST, IRIS_ENCODER);
        mv.visitVarInsn(Opcodes.ALOAD, contextSlot);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, IRIS_ENCODER, "setContext", "(L" + BLOCK_CONTEXT + ";)V", false);
        mv.visitLabel(ready);
        // The encoder local is dead at this label.
        mv.visitFrame(Opcodes.F_APPEND, 3, new Object[]{BLOCK_CONTEXT, Opcodes.INTEGER, MATERIAL_TYPE}, 0, null);
    }

    private static void loadArray(MethodVisitor mv, int slot, String field) {
        mv.visitVarInsn(Opcodes.ALOAD, slot);
        mv.visitFieldInsn(Opcodes.GETFIELD, HOOK, field, "[I");
    }
}
