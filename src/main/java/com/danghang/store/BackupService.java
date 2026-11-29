package com.danghang.store;

import com.danghang.model.AppData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * 每日备份：应用启动时写一份，最多保留 7 份；也用于导入前的自动兜底。
 */
public final class BackupService {

    private static final Logger LOG = Logger.getLogger(BackupService.class.getName());
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmssSSS");

    private final Path backupDir;
    private final DataStore store;

    public BackupService(Path backupDir, DataStore store) {
        this.backupDir = backupDir;
        this.store = store;
    }

    public Path backupDir() {
        return backupDir;
    }

    /**
     * 立即写一份备份。
     *
     * @param data   当前数据
     * @param reason 备份原因，写入文件名便于识别
     * @return 备份文件路径
     */
    public Path backup(AppData data, String reason) throws DataException {
        try {
            Files.createDirectories(backupDir);
            String safeReason = reason == null || reason.isBlank() ? "auto" : reason.replaceAll("[^a-zA-Z0-9_-]", "");
            Path target = backupDir.resolve("danghang-" + LocalDateTime.now().format(STAMP) + "-" + safeReason + ".json");
            int suffix = 1;
            while (Files.exists(target)) {
                target = backupDir.resolve("danghang-" + LocalDateTime.now().format(STAMP) + "-" + safeReason
                        + "-" + suffix + ".json");
                suffix++;
            }
            store.exportTo(target, data);
            return target;
        } catch (IOException e) {
            throw new DataException("创建备份失败：" + e.getMessage(), e);
        }
    }

    /** 按时间倒序列出全部备份。 */
    public List<Path> listBackups() {
        if (!Files.isDirectory(backupDir)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(backupDir)) {
            return stream
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
        } catch (IOException e) {
            LOG.warning("读取备份目录失败：" + e.getMessage());
            return List.of();
        }
    }

    /** 仅保留最近 keep 份备份。 */
    public void prune(int keep) {
        List<Path> backups = new ArrayList<>(listBackups());
        for (int i = keep; i < backups.size(); i++) {
            try {
                Files.deleteIfExists(backups.get(i));
            } catch (IOException e) {
                LOG.warning("删除旧备份失败：" + backups.get(i) + "：" + e.getMessage());
            }
        }
    }

    /** 读取并校验备份文件。 */
    public AppData restore(Path backupFile) throws DataException {
        return store.readFrom(backupFile);
    }

    /** 找到最新一份可用备份；没有则返回 null。 */
    public Path latestValidBackup() {
        for (Path p : listBackups()) {
            try {
                store.readFrom(p);
                return p;
            } catch (DataException e) {
                LOG.warning("跳过损坏的备份 " + p.getFileName() + "：" + e.getMessage());
            }
        }
        return null;
    }
}
