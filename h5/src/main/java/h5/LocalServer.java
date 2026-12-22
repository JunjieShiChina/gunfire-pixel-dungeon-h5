package h5;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

// Local single-player host. Each page gets a fresh JVM because the engine
// holds static game state and WebGL objects cannot survive a page reload.
public final class LocalServer {
    private final String host;
    private Process worker;
    private DataInputStream frames;
    private String session;

    public static void main(String[] args) throws IOException {
        System.setProperty("sun.net.httpserver.nodelay", "true");
        new LocalServer(args.length == 0 ? 8787 : Integer.parseInt(args[0]));
    }

    private LocalServer(int port) throws IOException {
        host = "127.0.0.1:" + port;
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 8);
        server.createContext("/", this::serve);
        server.setExecutor(Executors.newFixedThreadPool(4));
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
        server.start();
        System.out.println("http://" + host + "/");
    }

    private void serve(HttpExchange request) throws IOException {
        try (request) {
            var headers = request.getRequestHeaders();
            var response = request.getResponseHeaders();
            response.set("Cross-Origin-Resource-Policy", "same-origin");
            response.set("X-Frame-Options", "DENY");
            response.set("X-Content-Type-Options", "nosniff");
            response.set("Cache-Control", "no-store");
            String path = request.getRequestURI().getPath();
            if (!host.equals(headers.getFirst("Host"))) {
                request.sendResponseHeaders(403,-1);
            } else if (request.getRequestMethod().equals("POST") &&
                    ("http://" + host).equals(headers.getFirst("Origin"))) {
                byte[] input = request.getRequestBody().readNBytes(65537);
                if (input.length > 65536) {
                    request.sendResponseHeaders(413,-1);
                    return;
                }
                byte[] result;
                try {
                    result = exchange(path, input);
                } catch (IOException ex) {
                    ex.printStackTrace();
                    request.sendResponseHeaders(500,-1);
                    return;
                }
                if (result == null) request.sendResponseHeaders(409,-1);
                else send(request, "application/octet-stream", result);
            } else if (request.getRequestMethod().equals("GET")) {
                String file = path.equals("/") ? "/web/index.html" : "/web"+path;
                String mime = switch (path) {
                    case "/" -> "text/html; charset=utf-8";
                    case "/client.js", "/renderer.js" -> "text/javascript; charset=utf-8";
                    case "/favicon.png", "/cursor.png" -> "image/png";
                    default -> null;
                };
                if (path.equals("/favicon.png")) file = "/icons/icon_64.png";
                if (path.equals("/cursor.png")) file = "/hd/gdx/cursor_mouse.png";
                if (path.matches("/(sounds|music)/[a-zA-Z0-9_-]+\\.(ogg|mp3)")) {
                    file = path;
                    mime = path.endsWith(".ogg") ? "audio/ogg" : "audio/mpeg";
                    response.set("Cache-Control", "private, max-age=3600");
                }
                try (InputStream src = mime == null ? null : getClass().getResourceAsStream(file)) {
                    if (src == null) request.sendResponseHeaders(404,-1);
                    else send(request, mime, src.readAllBytes());
                }
            } else request.sendResponseHeaders(403,-1);
        }
    }

    private static void send(HttpExchange request, String type, byte[] bytes) throws IOException {
        request.getResponseHeaders().set("Content-Type",type);
        request.sendResponseHeaders(200,bytes.length);
        request.getResponseBody().write(bytes);
    }

    private synchronized byte[] exchange(String path, byte[] body) throws IOException {
        if (path.equals("/start") || path.equals("/start/classic") || path.equals("/start/unlit")) {
            stop();
            String executable = Path.of(System.getProperty("java.home"),"bin","java").toString();
            Path saves = Path.of(System.getProperty("h5.saves","saves")).toAbsolutePath();
            Files.createDirectories(saves);
            worker = new ProcessBuilder(executable,"-Dfile.encoding=UTF-8","-cp",
                    System.getProperty("java.class.path"),Engine.class.getName(),saves.toString(),
                    path.equals("/start") ? "hd" : path.substring("/start/".length()))
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            frames = new DataInputStream(new BufferedInputStream(worker.getInputStream()));
            session = UUID.randomUUID().toString();
            return session.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        }
        if (worker == null) return null;
        if (path.equals("/stop/"+session)) {
            stop();
            return new byte[]{1};
        }
        if (!path.equals("/frame/"+session)) return null;
        var input = new DataOutputStream(worker.getOutputStream());
        input.writeInt(body.length);
        input.write(body);
        input.flush();
        int size = frames.readInt();
        if (size < 0 || size > 128*1024*1024) throw new IOException("Invalid frame length");
        byte[] frame = new byte[size];
        frames.readFully(frame);
        return frame;
    }

    private synchronized void stop() {
        if (worker == null) return;
        try {
            worker.getOutputStream().close(); // EOF runs pause/save on the render thread
            if (!worker.waitFor(8, TimeUnit.SECONDS)) worker.destroyForcibly();
        } catch (IOException | InterruptedException ex) {
            worker.destroyForcibly();
        }
        worker = null;
    }
}
