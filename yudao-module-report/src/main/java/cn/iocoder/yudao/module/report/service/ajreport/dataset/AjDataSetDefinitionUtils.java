package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;
import lombok.experimental.UtilityClass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * AJ 数据集定义文件的工具类：大屏导入的 dataset.json 与数据集导入文件共用同一个严格读取器
 *
 * 只负责解析，格式错误抛出 {@link IOException}，由调用方映射成各自的错误码
 *
 * @author 芋道源码
 */
@UtilityClass
public class AjDataSetDefinitionUtils {

    /**
     * 数据集定义的读取器：独立于宿主 Web 的 ObjectMapper，不做 XSS 等请求字符串清理，SQL、脚本等文本逐字保留；
     * 类型严格：不做字符串与数字、布尔之间的转换，小数不截断成整数，末尾不能有多余内容
     */
    private static final ObjectReader DATA_SET_JSON_READER = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build().readerFor(new TypeReference<List<AjDataSetDefinitionBO>>() {});

    /**
     * 解析数据集定义：顶层必须是数组，元素是对象，多余的字段忽略
     *
     * @param content 文件内容
     * @return 数据集定义列表；内容为空或只有空白时返回空列表，内容为 JSON 的 null 时返回 null
     * @throws IOException 不是数组、元素不是对象、字段类型不对、末尾有多余内容等格式错误
     */
    public static List<AjDataSetDefinitionBO> parseDataSetDefinitions(byte[] content) throws IOException {
        if (content == null || StrUtil.isBlank(new String(content, StandardCharsets.UTF_8))) {
            return Collections.emptyList();
        }
        try {
            return DATA_SET_JSON_READER.readValue(content);
        } catch (JacksonException ex) {
            // Jackson 3 的解析异常不再是 IOException，这里转回 IOException，保持调用方的错误码映射
            throw new IOException(ex.getMessage(), ex);
        }
    }

}
