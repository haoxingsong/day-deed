package com.danghang;

import javafx.application.Application;

/**
 * 启动入口。单独的 Main 类不继承 Application，便于 jpackage 直接指定主类。
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Application.launch(DangHangApp.class, args);
    }
}
