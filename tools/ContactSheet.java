import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/**
 * Puts every rendered preview in a folder on one image, each with its name underneath.
 *
 * Usage: java tools/ContactSheet.java <folder with rendered PNGs> <output PNG> [columns] [cell width in pixels]
 *
 * The preview file names look like `Function_Preview name_hash_0.png`. The label is the preview name.
 */
public class ContactSheet {
    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        File out = new File(args[1]);
        int columns = args.length > 2 ? Integer.parseInt(args[2]) : 4;
        int cellWidth = args.length > 3 ? Integer.parseInt(args[3]) : 300;

        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder)) {
            files = walk.filter(p -> p.toString().endsWith(".png")).sorted().collect(Collectors.toList());
        }
        if (files.isEmpty()) throw new IllegalStateException("No PNG files in " + folder);

        int labelHeight = 28, pad = 14;
        BufferedImage[] images = new BufferedImage[files.size()];
        int cellHeight = 0;
        for (int i = 0; i < images.length; i++) {
            BufferedImage source = ImageIO.read(files.get(i).toFile());
            int height = Math.round(source.getHeight() * (cellWidth / (float) source.getWidth()));
            BufferedImage scaled = new BufferedImage(cellWidth, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(source, 0, 0, cellWidth, height, null);
            g.dispose();
            images[i] = scaled;
            cellHeight = Math.max(cellHeight, height);
        }

        int rows = (images.length + columns - 1) / columns;
        int width = columns * (cellWidth + pad) + pad;
        int height = rows * (cellHeight + labelHeight + pad) + pad;
        BufferedImage sheet = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x2B2B2B));
        g.fillRect(0, 0, width, height);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        for (int i = 0; i < images.length; i++) {
            int x = pad + (i % columns) * (cellWidth + pad);
            int y = pad + (i / columns) * (cellHeight + labelHeight + pad);
            g.setColor(Color.BLACK);
            g.fillRect(x, y, cellWidth, cellHeight);
            g.drawImage(images[i], x, y, null);
            g.setColor(Color.WHITE);
            g.drawString(label(files.get(i)), x, y + cellHeight + 18);
        }
        g.dispose();
        ImageIO.write(sheet, "png", out);
        System.out.println("Wrote " + out + " (" + images.length + " previews, " + width + "x" + height + ")");
    }

    private static String label(Path file) {
        String name = file.getFileName().toString().replace(".png", "");
        String[] parts = name.split("_");
        // Preview files: Function_Preview name_hash_0. Anything else: the file name, without a leading "01-".
        return parts.length >= 4 ? String.join("_", List.of(parts).subList(1, parts.length - 2)) : name.replaceFirst("^\\d+-", "");
    }
}
