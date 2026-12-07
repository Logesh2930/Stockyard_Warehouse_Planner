import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

public final class WebServer {
    private static final Path WEB_ROOT = Paths.get("web");
    private static final int MAX_FORM_BYTES = 8192;

    private final Inventory inventory = new Inventory(new ConsoleAlert());
    private final boolean demo;

    private WebServer(boolean demo) {
        this.demo = demo;
        if (demo) {
            inventory.add(new ProductStock("WH-1001", "Industrial Fastener Kit", 128, 40, 160));
            inventory.add(new ProductStock("WH-1002", "Hydraulic Filter", 18, 25, 90));
            inventory.add(new ProductStock("WH-1003", "Safety Work Gloves", 96, 30, 120));
            inventory.add(new ProductStock("WH-1004", "Pallet Wrap Roll", 42, 20, 80));
            inventory.add(new ProductStock("WH-1005", "Drive Belt A42", 9, 15, 50));
            inventory.add(new ProductStock("WH-1006", "Bearing Assembly", 64, 20, 100));
        }
    }

    public static void main(String[] args) throws IOException {
        int port = 8080;
        boolean demo = true;
        for (String arg : args) {
            if ("--empty".equals(arg)) {
                demo = false;
            } else {
                port = Integer.parseInt(arg);
            }
        }
        if (!Files.isRegularFile(WEB_ROOT.resolve("index.html"))) {
            throw new IOException("Run WebServer from the WarehousePlanner project folder.");
        }
        WebServer application = new WebServer(demo);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        // The default executor serializes access to the existing in-memory inventory.
        server.createContext("/", application::handle);
        server.start();
        System.out.println("Stockyard is available at http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            switch (path) {
                case "/api/state":
                    if (allows(exchange, method, "GET")) sendState(exchange, 200, 0);
                    break;
                case "/api/products":
                case "/api/stock/issue":
                case "/api/stock/receive":
                case "/api/orders/receive":
                    if (allows(exchange, method, "POST")) mutate(exchange, path);
                    break;
                case "/":
                    serve(exchange, method, "index.html", "text/html");
                    break;
                case "/styles.css":
                    serve(exchange, method, "styles.css", "text/css");
                    break;
                case "/app.js":
                    serve(exchange, method, "app.js", "text/javascript");
                    break;
                case "/yard.svg":
                    serve(exchange, method, "yard.svg", "image/svg+xml");
                    break;
                default:
                    error(exchange, 404, "Page not found.");
            }
        } catch (IllegalArgumentException exception) {
            error(exchange, 400, exception.getMessage());
        } finally {
            exchange.close();
        }
    }

    private void mutate(HttpExchange exchange, String path) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/x-www-form-urlencoded")) {
            error(exchange, 415, "Expected URL-encoded form data.");
            return;
        }
        // A cross-origin browser form cannot send this header.
        if (!"1".equals(exchange.getRequestHeaders().getFirst("X-Stockyard-Request"))) {
            error(exchange, 403, "Missing Stockyard request header.");
            return;
        }
        Map<String, String> fields = readForm(exchange.getRequestBody());
        int orderCount = inventory.getOrders().size();
        switch (path) {
            case "/api/products":
                String id = field(fields, "id");
                String name = field(fields, "name");
                if (id.length() > 32 || name.length() > 100) {
                    throw new IllegalArgumentException("Use up to 32 characters for the SKU and 100 for the product name.");
                }
                inventory.add(new ProductStock(id, name, number(fields, "quantity"),
                        number(fields, "threshold"), number(fields, "target")));
                break;
            case "/api/stock/issue":
                inventory.issue(field(fields, "id"), number(fields, "quantity"));
                break;
            case "/api/stock/receive":
                inventory.receive(field(fields, "id"), number(fields, "quantity"));
                break;
            case "/api/orders/receive":
                inventory.receiveOrder(number(fields, "orderId"));
                break;
            default:
                throw new IllegalStateException("Unexpected mutation endpoint.");
        }
        int createdOrder = inventory.getOrders().size() > orderCount
                ? inventory.getOrders().get(orderCount).getId() : 0;
        sendState(exchange, "/api/products".equals(path) ? 201 : 200, createdOrder);
    }

    private Map<String, String> readForm(InputStream input) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int length;
        while ((length = input.read(buffer)) != -1) {
            if (body.size() + length > MAX_FORM_BYTES) {
                throw new IllegalArgumentException("Form data is too large.");
            }
            body.write(buffer, 0, length);
        }
        Map<String, String> fields = new HashMap<>();
        for (String entry : body.toString("UTF-8").split("&")) {
            String[] parts = entry.split("=", 2);
            if (parts.length != 2) throw new IllegalArgumentException("Invalid form data.");
            String key = URLDecoder.decode(parts[0], "UTF-8");
            String value = URLDecoder.decode(parts[1], "UTF-8");
            if (fields.put(key, value) != null) throw new IllegalArgumentException("Duplicate form field.");
        }
        return fields;
    }

    private String field(Map<String, String> fields, String name) {
        String value = fields.get(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing " + name + ".");
        }
        return value.trim();
    }

    private int number(Map<String, String> fields, String name) {
        try {
            return Integer.parseInt(field(fields, name));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Enter a valid whole number for " + name + ".");
        }
    }

    private void sendState(HttpExchange exchange, int status, int createdOrder) throws IOException {
        StringJoiner products = new StringJoiner(",", "[", "]");
        for (ProductStock product : inventory.getProducts()) {
            products.add("{\"id\":" + json(product.getId()) + ",\"name\":" + json(product.getName())
                    + ",\"quantity\":" + product.getQuantity() + ",\"threshold\":" + product.getThreshold()
                    + ",\"target\":" + product.getTarget() + ",\"low\":" + product.isLow() + "}");
        }
        StringJoiner orders = new StringJoiner(",", "[", "]");
        for (PurchaseOrder order : inventory.getOrders()) {
            orders.add("{\"id\":" + order.getId() + ",\"productId\":" + json(order.getProductId())
                    + ",\"quantity\":" + order.getQuantity() + ",\"received\":" + order.isReceived() + "}");
        }
        String newOrder = createdOrder == 0 ? "null" : Integer.toString(createdOrder);
        sendJson(exchange, status, "{\"demo\":" + demo + ",\"products\":" + products
                + ",\"orders\":" + orders + ",\"createdOrder\":" + newOrder + "}");
    }

    private static String json(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '"' || character == '\\') {
                result.append('\\').append(character);
            } else if (character < ' ') {
                result.append(String.format(Locale.ROOT, "\\u%04x", (int) character));
            } else {
                result.append(character);
            }
        }
        return result.append('"').toString();
    }

    private boolean allows(HttpExchange exchange, String method, String allowed) throws IOException {
        if (allowed.equals(method)) return true;
        exchange.getResponseHeaders().set("Allow", allowed);
        error(exchange, 405, "Method not allowed.");
        return false;
    }

    private void serve(HttpExchange exchange, String method, String file, String type) throws IOException {
        if (allows(exchange, method, "GET")) {
            send(exchange, 200, type, Files.readAllBytes(WEB_ROOT.resolve(file)));
        }
    }

    private void error(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, "{\"error\":" + json(message) + "}");
    }

    private void sendJson(HttpExchange exchange, int status, String content) throws IOException {
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        send(exchange, status, "application/json", content.getBytes(StandardCharsets.UTF_8));
    }

    private void send(HttpExchange exchange, int status, String type, byte[] content) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, content.length);
        exchange.getResponseBody().write(content);
    }
}
