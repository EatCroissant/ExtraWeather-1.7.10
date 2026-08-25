package com.garden.modoptions.client;

import com.garden.modoptions.ModOptionsStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** Generic compact button. Can also act as a selected/left-aligned navigation item. */
public class TexturedButton extends GuiButton {
    private boolean selected;
    private boolean leftAligned;

    public TexturedButton(int id, int x, int y, int width, int height, String text) {
        super(id, x, y, width, height, text);
    }

    public TexturedButton selected(boolean selected) {
        this.selected = selected;
        return this;
    }

    public TexturedButton leftAligned(boolean leftAligned) {
        this.leftAligned = leftAligned;
        return this;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!visible) return;
        boolean hovered = mouseX >= xPosition && mouseY >= yPosition
                && mouseX < xPosition + width && mouseY < yPosition + height;
        ModOptionsTextures.drawSurface(xPosition, yPosition,
                width, height, hovered, selected, enabled);
        String text = mc.fontRenderer.trimStringToWidth(displayString, width - 16);
        int color = enabled ? (selected ? ModOptionsStyle.textColor : ModOptionsStyle.textColor)
                : ModOptionsStyle.disabledTextColor;
        int textY = yPosition + (height - 8) / 2;
        if (leftAligned) {
            drawString(mc.fontRenderer, text, xPosition + 9, textY, color);
        } else {
            drawCenteredString(mc.fontRenderer, text,
                    xPosition + width / 2, textY, color);
        }
    }
}
