package com.az.gitember.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.function.LongConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Utility class for managing a local Ollama installation.
 *
 * <p>Responsibilities:</p>
 * <ul>
 *   <li>Detect whether Ollama is running (HTTP ping)</li>
 *   <li>Locate an existing Ollama binary in common paths</li>
 *   <li>Download the appropriate Ollama binary/archive for the current OS/arch</li>
 *   <li>Start the Ollama server and wait for it to become ready</li>
 *   <li>Check whether a model is locally available</li>
 *   <li>Pull (download) a model</li>
 * </ul>
 *
 * <p>Downloaded binaries are stored in {@code ~/.gitember/ollama/}.</p>
 */
public final class OllamaManager {

    private static final Logger log = Logger.getLogger(OllamaManager.class.getName());

    public static final int    PORT     = 11434;
    public static final String BASE_URL = "http://localhost:" + PORT;

    /** Directory where Gitember stores a locally-downloaded Ollama binary. */
    public static final Path OLLAMA_HOME =
            Paths.get(System.getProperty("user.home"), ".gitember", "ollama");

    // GitHub releases base (follows redirects to the latest CDN asset)
    private static final String GH_RELEASE =
            "https://github.com/ollama/ollama/releases/latest/download/";

    private OllamaManager() {}

    // =========================================================================
    //  Status
    // =========================================================================

    public enum Status { RUNNING, STOPPED, NOT_INSTALLED }

    /** Returns the current status of Ollama on this machine. */
    public static  Status getStatus() {
        if (isRunning())              return Status.RUNNING;
        if (findBinary().isPresent()) return Status.STOPPED;
        return Status.NOT_INSTALLED;
    }

    /**
     * Returns {@code true} if the Ollama API is reachable on {@code localhost:11434}.
     * Uses a short timeout so it doesn't block the UI.
     */
    public static boolean isRunning() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/api/tags"))
                    .timeout(Duration.ofSeconds(3))
                    .GET().build();
            HttpResponse<Void> resp = client.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Locates an Ollama binary, checking (in order):
     * <ol>
     *   <li>Gitember's own download directory {@link #OLLAMA_HOME}</li>
     *   <li>Common system-install paths ({@code /usr/local/bin}, {@code /opt/homebrew/bin}, …)</li>
     *   <li>Each directory on {@code $PATH}</li>
     *   <li>macOS {@code Ollama.app} in {@code ~/Applications} or {@code /Applications}</li>
     * </ol>
     */
    public static Optional<Path> findBinary() {
        // 1. Our own download
        Path local = localBinaryPath();
        if (Files.isExecutable(local)) return Optional.of(local);

        // 2. Well-known prefixes
        List<String> candidates = new ArrayList<>();
        candidates.add("/usr/local/bin/ollama");
        candidates.add("/opt/homebrew/bin/ollama");
        candidates.add("/usr/bin/ollama");
        candidates.add(System.getProperty("user.home") + "/.local/bin/ollama");

        // macOS Ollama.app locations
        if (Context.isMac()) {
            candidates.add("/Applications/Ollama.app/Contents/Resources/ollama");
            candidates.add(System.getProperty("user.home")
                    + "/Applications/Ollama.app/Contents/Resources/ollama");
        }

        // Windows
        if (Context.isWindows()) {
            candidates.add(System.getenv("LOCALAPPDATA") + "\\Programs\\Ollama\\ollama.exe");
            candidates.add(System.getProperty("user.home") + "\\AppData\\Local\\Programs\\Ollama\\ollama.exe");
        }

        for (String c : candidates) {
            if (c != null) {
                Path p = Paths.get(c);
                if (Files.isExecutable(p)) return Optional.of(p);
            }
        }

        // 3. PATH
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            String binaryName = Context.isWindows() ? "ollama.exe" : "ollama";
            for (String dir : pathEnv.split(File.pathSeparator)) {
                Path p = Paths.get(dir, binaryName);
                if (Files.isExecutable(p)) return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    // =========================================================================
    //  Download
    // =========================================================================

    /**
     * Downloads the appropriate Ollama release for the current OS/architecture.
     *
     * @param onProgress callback receiving bytes downloaded so far (called periodically)
     * @param onTotal    callback receiving the total file size in bytes (called once,
     *                   may receive -1 if the server does not send {@code Content-Length})
     * @throws Exception on network or I/O failure
     */
    public static void download(LongConsumer onProgress, LongConsumer onTotal) throws Exception {
        Files.createDirectories(OLLAMA_HOME);
        String downloadUrl = resolveDownloadUrl();
        log.info("Downloading Ollama from: " + downloadUrl);

        // Follow redirects manually so we can read Content-Length after the final hop
        URL url = new URL(downloadUrl);
        HttpURLConnection conn = openFollowingRedirects(url);
        long total = conn.getContentLengthLong();
        onTotal.accept(total);

        Path dest = OLLAMA_HOME.resolve(archiveFileName());
        try (InputStream in = conn.getInputStream();
             OutputStream out = Files.newOutputStream(dest)) {
            byte[] buf = new byte[64 * 1024];
            long downloaded = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
                downloaded += n;
                onProgress.accept(downloaded);
            }
        } finally {
            conn.disconnect();
        }

        // Extract if ZIP; mark executable if a raw binary
        if (archiveFileName().endsWith(".zip")) {
            extractZip(dest, OLLAMA_HOME);
            Files.deleteIfExists(dest);
        } else {
            // Raw binary — mark executable
            dest.toFile().setExecutable(true, false);
            // Rename to standard name
            Path binPath = localBinaryPath();
            if (!dest.equals(binPath)) {
                Files.move(dest, binPath, StandardCopyOption.REPLACE_EXISTING);
                binPath.toFile().setExecutable(true, false);
            }
        }
    }

    // =========================================================================
    //  Start server
    // =========================================================================

    /**
     * Starts the Ollama server in the background.
     *
     * @return the {@link Process} running {@code ollama serve}
     * @throws IOException if the binary cannot be found or started
     */
    public static Process startServer() throws IOException {
        Path bin = findBinary()
                .orElseThrow(() -> new IOException("Ollama binary not found"));
        log.info("Starting Ollama: " + bin);
        ProcessBuilder pb = new ProcessBuilder(bin.toString(), "serve");
        pb.environment().put("OLLAMA_HOST", "127.0.0.1:" + PORT);
        pb.redirectErrorStream(true);
        return pb.start();
    }

    /**
     * Starts the Ollama server and blocks until the API becomes available or
     * the timeout elapses.
     *
     * @param timeoutMs maximum wait in milliseconds
     * @return the running {@link Process}
     * @throws Exception if the server does not start within the timeout
     */
    public static Process startServerAndWait(long timeoutMs) throws Exception {
        Process proc = startServer();
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (isRunning()) return proc;
            //noinspection BusyWait
            Thread.sleep(500);
        }
        proc.destroyForcibly();
        throw new IOException("Ollama did not start within " + (timeoutMs / 1000) + " s");
    }

    // =========================================================================
    //  Model management
    // =========================================================================

    /**
     * Returns {@code true} if the named model is present in the local Ollama library.
     * Requires Ollama to be running.
     */
    public static boolean isModelAvailable(String modelName) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return false;
            String body = resp.body();
            String base = modelName.contains(":") ? modelName : modelName + ":";
            return body.contains("\"" + modelName + "\"")
                    || body.contains("\"" + base);
        } catch (Exception e) {
            log.log(Level.FINE, "isModelAvailable check failed", e);
            return false;
        }
    }

    /**
     * Starts an {@code ollama pull <modelName>} process whose stdout can be consumed
     * by the caller to display streaming progress.
     *
     * @param modelName model identifier (e.g. {@code "llama3.2"})
     * @return the running {@link Process}
     */
    public static Process startModelPull(String modelName) throws IOException {
        Path bin = findBinary()
                .orElseThrow(() -> new IOException("Ollama binary not found"));
        ProcessBuilder pb = new ProcessBuilder(bin.toString(), "pull", modelName);
        pb.redirectErrorStream(true);
        return pb.start();
    }

    // =========================================================================
    //  Multi-model helpers
    // =========================================================================

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Returns a list of all models currently available in the local Ollama library.
     * Each entry is a map with keys like "name", "model", "size", "modified_at", etc.
     *
     * @return list of available model descriptors, or empty list if Ollama is not running
     */
    public static List<Map<String, Object>> listLocalModels() {
        return listLocalModels(BASE_URL);
    }

    /**
     * Returns a list of all models available at the specified Ollama server.
     *
     * @param baseUrl base URL of the Ollama server
     * @return list of available model descriptors
     */
    public static List<Map<String, Object>> listLocalModels(String baseUrl) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return Collections.emptyList();

            Map<String, Object> body = MAPPER.readValue(resp.body(),
                    new TypeReference<Map<String, Object>>() {});
            Object models = body.get("models");
            if (models instanceof List) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> modelList = (List<Map<String, Object>>) models;
                return modelList;
            }
            return Collections.emptyList();
        } catch (Exception e) {
            log.log(Level.FINE, "listLocalModels failed", e);
            return Collections.emptyList();
        }
    }

    /**
     * Returns just the names of all locally available models.
     *
     * @return list of model names (e.g. ["llama3.2:latest", "qwen2.5-coder:7b"])
     */
    public static List<String> listLocalModelNames() {
        return listLocalModels().stream()
                .map(m -> (String) m.get("name"))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Checks availability for a collection of model names at once.
     *
     * @param modelNames collection of model names to check
     * @return map of modelName → availability (true if present locally)
     */
    public static Map<String, Boolean> checkModelsAvailable(Collection<String> modelNames) {
        Set<String> available = new HashSet<>(listLocalModelNames());
        Map<String, Boolean> result = new LinkedHashMap<>();
        for (String name : modelNames) {
            result.put(name, isModelInSet(name, available));
        }
        return result;
    }

    private static boolean isModelInSet(String modelName, Set<String> available) {
        if (available.contains(modelName)) return true;
        String base = modelName.contains(":") ? modelName : modelName + ":";
        for (String a : available) {
            if (a.equals(modelName) || a.startsWith(base)) return true;
        }
        return false;
    }

    /**
     * Returns {@code true} if the named model is present at the given Ollama server.
     *
     * @param modelName model name to check
     * @param baseUrl   Ollama server base URL
     * @return true if the model is available
     */
    public static boolean isModelAvailable(String modelName, String baseUrl) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return false;
            String body = resp.body();
            String base = modelName.contains(":") ? modelName : modelName + ":";
            return body.contains("\"" + modelName + "\"")
                    || body.contains("\"" + base);
        } catch (Exception e) {
            log.log(Level.FINE, "isModelAvailable check failed for " + modelName, e);
            return false;
        }
    }

    /**
     * Pings a model to verify it's loadable and responding. This actually sends
     * a trivial generation request to ensure the model can be loaded into memory.
     *
     * @param baseUrl   Ollama server URL
     * @param modelName model to ping
     * @return true if the model responds successfully
     */
    public static boolean pingModel(String baseUrl, String modelName) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            String json = """
                    {"model": "%s", "prompt": "Hi", "stream": false, "options": {"num_predict": 1}}
                    """.formatted(modelName);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/generate"))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<Void> resp = client.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.statusCode() == 200;
        } catch (Exception e) {
            log.log(Level.FINE, "pingModel failed for " + modelName, e);
            return false;
        }
    }

    /**
     * Returns version information from the running Ollama server.
     *
     * @return version string, or "unknown" if not available
     */
    public static String getVersion() {
        return getVersion(BASE_URL);
    }

    /**
     * Returns version information from the specified Ollama server.
     *
     * @param baseUrl Ollama server URL
     * @return version string
     */
    public static String getVersion(String baseUrl) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/version"))
                    .timeout(Duration.ofSeconds(3))
                    .GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                Map<String, Object> body = MAPPER.readValue(resp.body(),
                        new TypeReference<Map<String, Object>>() {});
                Object ver = body.get("version");
                if (ver != null) return ver.toString();
            }
        } catch (Exception e) {
            log.log(Level.FINE, "getVersion failed", e);
        }
        return "unknown";
    }

    // =========================================================================
    //  Platform helpers
    // =========================================================================

    /** Returns the local path where the ready-to-run binary should live. */
    public static Path localBinaryPath() {
        String name = Context.isWindows() ? "ollama.exe" : "ollama";
        if (Context.isMac()) {
            // After extracting Ollama.app zip, the CLI binary is here:
            return OLLAMA_HOME.resolve("Ollama.app")
                    .resolve("Contents").resolve("Resources").resolve("ollama");
        }
        return OLLAMA_HOME.resolve(name);
    }

    private static String resolveDownloadUrl() {
        if (Context.isMac()) {
            return GH_RELEASE + "Ollama-darwin.zip";
        }
        if (Context.isWindows()) {
            return GH_RELEASE + "ollama-windows-amd64.zip";
        }
        String arch = System.getProperty("os.arch", "").toLowerCase();
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            return GH_RELEASE + "ollama-linux-arm64";
        }
        return GH_RELEASE + "ollama-linux-amd64";
    }

    private static String archiveFileName() {
        if (Context.isMac())     return "Ollama-darwin.zip";
        if (Context.isWindows()) return "ollama-windows-amd64.zip";
        String arch = System.getProperty("os.arch", "").toLowerCase();
        return (arch.contains("aarch64") || arch.contains("arm64"))
                ? "ollama-linux-arm64" : "ollama-linux-amd64";
    }

    /** Opens a URL, following HTTP redirects, and returns the final connection. */
    private static HttpURLConnection openFollowingRedirects(URL url) throws IOException {
        int maxHops = 10;
        while (maxHops-- > 0) {
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(60_000);
            conn.setRequestProperty("User-Agent", "Gitember/1.0");
            int status = conn.getResponseCode();
            if (status >= 300 && status < 400) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                url = new URL(location);
            } else {
                return conn;
            }
        }
        throw new IOException("Too many redirects");
    }

    /** Extracts a ZIP archive into {@code destDir}. */
    private static void extractZip(Path zipFile, Path destDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path target = destDir.resolve(entry.getName()).normalize();
                if (!target.startsWith(destDir))
                    throw new IOException("Zip slip detected: " + entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    try (OutputStream out = Files.newOutputStream(target)) {
                        zis.transferTo(out);
                    }
                    if (entry.getName().endsWith("/ollama")
                            || entry.getName().equals("ollama")
                            || entry.getName().endsWith(".exe")) {
                        target.toFile().setExecutable(true, false);
                    }
                }
                zis.closeEntry();
            }
        }
    }
}
