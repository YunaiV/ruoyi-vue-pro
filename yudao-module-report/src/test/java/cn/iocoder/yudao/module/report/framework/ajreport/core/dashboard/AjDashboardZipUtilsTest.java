package cn.iocoder.yudao.module.report.framework.ajreport.core.dashboard;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.report.framework.ajreport.core.dashboard.AjDashboardZipUtils.ZipContent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DASHBOARD_IMPORT_FILE_INVALID;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjDashboardZipUtils} 的单元测试类：解包限制、路径穿越、文件类型
 *
 * @author 芋道源码
 */
public class AjDashboardZipUtilsTest extends BaseMockitoUnitTest {

    @TempDir
    Path tmpDir;

    private ZipContent unzip(Map<String, byte[]> entries) {
        return AjDashboardZipUtils.unzip(new ByteArrayInputStream(zip(entries)), tmpDir);
    }

    @Test
    public void testUnzip_sourceLayout() throws Exception {
        // 准备参数：源码布局的压缩包（顶层目录 + dashboard.json、图片、dataset.json）
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("a1b2c3d4/dashboard.json", utf8("{}"));
        entries.put("a1b2c3d4/image/11111111-1111-1111-1111-111111111111.png", PNG);
        entries.put("a1b2c3d4/dataset.json", utf8("[]"));

        // 调用
        ZipContent content = unzip(entries);

        // 断言：dashboard、dataset 内容正确，图片按 UUID 文件名（去掉扩展名）索引
        assertEquals("{}", new String(content.dashboardJson()));
        assertEquals("[]", new String(content.dataSetJson()));
        assertEquals(1, content.images().size());
        Path image = content.images().get("11111111-1111-1111-1111-111111111111");
        assertArrayEquals(PNG, Files.readAllBytes(image));
    }

    @Test
    public void testUnzip_withoutTopDirectory() {
        // 准备参数：没有顶层目录，图片扩展名为大写
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("dashboard.json", utf8("{}"));
        entries.put("image/x.PNG", PNG);

        // 调用
        ZipContent content = unzip(entries);

        // 断言：能识别 dashboard.json，没有 dataset，图片按文件名（去掉扩展名）索引
        assertNotNull(content.dashboardJson());
        assertNull(content.dataSetJson());
        assertTrue(content.images().containsKey("x"));
    }

    @Test
    public void testUnzip_directoryEntriesAndMacosxIgnored() {
        // 准备参数：含目录条目，以及 __MACOSX、.DS_Store 垃圾文件
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/", new byte[0]);
        entries.put("top/image/", new byte[0]);
        entries.put("top/dashboard.json", utf8("{}"));
        entries.put("__MACOSX/top/._dashboard.json", utf8("junk"));
        entries.put("top/.DS_Store", utf8("junk"));

        // 调用
        ZipContent content = unzip(entries);

        // 断言：垃圾文件与目录条目被忽略，只剩 dashboard.json
        assertNotNull(content.dashboardJson());
        assertTrue(content.images().isEmpty());
    }

    @Test
    public void testUnzip_tooManyEntries() {
        // 准备参数：1 个 dashboard.json 加 MAX_ENTRIES 张图片，条目总数超限
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{}"));
        for (int i = 0; i < AjDashboardZipUtils.MAX_ENTRIES; i++) { // 加上第一个，共 501 个
            entries.put("top/image/img" + i + ".png", PNG);
        }
        // 调用，并断言异常
        assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "条目数超过 500");
    }

    @Test
    public void testUnzip_exactlyMaxEntries_ok() {
        // 准备参数：条目总数恰好等于 MAX_ENTRIES
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{}"));
        for (int i = 0; i < AjDashboardZipUtils.MAX_ENTRIES - 1; i++) {
            entries.put("top/image/img" + i + ".png", PNG);
        }
        // 调用，并断言：未超限，图片数为 MAX_ENTRIES - 1
        assertEquals(AjDashboardZipUtils.MAX_ENTRIES - 1, unzip(entries).images().size());
    }

    @Test
    public void testUnzip_entryTooLarge() {
        // 准备参数：单个图片条目解压后超过单条上限
        byte[] big = new byte[(int) AjDashboardZipUtils.MAX_ENTRY_BYTES + 1]; // 全 0，压缩后很小，解压超限
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{}"));
        entries.put("top/image/big.png", big);
        // 调用，并断言异常
        assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED,
                "条目 top/image/big.png 解压后超过 20 MB");
    }

    @Test
    public void testUnzip_entryAtLimit_ok() {
        // 准备参数：单个图片条目解压后恰好等于单条上限
        byte[] atLimit = new byte[(int) AjDashboardZipUtils.MAX_ENTRY_BYTES];
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/image/limit.png", atLimit);
        // 调用，并断言：解压成功，识别到 1 张图片
        assertEquals(1, unzip(entries).images().size());
    }

    @Test
    public void testUnzip_totalTooLarge() {
        // 6 个 19 MB 的图片，单个都不超限，总量 114 MB 超过 100 MB
        byte[] each = new byte[19 * 1024 * 1024];
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            entries.put("top/image/img" + i + ".png", each);
        }
        // 调用，并断言异常
        assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "总解压大小超过 100 MB");
    }

    @Test
    public void testUnzip_directoryEntryBytesCounted() {
        // 准备参数：5 个 19 MB 的图片（95 MB，未超限），另有一个带内容的目录条目 19 MB，合计超过 100 MB
        byte[] each = new byte[19 * 1024 * 1024];
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/", each);
        for (int i = 0; i < 5; i++) {
            entries.put("top/image/img" + i + ".png", each);
        }
        // 调用，并断言异常：目录条目的解包字节同样计入总量
        assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED, "总解压大小超过 100 MB");

        // 调用，并断言异常：目录条目同样受单条上限约束
        Map<String, byte[]> single = new LinkedHashMap<>();
        single.put("top/image/", new byte[(int) AjDashboardZipUtils.MAX_ENTRY_BYTES + 1]);
        assertServiceException(() -> unzip(single), AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED,
                "条目 top/image/ 解压后超过 20 MB");

        // 调用，并断言：去掉目录条目里的内容后同一个包照常导入
        entries.put("top/", new byte[0]);
        assertEquals(5, unzip(entries).images().size());
    }

    @Test
    public void testUnzip_pathTraversalAndAbsolutePath() {
        // 准备参数：路径穿越、绝对路径、反斜杠、盘符等非法条目名，逐个构造只含该条目的压缩包
        for (String name : new String[]{"../evil.json", "top/../../evil.png", "top/image/../../x.png", "/etc/dashboard.json",
                "\\windows\\dashboard.json", "C:/dashboard.json", "top\\dashboard.json", "top/image/a..png"}) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put(name, utf8("{}"));
            // 调用，并断言异常：条目名不合法
            assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_FILE_INVALID,
                    "条目名不合法：" + name);
        }
    }

    @Test
    public void testUnzip_unexpectedFileTypes() {
        // 准备参数：脚本、SVG、可执行文件、多级目录等不支持的条目，逐个构造只含该条目的压缩包
        for (String name : new String[]{"top/run.sh", "top/image/a.svg", "top/image/a.exe", "top/image/a.png.exe",
                "top/image/sub/a.png", "top/other.json", "a/b/c/dashboard.json", "top/image/a b.png"}) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put(name, utf8("{}"));
            // 调用，并断言异常：不支持的文件
            assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_FILE_INVALID, "不支持的文件：" + name);
        }
    }

    @Test
    public void testUnzip_duplicateDashboardJson() {
        // 准备参数：两个不同目录下各有一个 dashboard.json
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("a/dashboard.json", utf8("{}"));
        entries.put("b/dashboard.json", utf8("{}"));
        // 调用，并断言异常
        assertServiceException(() -> unzip(entries), AJ_DASHBOARD_IMPORT_FILE_INVALID, "重复的 dashboard.json");
    }

    @Test
    public void testUnzip_notZipOrCorrupted() {
        // 不是 ZIP：读不到任何条目，由上层以「缺少 dashboard.json」拒绝
        ZipContent content = AjDashboardZipUtils.unzip(new ByteArrayInputStream(utf8("not a zip")), tmpDir);
        assertNull(content.dashboardJson());
        // 损坏的 ZIP：压缩数据被截断
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("top/dashboard.json", utf8("{\"k\":\"" + StrUtil.repeat("0123456789abcdef", 4096) + "\"}"));
        byte[] zip = zip(entries);
        byte[] truncated = java.util.Arrays.copyOf(zip, zip.length / 2);
        // 调用，并断言异常
        assertServiceException(() -> AjDashboardZipUtils.unzip(new ByteArrayInputStream(truncated), tmpDir),
                AJ_DASHBOARD_IMPORT_FILE_INVALID, "不是有效的 ZIP 文件");
    }

    @Test
    public void testDetectImageExt() {
        // 调用，并断言：按文件头识别 PNG、JPEG、GIF、WebP
        assertEquals("png", AjDashboardZipUtils.detectImageExt(PNG));
        assertEquals("jpg", AjDashboardZipUtils.detectImageExt(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0}));
        assertEquals("gif", AjDashboardZipUtils.detectImageExt(utf8("GIF89a000000")));
        assertEquals("webp", AjDashboardZipUtils.detectImageExt(utf8("RIFF0000WEBP")));
        // 调用，并断言：SVG、内容过短、null 均不识别，返回 null
        assertNull(AjDashboardZipUtils.detectImageExt(utf8("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>")));
        assertNull(AjDashboardZipUtils.detectImageExt(utf8("short")));
        assertNull(AjDashboardZipUtils.detectImageExt(null));
    }

    /**
     * 最小的合法 PNG 文件头（识别格式只看文件头）
     */
    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0, 1, 2, 3};

    /**
     * @param entries 条目名 -> 内容，按迭代顺序写入；条目名以 / 结尾为目录条目，内容非空时同样写入
     */
    private static byte[] zip(Map<String, byte[]> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

}
