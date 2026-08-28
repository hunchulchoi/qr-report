package me.dgst.qrreport.qr;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.stereotype.Component;

@Component
public class QrImageRenderer {

    public byte[] png(String url, int pixels) {
        BitMatrix matrix = matrix(url, pixels);
        BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, pixels, pixels);
        graphics.setColor(Color.BLACK);
        for (int x = 0; x < pixels; x++) {
            for (int y = 0; y < pixels; y++) {
                if (matrix.get(x, y)) {
                    image.setRGB(x, y, Color.BLACK.getRGB());
                }
            }
        }
        graphics.dispose();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not render QR PNG", exception);
        }
    }

    public String svg(String url, int pixels) {
        BitMatrix matrix = matrix(url, pixels);
        StringBuilder paths = new StringBuilder();
        for (int y = 0; y < pixels; y++) {
            for (int x = 0; x < pixels; x++) {
                if (matrix.get(x, y)) {
                    paths.append("M").append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + pixels + " " + pixels
                + "\" width=\"" + pixels + "\" height=\"" + pixels + "\" shape-rendering=\"crispEdges\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"white\"/><path fill=\"black\" d=\"" + paths + "\"/></svg>";
    }

    private BitMatrix matrix(String url, int pixels) {
        if (url == null || url.isBlank() || pixels < 1) {
            throw new IllegalArgumentException("QR URL and pixel size are required");
        }
        try {
            return new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, pixels, pixels,
                    java.util.Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        } catch (WriterException exception) {
            throw new IllegalArgumentException("Could not encode QR URL", exception);
        }
    }
}
