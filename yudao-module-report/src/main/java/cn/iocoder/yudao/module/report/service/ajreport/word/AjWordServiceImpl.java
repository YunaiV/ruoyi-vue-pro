package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.word.AjWordMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjDashboardImageUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocxImporter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordDocxWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordPdfWriter;
import cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordSnapshotFiller;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.word.bo.AjWordExportBO;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ Word 报表 Service 实现类
 *
 * 芋道新增（AJ-Report 没有 Word 报表），保存、删除、复制同 {@link cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelServiceImpl}，差异：
 * 1. 保存另校验报表编号（Excel 现已同样校验）：报表删除后同编码重建时，拒绝旧设计器的保存（新内容的版本号也从 0 开始，只靠版本号区分不了）
 * 2. 删除报表时，{@link cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl#deleteReport(Long)}
 *    先按编号锁定待删的报表行，再调用本类删除内容，与保存同序，并发的首次保存不会在报表删除后留下内容
 * 3. content 是 Univer 文档快照（IDocumentData），只按严格 JSON（浏览器 JSON.parse 能解析）校验是一个对象，不解读内部结构，原样存取；
 *    setParam 同 Excel 宽松解析
 * 4. 预览、导出（含匿名分享）用同一份填好数据的快照：预览返回它，导出把它写成 docx，见 {@link AjWordSnapshotFiller}、{@link AjWordDocxWriter}。
 *    数据集只取文档引用、且 set_codes 登记过的（Excel 只在匿名分享时限定）；查询参数为库里保存的，请求带了的按数据集、参数覆盖，
 *    预览、导出相同（Excel 导出不用库里保存的）
 *    为什么不对齐？Word 的导出要与预览一致；后台与匿名分享按同一范围取数
 * 5. 导入 docx 用 POI 转成快照，另返回不保留、降级的元素清单，见 {@link AjWordDocxImporter}；只做转换，不保存
 * 6. 打印（含匿名分享）用同一份填好数据的快照排版成 PDF，见 {@link AjWordPdfWriter}；取数同导出。
 *    中文字体同 Excel 导出 PDF（yudao.report.ajreport.excel.pdf-font-path，没有时探测系统字体）
 *
 * @author 芋道源码
 */
@Slf4j
@Service
@Validated
public class AjWordServiceImpl implements AjWordService {

    /**
     * 保存时查询参数的长度上限：set_param 列长度
     */
    static final int SET_PARAM_MAX_LENGTH = 1024;
    /**
     * 文档内容的上限：content 列的容量，MySQL mediumtext 16777215 字节
     */
    static final int CONTENT_MAX_BYTES = 16_777_215;
    /**
     * docx 的文件类型，同 AjExcelServiceImpl 的 DOCX_CONTENT_TYPE
     * （Tika 的 MediaType 只有 zip、xml 等通用类型，没有 docx 的常量；报表模块也不依赖 Tika）
     */
    static final String DOCX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    /**
     * PDF 的文件类型：打印时浏览器直接打开（inline），不下载
     */
    static final String PDF_CONTENT_TYPE = "application/pdf";

    /**
     * 严格 JSON 的解析器工厂：Jackson 默认不接受单引号、不带引号的键、注释、尾逗号、NaN 等非标准写法
     */
    private static final JsonFactory STRICT_JSON_FACTORY = new JsonFactory();

    @Resource
    private AjWordMapper wordMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;
    @Resource
    private AjReportProperties properties;

    /**
     * 系统中文字体探测，可替换（测试用），同 AjExcelServiceImpl
     */
    private AjPdfSystemFontFinder fontFinder = AjPdfSystemFontFinder.defaultFinder();

    public void setFontFinder(AjPdfSystemFontFinder fontFinder) {
        this.fontFinder = fontFinder;
    }

    @Override
    public AjWordDO getWord(String reportCode) {
        return StrUtil.isBlank(reportCode) ? null : wordMapper.selectByReportCode(reportCode);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_WORD_TYPE, subType = AJ_WORD_SAVE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_WORD_SAVE_SUCCESS)
    public Integer saveWord(AjWordSaveReqVO reqVO) {
        // 1.1 校验长度：报表编码、数据集编码由 VO 校验
        validateSaveLength(reqVO);
        // 1.2 校验报表存在、是 Word、编号一致：锁定报表行，同一报表的保存串行执行，没有唯一索引也只会有一条未删除的 Word 内容
        String reportCode = reqVO.getReportCode();
        AjReportDO report = validateWordReport(reportCode, reqVO.getReportId(), reportService.getReportByCodeForUpdate(reportCode));
        // 1.3 校验内容、查询参数
        validateContent(reqVO.getContent());
        if (StrUtil.isNotBlank(reqVO.getSetParam())) {
            validateSetParam(reqVO.getSetParam());
        }

        // 2. 新增或更新 Word 内容
        AjWordDO exists = wordMapper.selectByReportCode(reportCode);
        Long id = exists == null ? createWord(reportCode, reqVO) : updateWord(exists, reqVO);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return wordMapper.selectById(id).getVersion();
    }

    /**
     * 首次保存：插入 Word 内容
     *
     * @return 编号
     */
    private Long createWord(String reportCode, AjWordSaveReqVO reqVO) {
        if (reqVO.getVersion() != null) { // 打开设计器后，原内容被删除（如报表删除后同编码重建）
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjWordDO word = BeanUtils.toBean(reqVO, AjWordDO.class, o -> o.setReportCode(reportCode).setVersion(null));
        wordMapper.insert(word);
        return word.getId();
    }

    /**
     * 再次保存：更新 Word 内容，带乐观锁，版本号不一致时不更新；null 的字段不更新
     *
     * @return 编号
     */
    private Long updateWord(AjWordDO exists, AjWordSaveReqVO reqVO) {
        if (reqVO.getVersion() == null) { // 打开设计器时还没有内容，期间已被别人首次保存
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        AjWordDO updateObj = BeanUtils.toBean(reqVO, AjWordDO.class, o -> o.setId(exists.getId()).setReportCode(null));
        if (wordMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return exists.getId();
    }

    @Override
    public void deleteWordByReportCode(String reportCode) {
        wordMapper.deleteByReportCode(reportCode);
    }

    @Override
    public void copyWord(String sourceReportCode, String targetReportCode) {
        AjWordDO word = wordMapper.selectByReportCode(sourceReportCode);
        if (word == null) {
            return;
        }
        AjWordDO copy = BeanUtils.toBean(word, AjWordDO.class, o -> o.setId(null).setVersion(null)
                .setReportCode(targetReportCode));
        copy.clean();
        wordMapper.insert(copy);
    }

    @Override
    public AjWordRespVO previewWord(AjWordPreviewReqVO reqVO) {
        return buildPreviewRespVO(expand(reqVO.getReportCode(), reqVO.getSetParam()));
    }

    @Override
    @LogRecord(type = AJ_WORD_TYPE, subType = AJ_WORD_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_WORD_EXPORT_SUCCESS)
    public AjWordExportBO exportWord(AjWordPreviewReqVO reqVO) {
        // 1. 按库里保存的文档重新取数、填数，同预览
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam());
        // 2. 写成 docx
        AjWordExportBO file = export(expanded);
        // 3. 记录操作日志：业务编号为报表编号
        LogRecordContext.putVariable("report", expanded.getReport());
        return file;
    }

    @Override
    @LogRecord(type = AJ_WORD_TYPE, subType = AJ_WORD_PRINT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_WORD_PRINT_SUCCESS)
    public AjWordExportBO printWord(AjWordPreviewReqVO reqVO) {
        // 1. 按库里保存的文档重新取数、填数，同预览、导出
        Expanded expanded = expand(reqVO.getReportCode(), reqVO.getSetParam());
        // 2. 排版成 PDF
        AjWordExportBO file = print(expanded);
        // 3. 记录操作日志：业务编号为报表编号
        LogRecordContext.putVariable("report", expanded.getReport());
        return file;
    }

    @Override
    public AjWordImportRespVO importWord(byte[] content, String fileName) {
        // 1. 校验文件非空；文件大小由宿主的上传配置限制，docx 里可能有不导入的部件，不按快照容量拦文件本身
        if (content == null || content.length == 0) {
            throw exception(AJ_PARAM_REQUIRED, "Word 文件");
        }
        // 2. 用 POI 把 docx 转成 Univer 文档快照；格式不对时提示原因，结构损坏时统一提示，原因只记日志
        AjWordDocxImporter.Result result;
        try {
            result = AjWordDocxImporter.read(content, StrUtil.isBlank(fileName) ? null : FileNameUtil.mainName(fileName));
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[importWord][docx 解析失败]", ex);
            throw exception(AJ_WORD_IMPORT_FAILED, "不是有效的 docx 文件，或内容无法解析");
        }
        // 3. 转出的快照超过内容列的容量时保存不了（图片转成文本后会比文件大）：导入时就提示，不等到编辑完保存才报
        String snapshot = result.getSnapshot().toJSONString();
        int bytes = snapshot.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_WORD_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
        return new AjWordImportRespVO().setContent(snapshot)
                .setWarnings(BeanUtils.toBean(result.getWarnings(), AjWordImportRespVO.Warning.class));
    }

    @Override
    public AjWordRespVO previewWordForShare(String reportCode, String setParam) {
        // 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        return buildPreviewRespVO(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam)));
    }

    @Override
    public AjWordExportBO exportWordForShare(String reportCode, String setParam) {
        // 取数按匿名分享；写 docx 不取数，在匿名分享取数之外执行
        return export(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam)));
    }

    @Override
    public AjWordExportBO printWordForShare(String reportCode, String setParam) {
        // 取数同匿名导出；排版不取数，在匿名分享取数之外执行
        return print(AjShareSecurityUtils.executeAsShare(() -> expand(reportCode, setParam)));
    }

    /**
     * 填好数据的报表
     */
    @Getter
    @AllArgsConstructor
    private static final class Expanded {

        /**
         * 库里保存的 Word 内容
         */
        private final AjWordDO word;
        /**
         * 报表目录
         */
        private final AjReportDO report;
        /**
         * 填好数据的文档快照
         */
        private final JSONObject snapshot;
        /**
         * 本次实际使用的查询参数 JSON
         */
        private final String setParam;

    }

    /**
     * 读取库里保存的文档，把数据集数据填进去，见类注释的差异 4
     *
     * @param reportCode      报表编码；匿名分享取自分享记录
     * @param requestSetParam 请求的查询参数，可为空
     */
    private Expanded expand(String reportCode, String requestSetParam) {
        // 1. 校验报表、内容存在
        AjReportDO report = validateWordReport(reportCode, reportService.getReportByCode(reportCode));
        AjWordDO word = wordMapper.selectByReportCode(reportCode);
        if (word == null || StrUtil.isBlank(word.getContent())) {
            throw exception(AJ_WORD_CONTENT_NOT_EXISTS);
        }
        // 2. 查询参数：库里保存的，请求带了的按数据集、参数覆盖
        JSONObject setParam = mergeSetParam(parseSetParam(word.getSetParam()), parseSetParam(requestSetParam));
        JSONObject snapshot = parseSnapshot(word.getContent());
        // 3. 取数：文档引用、且 set_codes 登记过的数据集，每个只取一次；没登记的占位符保持原样
        Set<String> allowSetCodes = new HashSet<>(CollUtil.emptyIfNull(word.getSetCodes()));
        Map<String, List<JSONObject>> data = new HashMap<>();
        for (String setCode : AjWordSnapshotFiller.collectSetCodes(snapshot)) {
            if (!allowSetCodes.contains(setCode)) {
                continue;
            }
            Map<String, Object> contextData = setParam == null ? null : new HashMap<>();
            if (setParam != null && setParam.get(setCode) instanceof Map) {
                contextData.putAll(setParam.getJSONObject(setCode));
            }
            PageResult<JSONObject> page = dataSetService.getDataSetDataPage(setCode, contextData);
            data.put(setCode, page == null || page.getList() == null ? Collections.emptyList() : page.getList());
        }
        // 4. 填数：明细行循环、内容控件、文字占位符、页眉页脚
        try {
            AjWordSnapshotFiller.fill(snapshot, data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("[expand][报表({}) 填数失败]", reportCode, ex);
            throw exception(AJ_WORD_TEMPLATE_UNSUPPORTED, "文档结构无法识别");
        }
        return new Expanded(word, report, snapshot, setParam == null ? "{}" : setParam.toJSONString());
    }

    /**
     * 组装预览结果：content 为填好数据的快照，setParam 为本次实际使用的查询参数
     */
    private static AjWordRespVO buildPreviewRespVO(Expanded expanded) {
        return BeanUtils.toBean(expanded.getWord(), AjWordRespVO.class, respVO -> respVO
                .setReportId(expanded.getReport().getId()).setReportName(expanded.getReport().getName())
                .setReportType(expanded.getReport().getType()).setSetParam(expanded.getSetParam())
                .setContent(expanded.getSnapshot().toJSONString()));
    }

    /**
     * 把填好数据的快照写成 docx，文件名为报表编码；插入的图片除嵌入的外，只读宿主文件服务登记过的文件（同 Excel 导出）
     */
    private static AjWordExportBO export(Expanded expanded) {
        try {
            byte[] docx = AjWordDocxWriter.write(expanded.getSnapshot(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES));
            return new AjWordExportBO(expanded.getWord().getReportCode() + ".docx", docx, DOCX_CONTENT_TYPE);
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw exception(AJ_WORD_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 把填好数据的快照排版成 PDF，文件名为报表编码；图片读取同 docx 导出；找不到中文字体时报错（同 Excel 导出 PDF）
     */
    private AjWordExportBO print(Expanded expanded) {
        try {
            String fontPath = properties.getExcel() != null ? properties.getExcel().getPdfFontPath() : null;
            byte[] pdf = AjWordPdfWriter.write(expanded.getSnapshot(), url -> AjDashboardImageUtils.read(url, CONTENT_MAX_BYTES),
                    fontPath, fontFinder);
            return new AjWordExportBO(expanded.getWord().getReportCode() + ".pdf", pdf, PDF_CONTENT_TYPE);
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("[print][报表({}) 排版 PDF 失败]", expanded.getWord().getReportCode(), ex);
            throw exception(AJ_WORD_EXPORT_FAILED, ex.getMessage());
        }
    }

    /**
     * 库里保存的文档快照
     */
    private static JSONObject parseSnapshot(String content) {
        try {
            JSONObject snapshot = JSON.parseObject(content);
            if (snapshot == null) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
            return snapshot;
        } catch (JSONException ex) {
            throw exception(AJ_WORD_JSON_INVALID);
        }
    }

    /**
     * 合并查询参数：overrides 里的数据集参数逐个覆盖 base 里的；都为空时返回 null（按没有查询参数取数，同 Excel）
     */
    private static JSONObject mergeSetParam(JSONObject base, JSONObject overrides) {
        // 1. 只有一方时直接用它
        if (base == null || overrides == null) {
            return base != null ? base : overrides;
        }
        // 2. 按数据集合并：请求里的数据集参数逐个覆盖保存的，没出现的参数沿用保存的
        JSONObject merged = new JSONObject(base);
        for (Map.Entry<String, Object> entry : overrides.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            JSONObject params = new JSONObject();
            if (merged.get(entry.getKey()) instanceof Map) {
                params.putAll(merged.getJSONObject(entry.getKey()));
            }
            params.putAll(overrides.getJSONObject(entry.getKey()));
            merged.put(entry.getKey(), params);
        }
        return merged;
    }

    /**
     * 校验保存的内容非空、查询参数和内容不超过列长度
     */
    private static void validateSaveLength(AjWordSaveReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getContent())) {
            throw exception(AJ_PARAM_REQUIRED, "报表内容");
        }
        if (reqVO.getSetParam() != null && reqVO.getSetParam().length() > SET_PARAM_MAX_LENGTH) {
            throw exception(AJ_PARAM_TOO_LONG, "数据集查询参数", SET_PARAM_MAX_LENGTH);
        }
        int bytes = reqVO.getContent().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CONTENT_MAX_BYTES) {
            throw exception(AJ_WORD_JSON_TOO_LARGE, bytes, CONTENT_MAX_BYTES);
        }
    }

    /**
     * 报表目录里必须存在该编码，类型是 Word，且编号与设计器打开时的一致，见类注释的差异 1
     */
    private static AjReportDO validateWordReport(String reportCode, Long reportId, AjReportDO report) {
        validateWordReport(reportCode, report);
        if (ObjUtil.notEqual(report.getId(), reportId)) { // 打开设计器后，报表被删除并同编码重建
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }
        return report;
    }

    /**
     * 报表目录里必须存在该编码，类型是 Word
     */
    private static AjReportDO validateWordReport(String reportCode, AjReportDO report) {
        if (report == null) {
            throw exception(AJ_WORD_REPORT_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(AjReportTypeEnum.WORD.getType(), report.getType())) {
            throw exception(AJ_WORD_REPORT_TYPE_INVALID, reportCode);
        }
        return report;
    }

    /**
     * 内容必须是严格 JSON 的一个对象，其后只能有空白，见类注释的差异 3
     */
    private static void validateContent(String content) {
        try (JsonParser parser = STRICT_JSON_FACTORY.createParser(content)) {
            // 1. 顶层必须是对象，逐个读完其中的值（不建对象树）；未闭合时 Jackson 报错
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
            parser.skipChildren();
            // 2. 对象之后不能再有内容
            if (parser.nextToken() != null) {
                throw exception(AJ_WORD_JSON_INVALID);
            }
        } catch (IOException ex) {
            throw exception(AJ_WORD_JSON_INVALID);
        }
    }

    /**
     * 查询参数：形如 {数据集编码: {参数名: 值}} 的 JSON 对象，解析规则同 Excel
     */
    private static void validateSetParam(String setParam) {
        parseSetParam(setParam);
    }

    /**
     * 解析查询参数，规则同 {@link #validateSetParam(String)}
     *
     * @return 为空、JSON 的 null 时返回 null
     */
    private static JSONObject parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return null;
        }
        try {
            // 1. 顶层必须是对象；JSON 的 null 按没有参数处理。同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
            Object parsed = JSON.parse(setParam, JSONReader.Feature.AllowUnQuotedFieldNames);
            if (parsed == null) {
                return null;
            }
            if (!(parsed instanceof Map)) {
                throw exception(AJ_WORD_SET_PARAM_INVALID, "不是 JSON 对象");
            }
            // 2. 每个数据集的参数也必须是对象
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) parsed).entrySet()) {
                if (entry.getValue() != null && !(entry.getValue() instanceof Map)) {
                    throw exception(AJ_WORD_SET_PARAM_INVALID, "数据集 " + entry.getKey() + " 的参数不是 JSON 对象");
                }
            }
            return parsed instanceof JSONObject ? (JSONObject) parsed : new JSONObject((Map<String, Object>) parsed);
        } catch (JSONException ex) {
            throw exception(AJ_WORD_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}
