import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.awt.print.PrinterJob;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;

/** 店内打印机兼容性验证，不连接业务系统。 */
public class PrinterProbe {
    public static void main(String[] args) throws Exception {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        if (args.length == 1 && "list".equals(args[0])) {
            if (services.length == 0) System.out.println("未发现系统打印机，请检查驱动和权限。");
            for (PrintService service : services) System.out.println(service.getName());
            return;
        }
        if (args.length != 2 || !"print".equals(args[0])) {
            System.err.println("用法：list 或 print \"打印机完整名称\"");
            System.exit(2);
        }
        PrintService selected = null;
        for (PrintService service : services) {
            if (service.getName().equals(args[1])) selected = service;
        }
        if (selected == null) {
            System.err.println("未找到指定打印机，请先执行 list。");
            System.exit(1);
        }
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setPrintService(selected);
        job.setJobName("旧约酒馆打印机测试单");
        Paper paper = new Paper();
        double width = 58 * 72.0 / 25.4;
        double height = 150 * 72.0 / 25.4;
        paper.setSize(width, height);
        paper.setImageableArea(4, 4, width - 8, height - 8);
        PageFormat format = new PageFormat();
        format.setPaper(paper);
        job.setPrintable(PrinterProbe::render, format);
        job.print();
        System.out.println("已提交给系统打印服务；请检查实际出纸，不能据此认定打印完成。");
    }

    private static int render(Graphics graphics, PageFormat page, int index) {
        if (index != 0) return Printable.NO_SUCH_PAGE;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(page.getImageableX(), page.getImageableY());
            g.setFont(new Font("Dialog", Font.PLAIN, 10));
            String[] lines = {"旧约酒馆 · 打印测试", "桌号：A01   批次：测试", "------------------------",
                    "威士忌酸  2杯", "规格：少冰", "备注：不要蛋清", "莫吉托  1杯",
                    "长名称：这是用于测试换行", "和中文显示的商品名称", "------------------------", "仅供设备测试，不是订单"};
            int y = 14;
            for (String line : lines) {
                g.drawString(line, 0, y);
                y += 17;
            }
            return Printable.PAGE_EXISTS;
        } finally {
            g.dispose();
        }
    }
}
