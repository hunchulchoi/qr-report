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
    void svgIncludesReportNameDemoNoticeAndBrandColor() {
        String svg = renderer.svg(URL, 256, TITLE, SUBTITLE);

        assertThat(svg)
                .startsWith("<?xml")
                .contains("<svg")
                .contains("viewBox=")
                .contains(TITLE)
                .contains(SUBTITLE)
                .doesNotContain(URL)
                .contains("데모용입니다. 실제 데이터가 아닙니다")
                .contains("#dc2626")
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

    @Test
    void shortPublicUrlRendersAsACompactHighContrastQrCard() throws Exception {
        String shortUrl = "https://qr-report.devfor.link/q/Ab3dE6gH9k";
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(renderer.png(shortUrl, 512, TITLE, SUBTITLE)));

        assertThat(image.getHeight()).isLessThanOrEqualTo(700);
        assertThat(qrUsesOnlyBlackAndWhite(image)).isTrue();
        assertThat(decode(image)).isEqualTo(shortUrl);
    }

    @Test
    void defaultDownloadSizeKeepsReportNumberAboveQr() throws Exception {
        String svg = renderer.svg(URL, 640, TITLE, SUBTITLE);

        int subtitleY = textBaselineY(svg, SUBTITLE);
        int qrY = qrAreaTop(svg);
        assertThat(subtitleY).isLessThan(qrY - 8);
        assertThat(decode(ImageIO.read(new ByteArrayInputStream(renderer.png(URL, 640, TITLE, SUBTITLE)))))
                .isEqualTo(URL);
    }

    @Test
    void largePngKeepsHeaderTitleAndSubtitleInSeparateTextBands() throws Exception {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(renderer.png(URL, 1024, TITLE, SUBTITLE)));

        assertThat(headerTextBands(image)).isEqualTo(2);
        assertThat(headerContainsReportTitleInk(image)).isFalse();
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

    private static int headerTextBands(BufferedImage image) {
        int brand = 0x2563EB;
        int bands = 0;
        boolean insideBand = false;
        int blankRows = 3;
        for (int y = 16; y < Math.max(image.getWidth() / 8, 64) + 20; y++) {
            int textPixels = 0;
            for (int x = 76; x < image.getWidth() - 24; x++) {
                if ((image.getRGB(x, y) & 0x00FFFFFF) != brand) {
                    textPixels++;
                }
            }
            if (textPixels > 5) {
                if (!insideBand && blankRows >= 3) {
                    bands++;
                }
                insideBand = true;
                blankRows = 0;
            } else if (insideBand) {
                blankRows++;
                if (blankRows >= 3) {
                    insideBand = false;
                }
            }
        }
        return bands;
    }

    private static boolean headerContainsReportTitleInk(BufferedImage image) {
        int ink = 0x172033;
        int headerBottom = Math.max(image.getWidth() / 8, 64) + 20;
        for (int y = 12; y < headerBottom; y++) {
            for (int x = 76; x < image.getWidth() - 24; x++) {
                if ((image.getRGB(x, y) & 0x00FFFFFF) == ink) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int textBaselineY(String svg, String text) {
        int textAt = svg.indexOf(">" + text + "</text>");
        assertThat(textAt).isPositive();
        int yAttr = svg.lastIndexOf(" y=\"", textAt);
        assertThat(yAttr).isPositive();
        int start = yAttr + 4;
        int end = svg.indexOf('"', start);
        return Integer.parseInt(svg.substring(start, end));
    }

    private static int qrAreaTop(String svg) {
        int viewBoxAt = svg.indexOf("viewBox=\"0 0 ");
        assertThat(viewBoxAt).isPositive();
        String[] box = svg.substring(viewBoxAt + 13, svg.indexOf('"', viewBoxAt + 13)).split(" ");
        int width = Integer.parseInt(box[0]);
        int height = Integer.parseInt(box[1]);
        int pad = Math.max(width / 12, 24);
        int qrSize = width - pad * 2;
        int footerH = Math.max(width / 8, 72);
        return height - footerH - qrSize;
    }

    private static boolean qrUsesOnlyBlackAndWhite(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int pad = Math.max(width / 12, 24);
        int qrSize = width - pad * 2;
        int footerH = Math.max(width / 8, 72);
        int startY = height - footerH - qrSize;
        for (int y = startY; y < startY + qrSize; y++) {
            for (int x = pad; x < width - pad; x++) {
                int rgb = image.getRGB(x, y) & 0x00FFFFFF;
                if (rgb != 0x000000 && rgb != 0xFFFFFF) {
                    return false;
                }
            }
        }
        return true;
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
