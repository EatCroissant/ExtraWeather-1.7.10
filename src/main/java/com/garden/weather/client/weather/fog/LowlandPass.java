package com.garden.weather.client.weather.fog;

import com.google.common.io.Resources;
import com.garden.weather.client.compat.DistantDepth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.util.vector.Matrix4f;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.*;

/** One depth copy and one compositing pass for all visible valleys. */
final class LowlandPass {
    private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
    private int program, texture, width, height, centres, count, profile;
    private boolean disabled;
    private final FloatBuffer values = BufferUtils.createFloatBuffer(16);
    private final Matrix4f view = new Matrix4f(), clip = new Matrix4f();
    private int inverseView, inverseClip, tint;
    private final DistantDepth distantDepth = new DistantDepth();
    private int dhSampler, haze;

    void prepare() {
        if (disabled || !GLContext.getCapabilities().OpenGL20) return;
        if (program == 0) {
            try {
                initialize();
                LogManager.getLogger("ExtraWeather").info("Lowland fog shader linked");
            } catch (IOException | RuntimeException error) {
                disabled = true;
                LogManager.getLogger("ExtraWeather").error("Lowland fog disabled", error);
                return;
            }
        }
    }

    private void readMatrix(int key, Matrix4f matrix) {
        values.clear();
        GL11.glGetFloat(key, values);
        matrix.load(values);
    }

    private void upload(int location, Matrix4f matrix) {
        values.clear();
        matrix.store(values);
        values.flip();
        glUniformMatrix4(location, false, values);
    }

    void draw(FloatBuffer volumes, boolean dense, float strength, float spread, boolean distant) {
        if (disabled || program == 0 || glGetInteger(GL_CURRENT_PROGRAM) != 0) return;
        int dh = distant ? distantDepth.texture() : 0;
        if (dh != 0 && !glIsTexture(dh)) dh = 0;
        if (dh == 0 && !volumes.hasRemaining()) return;
        readMatrix(GL_MODELVIEW_MATRIX, view);
        readMatrix(GL_PROJECTION_MATRIX, clip);
        Matrix4f.mul(clip, view, clip);
        if (view.invert() == null || clip.invert() == null) return;
        GL11.glGetInteger(GL_VIEWPORT, viewport);
        int w = viewport.get(2), h = viewport.get(3);
        if (w <= 0 || h <= 0) return;
        int active = glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int previousDh = 0;
        if (dh != 0) {
            OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE2);
            previousDh = glGetInteger(GL_TEXTURE_BINDING_2D);
            glBindTexture(GL_TEXTURE_2D, dh);
        }
        OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0);
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        glPushAttrib(GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        try {
            glBindTexture(GL_TEXTURE_2D, texture);
            if (width != w || height != h) {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glCopyTexImage2D(GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24,
                        viewport.get(0), viewport.get(1), w, h, 0);
                width = w;
                height = h;
            } else {
                glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, viewport.get(0), viewport.get(1), w, h);
            }
            glDisable(GL_ALPHA_TEST);
            glDisable(GL_DEPTH_TEST);
            glDepthMask(false);
            glDisable(GL_CULL_FACE);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(program);
            upload(inverseView, view);
            upload(inverseClip, clip);
            values.clear();
            GL11.glGetFloat(GL_FOG_COLOR, values);
            glUniform3f(tint, values.get(0), values.get(1), values.get(2));
            glUniform1i(dhSampler, 2);
            // Reach full haze before vanilla chunks transition to the DH depth buffer.
            float transition = Math.min(180f, Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 11f);
            glUniform2f(haze, strength, dh != 0 ? transition : 0f);
            if (volumes.hasRemaining()) GL20.glUniform4(centres, volumes);
            glUniform1i(count, volumes.remaining() / 4);
            float radius = (dense ? 17f : 26f) * (0.72f + 0.48f * spread);
            float height = (dense ? 3f : 7f) * (1f - 0.3f * spread);
            glUniform4f(profile, radius, height, height * 0.3f,
                    strength * (dense ? 0.13f : 0.065f));
            glBegin(GL_TRIANGLES);
            glVertex3f(-1, -1, 0);
            glVertex3f(3, -1, 0);
            glVertex3f(-1, 3, 0);
            glEnd();
        } finally {
            glUseProgram(0);
            glPopAttrib();
            glBindTexture(GL_TEXTURE_2D, previous);
            if (dh != 0) {
                OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE2);
                glBindTexture(GL_TEXTURE_2D, previousDh);
            }
            OpenGlHelper.setActiveTexture(active);
        }
    }

    private void initialize() throws IOException {
        program = glCreateProgram();
        try {
            attach(GL_VERTEX_SHADER, "vert");
            attach(GL_FRAGMENT_SHADER, "frag");
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetProgramInfoLog(program, 4096));
            centres = glGetUniformLocation(program, "centres[0]");
            count = glGetUniformLocation(program, "count");
            profile = glGetUniformLocation(program, "profile");
            inverseView = glGetUniformLocation(program, "inverseView");
            inverseClip = glGetUniformLocation(program, "inverseClip");
            tint = glGetUniformLocation(program, "fogTint");
            dhSampler = glGetUniformLocation(program, "dhDepth");
            haze = glGetUniformLocation(program, "haze");
            texture = glGenTextures();
        } catch (IOException | RuntimeException error) {
            glDeleteProgram(program);
            throw error;
        }
    }

    private void attach(int type, String suffix) throws IOException {
        String path = "/assets/particlerain/shaders/lowland." + suffix;
        String source = Resources.toString(LowlandPass.class.getResource(path), StandardCharsets.UTF_8);
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetShaderInfoLog(shader, 4096));
            glAttachShader(program, shader);
        } finally {
            glDeleteShader(shader);
        }
    }
}
