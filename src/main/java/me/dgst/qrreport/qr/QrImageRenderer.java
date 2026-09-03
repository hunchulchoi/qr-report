package me.dgst.qrreport.qr;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    private static final Color BRAND = new Color(0x2563EB);
    private static final Color BRAND_DARK = new Color(0x1D4ED8);
    private static final Color INK = new Color(0x172033);
    private static final Color MUTED = new Color(0x64748B);
    private static final Color SURFACE = new Color(0xF5F7FB);
    private static final Color CARD = Color.WHITE;

    private final Font titleFont;
    private final Font bodyFont;

    public QrImageRenderer() {
        this.titleFont = loadFont("/fonts/Pretendard-SemiBold.otf");
        this.bodyFont = loadFont("/fonts/Pretendard-Regular.otf");
    }

    public byte[] png(String url, int pixels) {
        return png(url, pixels, null, null);
    }

    public String svg(String url, int pixels) {
        return svg(url, pixels, null, null);
    }

    public byte[] png(String url, int pixels, String title, String subtitle) {
        Layout layout = layout(pixels);
        BitMatrix matrix = matrix(url);
        BufferedImage image = new BufferedImage(layout.width, layout.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(SURFACE);
        g.fillRect(0, 0, layout.width, layout.height);
        g.setColor(CARD);
        g.fill(new RoundRectangle2D.Float(12, 12, layout.width - 24, layout.height - 24, 36, 36));
        g.setColor(BRAND);
        g.fill(new RoundRectangle2D.Float(12, 12, layout.width - 24, layout.headerH + 8, 36, 36));
        g.fillRect(12, layout.headerH - 8, layout.width - 24, 28);
        HeaderLayout header = headerLayout(layout, pixels);
        drawBrandMark(g, header.iconX, header.iconY, header.iconSize);
        g.setFont(titleFont.deriveFont((float) header.titleFontSize));
        g.setColor(Color.WHITE);
        g.drawString("임상보고서 QR 플랫폼", header.textX, header.titleBaseline);
        g.setFont(bodyFont.deriveFont((float) header.subtitleFontSize));
        g.setColor(new Color(0xDBEAFE));
        g.drawString("공인 시험성적서 검증", header.textX, header.subtitleBaseline);

        ContentLayout content = contentLayout(layout, pixels);
        g.setColor(INK);
        g.setFont(titleFont.deriveFont((float) content.titleFontSize));
        drawCentered(g, firstNonBlank(title, "임상시험 보고서"), layout.width, content.titleBaseline);
        g.setColor(MUTED);
        g.setFont(bodyFont.deriveFont((float) content.subtitleFontSize));
        if (subtitle != null && !subtitle.isBlank()) {
            drawCentered(g, subtitle, layout.width, content.subtitleBaseline);
        }

        drawQr(g, matrix, layout.qrX, layout.qrY, layout.qrSize);
        drawCenterBadge(g, layout.qrX, layout.qrY, layout.qrSize);

        g.setColor(INK);
        g.setFont(bodyFont.deriveFont(Math.max(11f, pixels / 36f)));
        int urlY = layout.qrY + layout.qrSize + Math.max(28, pixels / 18);
        for (String line : wrap(g.getFontMetrics(), url, layout.width - 64)) {
            drawCentered(g, line, layout.width, urlY);
            urlY += g.getFontMetrics().getHeight();
        }
        g.setColor(MUTED);
        g.setFont(titleFont.deriveFont(Math.max(11f, pixels / 34f)));
        drawCentered(g, "스캔하여 공인 시험성적서 확인", layout.width, layout.height - 36);
        g.dispose();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "PNG", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not render QR PNG", exception);
        }
    }

    public String svg(String url, int pixels, String title, String subtitle) {
        Layout layout = layout(pixels);
        BitMatrix matrix = matrix(url);
        int modules = matrix.getWidth();
        int cell = layout.qrSize / modules;
        int drawn = cell * modules;
        int ox = layout.qrX + (layout.qrSize - drawn) / 2;
        int oy = layout.qrY + (layout.qrSize - drawn) / 2;
        StringBuilder modulesPath = new StringBuilder();
        for (int y = 0; y < modules; y++) {
            for (int x = 0; x < modules; x++) {
                if (matrix.get(x, y) && !isFinder(x, y, modules)) {
                    modulesPath.append("M").append(ox + x * cell).append(' ').append(oy + y * cell)
                            .append("h").append(cell).append("v").append(cell).append("h-").append(cell).append("z");
                }
            }
        }
        int badge = Math.max(cell * 5, layout.qrSize / 7);
        int bx = layout.qrX + (layout.qrSize - badge) / 2;
        int by = layout.qrY + (layout.qrSize - badge) / 2;
        String safeTitle = escape(firstNonBlank(title, "임상시험 보고서"));
        String safeSubtitle = subtitle == null ? "" : escape(subtitle);
        String safeUrl = escape(url);
        HeaderLayout header = headerLayout(layout, pixels);
        ContentLayout content = contentLayout(layout, pixels);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + layout.width + " " + layout.height
                + "\" width=\"" + layout.width + "\" height=\"" + layout.height + "\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#f5f7fb\"/>"
                + "<rect x=\"12\" y=\"12\" width=\"" + (layout.width - 24) + "\" height=\"" + (layout.height - 24)
                + "\" rx=\"36\" fill=\"#ffffff\"/>"
                + "<path d=\"M12 48c0-19.882 16.118-36 36-36h" + (layout.width - 96)
                + "c19.882 0 36 16.118 36 36v" + layout.headerH + "H12z\" fill=\"#2563eb\"/>"
                + "<circle cx=\"" + (header.iconX + header.iconSize / 2d) + "\" cy=\"" + (header.iconY + header.iconSize / 2d)
                + "\" r=\"" + (header.iconSize / 2d) + "\" fill=\"#ffffff\"/>"
                + "<text x=\"" + (header.iconX + header.iconSize / 2d) + "\" y=\"" + (header.iconY + header.iconSize * 0.68)
                + "\" text-anchor=\"middle\" font-size=\"" + (header.iconSize * 0.55)
                + "\" font-family=\"Pretendard, sans-serif\" font-weight=\"700\" fill=\"#2563eb\">Q</text>"
                + "<text x=\"" + header.textX + "\" y=\"" + header.titleBaseline + "\" font-size=\"" + header.titleFontSize
                + "\" font-family=\"Pretendard, sans-serif\" font-weight=\"700\" fill=\"#ffffff\">임상보고서 QR 플랫폼</text>"
                + "<text x=\"" + header.textX + "\" y=\"" + header.subtitleBaseline + "\" font-size=\"" + header.subtitleFontSize
                + "\" font-family=\"Pretendard, sans-serif\" fill=\"#dbeafe\">공인 시험성적서 검증</text>"
                + "<text x=\"" + (layout.width / 2) + "\" y=\"" + content.titleBaseline
                + "\" text-anchor=\"middle\" font-size=\"" + content.titleFontSize
                + "\" font-family=\"Pretendard, sans-serif\" font-weight=\"700\" fill=\"#172033\">" + safeTitle + "</text>"
                + (safeSubtitle.isEmpty() ? "" : "<text x=\"" + (layout.width / 2) + "\" y=\"" + content.subtitleBaseline
                + "\" text-anchor=\"middle\" font-size=\"" + content.subtitleFontSize
                + "\" font-family=\"Pretendard, sans-serif\" fill=\"#64748b\">" + safeSubtitle + "</text>")
                + finderSvg(matrix, ox, oy, cell, modules)
                + "<path fill=\"#1d4ed8\" d=\"" + modulesPath + "\"/>"
                + "<rect x=\"" + bx + "\" y=\"" + by + "\" width=\"" + badge + "\" height=\"" + badge
                + "\" rx=\"" + (badge / 4) + "\" fill=\"#ffffff\"/>"
                + "<rect x=\"" + (bx + 4) + "\" y=\"" + (by + 4) + "\" width=\"" + (badge - 8) + "\" height=\"" + (badge - 8)
                + "\" rx=\"" + (badge / 5) + "\" fill=\"#2563eb\"/>"
                + "<text x=\"" + (bx + badge / 2d) + "\" y=\"" + (by + badge * 0.68)
                + "\" text-anchor=\"middle\" font-size=\"" + (badge * 0.48)
                + "\" font-family=\"Pretendard, sans-serif\" font-weight=\"700\" fill=\"#ffffff\">Q</text>"
                + "<text x=\"" + (layout.width / 2) + "\" y=\"" + (layout.qrY + layout.qrSize + Math.max(32, pixels / 16))
                + "\" text-anchor=\"middle\" font-size=\"" + Math.max(11, pixels / 36)
                + "\" font-family=\"Pretendard, sans-serif\" fill=\"#172033\">" + safeUrl + "</text>"
                + "<text x=\"" + (layout.width / 2) + "\" y=\"" + (layout.height - 36)
                + "\" text-anchor=\"middle\" font-size=\"" + Math.max(11, pixels / 34)
                + "\" font-family=\"Pretendard, sans-serif\" font-weight=\"700\" fill=\"#64748b\">스캔하여 공인 시험성적서 확인</text>"
                + "</svg>";
    }

    private void drawQr(Graphics2D g, BitMatrix matrix, int qrX, int qrY, int qrSize) {
        int modules = matrix.getWidth();
        int cell = qrSize / modules;
        int drawn = cell * modules;
        int ox = qrX + (qrSize - drawn) / 2;
        int oy = qrY + (qrSize - drawn) / 2;
        g.setColor(Color.WHITE);
        g.fillRoundRect(qrX - 8, qrY - 8, qrSize + 16, qrSize + 16, 24, 24);
        g.setColor(new Color(0xDBEAFE));
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(qrX - 8, qrY - 8, qrSize + 16, qrSize + 16, 24, 24);
        for (int y = 0; y < modules; y++) {
            for (int x = 0; x < modules; x++) {
                if (!matrix.get(x, y)) {
                    continue;
                }
                int px = ox + x * cell;
                int py = oy + y * cell;
                if (isFinder(x, y, modules)) {
                    g.setColor(BRAND_DARK);
                    g.fillRect(px, py, cell, cell);
                } else {
                    g.setColor(BRAND_DARK);
                    int arc = Math.max(2, cell / 2);
                    g.fillRoundRect(px, py, cell, cell, arc, arc);
                }
            }
        }
    }

    private void drawCenterBadge(Graphics2D g, int qrX, int qrY, int qrSize) {
        int badge = Math.max(28, qrSize / 7);
        int bx = qrX + (qrSize - badge) / 2;
        int by = qrY + (qrSize - badge) / 2;
        g.setColor(Color.WHITE);
        g.fillRoundRect(bx, by, badge, badge, badge / 3, badge / 3);
        g.setColor(BRAND);
        g.fillRoundRect(bx + 4, by + 4, badge - 8, badge - 8, badge / 4, badge / 4);
        g.setColor(Color.WHITE);
        g.setFont(titleFont.deriveFont((float) (badge * 0.48)));
        FontMetrics metrics = g.getFontMetrics();
        g.drawString("Q", bx + (badge - metrics.charWidth('Q')) / 2, by + (badge + metrics.getAscent() - metrics.getDescent()) / 2 - 1);
    }

    private void drawBrandMark(Graphics2D g, int x, int y, int size) {
        g.setColor(Color.WHITE);
        g.fillOval(x, y, size, size);
        g.setColor(BRAND);
        g.setFont(titleFont.deriveFont(size * 0.55f));
        FontMetrics metrics = g.getFontMetrics();
        g.drawString("Q", x + (size - metrics.charWidth('Q')) / 2, y + (size + metrics.getAscent() - metrics.getDescent()) / 2 - 2);
    }

    private void drawCentered(Graphics2D g, String text, int width, int y) {
        FontMetrics metrics = g.getFontMetrics();
        String fitted = ellipsize(metrics, text, width - 64);
        g.drawString(fitted, (width - metrics.stringWidth(fitted)) / 2, y);
    }

    private static String ellipsize(FontMetrics metrics, String text, int maxWidth) {
        if (metrics.stringWidth(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int width = maxWidth - metrics.stringWidth(ellipsis);
        StringBuilder fitted = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            fitted.append(text.charAt(i));
            if (metrics.stringWidth(fitted.toString()) > width) {
                fitted.setLength(Math.max(0, fitted.length() - 1));
                break;
            }
        }
        return fitted.append(ellipsis).toString();
    }

    private static List<String> wrap(FontMetrics metrics, String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        String remaining = text;
        while (!remaining.isEmpty()) {
            int cut = remaining.length();
            while (cut > 1 && metrics.stringWidth(remaining.substring(0, cut)) > maxWidth) {
                cut--;
            }
            lines.add(remaining.substring(0, cut));
            remaining = remaining.substring(cut);
            if (lines.size() == 3 && !remaining.isEmpty()) {
                lines.set(2, ellipsize(metrics, lines.get(2) + remaining, maxWidth));
                break;
            }
        }
        return lines;
    }

    private static String finderSvg(BitMatrix matrix, int ox, int oy, int cell, int modules) {
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < modules; y++) {
            for (int x = 0; x < modules; x++) {
                if (matrix.get(x, y) && isFinder(x, y, modules)) {
                    path.append("M").append(ox + x * cell).append(' ').append(oy + y * cell)
                            .append("h").append(cell).append("v").append(cell).append("h-").append(cell).append("z");
                }
            }
        }
        return "<path fill=\"#1d4ed8\" d=\"" + path + "\"/>";
    }

    private static boolean isFinder(int x, int y, int modules) {
        return inFinder(x, y, 0, 0) || inFinder(x, y, modules - 7, 0) || inFinder(x, y, 0, modules - 7);
    }

    private static boolean inFinder(int x, int y, int originX, int originY) {
        return x >= originX && x < originX + 7 && y >= originY && y < originY + 7;
    }

    private static Layout layout(int pixels) {
        if (pixels < 1) {
            throw new IllegalArgumentException("QR URL and pixel size are required");
        }
        int width = Math.max(pixels, 320);
        int pad = Math.max(width / 14, 28);
        int headerH = Math.max(width / 6, 88);
        int titleBlock = Math.max(width / 5, 100);
        int qrSize = width - pad * 2;
        int footerH = Math.max(width / 5, 108);
        int qrY = headerH + titleBlock;
        int height = qrY + qrSize + footerH;
        return new Layout(width, height, pad, headerH, pad, qrY, qrSize, footerH);
    }

    private static HeaderLayout headerLayout(Layout layout, int pixels) {
        int headerTop = 12;
        int headerHeight = layout.headerH + 8;
        int iconSize = Math.min(48, Math.max(36, pixels / 22));
        int iconX = 32;
        int iconY = headerTop + (headerHeight - iconSize) / 2;
        int titleFontSize = Math.min(32, Math.max(16, pixels / 28));
        int subtitleFontSize = Math.min(18, Math.max(12, pixels / 48));
        int gap = Math.max(8, titleFontSize / 3);
        int textBlockHeight = titleFontSize + gap + subtitleFontSize;
        int textTop = headerTop + (headerHeight - textBlockHeight) / 2;
        return new HeaderLayout(
                iconX,
                iconY,
                iconSize,
                iconX + iconSize + 16,
                textTop + titleFontSize,
                textTop + titleFontSize + gap + subtitleFontSize,
                titleFontSize,
                subtitleFontSize);
    }

    private static ContentLayout contentLayout(Layout layout, int pixels) {
        int titleFontSize = Math.max(18, pixels / 16);
        int subtitleFontSize = Math.max(13, pixels / 24);
        int headerBottom = layout.headerH + 20;
        int topGap = Math.max(16, pixels / 48);
        int lineGap = Math.max(10, pixels / 64);
        int titleBaseline = headerBottom + topGap + titleFontSize;
        int subtitleBaseline = titleBaseline + lineGap + subtitleFontSize;
        return new ContentLayout(titleBaseline, subtitleBaseline, titleFontSize, subtitleFontSize);
    }

    private BitMatrix matrix(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("QR URL and pixel size are required");
        }
        try {
            return new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 0, 0, Map.of(
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H,
                    EncodeHintType.MARGIN, 2,
                    EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (WriterException exception) {
            throw new IllegalArgumentException("Could not encode QR URL", exception);
        }
    }

    private static Font loadFont(String resource) {
        try (InputStream input = QrImageRenderer.class.getResourceAsStream(resource)) {
            if (input == null) {
                return new Font(Font.SANS_SERIF, Font.PLAIN, 16);
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (Exception exception) {
            return new Font(Font.SANS_SERIF, Font.PLAIN, 16);
        }
    }

    private static String firstNonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private record Layout(int width, int height, int pad, int headerH, int qrX, int qrY, int qrSize, int footerH) {
    }

    private record HeaderLayout(
            int iconX,
            int iconY,
            int iconSize,
            int textX,
            int titleBaseline,
            int subtitleBaseline,
            int titleFontSize,
            int subtitleFontSize) {
    }

    private record ContentLayout(
            int titleBaseline,
            int subtitleBaseline,
            int titleFontSize,
            int subtitleFontSize) {
    }
}
