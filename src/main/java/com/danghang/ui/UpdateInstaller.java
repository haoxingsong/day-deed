package com.danghang.ui;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * 启动 MSI 安装并退出当前进程。
 * 借助一个临时批处理等待本进程结束后再安装，安装完成后再启动新版本。
 */
public final class UpdateInstaller {

    private static final Logger LOG = Logger.getLogger(UpdateInstaller.class.getName());

    private UpdateInstaller() {
    }

    public static void installAndExit(Path msi) throws IOException {
        long pid = ProcessHandle.current().pid();
        String exe = System.getProperty("jpackage.app-path", "");
        if (exe == null || exe.isBlank()) {
            exe = ProcessHandle.current().info().command().orElse("");
        }

        String content = "@echo off\r\n"
                + "setlocal\r\n"
                + ":wait\r\n"
                + "tasklist /FI \"PID eq " + pid + "\" 2>nul | find /I \"" + pid + "\" >nul\r\n"
                + "if not errorlevel 1 (\r\n"
                + "  ping -n 2 127.0.0.1 >nul\r\n"
                + "  goto wait\r\n"
                + ")\r\n"
                + "start \"\" /wait msiexec.exe /i \"" + msi.toAbsolutePath() + "\" /passive /norestart\r\n"
                + (exe.isBlank() ? "" : "if exist \"" + exe + "\" start \"\" \"" + exe + "\"\r\n")
                + "del \"%~f0\"\r\n";

        Path script = Files.createTempFile("danghang-update-", ".cmd");
        // 中文 Windows 的命令行使用 GBK，避免含中文的安装路径变成乱码
        Files.writeString(script, content, Charset.forName("GBK"));
        LOG.info("开始安装更新：" + msi + "，脚本：" + script);

        new ProcessBuilder("cmd.exe", "/c", "start", "", "/min", script.toAbsolutePath().toString())
                .directory(script.getParent().toFile())
                .start();
    }
}
