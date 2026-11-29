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
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataStoreTest {

    @TempDir
    Path tempDir;

    private AppData sampleData() {
        LocalDate today = LocalDate.of(2026, 11, 29);
        AppData data = new AppData();
        TaskDef task = new TaskDef("t1", "晨间阅读", "备注", "#2F6F5E", "书", today.minusDays(3), null, 0);
        data.addTask(task);
        data.putDay(new DayRecord(today, List.of(
                new TaskSnapshot("t1", "晨间阅读", "#2F6F5E", "书", true, today.atTime(8, 30)))));
        data.setLastActiveDate(today);
        return data;
    }

    @Test
    void saveAndLoadRoundTrip() throws Exception {
        DataStore store = new DataStore(tempDir);
        AppData data = sampleData();
        store.save(data);

        assertTrue(store.exists());
        AppData loaded = store.load();
        assertEquals(1, loaded.getTasks().size());
        assertEquals("晨间阅读", loaded.getTasks().get(0).name());
        DayRecord record = loaded.day(LocalDate.of(2026, 11, 29)).orElseThrow();
        assertEquals(1, record.completedCount());
        assertNotNull(record.items().get(0).completedAt());
        assertEquals(LocalDate.of(2026, 11, 29), loaded.getLastActiveDate());
        assertEquals(AppData.SCHEMA_VERSION, loaded.getSchemaVersion());
    }

    @Test
    void saveLeavesNoTemporaryFiles() throws Exception {
        DataStore store = new DataStore(tempDir);
        store.save(sampleData());
        try (Stream<Path> files = Files.list(tempDir)) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void loadMissingFileReturnsEmptyData() throws Exception {
        DataStore store = new DataStore(tempDir.resolve("none"));
        AppData data = store.load();
        assertEquals(0, data.getTasks().size());
        assertFalse(store.exists());
    }

    @Test
    void corruptedFileIsRejected() throws Exception {
        DataStore store = new DataStore(tempDir);
        Files.createDirectories(tempDir);
        Files.writeString(tempDir.resolve("danghang.json"), "{ this is not json", StandardCharsets.UTF_8);
        DataException ex = assertThrows(DataException.class, store::load);
        assertTrue(ex.getMessage().contains("损坏"));
    }

    @Test
    void unsupportedSchemaVersionIsRejected() throws Exception {
        Path file = tempDir.resolve("future.json");
        Files.writeString(file, """
                {"schemaVersion": 99, "tasks": [], "days": {}, "settings": {"theme": "system"}}
                """, StandardCharsets.UTF_8);
        DataStore store = new DataStore(tempDir);
        DataException ex = assertThrows(DataException.class, () -> store.readFrom(file));
        assertTrue(ex.getMessage().contains("schemaVersion"));
    }

    @Test
    void duplicateTaskIdsAreRejected() throws Exception {
        Path file = tempDir.resolve("dup.json");
        Files.writeString(file, """
                {"schemaVersion": 1, "tasks": [
                  {"id": "a", "name": "A", "color": "#2F6F5E", "createdAt": "2026-11-01", "sortOrder": 0},
                  {"id": "a", "name": "B", "color": "#2F6F5E", "createdAt": "2026-11-01", "sortOrder": 1}
                ], "days": {}, "settings": {"theme": "system"}}
                """, StandardCharsets.UTF_8);
        DataStore store = new DataStore(tempDir);
        DataException ex = assertThrows(DataException.class, () -> store.readFrom(file));
        assertTrue(ex.getMessage().contains("重复"));
    }

    @Test
    void completedSnapshotWithoutTimestampIsRejected() throws Exception {
        Path file = tempDir.resolve("badtime.json");
        Files.writeString(file, """
                {"schemaVersion": 1, "tasks": [], "days": {
                  "2026-11-29": {"date": "2026-11-29", "items": [
                    {"taskId": "x", "name": "X", "color": "#2F6F5E", "completed": true}
                  ]}
                }, "settings": {"theme": "system"}}
                """, StandardCharsets.UTF_8);
        DataStore store = new DataStore(tempDir);
        DataException ex = assertThrows(DataException.class, () -> store.readFrom(file));
        assertTrue(ex.getMessage().contains("完成时间"));
    }

    @Test
    void dayKeyMustMatchRecordDate() throws Exception {
        Path file = tempDir.resolve("badkey.json");
        Files.writeString(file, """
                {"schemaVersion": 1, "tasks": [], "days": {
                  "2026-11-28": {"date": "2026-11-29", "items": []}
                }, "settings": {"theme": "system"}}
                """, StandardCharsets.UTF_8);
        DataStore store = new DataStore(tempDir);
        DataException ex = assertThrows(DataException.class, () -> store.readFrom(file));
        assertTrue(ex.getMessage().contains("不一致"));
    }
}
