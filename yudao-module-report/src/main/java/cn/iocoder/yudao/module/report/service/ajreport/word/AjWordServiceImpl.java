package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.word.AjWordMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONReader;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ Word 报表 Service 实现类
 *
 * 芋道新增（AJ-Report 没有 Word 报表），保存、删除、复制同 {@link cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelServiceImpl}，差异：
 * 1. 保存另校验报表编号：报表删除后同编码重建时，拒绝旧设计器的保存（新内容的版本号也从 0 开始，只靠版本号区分不了）
 * 2. 删除报表时，{@link cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl#deleteReport(Long)}
 *    先按编号锁定待删的报表行，再调用本类删除内容，与保存同序，并发的首次保存不会在报表删除后留下内容
 * 3. content 是 Univer 文档快照（IDocumentData），只按严格 JSON（浏览器 JSON.parse 能解析）校验是一个对象，不解读内部结构，原样存取；
 *    setParam 同 Excel 宽松解析
 *
 * @author 芋道源码
 */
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
     * 严格 JSON 的解析器工厂：Jackson 默认不接受单引号、不带引号的键、注释、尾逗号、NaN 等非标准写法
     */
    private static final JsonFactory STRICT_JSON_FACTORY = new JsonFactory();

    @Resource
    private AjWordMapper wordMapper;

    @Resource
    private AjReportService reportService;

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
        if (report == null) {
            throw exception(AJ_WORD_REPORT_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(AjReportTypeEnum.WORD.getType(), report.getType())) {
            throw exception(AJ_WORD_REPORT_TYPE_INVALID, reportCode);
        }
        if (ObjUtil.notEqual(report.getId(), reportId)) { // 打开设计器后，报表被删除并同编码重建
            throw exception(AJ_DATA_VERSION_CONFLICT);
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
        try {
            // 1. 顶层必须是对象；JSON 的 null 按没有参数处理。同 fastjson 1.x API 的宽松解析，键可以不带引号、可以用单引号
            Object parsed = JSON.parse(setParam, JSONReader.Feature.AllowUnQuotedFieldNames);
            if (parsed == null) {
                return;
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
        } catch (JSONException ex) {
            throw exception(AJ_WORD_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}
