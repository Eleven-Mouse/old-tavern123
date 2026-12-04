import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.Printable;
import java.util.ArrayList;
import java.util.List;

/** 按打印区域换行分页；由调用方提供已经核对的后厨文本。 */
public final class KitchenTicket implements Printable {
    private final String text;
    private final Font font = new Font("Dialog", Font.PLAIN, 10);

    public KitchenTicket(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("小票内容不能为空");
        this.text = text;
    }

    @Override
    public int print(Graphics graphics, PageFormat format, int pageIndex) {
        if (pageIndex < 0 || format.getImageableWidth() <= 0 || format.getImageableHeight() <= 0) {
            return NO_SUCH_PAGE;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setFont(font);
            FontMetrics metrics = g.getFontMetrics();
            int lineHeight = metrics.getHeight();
            int linesPerPage = (int) (format.getImageableHeight() / lineHeight);
            if (linesPerPage < 1) throw new IllegalArgumentException("打印区域高度不足");
            List<String> lines = wrap(text, metrics, format.getImageableWidth());
            long start = (long) pageIndex * linesPerPage;
            if (start >= lines.size()) return NO_SUCH_PAGE;
            g.translate(format.getImageableX(), format.getImageableY());
            int end = (int) Math.min(start + linesPerPage, lines.size());
            for (int i = (int) start; i < end; i++) {
                g.drawString(lines.get(i), 0, metrics.getAscent() + (i - (int) start) * lineHeight);
            }
            return PAGE_EXISTS;
        } finally {
            g.dispose();
        }
    }

    static List<String> wrap(String text, FontMetrics metrics, double width) {
        List<String> result = new ArrayList<>();
        for (String line : text.split("\\R", -1)) {
            if (line.isEmpty()) { result.add(""); continue; }
            StringBuilder current = new StringBuilder();
            for (int offset = 0; offset < line.length();) {
                int codePoint = line.codePointAt(offset);
                String next = new String(Character.toChars(codePoint));
                if (current.length() > 0 && metrics.stringWidth(current + next) > width) {
                    result.add(current.toString()); current.setLength(0);
                }
                if (metrics.stringWidth(next) > width) throw new IllegalArgumentException("打印区域宽度不足");
                current.append(next);
                offset += Character.charCount(codePoint);
            }
            result.add(current.toString());
        }
        return result;
    }
}
