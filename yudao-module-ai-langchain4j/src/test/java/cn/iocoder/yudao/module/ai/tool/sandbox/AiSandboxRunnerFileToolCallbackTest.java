package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import com.google.common.collect.ImmutableMap;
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
        Files.write(skillDir.resolve("demo/SKILL.md"), "技能说明".getBytes(StandardCharsets.UTF_8));
        outside = Files.write(tempDir.resolve("outside.txt"), "outside-secret".getBytes(StandardCharsets.UTF_8));
        tools = new LinkedHashMap<>();
        for (AiToolCallback tool : AiSandboxRunnerFileToolCallback.build(sessionDir, skillDir)) {
            tools.put(tool.getToolDefinition().name(), tool);
        }
    }

    @Test
    public void testRead() throws Exception {
        assertEquals("[Read, Write, Edit]", tools.keySet().toString());
        Files.write(sessionDir.resolve("a.txt"), "第一行\r\nsecond\nthird\n".getBytes(StandardCharsets.UTF_8));

        // 调用：相对路径按会话目录解析，cat -n 格式，按 offset、limit 截取
        String result = call("Read", ImmutableMap.of("file_path", "a.txt", "offset", 2, "limit", 1));
        // 断言
        assertTrue(result.startsWith("     2\tsecond\n"), result);
        assertTrue(result.contains("已显示第 2-2 行"), result);

        // 调用：技能快照可读
        assertTrue(call("Read", ImmutableMap.of("file_path", skillDir.resolve("demo/SKILL.md").toString())).contains("技能说明"));
        // 调用：会话目录之外、不存在的文件、目录
        assertTrue(call("Read", ImmutableMap.of("file_path", outside.toString())).startsWith("Error: 只能读取本会话工作目录"));
        assertTrue(call("Read", ImmutableMap.of("file_path", "../../../outside.txt")).startsWith("Error: 只能读取本会话工作目录"));
        assertTrue(call("Read", ImmutableMap.of("file_path", "none.txt")).startsWith("Error: 文件不存在，或不是普通文件"));
        assertTrue(call("Read", ImmutableMap.of("file_path", ".")).startsWith("Error: 文件不存在，或不是普通文件"));
        // 调用：二进制文件不读取
        Files.write(sessionDir.resolve("b.bin"), new byte[]{'a', 0, 'b'});
        // 断言
        assertTrue(call("Read", ImmutableMap.of("file_path", "b.bin")).contains("不是 UTF-8 文本"));

        // 调用：参数不合法
        assertEquals("Error: 参数格式不正确", tools.get("Read").call("not-json"));
        assertTrue(call("Read", ImmutableMap.of("file_path", "a\nb")).startsWith("Error: 路径(a\nb)不合法"));
    }

    @Test
    public void testWrite() throws Exception {
        // 调用：不存在时创建（含上级目录）
        String result = call("Write", ImmutableMap.of("file_path", "out/sub/a.txt", "content", "中文"));
        // 断言
        assertTrue(result.startsWith("已写入 "), result);
        assertEquals("中文", new String(Files.readAllBytes(sessionDir.resolve("out/sub/a.txt")), StandardCharsets.UTF_8));

        // 调用：已存在时整体覆盖，不留下临时文件
        call("Write", ImmutableMap.of("file_path", "out/sub/a.txt", "content", "v2"));
        // 断言
        assertEquals("v2", new String(Files.readAllBytes(sessionDir.resolve("out/sub/a.txt")), StandardCharsets.UTF_8));
        assertEquals(1, sessionDir.resolve("out/sub").toFile().list().length);

        // 调用：技能快照只读、会话目录之外、会话目录本身、目录
        assertTrue(call("Write", ImmutableMap.of("file_path", skillDir.resolve("demo/x.txt").toString(), "content", "x"))
                .startsWith("Error: 只能写入本会话工作目录"));
        assertFalse(Files.exists(skillDir.resolve("demo/x.txt")));
        assertTrue(call("Write", ImmutableMap.of("file_path", outside.toString(), "content", "x")).startsWith("Error: 只能写入本会话工作目录"));
        assertTrue(call("Write", ImmutableMap.of("file_path", ".", "content", "x")).startsWith("Error: 只能写入本会话工作目录"));
        assertTrue(call("Write", ImmutableMap.of("file_path", "out", "content", "x")).startsWith("Error: 目标是符号链接、目录或特殊文件"));
        assertEquals("outside-secret", new String(Files.readAllBytes(outside), StandardCharsets.UTF_8));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void testSymbolicLink() throws Exception {
        // 准备参数：会话目录内指向外部文件、外部目录的符号链接
        Files.createSymbolicLink(sessionDir.resolve("leak.txt"), outside);
        Files.createSymbolicLink(sessionDir.resolve("leak-dir"), tempDir);

        // 调用：解析符号链接后不在允许的目录内，不读取、不写入
        String read = call("Read", ImmutableMap.of("file_path", "leak.txt"));
        assertTrue(read.startsWith("Error: 路径解析符号链接后不在允许的目录内"), read);
        assertFalse(read.contains("outside-secret"), read);
        assertTrue(call("Write", ImmutableMap.of("file_path", "leak.txt", "content", "x")).startsWith("Error: 目标是符号链接、目录或特殊文件"));
        assertTrue(call("Write", ImmutableMap.of("file_path", "leak-dir/new.txt", "content", "x"))
                .startsWith("Error: 路径解析符号链接后不在本会话工作目录内"));
        assertTrue(call("Edit", ImmutableMap.of("file_path", "leak.txt", "old_string", "outside", "new_string", "x"))
                .startsWith("Error: 路径解析符号链接后不在允许的目录内"));
        // 断言：外部文件未被修改，外部目录没有新文件
        assertEquals("outside-secret", new String(Files.readAllBytes(outside), StandardCharsets.UTF_8));
        assertFalse(Files.exists(tempDir.resolve("new.txt")));
    }

    @Test
    public void testEdit() throws Exception {
        Path file = Files.write(sessionDir.resolve("c.txt"), "a=1\nb=1\n".getBytes(StandardCharsets.UTF_8));

        // 调用，并断言：多处匹配时要求 replace_all
        assertTrue(call("Edit", ImmutableMap.of("file_path", "c.txt", "old_string", "=1", "new_string", "=2")).contains("出现 2 次"));
        assertEquals("a=1\nb=1\n", new String(Files.readAllBytes(file), StandardCharsets.UTF_8));

        // 调用，并断言：唯一匹配时替换并写回
        assertTrue(call("Edit", ImmutableMap.of("file_path", "c.txt", "old_string", "b=1", "new_string", "b=2")).contains("替换 1 处"));
        assertEquals("a=1\nb=2\n", new String(Files.readAllBytes(file), StandardCharsets.UTF_8));

        // 调用，并断言：replace_all 替换全部
        assertTrue(call("Edit", ImmutableMap.of("file_path", "c.txt", "old_string", "=", "new_string", ":", "replace_all", true))
                .contains("替换 2 处"));
        assertEquals("a:1\nb:2\n", new String(Files.readAllBytes(file), StandardCharsets.UTF_8));

        // 调用，并断言：找不到原文、参数不合法、文件不存在
        assertTrue(call("Edit", ImmutableMap.of("file_path", "c.txt", "old_string", "none", "new_string", "x")).contains("找不到 old_string"));
        assertEquals("Error: new_string 必须与 old_string 不同",
                call("Edit", ImmutableMap.of("file_path", "c.txt", "old_string", "a", "new_string", "a")));
        assertTrue(call("Edit", ImmutableMap.of("file_path", "none.txt", "old_string", "a", "new_string", "b"))
                .startsWith("Error: 文件不存在，或不是普通文件"));
    }

    private String call(String name, Map<String, Object> args) {
        return tools.get(name).call(JsonUtils.toJsonString(args));
    }

}
