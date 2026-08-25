import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Generates the pixel-art skin used by the portable Mod Options GUI. */
public final class ModOptionsTextureGenerator {
    public static void main(String[] args) throws Exception {
        File root = new File("src/main/resources/assets/particlerain/textures/gui/modoptions");
        if (!root.exists() && !root.mkdirs()) throw new IllegalStateException("Cannot create " + root);
        panel(new File(root, "panel.png"));
        button(new File(root, "button.png"), new Color(38, 78, 93), new Color(48, 126, 143));
        button(new File(root, "button_hover.png"), new Color(48, 116, 126), new Color(75, 184, 183));
        button(new File(root, "button_pressed.png"), new Color(76, 43, 76), new Color(122, 67, 91));
        button(new File(root, "button_disabled.png"), new Color(35, 39, 58), new Color(55, 60, 78));
        scrollbar(new File(root, "scrollbar.png"));
    }

    private static void panel(File file) throws Exception {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        fill(image, new Color(21, 27, 54, 232));
        border(image, new Color(70, 48, 85, 255), new Color(8, 12, 28, 255));
        ImageIO.write(image, "png", file);
    }

    private static void button(File file, Color dark, Color light) throws Exception {
        BufferedImage image = new BufferedImage(64, 24, BufferedImage.TYPE_INT_ARGB);
        fill(image, dark);
        for (int y = 1; y < 22; y++) {
            for (int x = 1; x < 63; x++) {
                int variation = ((x * 17 + y * 31) & 7) - 3;
                Color base = y < 12 ? light : dark;
                image.setRGB(x, y, new Color(
                        clamp(base.getRed() + variation),
                        clamp(base.getGreen() + variation),
                        clamp(base.getBlue() + variation), 255).getRGB());
            }
        }
        border(image, new Color(210, 210, 210, 255), new Color(18, 18, 18, 255));
        ImageIO.write(image, "png", file);
    }

    private static void scrollbar(File file) throws Exception {
        BufferedImage image = new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB);
        fill(image, new Color(21, 27, 54, 220));
        for (int y = 2; y < 30; y++) for (int x = 3; x < 13; x++) {
            image.setRGB(x, y, new Color(62, 181 + ((x + y) & 5), 183, 255).getRGB());
        }
        border(image, new Color(165, 165, 165, 255), new Color(8, 8, 8, 255));
        ImageIO.write(image, "png", file);
    }

    private static void fill(BufferedImage image, Color color) {
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, color.getRGB());
    }

    private static void border(BufferedImage image, Color top, Color bottom) {
        int w = image.getWidth() - 1;
        int h = image.getHeight() - 1;
        for (int x = 0; x <= w; x++) {
            image.setRGB(x, 0, top.getRGB());
            image.setRGB(x, h, bottom.getRGB());
        }
        for (int y = 0; y <= h; y++) {
            image.setRGB(0, y, top.getRGB());
            image.setRGB(w, y, bottom.getRGB());
        }
    }

    private static int clamp(int value) { return Math.max(0, Math.min(255, value)); }
}
