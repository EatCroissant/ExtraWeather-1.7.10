package com.garden.weather.core.transform;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Patches the vanilla weather renderer and the entity water-entry particle path.
 *
 * EntityRenderer:
 *   renderRainSnow / func_78474_d(F)V -> WeatherHooks.onRenderRain()
 *   addRainParticles / func_78484_h()V -> WeatherHooks.onAddRainParticles()
 *   renderWorld (FJ)V, after the "water" profiler section starts
 *     -> WeatherHooks.onBeforeTranslucent(partialTicks). Found by descriptor and
 *     profiler string so it works with any method naming.
 *
 * Entity:
 *   handleWaterMovement / func_70072_I()Z
 *   replaces only World.spawnParticle("bubble"/"splash", ...) calls with a
 *   common hook. The hook suppresses those vanilla entry particles client-side
 *   while preserving the water-state logic and splash sound.
 */
public class ExtraWeatherClassTransformer implements IClassTransformer {
    private static final String WEATHER_HOOK_OWNER =
            "com/garden/weather/client/events/WeatherHooks";
    private static final String WATER_HOOK_OWNER =
            "com/garden/weather/core/hooks/WaterParticleHooks";
    private static final String SEASON_SYNC_HOOK_OWNER =
            "com/garden/weather/client/events/WeatherHooks";
    private static final String SEASON_MESSAGE =
            "sereneseasons.network.message.MessageSyncSeasonCycle";
    private static final String BOOL_HOOK_DESC = "()Z";
    private static final String RENDER_WORLD_DESC = "(FJ)V";
    /** Profiler section vanilla starts right before the translucent terrain pass. */
    private static final String TRANSLUCENT_SECTION = "water";
    private static final int PARTIAL_TICKS_SLOT = 1;
    private static final String WORLD_SPAWN_DESC = "(Ljava/lang/String;DDDDDD)V";
    private static final String WATER_HOOK_DESC =
            "(Lnet/minecraft/world/World;Ljava/lang/String;DDDDDD)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null) return null;
        if (AngelicaGlassTransformer.TARGET.equals(transformedName)) {
            return AngelicaGlassTransformer.patch(bytes);
        }
        if (AngelicaGlassTransformer.SHADER_TARGET.equals(transformedName)) {
            return AngelicaGlassTransformer.patchShaderLoader(bytes);
        }
        if (AngelicaGlassTransformer.CTM_TARGET.equals(transformedName)) {
            return AngelicaGlassTransformer.patchCtmRuleLoader(bytes);
        }
        if (AngelicaGlassTransformer.CONTEXT_TARGET.equals(transformedName)) {
            return AngelicaGlassTransformer.patchBuildContext(bytes);
        }
        if (ForgeGlassTransformer.TARGET.equals(transformedName)) {
            return ForgeGlassTransformer.patch(bytes);
        }
        if ("net.minecraft.client.renderer.EntityRenderer".equals(transformedName)) {
            return patchEntityRenderer(bytes);
        }
        if ("net.minecraft.entity.Entity".equals(transformedName)) {
            return patchEntityWaterParticles(bytes);
        }
        if (SEASON_MESSAGE.equals(transformedName)) {
            return patchSeasonSync(bytes);
        }
        return bytes;
    }

    private byte[] patchSeasonSync(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            SeasonSyncVisitor visitor = new SeasonSyncVisitor(writer);
            reader.accept(visitor, 0);
            if (visitor.patchedReturns > 0) {
                System.out.println("[ExtraWeather] Patched Serene Seasons sync handler, returns="
                        + visitor.patchedReturns);
                return writer.toByteArray();
            }
            System.err.println("[ExtraWeather] WARNING: Serene Seasons sync handler not patched");
        } catch (Throwable t) {
            System.err.println("[ExtraWeather] FAILED to patch Serene Seasons sync handler");
            t.printStackTrace();
        }
        return bytes;
    }

    private byte[] patchEntityRenderer(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            WeatherHookVisitor visitor = new WeatherHookVisitor(writer, "blt".equals(reader.getClassName()));
            reader.accept(visitor, 0);

            if (visitor.renderRainPatched) {
                System.out.println("[ExtraWeather] Patched EntityRenderer."
                        + visitor.renderRainMethod);
            } else {
                System.err.println("[ExtraWeather] WARNING: renderRainSnow/func_78474_d not found");
            }

            if (visitor.addRainParticlesPatched) {
                System.out.println("[ExtraWeather] Patched EntityRenderer."
                        + visitor.addRainParticlesMethod);
            } else {
                System.err.println("[ExtraWeather] WARNING: addRainParticles/func_78484_h not found; "
                        + "vanilla rain splashes may remain");
            }
            if (visitor.translucentStagePatched) {
                System.out.println("[ExtraWeather] Patched EntityRenderer translucent stage");
            } else {
                System.err.println("[ExtraWeather] WARNING: translucent stage not found; "
                        + "weather behind glass is drawn after it");
            }
            return writer.toByteArray();
        } catch (Throwable t) {
            System.err.println("[ExtraWeather] FAILED to patch EntityRenderer");
            t.printStackTrace();
            return bytes;
        }
    }

    private byte[] patchEntityWaterParticles(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            EntityWaterVisitor visitor = new EntityWaterVisitor(writer);
            reader.accept(visitor, 0);
            if (visitor.waterMethodFound && visitor.replacedCalls > 0) {
                System.out.println("[ExtraWeather] Patched Entity."
                        + visitor.waterMethodName + " water particles, calls="
                        + visitor.replacedCalls);
            } else {
                System.err.println("[ExtraWeather] WARNING: Entity handleWaterMovement water "
                        + "particle calls not patched");
            }
            return writer.toByteArray();
        } catch (Throwable t) {
            System.err.println("[ExtraWeather] FAILED to patch Entity water particles");
            t.printStackTrace();
            return bytes;
        }
    }

    private static class WeatherHookVisitor extends ClassVisitor {
        boolean renderRainPatched;
        boolean addRainParticlesPatched;
        boolean translucentStagePatched;
        String renderRainMethod;
        String addRainParticlesMethod;

        private final boolean obfuscated;

        WeatherHookVisitor(ClassVisitor cv, boolean obfuscated) {
            super(Opcodes.ASM5, cv);
            this.obfuscated = obfuscated;
        }

        @Override
        public MethodVisitor visitMethod(int access, String mName, String mDesc,
                String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, mName, mDesc, signature, exceptions);

            boolean isRenderRain = "renderRainSnow".equals(mName)
                    || "func_78474_d".equals(mName) || (obfuscated && "e".equals(mName));
            if (isRenderRain && "(F)V".equals(mDesc) && !renderRainPatched) {
                renderRainPatched = true;
                renderRainMethod = mName;
                return earlyReturnOnHook(mv, "onRenderRain");
            }

            boolean isAddRainParticles = "addRainParticles".equals(mName)
                    || "func_78484_h".equals(mName) || (obfuscated && "l".equals(mName));
            if (isAddRainParticles && "()V".equals(mDesc) && !addRainParticlesPatched) {
                addRainParticlesPatched = true;
                addRainParticlesMethod = mName;
                return earlyReturnOnHook(mv, "onAddRainParticles");
            }

            if (RENDER_WORLD_DESC.equals(mDesc) && !translucentStagePatched) {
                return translucentStageHook(mv);
            }
            return mv;
        }

        /** Calls the hook after the profiler call that starts the "water" section. */
        private MethodVisitor translucentStageHook(final MethodVisitor mv) {
            return new MethodVisitor(Opcodes.ASM5, mv) {
                private boolean sectionPushed;

                @Override
                public void visitLdcInsn(Object constant) {
                    super.visitLdcInsn(constant);
                    sectionPushed = !translucentStagePatched && TRANSLUCENT_SECTION.equals(constant);
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                    super.visitMethodInsn(opcode, owner, name, desc, itf);
                    if (!sectionPushed) return;
                    sectionPushed = false;
                    if (!"(Ljava/lang/String;)V".equals(desc)) return;
                    mv.visitVarInsn(Opcodes.FLOAD, PARTIAL_TICKS_SLOT);
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, WEATHER_HOOK_OWNER, "onBeforeTranslucent",
                            "(F)V", false);
                    translucentStagePatched = true;
                }
            };
        }

        private MethodVisitor earlyReturnOnHook(final MethodVisitor mv, final String hookName) {
            return new MethodVisitor(Opcodes.ASM5, mv) {
                @Override
                public void visitCode() {
                    super.visitCode();
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, WEATHER_HOOK_OWNER, hookName,
                            BOOL_HOOK_DESC, false);
                    Label continueVanilla = new Label();
                    mv.visitJumpInsn(Opcodes.IFEQ, continueVanilla);
                    mv.visitInsn(Opcodes.RETURN);
                    mv.visitLabel(continueVanilla);
                }
            };
        }
    }

    private static class EntityWaterVisitor extends ClassVisitor {
        boolean waterMethodFound;
        String waterMethodName;
        int replacedCalls;

        EntityWaterVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String mName, String mDesc,
                String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, mName, mDesc, signature, exceptions);
            boolean isWaterMethod = ("handleWaterMovement".equals(mName)
                    || "func_70072_I".equals(mName)) && "()Z".equals(mDesc);
            if (!isWaterMethod) return mv;

            waterMethodFound = true;
            waterMethodName = mName;
            return new MethodVisitor(Opcodes.ASM5, mv) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String name,
                        String desc, boolean itf) {
                    boolean spawnParticle = ("spawnParticle".equals(name)
                            || "func_72869_a".equals(name))
                            && WORLD_SPAWN_DESC.equals(desc)
                            && (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE);
                    if (spawnParticle) {
                        // The stack already contains World + String + 6 doubles,
                        // exactly matching the static hook descriptor.
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, WATER_HOOK_OWNER,
                                "spawnParticle", WATER_HOOK_DESC, false);
                        replacedCalls++;
                        return;
                    }
                    super.visitMethodInsn(opcode, owner, name, desc, itf);
                }
            };
        }
    }

    private static class SeasonSyncVisitor extends ClassVisitor {
        int patchedReturns;

        SeasonSyncVisitor(ClassVisitor cv) {
            super(Opcodes.ASM5, cv);
        }

        @Override
        public MethodVisitor visitMethod(int access, String mName, String mDesc,
                String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, mName, mDesc, signature, exceptions);
            boolean typedHandler = "onMessage".equals(mName)
                    && mDesc.startsWith("(Lsereneseasons/network/message/MessageSyncSeasonCycle;");
            if (!typedHandler) return mv;

            return new MethodVisitor(Opcodes.ASM5, mv) {
                @Override
                public void visitInsn(int opcode) {
                    if (opcode == Opcodes.ARETURN) {
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, SEASON_SYNC_HOOK_OWNER,
                                "onSeasonSync", "(Ljava/lang/Object;)V", false);
                        patchedReturns++;
                    }
                    super.visitInsn(opcode);
                }
            };
        }
    }
}
