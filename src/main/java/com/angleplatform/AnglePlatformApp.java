package com.angleplatform;

import com.angleplatform.ui.MainFrame;
import com.angleplatform.ui.Theme;
import com.angleplatform.ui.UiKit;

import javax.swing.SwingUtilities;
import java.awt.Frame;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Angle Platform 桌面入口。
 */
public final class AnglePlatformApp {

    private AnglePlatformApp() {
    }

    public static void main(String[] args) {
        Theme.install();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            StringWriter buffer = new StringWriter();
            throwable.printStackTrace(new PrintWriter(buffer));
            System.err.println(buffer);
            SwingUtilities.invokeLater(() -> {
                Frame[] frames = Frame.getFrames();
                Frame owner = frames.length > 0 ? frames[0] : null;
                UiKit.showError(owner, "程序遇到未处理的错误",
                        throwable.getMessage() + "\n\n" + buffer.toString());
            });
        });
        SwingUtilities.invokeLater(() -> {
            java.util.List<java.nio.file.Path> initialFiles = new java.util.ArrayList<>();
            for (String arg : args) {
                try {
                    java.nio.file.Path path = java.nio.file.Path.of(arg).toAbsolutePath().normalize();
                    if (java.nio.file.Files.isRegularFile(path)) {
                        initialFiles.add(path);
                    }
                } catch (RuntimeException ignored) {
                    // 忽略无法识别的命令行参数。
                }
            }
            MainFrame frame = new MainFrame(initialFiles);
            frame.setVisible(true);
            frame.setStatus(initialFiles.isEmpty()
                    ? "就绪 · 选择左侧模块开始使用"
                    : "已从命令行载入 " + initialFiles.size() + " 个文件");
        });
    }
}
