package com.danghang.store;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupServiceTest {

    @TempDir
    Path tempDir;

    private DataStore store() {
        return new DataStore(tempDir.resolve("data"));
    }

    private BackupService service(DataStore store) {
        return new BackupService(tempDir.resolve("backups"), store);
    }

    private AppData dataWith(String taskName) {
        AppData data = new AppData();
        LocalDate today = LocalDate.of(2026, 11, 29);
        data.addTask(new TaskDef("t1", taskName, "", "#2F6F5E", "", today, null, 0));
        data.putDay(new DayRecord(today, List.of(
                new TaskSnapshot("t1", taskName, "#2F6F5E", "", true, today.atTime(9, 0)))));
        data.setLastActiveDate(today);
        return data;
    }

    @Test
    void backupAndRestoreRoundTrip() throws Exception {
        DataStore store = store();
        BackupService backups = service(store);
        Path file = backups.backup(dataWith("晨间阅读"), "startup");

        assertTrue(Files.isRegularFile(file));
        AppData restored = backups.restore(file);
        assertEquals(1, restored.getTasks().size());
        assertEquals("晨间阅读", restored.getTasks().get(0).name());
        assertEquals(1, restored.day(LocalDate.of(2026, 11, 29)).orElseThrow().completedCount());
    }

    @Test
    void pruneKeepsOnlyRequestedCount() throws Exception {
        DataStore store = store();
        BackupService backups = service(store);
        for (int i = 0; i < 5; i++) {
            backups.backup(dataWith("任务" + i), "startup");
            Thread.sleep(5);
        }
        assertEquals(5, backups.listBackups().size());
        backups.prune(2);
        assertEquals(2, backups.listBackups().size());
        // 保留的是最新的两份
        AppData newest = backups.restore(backups.listBackups().get(0));
        assertEquals("任务4", newest.getTasks().get(0).name());
    }

    @Test
    void latestValidBackupSkipsCorruptedFiles() throws Exception {
        DataStore store = store();
        BackupService backups = service(store);
        backups.backup(dataWith("好备份"), "startup");
        Files.createDirectories(backups.backupDir());
        Files.writeString(backups.backupDir().resolve("danghang-99999999-999999999-corrupt.json"),
                "{ broken", StandardCharsets.UTF_8);

        Path latest = backups.latestValidBackup();
        assertNotNull(latest);
        assertEquals("好备份", backups.restore(latest).getTasks().get(0).name());
    }

    @Test
    void listBackupsIsNewestFirst() throws Exception {
        DataStore store = store();
        BackupService backups = service(store);
        backups.backup(dataWith("旧"), "startup");
        Thread.sleep(10);
        backups.backup(dataWith("新"), "startup");

        List<Path> files = backups.listBackups();
        AppData newest = backups.restore(files.get(0));
        assertEquals("新", newest.getTasks().get(0).name());
    }
}
