package com.danghang.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleConsumer;

/**
 * 基于 GitHub Releases 的更新检查与安装包下载。
 * 只读取公开的 latest release，不携带任何用户数据。
 */
public final class UpdateService {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/haoxingsong/day-deed/releases/latest";
    private static final byte[] MSI_MAGIC = {
            (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1
    };

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** 一个可用更新：版本号、发布说明、MSI 下载地址与校验信息。 */
    public record UpdateInfo(String version, String notes, String releaseUrl,
                             String msiUrl, String msiName, long msiSize, String digest, long assetId) {
    }

    /** 查询最新发布；有新版本时返回信息，否则返回空。 */
    public Optional<UpdateInfo> checkForUpdate(String currentVersion) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST_RELEASE_API))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DangHang-Updater")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("GitHub 返回状态码 " + response.statusCode());
        }
        Optional<UpdateInfo> info = parseRelease(response.body());
        return info.filter(value -> isNewer(value.version(), currentVersion));
    }

    /** 解析 GitHub release JSON，优先选择 MSI 资产。 */
    static Optional<UpdateInfo> parseRelease(String json) {
        try {
            JsonNode root = new ObjectMapper().readTree(json);
            String version = normalizeVersion(root.path("tag_name").asText(""));
            if (version.isBlank()) {
                return Optional.empty();
            }
            JsonNode msi = null;
            for (JsonNode asset : root.path("assets")) {
                String name = asset.path("name").asText("");
                if (name.toLowerCase(Locale.ROOT).endsWith(".msi")) {
                    msi = asset;
                    break;
                }
            }
            if (msi == null) {
                return Optional.empty();
            }
            String msiUrl = msi.path("browser_download_url").asText("");
            if (msiUrl.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(new UpdateInfo(
                    version,
                    root.path("body").asText(""),
                    root.path("html_url").asText(""),
                    msiUrl,
                    msi.path("name").asText("DangHang-" + version + ".msi"),
                    msi.path("size").asLong(0),
                    msi.path("digest").asText(""),
                    msi.path("id").asLong(0)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** 下载安装包，支持断点续传与最多 3 次重试；最后校验大小、SHA-256 与 MSI 文件头。 */
    public void download(UpdateInfo info, Path destination, DoubleConsumer progress)
            throws IOException, InterruptedException {
        List<String> sources = downloadSources(info);
        IOException lastError = null;
        for (String source : sources) {
            boolean apiAsset = source.contains("api.github.com/repos/");
            for (int attempt = 1; attempt <= 2; attempt++) {
                try {
                    downloadOnce(info, source, apiAsset, destination, progress);
                    lastError = null;
                    break;
                } catch (IOException e) {
                    lastError = e;
                    if (attempt < 2) {
                        Thread.sleep(1200L * attempt);
                    }
                }
            }
            if (lastError == null) {
                break;
            }
        }
        if (lastError != null) {
            deleteQuietly(destination);
            throw lastError;
        }

        long size = Files.size(destination);
        if (info.msiSize() > 0 && size != info.msiSize()) {
            deleteQuietly(destination);
            throw new IOException("安装包大小与发布信息不一致，已取消更新");
        }
        if (info.digest() != null && info.digest().startsWith("sha256:")) {
            String actual = sha256Of(destination);
            if (actual != null
                    && !actual.equalsIgnoreCase(info.digest().substring("sha256:".length()))) {
                deleteQuietly(destination);
                throw new IOException("安装包校验失败，已取消更新");
            }
        }
        if (!hasMsiHeader(destination)) {
            deleteQuietly(destination);
            throw new IOException("下载到的文件不是有效的 MSI 安装包");
        }
        if (progress != null) {
            progress.accept(1d);
        }
    }

    /** 下载地址：优先走 GitHub API 资产接口，避免部分网络下 github.com 不可达。 */
    static List<String> downloadSources(UpdateInfo info) {
        List<String> sources = new ArrayList<>();
        if (info.assetId() > 0) {
            sources.add("https://api.github.com/repos/haoxingsong/day-deed/releases/assets/" + info.assetId());
        }
        if (info.msiUrl() != null && !info.msiUrl().isBlank() && !sources.contains(info.msiUrl())) {
            sources.add(info.msiUrl());
        }
        return sources;
    }

    /** 单次下载；已有部分文件时用 Range 请求续传。 */
    private void downloadOnce(UpdateInfo info, String source, boolean apiAsset,
                              Path destination, DoubleConsumer progress)
            throws IOException, InterruptedException {
        long expected = info.msiSize();
        long existing = Files.exists(destination) ? Files.size(destination) : 0;
        if (expected > 0 && existing == expected) {
            if (progress != null) {
                progress.accept(1d);
            }
            return;
        }
        if (existing > 0 && expected > 0 && existing > expected) {
            deleteQuietly(destination);
            existing = 0;
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(source))
                .header("User-Agent", "DangHang-Updater")
                .timeout(Duration.ofMinutes(10))
                .GET();
        if (apiAsset) {
            builder.header("Accept", "application/octet-stream");
        }
        if (existing > 0) {
            builder.header("Range", "bytes=" + existing + "-");
        }
        HttpResponse<InputStream> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
        int status = response.statusCode();
        if (status == 416 && existing > 0) {
            deleteQuietly(destination);
            downloadOnce(info, source, apiAsset, destination, progress);
            return;
        }
        if (status != 200 && status != 206) {
            throw new IOException("下载安装包失败，HTTP " + status);
        }
        boolean append = status == 206 && existing > 0;
        if (!append) {
            existing = 0;
        }
        long total = append
                ? expected
                : response.headers().firstValueAsLong("content-length").orElse(expected);

        try (InputStream in = response.body();
             OutputStream out = append
                     ? Files.newOutputStream(destination, java.nio.file.StandardOpenOption.APPEND)
                     : Files.newOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            long read = existing;
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
                read += n;
                if (progress != null && total > 0) {
                    progress.accept(Math.min(1d, (double) read / total));
                }
            }
        }
    }

    /** 比较 a 是否比 b 新。 */
    static boolean isNewer(String a, String b) {
        return compareVersions(a, b) > 0;
    }

    static int compareVersions(String a, String b) {
        List<Integer> left = versionParts(a);
        List<Integer> right = versionParts(b);
        int length = Math.max(left.size(), right.size());
        for (int i = 0; i < length; i++) {
            int x = i < left.size() ? left.get(i) : 0;
            int y = i < right.size() ? right.get(i) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    static String normalizeVersion(String tag) {
        if (tag == null) {
            return "";
        }
        String value = tag.trim();
        if (value.startsWith("v") || value.startsWith("V")) {
            value = value.substring(1);
        }
        return value;
    }

    private static List<Integer> versionParts(String version) {
        String cleaned = normalizeVersion(version);
        List<Integer> parts = new ArrayList<>();
        for (String token : cleaned.split("[^0-9]+")) {
            if (!token.isEmpty()) {
                try {
                    parts.add(Integer.parseInt(token));
                } catch (NumberFormatException ignored) {
                    // 超长数字忽略，按 0 处理
                }
            }
        }
        return parts;
    }

    private static String sha256Of(Path file) {
        MessageDigest digest = sha256();
        if (digest == null) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) {
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            return null;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            return null;
        }
    }

    private static boolean hasMsiHeader(Path file) {
        byte[] head = new byte[MSI_MAGIC.length];
        try (InputStream in = Files.newInputStream(file)) {
            int n = in.readNBytes(head, 0, head.length);
            if (n < head.length) {
                return false;
            }
            for (int i = 0; i < head.length; i++) {
                if (head[i] != MSI_MAGIC[i]) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // 清理失败不影响错误提示
        }
    }
}
