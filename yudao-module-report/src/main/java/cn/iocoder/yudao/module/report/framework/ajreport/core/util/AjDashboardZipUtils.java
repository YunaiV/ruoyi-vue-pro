package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.hutool.core.io.NullOutputStream;
import cn.hutool.core.util.StrUtil;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DASHBOARD_IMPORT_FILE_INVALID;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED;

// TODO @AI：挪到 core/util 包？DONE：已从 core/dashboard 挪到 core/util，同 AjDashboardImageUtils；core/dashboard 只剩这两个工具类，随之去掉
/**
 * 大屏导入导出 ZIP 的工具类：安全解包、图片类型识别
 *
 * ZIP 结构同 AJ-Report：{@code <顶层目录>/dashboard.json}、{@code <顶层目录>/image/<图片编号>.<扩展名>}；
 * 另外本项目在 {@code <顶层目录>/dataset.json} 里附带数据集定义（可选，源导入时会忽略）。顶层目录可有可无
 *
 * @author 芋道源码
 */
public final class AjDashboardZipUtils {

    /**
     * ZIP 里的大屏设计文件名
     */
    public static final String DASHBOARD_JSON = "dashboard.json";
    /**
     * ZIP 里的数据集定义文件名
     */
    public static final String DATASET_JSON = "dataset.json";
    /**
     * ZIP 里的图片目录名
     */
    public static final String IMAGE_DIR = "image";

    /**
     * 条目数上限
     */
    public static final int MAX_ENTRIES = 500;
    /**
     * 单个条目解压后的大小上限：20 MB
     */
    public static final long MAX_ENTRY_BYTES = 20L * 1024 * 1024;
    /**
     * 总解压大小上限：100 MB
     */
    public static final long MAX_TOTAL_BYTES = 100L * 1024 * 1024;

    /**
     * 图片条目的文件名：编号 + 图片扩展名
     */
    private static final Pattern IMAGE_FILE_NAME = Pattern.compile(
            "^[A-Za-z0-9_\\-]{1,100}\\.(png|jpg|jpeg|gif|bmp|webp)$", Pattern.CASE_INSENSITIVE);
    /**
     * Windows 盘符开头的路径，解包时拒绝
     */
    private static final Pattern WINDOWS_DRIVE = Pattern.compile("^[A-Za-z]:.*");

    private AjDashboardZipUtils() {
    }

    /**
     * 解包结果；不用 record，保持 JDK 8 可编译，访问方法名同 record
     */
    public static final class ZipContent {

        /**
         * dashboard.json 的内容
         */
        private final byte[] dashboardJson;
        /**
         * dataset.json 的内容，没有则为 null
         */
        private final byte[] dataSetJson;
        /**
         * 图片：图片编号（文件名去掉扩展名）-> 临时文件；图片内容已落在解包用的临时目录
         */
        private final Map<String, Path> images;

        ZipContent(byte[] dashboardJson, byte[] dataSetJson, Map<String, Path> images) {
            this.dashboardJson = dashboardJson;
            this.dataSetJson = dataSetJson;
            this.images = images;
        }

        public byte[] dashboardJson() {
            return dashboardJson;
        }

        public byte[] dataSetJson() {
            return dataSetJson;
        }

        public Map<String, Path> images() {
            return images;
        }

    }

    /**
     * 安全解包：只读取预期的条目，不按条目名落盘（图片落到调用方给的临时目录下自己生成的文件名）
     *
     * 限制：条目数 ≤ 500、单个条目解压后 ≤ 20 MB、总解压 ≤ 100 MB（所有条目，含目录条目、忽略项）；拒绝绝对路径和含 .. 的条目名；
     * 只接受 dashboard.json、dataset.json 和 image 目录下的 png、jpg、jpeg、gif、bmp、webp
     *
     * @param in     ZIP 内容
     * @param tmpDir 存放图片的临时目录，由调用方创建和删除
     */
    public static ZipContent unzip(InputStream in, Path tmpDir) {
        byte[] dashboardJson = null;
        byte[] dataSetJson = null;
        Map<String, Path> images = new LinkedHashMap<>();
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(in, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) {
                    throw exception(AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "条目数超过 " + MAX_ENTRIES);
                }
                String name = entry.getName();
                validateEntryName(name);
                // 目录条目不保留；正常没有内容，带了内容时同忽略项读完丢弃，字节同样计入单条、总量上限（上游跟进 UP-24）
                if (entry.isDirectory()) {
                    total = copyLimited(zip, NullOutputStream.NULL_OUTPUT_STREAM, total, name);
                    continue;
                }
                Kind kind = classify(name);
                // 无论是否保留，都边读边计数，避免压缩炸弹
                if (kind.type == Type.DASHBOARD || kind.type == Type.DATASET) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    total = copyLimited(zip, out, total, name);
                    if (kind.type == Type.DASHBOARD) {
                        if (dashboardJson != null) {
                            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "重复的 " + DASHBOARD_JSON);
                        }
                        dashboardJson = out.toByteArray();
                    } else {
                        if (dataSetJson != null) {
                            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "重复的 " + DATASET_JSON);
                        }
                        dataSetJson = out.toByteArray();
                    }
                } else if (kind.type == Type.IMAGE) {
                    if (images.containsKey(kind.imageKey)) {
                        throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "重复的图片 " + StrUtil.maxLength(name, 100));
                    }
                    Path file = tmpDir.resolve("img-" + images.size());
                    try (OutputStream out = Files.newOutputStream(file)) {
                        total = copyLimited(zip, out, total, name);
                    }
                    images.put(kind.imageKey, file);
                } else { // 忽略项（如 __MACOSX、.DS_Store）：读完丢弃
                    total = copyLimited(zip, NullOutputStream.NULL_OUTPUT_STREAM, total, name);
                }
            }
        } catch (IOException ex) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID, "不是有效的 ZIP 文件");
        }
        return new ZipContent(dashboardJson, dataSetJson, images);
    }

    private static long copyLimited(InputStream in, OutputStream out, long total, String name) throws IOException {
        byte[] buffer = new byte[8192];
        long entryBytes = 0;
        int len;
        while ((len = in.read(buffer)) > 0) {
            entryBytes += len;
            total += len;
            if (entryBytes > MAX_ENTRY_BYTES) {
                throw exception(AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED,
                        "条目 " + StrUtil.maxLength(name, 100) + " 解压后超过 " + (MAX_ENTRY_BYTES >> 20) + " MB");
            }
            if (total > MAX_TOTAL_BYTES) {
                throw exception(AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "总解压大小超过 " + (MAX_TOTAL_BYTES >> 20) + " MB");
            }
            out.write(buffer, 0, len);
        }
        return total;
    }

    /**
     * 拒绝绝对路径、盘符、含 .. 或反斜杠、含控制字符的条目名
     */
    static void validateEntryName(String name) {
        boolean invalid = StrUtil.isEmpty(name) || name.length() > 255
                || name.startsWith("/") || name.startsWith("\\") || WINDOWS_DRIVE.matcher(name).matches()
                || name.contains("..") || name.contains("\\")
                || name.chars().anyMatch(c -> c < 0x20 || c == 0x7f);
        if (invalid) {
            throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID,
                    "条目名不合法：" + StrUtil.maxLength(StrUtil.nullToEmpty(name).replaceAll("[\\p{Cntrl}]", "?"), 100));
        }
    }

    private enum Type {DASHBOARD, DATASET, IMAGE, IGNORE}

    private static final class Kind {

        /**
         * 条目类型
         */
        private final Type type;
        /**
         * 图片编号，仅图片条目有值
         */
        private final String imageKey;

        private Kind(Type type, String imageKey) {
            this.type = type;
            this.imageKey = imageKey;
        }

        private Type type() {
            return type;
        }

        private String imageKey() {
            return imageKey;
        }

    }

    /**
     * 条目分类：[顶层目录/]dashboard.json、[顶层目录/]dataset.json、[顶层目录/]image/文件；其余拒绝（除 macOS 的附带文件）
     */
    private static Kind classify(String name) {
        String[] segments = name.split("/");
        String file = segments[segments.length - 1];
        if (segments[0].equals("__MACOSX") || file.equals(".DS_Store")) {
            return new Kind(Type.IGNORE, null);
        }
        if (segments.length <= 2 && file.equals(DASHBOARD_JSON)) {
            return new Kind(Type.DASHBOARD, null);
        }
        if (segments.length <= 2 && file.equals(DATASET_JSON)) {
            return new Kind(Type.DATASET, null);
        }
        boolean inImageDir = (segments.length == 2 && segments[0].equals(IMAGE_DIR))
                || (segments.length == 3 && segments[1].equals(IMAGE_DIR));
        if (inImageDir && IMAGE_FILE_NAME.matcher(file).matches()) {
            return new Kind(Type.IMAGE, file.substring(0, file.indexOf('.')));
        }
        throw exception(AJ_DASHBOARD_IMPORT_FILE_INVALID,
                "不支持的文件：" + StrUtil.maxLength(name, 100));
    }

    /**
     * 按文件头识别图片格式
     *
     * @return 扩展名（png、jpg、gif、bmp、webp）；不是支持的图片返回 null
     */
    public static String detectImageExt(byte[] content) {
        if (content == null || content.length < 12) {
            return null;
        }
        if ((content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G') {
            return "png";
        }
        if ((content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (content[0] == 'G' && content[1] == 'I' && content[2] == 'F' && content[3] == '8') {
            return "gif";
        }
        if (content[0] == 'B' && content[1] == 'M') {
            return "bmp";
        }
        if (content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return "webp";
        }
        return null;
    }

}
