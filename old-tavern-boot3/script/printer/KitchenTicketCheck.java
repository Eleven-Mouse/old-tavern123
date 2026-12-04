import java.awt.Font;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;

/** 不连接打印机的排版检查。 */
public class KitchenTicketCheck {
    public static void main(String[] args) {
        var image = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setFont(new Font("Dialog", Font.PLAIN, 10));
            String sample = "桌号A01\n" + "特制酒水少冰".repeat(20) + "\n结束";
            var lines = KitchenTicket.wrap(sample, graphics.getFontMetrics(), 80);
            if (!String.join("", lines).equals(sample.replace("\n", ""))) throw new AssertionError("换行丢失内容");
            var paper = new Paper(); paper.setSize(100, 60); paper.setImageableArea(5, 5, 80, 40);
            var page = new PageFormat(); page.setPaper(paper);
            var ticket = new KitchenTicket(sample);
            int count = 0;
            while (count < 100 && ticket.print(graphics, page, count) == Printable.PAGE_EXISTS) count++;
            if (count <= 1 || count == 100 || ticket.print(graphics, page, count) != Printable.NO_SUCH_PAGE)
                throw new AssertionError("分页结果不正确");
            System.out.println("排版检查通过：" + lines.size() + " 行，" + count + " 页");
        } finally {
            graphics.dispose();
        }
    }
}
