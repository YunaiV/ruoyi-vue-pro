package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SKILL_FILE_SKILL_MD_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SKILL_IMPORT_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSkillUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiSkillUtilsTest {

    private static final String SKILL_MD = "---\nname: Order-Analysis\ndescription: 订单统计口径\n---\n\n# 订单统计\n";

    @Test
    public void testParse_root() throws IOException {
        // 调用
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip(entries("SKILL.md", SKILL_MD,
                "reference/guide.md", "# 指南", "reference/deep/a.json", "{}")));
        // 断言
        assertEquals("Order-Analysis", parsed.name());
        assertEquals("订单统计口径", parsed.description());
        assertEquals(Arrays.asList("reference", "reference/deep"), parsed.directories());
        assertEquals(Arrays.asList("SKILL.md", "reference/deep/a.json", "reference/guide.md"),
                parsed.files().stream().map(AiSkillUtils.ParsedFile::path).collect(Collectors.toList()));
    }

    @Test
    public void testParse_wrappedByTopDirectory() throws IOException {
        // 准备参数：单一顶层目录包裹，并带有 macOS 元数据
        byte[] zip = zip(entries("pkg/SKILL.md", SKILL_MD, "pkg/scripts/run.txt", "x",
                "__MACOSX/pkg/._SKILL.md", "junk", "pkg/.DS_Store", "junk"));

        // 调用
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip);
        // 断言：去掉包裹目录，忽略元数据
        assertEquals(Arrays.asList("SKILL.md", "scripts/run.txt"),
                parsed.files().stream().map(AiSkillUtils.ParsedFile::path).collect(Collectors.toList()));
    }

    @Test
    public void testParse_wrappedWithEmptyDirectory() throws IOException {
        // 调用：包裹目录下带显式的空目录
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip(entries("pkg/", "", "pkg/SKILL.md", SKILL_MD,
                "pkg/empty/", "")));
        // 断言：空目录同样去掉包裹目录
        assertEquals(Collections.singletonList("empty"), parsed.directories());
        assertEquals(Collections.singletonList("SKILL.md"),
                parsed.files().stream().map(AiSkillUtils.ParsedFile::path).collect(Collectors.toList()));
    }

    @Test
    public void testParse_emptyDirectoryOutsideWrapper() throws IOException {
        // 空目录 other/ 不在 pkg 里：不是单一包裹目录，不去包裹，根级没有 SKILL.md
        assertInvalid(zip(entries("pkg/SKILL.md", SKILL_MD, "other/", "")), "根级必须有 SKILL.md");
    }

    @Test
    public void testParse_emptyDirectoryParents() throws IOException {
        // 调用：只有显式的空目录 a/b/，没有 a/
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip(entries("SKILL.md", SKILL_MD, "a/b/", "")));
        // 断言：补齐上级目录 a，且排在 a/b 前面
        assertEquals(Arrays.asList("a", "a/b"), parsed.directories());
    }

    @Test
    public void testParse_paddedName() throws IOException {
        // 文件、目录名称首尾有空白
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, " guide.md", "x")), "首尾不能有空白");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "reference/ guide.md", "x")), "首尾不能有空白");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "reference /guide.md", "x")), "首尾不能有空白");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, " docs/", "")), "首尾不能有空白");
        // 中间有空白、带冒号的名称仍然允许
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip(entries("SKILL.md", SKILL_MD,
                "reference/my guide.md", "x", "reference/a:guide.md", "y")));
        assertEquals(Arrays.asList("SKILL.md", "reference/a:guide.md", "reference/my guide.md"),
                parsed.files().stream().map(AiSkillUtils.ParsedFile::path).collect(Collectors.toList()));
    }

    @Test
    public void testParse_invalid() throws IOException {
        // 缺少根级 SKILL.md（多个顶层目录不包裹）
        assertInvalid(zip(entries("a/SKILL.md", SKILL_MD, "b/x.md", "x")), "根级必须有 SKILL.md");
        // 头信息问题：沿用 SKILL.md 头信息的校验错误
        assertHeaderInvalid(zip(entries("SKILL.md", "# 没有头信息")), "必须以 --- 开头");
        assertHeaderInvalid(zip(entries("SKILL.md", "---\nname: Order-Analysis\n---\n")), "缺少 description");
        assertInvalid(zip(entries("SKILL.md", "---\nname: bad name\ndescription: d\n---\n")), "name 仅支持");
        assertInvalid(zip(entries("SKILL.md", "---\nname: -bad\ndescription: d\n---\n")), "name 仅支持");
        assertInvalid(zip(entries("SKILL.md", "---\nname: " + StrUtil.repeat('a', 101) + "\ndescription: d\n---\n")), "name 仅支持");
        // 路径
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "../evil.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a/../../evil.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "/abs.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a\\b.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a/./b.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a/b/c/d/e/f/g.md", "x")), "目录层级");
        // 重复条目（忽略大小写）
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a.md", "x", "A.md", "y")), "重复");
        // 文件类型
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "run.sh", "echo")), "类型不支持");
        // 非空
        assertInvalid(new byte[0], "文件为空");
        assertInvalid("not a zip".getBytes(StandardCharsets.UTF_8), "不是有效的 ZIP");
    }

    @Test
    public void testParse_notUtf8() throws IOException {
        // 准备参数：GBK 编码的文本
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("SKILL.md"));
            zip.write(SKILL_MD.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("a.md"));
            zip.write("中文".getBytes(java.nio.charset.Charset.forName("GBK")));
            zip.closeEntry();
        }
        assertInvalid(out.toByteArray(), "不是 UTF-8");
    }

    @Test
    public void testParse_limits() throws IOException {
        // 单文件超过 256 KB（按实际解压字节）
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "big.md", StrUtil.repeat('a', 256 * 1024 + 1))), "不能超过 256 KB");
        // 条目数
        Map<String, String> many = new LinkedHashMap<>();
        many.put("SKILL.md", SKILL_MD);
        for (int i = 0; i < AiSkillUtils.ENTRY_COUNT_MAX; i++) {
            many.put("f" + i + ".md", "x");
        }
        assertInvalid(zip(many), "条目数");
        // 合计超过 2 MB：9 个 255 KB 的文件
        Map<String, String> total = new LinkedHashMap<>();
        total.put("SKILL.md", SKILL_MD);
        for (int i = 0; i < 9; i++) {
            total.put("f" + i + ".md", StrUtil.repeat('b', 255 * 1024));
        }
        assertInvalid(zip(total), "合计不能超过");
    }

    @Test
    public void testParse_conflictFileAndDirectory() throws IOException {
        // 文件与目录同名：a.md 既是文件又是目录前缀
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a.md", "x", "a.md/b.md", "y")), "同名");
        // 显式目录条目与文件同名
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "docs/", "", "docs", "x")), "重复");
        // 仅大小写不同的目录：Ref/、ref/（隐式父目录）
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "Ref/a.md", "x", "ref/b.md", "y")), "大小写");
        // 目录与固定目录仅大小写不同
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "Scripts/a.md", "x", "scripts/b.md", "y")), "大小写");
        // 隐式目录与文件仅大小写不同
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a.md", "x", "A.md/b.md", "y")), "大小写");
    }

    @Test
    public void testParse_driveLetterAndControlChar() throws IOException {
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "C:/evil.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "C:evil.md", "x")), "不合法");
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "a\u0001b.md", "x")), "不合法");
    }

    @Test
    public void testParse_bombInSkippedEntry() throws IOException {
        // 被忽略的元数据条目也不能无限解压：3 MB 的 0 字节，压缩后只有几 KB
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "__MACOSX/big", StrUtil.repeat('0', 3 * 1024 * 1024))), "不能超过");
    }

    @Test
    public void testParse_bombInDirectoryEntry() throws IOException {
        // 目录条目携带大量数据
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "d/", StrUtil.repeat('0', 3 * 1024 * 1024))), "不能超过");
    }

    @Test
    public void testParse_compressionRatio() throws IOException {
        // 多个 100 KB 的重复内容：单文件、合计都没超限，但压缩比远超 100:1
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("SKILL.md", SKILL_MD);
        for (int i = 0; i < 3; i++) {
            entries.put("f" + i + ".md", StrUtil.repeat('a', 100 * 1024));
        }
        assertInvalid(zip(entries), "压缩比");
    }

    @Test
    public void testParse_nestedZipRejected() throws IOException {
        assertInvalid(zip(entries("SKILL.md", SKILL_MD, "inner.zip", "PK")), "类型不支持");
    }

    @Test
    public void testParse_symlink() throws IOException {
        // 准备参数：把中央目录里第一个条目标记为 Unix 符号链接
        byte[] zip = zip(entries("SKILL.md", SKILL_MD, "link.md", "SKILL.md"));
        markFirstEntryAsSymlink(zip);
        assertInvalid(zip, "符号链接");
    }

    @Test
    public void testParse_version() throws IOException {
        // 头信息里写了 version
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip(entries("SKILL.md",
                "---\nname: order-analysis\ndescription: 订单统计\nversion: \"1.2.0\"\n---\n")));
        assertEquals("1.2.0", parsed.version());
        // 没有写、或过长：不取
        assertNull(AiSkillUtils.parseZip(zip(entries("SKILL.md", SKILL_MD))).version());
        assertNull(AiSkillUtils.parseZip(zip(entries("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\nversion: "
                + StrUtil.repeat('1', 33) + "\n---\n"))).version());
    }

    @Test
    public void testParseFiles_success() {
        // 准备参数：带一个系统元数据文件
        Map<String, byte[]> files = files("SKILL.md", SKILL_MD, "reference/deep/a.json", "{}",
                "reference/guide.md", "# 指南", "reference/.DS_Store", "junk");

        // 调用
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseFiles(files);
        // 断言：目录由文件路径推出，元数据忽略
        assertEquals("Order-Analysis", parsed.name());
        assertEquals("订单统计口径", parsed.description());
        assertNull(parsed.version());
        assertEquals(Arrays.asList("reference", "reference/deep"), parsed.directories());
        assertEquals(Arrays.asList("SKILL.md", "reference/deep/a.json", "reference/guide.md"),
                parsed.files().stream().map(AiSkillUtils.ParsedFile::path).collect(Collectors.toList()));
    }

    @Test
    public void testParseFiles_invalid() {
        // 目录下没有 SKILL.md
        assertFilesInvalid(files("README.md", "# 说明"), "该目录下必须有 SKILL.md");
        // 类型不支持的文件应由调用方先去掉，传进来时拒绝
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "scripts/run.py", "print(1)"), "类型不支持");
        // 路径不合法、层级过深
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "../evil.md", "x"), "不合法");
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "a/b/c/d/e/f/g.md", "x"), "目录层级不能超过");
        // 文件、目录名称首尾有空白
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "reference/ guide.md", "x"), "首尾不能有空白");
        assertFilesInvalid(files("SKILL.md", SKILL_MD, " reference/guide.md", "x"), "首尾不能有空白");
        // 仅大小写不同
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "a.md", "x", "A.md", "y"), "仅大小写不同");
        // 单个文件、合计、数量超限
        assertFilesInvalid(files("SKILL.md", SKILL_MD, "big.md", StrUtil.repeat('a', AiSkillUtils.FILE_SIZE_MAX + 1)),
                "不能超过 256 KB");
        Map<String, byte[]> many = files("SKILL.md", SKILL_MD);
        for (int i = 0; i < 9; i++) {
            many.put("f" + i + ".md", StrUtil.repeat('a', AiSkillUtils.FILE_SIZE_MAX).getBytes(StandardCharsets.UTF_8));
        }
        assertFilesInvalid(many, "文件合计不能超过 2 MB");
        Map<String, byte[]> count = files("SKILL.md", SKILL_MD);
        for (int i = 0; i < AiSkillUtils.ENTRY_COUNT_MAX; i++) {
            count.put("f" + i + ".md", "x".getBytes(StandardCharsets.UTF_8));
        }
        assertFilesInvalid(count, "文件数不能超过 200 个");
        // 不是 UTF-8 文本
        Map<String, byte[]> binary = files("SKILL.md", SKILL_MD);
        binary.put("a.md", new byte[]{(byte) 0xFF, (byte) 0xFE, 0x00});
        assertFilesInvalid(binary, "不是 UTF-8 编码");
    }

    @Test
    public void testIsFileTypeSupported() {
        assertTrue(AiSkillUtils.isFileTypeSupported("SKILL.md"));
        assertTrue(AiSkillUtils.isFileTypeSupported("reference/Data.CSV"));
        assertFalse(AiSkillUtils.isFileTypeSupported("scripts/run.py"));
        assertFalse(AiSkillUtils.isFileTypeSupported("LICENSE"));
    }

    @Test
    public void testValidateGitUrl() {
        assertEquals("https://github.com/yudaocode/ai-skills.git",
                AiSkillUtils.validateGitUrl(" https://github.com/yudaocode/ai-skills.git "));
        assertEquals("http://gitlab.local:8080/a/b.git", AiSkillUtils.validateGitUrl("http://gitlab.local:8080/a/b.git"));
        // 只支持 http / https
        for (String url : Arrays.asList("file:///etc/passwd", "ssh://git@github.com/a/b.git", "git@github.com:a/b.git",
                "git://github.com/a/b.git", "ext::sh -c id", "/tmp/repo", "")) {
            ServiceException ex = assertThrows(ServiceException.class, () -> AiSkillUtils.validateGitUrl(url), url);
            assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        }
        // 缺少主机名、携带用户名密码
        assertGitUrlInvalid("https:///a/b.git", "缺少主机名");
        assertGitUrlInvalid("https://user:token@github.com/a/b.git", "不允许携带用户名、密码");
        assertGitUrlInvalid("https://token@github.com/a/b.git", "不允许携带用户名、密码");
    }

    @Test
    public void testNormalizeGitDirectory() {
        assertEquals("", AiSkillUtils.normalizeGitDirectory(null));
        assertEquals("", AiSkillUtils.normalizeGitDirectory(" / "));
        assertEquals("skills/sql-daily-report", AiSkillUtils.normalizeGitDirectory("/skills/sql-daily-report/"));
        for (String directory : Arrays.asList("../a", "a/../b", "a//b", "a/./b", "a\\b")) {
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> AiSkillUtils.normalizeGitDirectory(directory), directory);
            assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        }
    }

    private static Map<String, byte[]> files(String... pathAndContent) {
        Map<String, byte[]> map = new LinkedHashMap<>();
        for (int i = 0; i < pathAndContent.length; i += 2) {
            map.put(pathAndContent[i], pathAndContent[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return map;
    }

    private static void assertFilesInvalid(Map<String, byte[]> files, String messagePart) {
        ServiceException ex = assertThrows(ServiceException.class, () -> AiSkillUtils.parseFiles(files));
        assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains(messagePart), ex.getMessage());
    }

    private static void assertGitUrlInvalid(String url, String messagePart) {
        ServiceException ex = assertThrows(ServiceException.class, () -> AiSkillUtils.validateGitUrl(url));
        assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains(messagePart), ex.getMessage());
    }

    private static void markFirstEntryAsSymlink(byte[] zip) {
        for (int i = 0; i < zip.length - 46; i++) {
            if ((zip[i] & 0xFF) == 0x50 && (zip[i + 1] & 0xFF) == 0x4b && zip[i + 2] == 0x01 && zip[i + 3] == 0x02) {
                zip[i + 5] = 3; // 创建系统：Unix
                // 外部属性高 16 位：0120777
                zip[i + 40] = (byte) 0xFF;
                zip[i + 41] = (byte) 0xA1;
                return;
            }
        }
        fail("没有找到中央目录");
    }

    private static void assertInvalid(byte[] zip, String messagePart) {
        ServiceException ex = assertThrows(ServiceException.class, () -> AiSkillUtils.parseZip(zip));
        assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains(messagePart), ex.getMessage());
    }

    private static void assertHeaderInvalid(byte[] zip, String messagePart) {
        ServiceException ex = assertThrows(ServiceException.class, () -> AiSkillUtils.parseZip(zip));
        assertEquals(SKILL_FILE_SKILL_MD_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains(messagePart), ex.getMessage());
    }

    private static Map<String, String> entries(String... pathAndContent) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pathAndContent.length; i += 2) {
            map.put(pathAndContent[i], pathAndContent[i + 1]);
        }
        return map;
    }

    private static byte[] zip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

}
