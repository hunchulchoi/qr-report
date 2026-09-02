package me.dgst.qrreport.qr;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

class QrImageRendererTest {

    private static final String URL = "https://qr-report.devfor.link/q/token-example";
    private static final String TITLE = "보습 크림";
    private static final String SUBTITLE = "R-100";

    private final QrImageRenderer renderer = new QrImageRenderer();

    @Test
    void svgIncludesReportNameUrlAndBrandColor() {
        String svg = renderer.svg(URL, 256, TITLE, SUBTITLE);

        assertThat(svg)
                .startsWith("<?xml")
                .contains("<svg")
                .contains("viewBox=")
                .contains(TITLE)
                .contains(SUBTITLE)
                .contains(URL)
                .contains("#2563eb")
                .contains("임상보고서");
    }

    @Test
    void pngIsTallerBrandedLabelAndStillScansToThePublicUrl() throws Exception {
        byte[] png = renderer.png(URL, 256, TITLE, SUBTITLE);

        assertThat(png).startsWith(new byte[] {(byte) 0x89, 'P', 'N', 'G'});
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getHeight()).isGreaterThan(image.getWidth());
        assertThat(containsBrandBlue(image)).isTrue();
        assertThat(decode(image)).isEqualTo(URL);
    }

    private static boolean containsBrandBlue(BufferedImage image) {
        int brand = 0xFF2563EB;
        for (int y = 0; y < image.getHeight(); y += 4) {
            for (int x = 0; x < image.getWidth(); x += 4) {
                if ((image.getRGB(x, y) & 0x00FFFFFF) == (brand & 0x00FFFFFF)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String decode(BufferedImage image) throws Exception {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
        Result result = new QRCodeReader().decode(bitmap, java.util.Map.of(DecodeHintType.TRY_HARDER, Boolean.TRUE));
        return result.getText();
    }
}
