package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 系统中文字体探测：未配置 {@code yudao.report.ajreport.excel.pdf-font-path} 时，按常见系统路径找可用的中文字体文件
 *
 * 做成接口，便于测试里替换（例如模拟“找不到任何中文字体”）
 *
 * @author 芋道源码
 */
@FunctionalInterface
public interface AjPdfSystemFontFinder {

    /**
     * @return 候选字体文件，按优先级从高到低；找不到返回空列表
     */
    List<File> find();

    /**
     * @return 默认实现：macOS、Linux、Windows 的常见中文字体路径
     */
    static AjPdfSystemFontFinder defaultFinder() {
        return Default.INSTANCE;
    }

    /**
     * 默认实现
     */
    final class Default implements AjPdfSystemFontFinder {

        /**
         * 单例
         */
        private static final Default INSTANCE = new Default();

        /**
         * macOS、Windows 的固定路径，优先 TrueType（.ttf、.ttc）
         */
        private static final String[] FIXED_PATHS = {
                // macOS
                "/System/Library/Fonts/PingFang.ttc",
                "/System/Library/Fonts/Hiragino Sans GB.ttc",
                "/System/Library/Fonts/STHeiti Light.ttc",
                "/System/Library/Fonts/STHeiti Medium.ttc",
                "/System/Library/Fonts/Supplemental/Songti.ttc",
                "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",
                "/Library/Fonts/Arial Unicode.ttf",
                "/Library/Fonts/Microsoft/Kaiti.ttf",
                // Windows
                "C:/Windows/Fonts/msyh.ttc",
                "C:/Windows/Fonts/simsun.ttc",
                "C:/Windows/Fonts/simhei.ttf",
        };
        /**
         * Linux 的字体目录
         */
        private static final String[] LINUX_DIRS = {"/usr/share/fonts", "/usr/local/share/fonts", "/usr/lib/jvm"};
        /**
         * Linux 上按文件名（小写，包含即可）匹配的中文字体，按优先级
         */
        private static final String[] LINUX_NAMES = {
                // TrueType 轮廓，可以子集嵌入
                "wqy-microhei", "wqy-zenhei", "wenquanyi", "droidsansfallback", "notosanssc", "notoserifsc", "arplukai",
                "arplumingcn", "uming", "ukai", "simsun", "simhei", "msyh",
                // Noto Sans CJK、思源黑体多为 CFF 轮廓，加载器会跳过；排在最后，万一系统里装的是 TrueType 版本
                "notosanscjk", "notoserifcjk", "sourcehansans", "sourcehanserif"};

        /**
         * 先按 macOS、Windows 的固定路径找，再在 Linux 字体目录里按文件名匹配
         *
         * @return 候选字体文件，固定路径在前，Linux 字体按 {@link #LINUX_NAMES} 的优先级排序
         */
        @Override
        public List<File> find() {
            // 1. 固定路径：存在即加入
            List<File> result = new ArrayList<>();
            for (String path : FIXED_PATHS) {
                File file = Paths.get(path).toFile();
                if (file.isFile()) {
                    result.add(file);
                }
            }
            // 2. Linux 字体目录：最多向下 6 层，只收文件名能匹配上中文字体名的
            List<File> linuxFonts = new ArrayList<>();
            for (String dir : LINUX_DIRS) {
                Path root = Paths.get(dir);
                if (!Files.isDirectory(root)) {
                    continue;
                }
                try (Stream<Path> stream = Files.walk(root, 6)) {
                    linuxFonts.addAll(stream.filter(Files::isRegularFile)
                            .filter(p -> isFontFile(p.getFileName().toString().toLowerCase()))
                            .filter(p -> priority(p.getFileName().toString().toLowerCase()) >= 0)
                            .map(Path::toFile).collect(Collectors.toList()));
                } catch (IOException | RuntimeException ignored) { // 目录不可读，跳过
                }
            }
            // 3. 按名称优先级排序；同优先级里 TrueType（.ttc、.ttf）排在 CFF 的 .otf 前面
            linuxFonts.sort(Comparator.comparingInt((File f) -> priority(f.getName().toLowerCase()))
                    .thenComparingInt(f -> f.getName().toLowerCase().endsWith(".otf") ? 1 : 0)
                    .thenComparing(File::getPath));
            result.addAll(linuxFonts);
            return result;
        }

        private static boolean isFontFile(String name) {
            return name.endsWith(".ttc") || name.endsWith(".ttf") || name.endsWith(".otf");
        }

        private static int priority(String lowerName) {
            for (int i = 0; i < LINUX_NAMES.length; i++) {
                if (lowerName.contains(LINUX_NAMES[i])) {
                    return i;
                }
            }
            return -1;
        }

    }

}
