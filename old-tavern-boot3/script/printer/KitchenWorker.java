import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.PrinterJob;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.channels.FileChannel;
import java.time.Duration;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;

/** 单机打印客户端。打印结果不明确时交由服务端超时转人工核对。 */
public class KitchenWorker {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String base;
    private final Path tokenFile;
    private final String printerName;

    KitchenWorker(String base, Path tokenFile, String printerName) {
        URI uri = URI.create(base);
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !("http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))))
            throw new IllegalArgumentException("服务地址须使用 HTTPS");
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
            throw new IllegalArgumentException("服务地址不合法");
        this.base = base.replaceAll("/+$", ""); this.tokenFile = tokenFile; this.printerName = printerName;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("用法：java -jar kitchen-print-client.jar <管理API地址> <令牌文件路径> <打印机名称>");
            System.exit(2);
        }
        var worker = new KitchenWorker(args[0], Path.of(args[1]), args[2]);
        Path lockPath = Path.of(args[1] + ".lock");
        try (var lockChannel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = lockChannel.tryLock()) {
            if (lock == null) throw new IllegalStateException("打印客户端已经运行");
            System.out.println("后厨打印客户端启动；请保持窗口运行。");
            while (!Thread.currentThread().isInterrupted()) {
                try { worker.poll(); }
                catch (TokenRefreshException ex) {
                    System.err.println("令牌刷新失败或结果未知，请重新获取令牌并重启客户端。");
                    return;
                }
                catch (Exception ex) { System.err.println("打印任务处理异常，请检查网络、令牌和设备；已领取任务需人工核对。"); }
                Thread.sleep(3000);
            }
        }
    }

    JsonNode post(String path, JsonNode body) throws Exception {
        JsonNode tokens = JSON.readTree(Files.readString(tokenFile, StandardCharsets.UTF_8));
        String token = tokens.path("accessToken").asText("");
        if (token.isBlank() || token.contains("\n") || token.contains("\r")) throw new IllegalStateException("令牌不可用");
        JsonNode response = send(path, body, token);
        if (response.path("code").asInt(-1) == 401) {
            token = refresh(tokens.path("refreshToken").asText(""));
            response = send(path, body, token);
        }
        if (response.path("code").asInt(-1) != 0) throw new IllegalStateException("服务拒绝请求");
        return response.path("data");
    }

    private JsonNode send(String path, JsonNode body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "{}" : JSON.writeValueAsString(body))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 401) return JSON.createObjectNode().put("code", 401);
        if (response.statusCode() != 200) throw new IllegalStateException("服务请求失败");
        return JSON.readTree(response.body());
    }

    private String refresh(String refreshToken) throws TokenRefreshException {
        if (refreshToken.isBlank()) throw new TokenRefreshException();
        try {
            URI uri = URI.create(base + "/system/auth/refresh-token?refreshToken=" + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8));
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).POST(HttpRequest.BodyPublishers.noBody()).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode result = JSON.readTree(response.body());
            JsonNode data = result.path("data");
            if (response.statusCode() != 200 || result.path("code").asInt(-1) != 0
                    || data.path("accessToken").asText("").isBlank() || data.path("refreshToken").asText("").isBlank())
                throw new TokenRefreshException();
            var next = JSON.createObjectNode().put("accessToken", data.path("accessToken").asText())
                    .put("refreshToken", data.path("refreshToken").asText());
            Path temp = tokenFile.resolveSibling(tokenFile.getFileName() + ".new");
            Files.writeString(temp, JSON.writeValueAsString(next), StandardCharsets.UTF_8);
            Files.move(temp, tokenFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return data.path("accessToken").asText();
        } catch (Exception ex) { throw new TokenRefreshException(); }
    }

    private static class TokenRefreshException extends Exception {}

    void poll() throws Exception {
        PrintService printer = null;
        for (PrintService candidate : PrintServiceLookup.lookupPrintServices(null, null))
            if (candidate.getName().equals(printerName)) printer = candidate;
        if (printer == null) throw new IllegalStateException("打印机不可用");
        JsonNode task = post("/order/kitchen-print/worker/claim", null);
        if (task.isNull() || task.isMissingNode()) return;
        String id = task.path("id").asText();
        String token = task.path("claimToken").asText();
        if (!id.matches("[0-9]+") || token.isBlank()) throw new IllegalStateException("领取结果不完整");
        boolean submitted = false;
        try {
            String text = ticketText(task);
            PrinterJob job = PrinterJob.getPrinterJob(); job.setPrintService(printer); job.setJobName("旧约酒馆后厨单 #" + id);
            Paper paper = new Paper(); double width = 58 * 72.0 / 25.4, height = 150 * 72.0 / 25.4;
            paper.setSize(width, height); paper.setImageableArea(4, 4, width - 8, height - 8);
            PageFormat page = new PageFormat(); page.setPaper(paper); job.setPrintable(new KitchenTicket(text), page);
            job.print(); submitted = true;
        } finally {
            var result = JSON.createObjectNode().put("token", token).put("submitted", submitted);
            post("/order/kitchen-print/worker/" + id + "/report", result);
        }
    }

    static String ticketText(JsonNode task) throws Exception {
        JsonNode snapshot = JSON.readTree(task.path("snapshot").asText());
        if (!snapshot.isObject() || !snapshot.path("items").isArray() || snapshot.path("items").isEmpty())
            throw new IllegalArgumentException("小票内容不完整");
        if (snapshot.path("tableCode").asText("").isBlank()) throw new IllegalArgumentException("小票桌号不完整");
        var text = new StringBuilder(task.path("originalTaskId").isNull() || task.path("originalTaskId").isMissingNode() ? "旧约酒馆 后厨单\n" : "【补打】旧约酒馆 后厨单\n");
        JsonNode created = task.path("createTime");
        String time = created.isNumber() ? java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                .format(java.time.Instant.ofEpochMilli(created.asLong()).atZone(java.time.ZoneId.of("Asia/Shanghai"))) : created.asText("");
        JsonNode batchNo = snapshot.path("batchNo");
        if (!batchNo.isIntegralNumber() || batchNo.asInt() < 0) throw new IllegalArgumentException("小票批次不完整");
        String batchLabel = batchNo.asInt() == 0 ? "首次点单" : "第 " + batchNo.asInt() + " 次加单";
        text.append("桌号：").append(snapshot.path("tableCode").asText(""))
                .append("\n批次：").append(batchLabel).append("\n时间：").append(time).append("\n----------------\n");
        for (JsonNode item : snapshot.path("items")) {
            if (item.path("title").asText().isBlank() || item.path("quantity").asInt() <= 0) throw new IllegalArgumentException("小票商品不完整");
            text.append(item.path("title").asText()).append(" × ").append(item.path("quantity").asInt()).append("\n");
            if (!item.path("spec").asText("").isBlank()) text.append("规格：").append(item.path("spec").asText()).append("\n");
            if (!item.path("remark").asText("").isBlank()) text.append("备注：").append(item.path("remark").asText()).append("\n");
        }
        if (!snapshot.path("remark").asText("").isBlank()) text.append("整单备注：").append(snapshot.path("remark").asText()).append("\n");
        return text.append("----------------\n").toString();
    }
}
