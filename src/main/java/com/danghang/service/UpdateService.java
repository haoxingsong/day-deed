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
                             String msiUrl, String msiName, long msiSize, String digest) {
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
                    msi.path("digest").asText("")));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** 下载安装包，边下载边回报进度；校验大小、SHA-256 与 MSI 文件头。 */
    public void download(UpdateInfo info, Path destination, DoubleConsumer progress)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(info.msiUrl()))
                .header("User-Agent", "DangHang-Updater")
                .timeout(Duration.ofMinutes(10))
                .GET()
                .build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IOException("下载安装包失败，HTTP " + response.statusCode());
        }
        long total = response.headers().firstValueAsLong("content-length").orElse(info.msiSize());
        MessageDigest sha = sha256();
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            long read = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
                if (sha != null) {
                    sha.update(buffer, 0, n);
                }
                read += n;
                if (progress != null && total > 0) {
                    progress.accept(Math.min(1d, (double) read / total));
                }
            }
        } catch (IOException e) {
            deleteQuietly(destination);
            throw e;
        }

        if (info.msiSize() > 0 && Files.size(destination) != info.msiSize()) {
            deleteQuietly(destination);
            throw new IOException("安装包大小与发布信息不一致，已取消更新");
        }
        if (sha != null && info.digest() != null && info.digest().startsWith("sha256:")) {
            String actual = HexFormat.of().formatHex(sha.digest());
            if (!actual.equalsIgnoreCase(info.digest().substring("sha256:".length()))) {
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
