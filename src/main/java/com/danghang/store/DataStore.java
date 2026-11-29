package com.danghang.store;

import com.danghang.model.AppData;
import com.danghang.model.DayRecord;
import com.danghang.model.Settings;
import com.danghang.model.TaskDef;
import com.danghang.model.TaskSnapshot;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 主数据文件的读写。写入采用「临时文件 + 原子重命名」，避免半截文件损坏数据。
 */
public final class DataStore {

    private static final Logger LOG = Logger.getLogger(DataStore.class.getName());
    private static final Set<String> ALLOWED_THEMES = Set.of("light", "dark", "system");

    private final Path dataDir;
    private final Path dataFile;
    private final ObjectMapper mapper;

    public DataStore(Path dataDir) {
        this.dataDir = dataDir;
        this.dataFile = dataDir.resolve("danghang.json");
        this.mapper = newMapper();
    }

    public static ObjectMapper newMapper() {
        ObjectMapper m = new ObjectMapper();
        m.registerModule(new JavaTimeModule());
        m.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        m.enable(SerializationFeature.INDENT_OUTPUT);
        m.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return m;
    }

    public Path dataFile() {
        return dataFile;
    }

    public Path dataDir() {
        return dataDir;
    }

    public boolean exists() {
        return Files.isRegularFile(dataFile);
    }

    /**
     * 读取主数据；文件不存在时返回一份全新的空数据。
     */
    public AppData load() throws DataException {
        if (!Files.isRegularFile(dataFile)) {
            return new AppData();
        }
        return readFrom(dataFile);
    }

    /**
     * 从任意 JSON 文件读取并校验（导入、备份恢复共用）。
     */
    public AppData readFrom(Path source) throws DataException {
        try {
            AppData data = mapper.readValue(source.toFile(), AppData.class);
            validate(data);
            return data;
        } catch (IOException e) {
            throw new DataException("文件不是合法的「当行」数据，或内容已损坏：" + e.getMessage(), e);
        }
    }

    /**
     * 原子写入主数据文件。
     */
    public void save(AppData data) throws DataException {
        try {
            Files.createDirectories(dataDir);
            Path tmp = Files.createTempFile(dataDir, "danghang-", ".json.tmp");
            try {
                try (OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.WRITE,
                        StandardOpenOption.TRUNCATE_EXISTING)) {
                    mapper.writeValue(out, data);
                }
                forceFsync(tmp);
                moveAtomic(tmp, dataFile);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new DataException("保存数据失败：" + e.getMessage(), e);
        }
    }

    /**
     * 导出到指定路径（先写临时文件再替换，避免导出中断留下坏文件）。
     */
    public void exportTo(Path target, AppData data) throws DataException {
        try {
            Path parent = target.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = Files.createTempFile(parent == null ? dataDir : parent, "danghang-export-", ".tmp");
            try {
                try (OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.WRITE)) {
                    mapper.writeValue(out, data);
                }
                forceFsync(tmp);
                moveAtomic(tmp, target);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new DataException("导出数据失败：" + e.getMessage(), e);
        }
    }

    /**
     * 校验数据完整性与 schemaVersion，导入前必须通过。
     */
    public static void validate(AppData data) throws DataException {
        if (data == null) {
            throw new DataException("数据为空");
        }
        if (data.getSchemaVersion() != AppData.SCHEMA_VERSION) {
            throw new DataException("不支持的数据版本：schemaVersion=" + data.getSchemaVersion()
                    + "（当前支持 " + AppData.SCHEMA_VERSION + "）");
        }
        Set<String> ids = new HashSet<>();
        int order = 0;
        for (TaskDef task : data.getTasks()) {
            if (task == null) {
                throw new DataException("任务列表中存在空项");
            }
            if (task.id() == null || task.id().isBlank()) {
                throw new DataException("存在缺少 id 的任务");
            }
            if (task.name() == null || task.name().isBlank()) {
                throw new DataException("任务「" + task.id() + "」缺少名称");
            }
            if (!ids.add(task.id())) {
                throw new DataException("任务 id 重复：" + task.id());
            }
            if (task.createdAt() == null) {
                throw new DataException("任务「" + task.name() + "」缺少创建日期");
            }
            if (task.archivedAt() != null && task.archivedAt().isBefore(task.createdAt())) {
                throw new DataException("任务「" + task.name() + "」归档日期早于创建日期");
            }
            if (!isHexColor(task.color())) {
                throw new DataException("任务「" + task.name() + "」颜色格式不合法：" + task.color());
            }
            order = Math.max(order, task.sortOrder());
        }
        for (var entry : data.getDays().entrySet()) {
            DayRecord record = entry.getValue();
            if (record == null) {
                throw new DataException("日期记录为空：" + entry.getKey());
            }
            try {
                LocalDate.parse(entry.getKey(), AppData.DAY_KEY);
            } catch (RuntimeException e) {
                throw new DataException("日期键格式错误：" + entry.getKey());
            }
            if (!entry.getKey().equals(record.date().format(AppData.DAY_KEY))) {
                throw new DataException("日期记录与键不一致：" + entry.getKey());
            }
            for (TaskSnapshot snapshot : record.items()) {
                if (snapshot == null || snapshot.taskId() == null || snapshot.taskId().isBlank()) {
                    throw new DataException("日期 " + entry.getKey() + " 存在无效任务快照");
                }
                if (snapshot.completed() && snapshot.completedAt() == null) {
                    throw new DataException("日期 " + entry.getKey() + " 的「" + snapshot.name() + "」已完成但缺少完成时间");
                }
                if (!isHexColor(snapshot.color())) {
                    throw new DataException("日期 " + entry.getKey() + " 的颜色格式不合法：" + snapshot.color());
                }
            }
        }
        Settings settings = data.getSettings();
        if (settings == null || !ALLOWED_THEMES.contains(settings.getTheme())) {
            throw new DataException("主题设置不合法：" + (settings == null ? "null" : settings.getTheme()));
        }
        LOG.log(Level.FINE, "数据校验通过：{0} 个任务，{1} 天记录", new Object[]{data.getTasks().size(), data.getDays().size()});
    }

    private static boolean isHexColor(String color) {
        return color != null && color.matches("^#[0-9a-fA-F]{6}$");
    }

    private static void forceFsync(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    private static void moveAtomic(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            LOG.warning("文件系统不支持原子重命名，退化为普通替换：" + target);
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
