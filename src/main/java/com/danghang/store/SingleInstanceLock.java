package com.danghang.store;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.logging.Logger;

/**
 * 单实例锁：数据目录下对 app.lock 加文件锁，防止双开互相覆盖数据。
 * 锁在进程退出时自动释放；同一进程内重复获取会返回 null。
 */
public final class SingleInstanceLock implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(SingleInstanceLock.class.getName());

    private FileChannel channel;
    private FileLock lock;

    private SingleInstanceLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    /**
     * 尝试获取锁。
     *
     * @return 获取成功返回实例；已被其他进程持有时返回 null
     */
    public static SingleInstanceLock tryAcquire(Path lockFile) throws IOException {
        Files.createDirectories(lockFile.getParent());
        FileChannel channel = FileChannel.open(lockFile,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            lock = null;
        }
        if (lock == null) {
            channel.close();
            return null;
        }
        return new SingleInstanceLock(channel, lock);
    }

    @Override
    public void close() {
        try {
            if (lock != null && lock.isValid()) {
                lock.release();
            }
        } catch (IOException e) {
            LOG.warning("释放单实例锁失败：" + e.getMessage());
        }
        try {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
        } catch (IOException e) {
            LOG.warning("关闭锁文件失败：" + e.getMessage());
        }
        lock = null;
        channel = null;
    }
}
