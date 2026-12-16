package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolCallback;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSandboxRunnerFileToolCallback} 的单元测试：Read、Write、Edit 的范围（会话目录、技能快照、符号链接）与文本处理
 *
 * @author 芋道源码
 */
public class AiSandboxRunnerFileToolCallbackTest {

    @TempDir
    Path tempDir;

    private Path sessionDir;
    private Path skillDir;
    private Path outside;
    private Map<String, AiToolCallback> tools;

    @BeforeEach
    public void setUp() throws Exception {
        sessionDir = Files.createDirectories(tempDir.resolve("root/1/56"));
        skillDir = Files.createDirectories(tempDir.resolve("root/1/skills/56/abc"));
        Files.createDirectories(skillDir.resolve("demo"));
        Files.writeString(skillDir.resolve("demo/SKILL.md"), "技能说明", StandardCharsets.UTF_8);
        outside = Files.writeString(tempDir.resolve("outside.txt"), "outside-secret", StandardCharsets.UTF_8);
        tools = new LinkedHashMap<>();
        for (AiToolCallback tool : AiSandboxRunnerFileToolCallback.build(sessionDir, skillDir)) {
            tools.put(tool.getToolDefinition().name(), tool);
        }
    }

    @Test
    public void testRead() throws Exception {
        assertEquals("[Read, Write, Edit]", tools.keySet().toString());
        Files.writeString(sessionDir.resolve("a.txt"), "第一行\r\nsecond\nthird\n", StandardCharsets.UTF_8);

        // 调用：相对路径按会话目录解析，cat -n 格式，按 offset、limit 截取
        String result = call("Read", Map.of("file_path", "a.txt", "offset", 2, "limit", 1));
        assertTrue(result.startsWith("     2\tsecond\n"), result);
        assertTrue(result.contains("已显示第 2-2 行"), result);
        // 调用：技能快照可读
        assertTrue(call("Read", Map.of("file_path", skillDir.resolve("demo/SKILL.md").toString())).contains("技能说明"));
        // 调用：会话目录之外、不存在的文件、目录
        assertTrue(call("Read", Map.of("file_path", outside.toString())).startsWith("Error: 只能读取本会话工作目录"));
        assertTrue(call("Read", Map.of("file_path", "../../../outside.txt")).startsWith("Error: 只能读取本会话工作目录"));
        assertTrue(call("Read", Map.of("file_path", "none.txt")).startsWith("Error: 文件不存在，或不是普通文件"));
        assertTrue(call("Read", Map.of("file_path", ".")).startsWith("Error: 文件不存在，或不是普通文件"));
        // 调用：二进制文件不读取
        Files.write(sessionDir.resolve("b.bin"), new byte[]{'a', 0, 'b'});
        assertTrue(call("Read", Map.of("file_path", "b.bin")).contains("不是 UTF-8 文本"));
        // 调用：参数不合法
        assertEquals("Error: 参数格式不正确", tools.get("Read").call("not-json"));
        assertTrue(call("Read", Map.of("file_path", "a\nb")).startsWith("Error: 路径(a\nb)不合法"));
    }

    @Test
    public void testWrite() throws Exception {
        // 调用：不存在时创建（含上级目录）
        String result = call("Write", Map.of("file_path", "out/sub/a.txt", "content", "中文"));
        assertTrue(result.startsWith("已写入 "), result);
        assertEquals("中文", Files.readString(sessionDir.resolve("out/sub/a.txt"), StandardCharsets.UTF_8));
        // 调用：已存在时整体覆盖，不留下临时文件
        call("Write", Map.of("file_path", "out/sub/a.txt", "content", "v2"));
        assertEquals("v2", Files.readString(sessionDir.resolve("out/sub/a.txt"), StandardCharsets.UTF_8));
        assertEquals(1, sessionDir.resolve("out/sub").toFile().list().length);
        // 调用：技能快照只读、会话目录之外、会话目录本身、目录
        assertTrue(call("Write", Map.of("file_path", skillDir.resolve("demo/x.txt").toString(), "content", "x"))
                .startsWith("Error: 只能写入本会话工作目录"));
        assertFalse(Files.exists(skillDir.resolve("demo/x.txt")));
        assertTrue(call("Write", Map.of("file_path", outside.toString(), "content", "x")).startsWith("Error: 只能写入本会话工作目录"));
        assertTrue(call("Write", Map.of("file_path", ".", "content", "x")).startsWith("Error: 只能写入本会话工作目录"));
        assertTrue(call("Write", Map.of("file_path", "out", "content", "x")).startsWith("Error: 目标是符号链接、目录或特殊文件"));
        assertEquals("outside-secret", Files.readString(outside, StandardCharsets.UTF_8));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void testSymbolicLink() throws Exception {
        // 准备参数：会话目录内指向外部文件、外部目录的符号链接
        Files.createSymbolicLink(sessionDir.resolve("leak.txt"), outside);
        Files.createSymbolicLink(sessionDir.resolve("leak-dir"), tempDir);

        // 调用：解析符号链接后不在允许的目录内，不读取、不写入
        String read = call("Read", Map.of("file_path", "leak.txt"));
        assertTrue(read.startsWith("Error: 路径解析符号链接后不在允许的目录内"), read);
        assertFalse(read.contains("outside-secret"), read);
        assertTrue(call("Write", Map.of("file_path", "leak.txt", "content", "x")).startsWith("Error: 目标是符号链接、目录或特殊文件"));
        assertTrue(call("Write", Map.of("file_path", "leak-dir/new.txt", "content", "x"))
                .startsWith("Error: 路径解析符号链接后不在本会话工作目录内"));
        assertTrue(call("Edit", Map.of("file_path", "leak.txt", "old_string", "outside", "new_string", "x"))
                .startsWith("Error: 路径解析符号链接后不在允许的目录内"));
        // 断言：外部文件未被修改，外部目录没有新文件
        assertEquals("outside-secret", Files.readString(outside, StandardCharsets.UTF_8));
        assertFalse(Files.exists(tempDir.resolve("new.txt")));
    }

    @Test
    public void testEdit() throws Exception {
        Path file = Files.writeString(sessionDir.resolve("c.txt"), "a=1\nb=1\n", StandardCharsets.UTF_8);

        // 调用：多处匹配时要求 replace_all
        assertTrue(call("Edit", Map.of("file_path", "c.txt", "old_string", "=1", "new_string", "=2")).contains("出现 2 次"));
        assertEquals("a=1\nb=1\n", Files.readString(file, StandardCharsets.UTF_8));
        // 调用：唯一匹配时替换并写回
        assertTrue(call("Edit", Map.of("file_path", "c.txt", "old_string", "b=1", "new_string", "b=2")).contains("替换 1 处"));
        assertEquals("a=1\nb=2\n", Files.readString(file, StandardCharsets.UTF_8));
        // 调用：replace_all 替换全部
        assertTrue(call("Edit", Map.of("file_path", "c.txt", "old_string", "=", "new_string", ":", "replace_all", true))
                .contains("替换 2 处"));
        assertEquals("a:1\nb:2\n", Files.readString(file, StandardCharsets.UTF_8));
        // 调用：找不到原文、参数不合法、文件不存在
        assertTrue(call("Edit", Map.of("file_path", "c.txt", "old_string", "none", "new_string", "x")).contains("找不到 old_string"));
        assertEquals("Error: new_string 必须与 old_string 不同",
                call("Edit", Map.of("file_path", "c.txt", "old_string", "a", "new_string", "a")));
        assertTrue(call("Edit", Map.of("file_path", "none.txt", "old_string", "a", "new_string", "b"))
                .startsWith("Error: 文件不存在，或不是普通文件"));
    }

    private String call(String name, Map<String, Object> args) {
        return tools.get(name).call(JsonUtils.toJsonString(args));
    }

}
