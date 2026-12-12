package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ZipUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenVOTypeEnum;
import cn.iocoder.yudao.module.infra.framework.codegen.config.CodegenProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Spy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * {@link CodegenEngine} 的单元测试抽象基类
 *
 * @author 芋道源码
 */
public abstract class CodegenEngineAbstractTest extends BaseMockitoUnitTest {

    /**
     * 测试文件资源目录
     */
    private String resourcesPath = "";

    @InjectMocks
    protected CodegenEngine codegenEngine;

    @Spy
    protected CodegenProperties codegenProperties = new CodegenProperties()
            .setBasePackage("cn.iocoder.yudao")
            .setVoType(CodegenVOTypeEnum.VO.getType())
            .setDeleteBatchEnable(true)
            .setUnitTestEnable(true)
            .setImportEnable(false)
            .setExportEnable(true); // 历史快照包含导出，显式开启；关闭导出的产物由开关组合用例断言

    @BeforeEach
    public void setUp() {
        codegenEngine.setJakartaEnable(true); // 强制使用 jakarta，保证单测可以基于 jakarta 断言
        codegenEngine.initGlobalBindingMap();
        // 获取测试文件 resources 路径，writeResult 调试用
        String absolutePath = FileUtil.getAbsolutePath("application-unit-test.yaml");
        resourcesPath = absolutePath.split("/target")[0] + "/src/test/resources/codegen/";
    }

    protected static CodegenTableDO getTable(String name) {
        String content = ResourceUtil.readUtf8Str("codegen/table/" + name + ".json");
        return JsonUtils.parseObject(content, "table", CodegenTableDO.class);
    }

    protected static List<CodegenColumnDO> getColumnList(String name) {
        String content = ResourceUtil.readUtf8Str("codegen/table/" + name + ".json");
        List<CodegenColumnDO> list = JsonUtils.parseArray(content, "columns", CodegenColumnDO.class);
        list.forEach(column -> {
            if (column.getNullable() == null) {
                column.setNullable(false);
            }
            if (column.getCreateOperation() == null) {
                column.setCreateOperation(false);
            }
            if (column.getUpdateOperation() == null) {
                column.setUpdateOperation(false);
            }
            if (column.getListOperation() == null) {
                column.setListOperation(false);
            }
            if (column.getListOperationResult() == null) {
                column.setListOperationResult(false);
            }
            if (column.getDictType() == null) {
                column.setDictType(""); // 与 infra_codegen_column 表 dict_type 字段的默认值一致
            }
        });
        return list;
    }

    /**
     * 重新生成断言数据的开关，命令行加 {@code -Dcodegen.regenerate=true} 启用
     */
    private static final boolean REGENERATE = Boolean.parseBoolean(System.getProperty("codegen.regenerate", "false"));

    @SuppressWarnings("rawtypes")
    protected void assertResult(Map<String, String> result, String path) {
        if (REGENERATE) {
            writeResult(result, resourcesPath + path);
            return;
        }
        String assertContent = ResourceUtil.readUtf8Str("codegen/" + path + "/assert.json");
        List<HashMap> asserts = JsonUtils.parseArray(assertContent, HashMap.class);
        Set<String> expectedFiles = asserts.stream()
                .map(m -> (String) m.get("filePath"))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        assertEquals(expectedFiles, result.keySet(), "生成文件集合不匹配");
        // 校验每个文件；归一化 \r\n 为 \n，让断言不依赖文件落盘的换行风格
        asserts.forEach(assertMap -> {
            String contentPath = (String) assertMap.get("contentPath");
            String filePath = (String) assertMap.get("filePath");
            String expected = normalizeLineEndings(ResourceUtil.readUtf8Str("codegen/" + path + "/" + contentPath));
            String actual = result.get(filePath);
            assertEquals(expected, normalizeLineEndings(actual), filePath + "：不匹配");
        });
    }

    /**
     * 统一换行符并忽略文件末尾换行，避免 Windows/Unix 落盘差异导致快照断言失败
     */
    private static String normalizeLineEndings(String content) {
        if (content == null) {
            return null;
        }
        content = content.replace("\r\n", "\n").replace('\r', '\n');
        // 从尾部扫描一次末尾换行，只 substring 一次，避免正则回溯
        int end = content.length();
        while (end > 0 && content.charAt(end - 1) == '\n') {
            end--;
        }
        return content.substring(0, end);
    }

    // ==================== normalizeLineEndings 单测 ====================

    @Test
    void testNormalizeLineEndings_nullAndEmpty() {
        assertNull(normalizeLineEndings(null));
        assertEquals("", normalizeLineEndings(""));
    }

    @Test
    void testNormalizeLineEndings_crlf() {
        assertEquals("a\nb", normalizeLineEndings("a\r\nb\r\n\r\n"));
        assertEquals("a\nb", normalizeLineEndings("a\rb\r"));
        assertEquals("a\n\nb", normalizeLineEndings("a\r\n\rb\n\r\n"));
    }

    @Test
    void testNormalizeLineEndings_innerNewlinesKept() {
        // 连续换行后还有正文，只去掉末尾的换行
        assertEquals("a\n\n\nb", normalizeLineEndings("a\n\n\nb\n\n"));
        assertEquals("\n\na", normalizeLineEndings("\n\na\n"));
    }

    @Test
    void testNormalizeLineEndings_onlyNewlines() {
        assertEquals("", normalizeLineEndings("\n"));
        assertEquals("", normalizeLineEndings("\n\r\n\r"));
    }

    @Test
    void testNormalizeLineEndings_noTrailingNewline() {
        assertEquals("abc", normalizeLineEndings("abc"));
        assertEquals("a\nb", normalizeLineEndings("a\nb"));
    }

    @Test
    void testNormalizeLineEndings_blankKept() {
        // 只去掉换行，其它空白保持原样
        assertEquals("  \t", normalizeLineEndings("  \t"));
        assertEquals("a  ", normalizeLineEndings("a  \n\n"));
        assertEquals("a\n  ", normalizeLineEndings("a\n  "));
    }

    @Test
    void testNormalizeLineEndings_longInput() {
        String inner = StrUtil.repeat("\n", 200_000);
        String content = "x" + inner + "y" + StrUtil.repeat("\r\n", 200_000);
        String result = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> normalizeLineEndings(content));
        assertEquals("x" + inner + "y", result);

        String onlyNewlines = StrUtil.repeat("\r\n", 500_000);
        assertEquals("", assertTimeoutPreemptively(Duration.ofSeconds(5), () -> normalizeLineEndings(onlyNewlines)));
    }

    // ==================== 调试专用 ====================

    /**
     * 【调试使用】将生成的代码，写入到文件
     *
     * @param result 生成的代码
     * @param path   写入文件的路径
     */
    protected void writeFile(Map<String, String> result, String path) {
        // 生成压缩包
        String[] paths = result.keySet().toArray(new String[0]);
        ByteArrayInputStream[] ins = result.values().stream().map(IoUtil::toUtf8Stream).toArray(ByteArrayInputStream[]::new);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ZipUtil.zip(outputStream, paths, ins);
        // 写入文件
        FileUtil.writeBytes(outputStream.toByteArray(), path);
    }

    /**
     * 【调试使用】将生成的结果，写入到文件
     *
     * @param result   生成的代码
     * @param basePath 写入文件的路径（绝对路径）
     */
    protected void writeResult(Map<String, String> result, String basePath) {
        // 写入文件内容
        List<Map<String, String>> asserts = new ArrayList<>();
        Set<String> usedContentPaths = new LinkedHashSet<>();
        result.forEach((filePath, fileContent) -> {
            String lastFilePath = StrUtil.subAfter(filePath, '/', true);
            String ext = StrUtil.subAfter(lastFilePath, '.', true);
            String name = StrUtil.subBefore(lastFilePath, '.', true);
            String parentPath = StrUtil.subBefore(filePath, '/' + lastFilePath, true);
            String parentDir = StrUtil.subAfter(parentPath, '/', true);
            // index.vue 按页面语义稳定归档，避免结果迭代顺序导致列表页和表单页的快照路径互换
            String contentPath = "index".equals(name) && ObjectUtils.equalsAny(parentDir, "form", "detail")
                    ? ext + '/' + parentDir + '/' + name : ext + '/' + name;
            // ERP 多个子表的 form/index.vue 仍可能撞名，继续补充祖父目录区分
            if (usedContentPaths.contains(contentPath)) {
                String grandParentDir = StrUtil.subAfter(StrUtil.subBefore(parentPath, '/' + parentDir, true), '/', true);
                contentPath = ext + '/' + grandParentDir + '/' + parentDir + '/' + name;
                for (int i = 2; usedContentPaths.contains(contentPath); i++) {
                    contentPath = ext + '/' + grandParentDir + '/' + parentDir + '/' + name + '-' + i;
                }
            }
            usedContentPaths.add(contentPath);
            asserts.add(MapUtil.<String, String>builder().put("filePath", filePath)
                    .put("contentPath", contentPath).build());
            FileUtil.writeUtf8String(fileContent, basePath + "/" + contentPath);
        });
        // 写入 assert.json 文件
        FileUtil.writeUtf8String(JsonUtils.toJsonPrettyString(asserts), basePath + "/assert.json");
    }

}
