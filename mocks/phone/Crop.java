import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Crops an image to its top-left corner. Usage: java Crop.java <image> <width> <height> (overwrites the image). */
public class Crop {
    public static void main(String[] args) throws Exception {
        File file = new File(args[0]);
        BufferedImage image = ImageIO.read(file);
        BufferedImage cropped = image.getSubimage(0, 0, Integer.parseInt(args[1]), Integer.parseInt(args[2]));
        ImageIO.write(cropped, "png", file);
    }
}
