package com.garden.weather.client.gui;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

@SideOnly(Side.CLIENT)
public final class WindMapGui extends GuiScreen {
    private static final int AREA_SIZE = 256;
    private static final int CHUNKS = 16;
    private static final int CELL_SIZE = 28;
    private static final int MAP_SIZE = CHUNKS * CELL_SIZE;

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            drawCenteredString(fontRendererObj, "Wind map unavailable", width / 2, height / 2, 0xffffff);
            return;
        }

        int left = (width - MAP_SIZE) / 2;
        int top = Math.max(28, (height - MAP_SIZE) / 2);
        int areaX = floor(mc.thePlayer.posX / AREA_SIZE) * AREA_SIZE;
        int areaZ = floor(mc.thePlayer.posZ / AREA_SIZE) * AREA_SIZE;
        drawCenteredString(fontRendererObj,
                "Wind map 256x256 | area " + areaX + ", " + areaZ,
                width / 2, top - 20, 0xffffff);

        for (int chunkX = 0; chunkX < CHUNKS; chunkX++) {
            for (int chunkZ = 0; chunkZ < CHUNKS; chunkZ++) {
                double worldX = areaX + chunkX * 16 + 8;
                double worldZ = areaZ + chunkZ * 16 + 8;
                float[] wind = WindField.wind(worldX, worldZ, 1.0f);
                float speed = (float) Math.sqrt(wind[0] * wind[0] + wind[1] * wind[1]);
                int x = left + chunkX * CELL_SIZE;
                int y = top + chunkZ * CELL_SIZE;
                int shade = 45 + Math.min(170, (int) (speed * 170.0f));
                drawRect(x, y, x + CELL_SIZE - 1, y + CELL_SIZE - 1,
                        (shade << 16) | (shade << 8) | shade);
                drawArrow(x + CELL_SIZE / 2, y + CELL_SIZE / 2, wind[0], wind[1]);
            }
        }
        drawString(fontRendererObj, "ESC: close | each cell = one Minecraft chunk (16x16)",
                left, top + MAP_SIZE + 8, 0xffffff);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawArrow(int centerX, int centerY, float x, float z) {
        float length = (float) Math.sqrt(x * x + z * z);
        if (length < 0.001f) return;
        int arrowLength = 9;
        int endX = centerX + Math.round(x / length * arrowLength);
        int endY = centerY + Math.round(z / length * arrowLength);
        line(centerX, centerY, endX, endY, 0xffffffff);
        int sideX = Math.round(-z / length * 3.0f);
        int sideY = Math.round(x / length * 3.0f);
        int backX = endX - Math.round(x / length * 4.0f);
        int backY = endY - Math.round(z / length * 4.0f);
        line(endX, endY, backX + sideX, backY + sideY, 0xffffffff);
        line(endX, endY, backX - sideX, backY - sideY, 0xffffffff);
    }

    private void line(int x1, int y1, int x2, int y2, int color) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int error = dx - dy;
        while (true) {
            drawRect(x1, y1, x1 + 1, y1 + 1, color);
            if (x1 == x2 && y1 == y2) return;
            int twiceError = error * 2;
            if (twiceError > -dy) {
                error -= dy;
                x1 += sx;
            }
            if (twiceError < dx) {
                error += dx;
                y1 += sy;
            }
        }
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
