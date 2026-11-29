package com.danghang.service;

import com.danghang.service.UpdateService.UpdateInfo;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateServiceTest {

    @Test
    void newerVersionDetected() {
        assertTrue(UpdateService.isNewer("1.2.0", "1.1.0"));
        assertTrue(UpdateService.isNewer("v1.2.0", "1.1.9"));
        assertTrue(UpdateService.isNewer("1.10.0", "1.9.9"));
    }

    @Test
    void sameOrOlderVersionNotNewer() {
        assertFalse(UpdateService.isNewer("1.1.0", "1.1.0"));
        assertFalse(UpdateService.isNewer("1.0.9", "1.1.0"));
    }

    @Test
    void missingSegmentsTreatedAsZero() {
        assertFalse(UpdateService.isNewer("1.2", "1.2.0"));
        assertTrue(UpdateService.isNewer("1.2.1", "1.2"));
    }

    @Test
    void parseReleasePicksMsiAsset() {
        String json = """
                {
                  "tag_name": "v1.2.0",
                  "html_url": "https://github.com/haoxingsong/day-deed/releases/tag/v1.2.0",
                  "body": "本次更新：自动更新。",
                  "assets": [
                    {"name": "source.zip", "browser_download_url": "https://example.com/source.zip", "size": 10},
                    {"id": 42, "name": "DangHang-1.2.0.msi",
                     "browser_download_url": "https://example.com/DangHang-1.2.0.msi",
                     "size": 1234, "digest": "sha256:abcd"}
                  ]
                }
                """;
        Optional<UpdateInfo> parsed = UpdateService.parseRelease(json);
        assertTrue(parsed.isPresent());
        UpdateInfo info = parsed.get();
        assertEquals("1.2.0", info.version());
        assertEquals("DangHang-1.2.0.msi", info.msiName());
        assertEquals("https://example.com/DangHang-1.2.0.msi", info.msiUrl());
        assertEquals(1234, info.msiSize());
        assertEquals("sha256:abcd", info.digest());
        assertEquals(42, info.assetId());
        assertEquals("本次更新：自动更新。", info.notes());
    }

    @Test
    void downloadPrefersApiAssetEndpoint() {
        UpdateInfo info = new UpdateInfo("1.2.0", "", "https://example.com/release", 
                "https://github.com/x/y/releases/download/v1.2.0/DangHang-1.2.0.msi",
                "DangHang-1.2.0.msi", 100, "", 42);
        var sources = UpdateService.downloadSources(info);
        assertEquals(2, sources.size());
        assertTrue(sources.get(0).endsWith("/releases/assets/42"));
        assertTrue(sources.get(1).endsWith(".msi"));
    }

    @Test
    void downloadFallsBackToBrowserUrlWithoutAssetId() {
        UpdateInfo info = new UpdateInfo("1.2.0", "", "https://example.com/release",
                "https://github.com/x/y/releases/download/v1.2.0/DangHang-1.2.0.msi",
                "DangHang-1.2.0.msi", 100, "", 0);
        var sources = UpdateService.downloadSources(info);
        assertEquals(1, sources.size());
        assertTrue(sources.get(0).endsWith(".msi"));
    }

    @Test
    void parseReleaseWithoutMsiIsEmpty() {
        String json = """
                {"tag_name": "v1.2.0", "assets": [{"name": "app.zip", "browser_download_url": "https://example.com/a.zip"}]}
                """;
        assertTrue(UpdateService.parseRelease(json).isEmpty());
    }

    @Test
    void malformedJsonIsEmpty() {
        assertTrue(UpdateService.parseRelease("not json").isEmpty());
    }
}
