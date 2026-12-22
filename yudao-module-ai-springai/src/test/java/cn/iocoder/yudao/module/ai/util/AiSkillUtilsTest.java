package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SKILL_FILE_SKILL_MD_INVALID;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SKILL_IMPORT_INVALID;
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
        // 准备：单一顶层目录包裹，并带有 macOS 元数据
        byte[] zip = zip(entries("pkg/SKILL.md", SKILL_MD, "pkg/scripts/run.txt", "x",
                "__MACOSX/pkg/._SKILL.md", "junk", "pkg/.DS_Store", "junk"));
        // 调用
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip);
        // 断言：去掉包裹目录，忽略元数据
        assertEquals(Arrays.asList("SKILL.md", "scripts/run.txt"),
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
        // 准备：GBK 编码的文本
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("SKILL.md"));
            zip.write(SKILL_MD.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("a.md"));
            zip.write("中文".getBytes(java.nio.charset.Charset.forName("GBK")));
            zip.closeEntry();
        }

        // 调用，并断言异常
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
        // 准备：把中央目录里第一个条目标记为 Unix 符号链接
        byte[] zip = zip(entries("SKILL.md", SKILL_MD, "link.md", "SKILL.md"));
        markFirstEntryAsSymlink(zip);

        // 调用，并断言异常
        assertInvalid(zip, "符号链接");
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
