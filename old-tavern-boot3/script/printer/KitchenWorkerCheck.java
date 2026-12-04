import com.fasterxml.jackson.databind.ObjectMapper;

public class KitchenWorkerCheck {
    public static void main(String[] args) throws Exception {
        var json = new ObjectMapper();
        var task = json.createObjectNode(); task.put("originalTaskId", 9);
        task.put("snapshot", "{\"tableCode\":\"A01\",\"batchNo\":1,\"items\":[{\"title\":\"莫吉托\",\"quantity\":2,\"spec\":\"少冰\"}]}");
        String text = KitchenWorker.ticketText(task);
        if (!text.contains("补打") || !text.contains("莫吉托 × 2") || !text.contains("少冰")) throw new AssertionError("小票内容错误");
        task.put("snapshot", "{\"items\":[]}");
        try { KitchenWorker.ticketText(task); throw new AssertionError("空小票应被拒绝"); }
        catch (IllegalArgumentException expected) { }
        var dir = java.nio.file.Files.createTempDirectory("kitchen-client-test-");
        var file = dir.resolve("token.json");
        java.nio.file.Files.writeString(file, "{\"accessToken\":\"old\",\"refreshToken\":\"refresh\"}");
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/admin-api/order/kitchen-print/worker/claim", exchange -> {
            String response = "Bearer new".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    ? "{\"code\":0,\"data\":null}" : "{\"code\":401}";
            byte[] bytes = response.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.createContext("/admin-api/system/auth/refresh-token", exchange -> {
            byte[] bytes = "{\"code\":0,\"data\":{\"accessToken\":\"new\",\"refreshToken\":\"new-refresh\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            var worker = new KitchenWorker("http://127.0.0.1:" + server.getAddress().getPort() + "/admin-api", file, "test");
            if (!worker.post("/order/kitchen-print/worker/claim", null).isNull()) throw new AssertionError("领取响应错误");
            if (!"new-refresh".equals(json.readTree(java.nio.file.Files.readString(file)).path("refreshToken").asText())) throw new AssertionError("令牌未更新");
        } finally {
            server.stop(0); java.nio.file.Files.deleteIfExists(file); java.nio.file.Files.deleteIfExists(dir);
        }
        System.out.println("客户端内容与令牌刷新检查通过");
    }
}
