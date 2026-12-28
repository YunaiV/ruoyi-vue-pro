package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyBackupBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyQuestionBuildReqBO;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import jakarta.annotation.Resource;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.metadata.data.ReadCellData;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;

/**
 * 问卷导入导出 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyImportExportServiceImpl implements SurveyImportExportService {

    // TODO @AI：注释；
    private static final int MAX_JSON_BYTES = 5 * 1024 * 1024;
    private static final int MAX_EXCEL_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EXCEL_ROW_COUNT = 200;

    // TODO @AI：注释；
    private static final int TITLE_MAX_LENGTH = 200;
    private static final int DESCRIPTION_MAX_LENGTH = 1000;
    private static final int TAG_MAX_LENGTH = 20;
    private static final int MAX_TAG_COUNT = 5;

    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyPermissionService permissionService;

    // TODO @AI：一次性读把，我们不要这么墨迹；对齐项目的风格；这 agents md 记录下，我们一般使用标准的读取，不用搞这些；除非我强调了；
    /**
     * 题目导入监听器，保留行号用于逐行报错
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    @Getter
    private static class QuestionImportListener implements ReadListener<SurveyQuestionImportExcelVO> {

        private final int maxRowCount;

        /**
         * 数据行，Key 为 Excel 中的行号，从 1 开始
         */
        private final Map<Integer, SurveyQuestionImportExcelVO> rows = new LinkedHashMap<>();
        /**
         * 表头是否正确
         */
        private boolean headValid;
        /**
         * 是否超过行数上限
         */
        private boolean exceeded;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> headMap, AnalysisContext context) {
            Set<String> names = new HashSet<>();
            headMap.values().forEach(cell -> names.add(cell.getStringValue()));
            headValid = names.contains("题型") && names.contains("题目标题");
        }

        @Override
        public void invoke(SurveyQuestionImportExcelVO data, AnalysisContext context) {
            if (rows.size() >= maxRowCount) {
                exceeded = true;
                return;
            }
            rows.put(context.readRowHolder().getRowIndex() + 1, data);
        }

        @Override
        public boolean hasNext(AnalysisContext context) {
            return !exceeded;
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
        }

    }

    // ========== JSON 备份 ==========

    @Override
    public SurveyBackupBO getBackup(Long userId, Long id) {
        // TODO @AI：这块关注下；感觉哟有点过度了
        SurveyDO survey = permissionService.validatePermission(id, userId, SurveyPermissionLevelEnum.WRITE);
        return new SurveyBackupBO().setFormat(SurveyBackupBO.FORMAT).setFormatVersion(SurveyBackupBO.FORMAT_VERSION)
                .setExportedAt(LocalDateTimeUtil.format(LocalDateTime.now(), DatePattern.NORM_DATETIME_PATTERN))
                .setSurvey(buildBackupSurvey(survey)).setContent(survey.getContent())
                .setCollect(SurveySettingUtils.buildPortableCollect(survey.getCollect())).setChannels(survey.getChannels());
    }

    /**
     * 构建备份的基础信息
     */
    private static SurveyBackupBO.Info buildBackupSurvey(SurveyDO survey) {
        // TODO @AI：这块关注下；感觉哟有点过度了
        return new SurveyBackupBO.Info().setTitle(survey.getTitle())
                .setDescription(survey.getDescription()).setTags(survey.getTags())
                .setAnonymous(survey.getAnonymous()).setAccessMode(survey.getAccessMode())
                .setTargetScope(survey.getTargetScope()).setPerTargetLimit(survey.getPerTargetLimit())
                .setStartTime(survey.getStartTime()).setEndTime(survey.getEndTime())
                .setMaxAnswerCount(survey.getMaxAnswerCount());
    }

    // TODO @AI：这个功能，存疑？！
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long importBackup(Long userId, MultipartFile file, Long groupId) {
        // 1. 解析信封
        SurveyBackupBO backup = parseBackup(readFile(file, ".json", MAX_JSON_BYTES));
        try {
            // 2. 创建草稿，内容与收集设置在创建时清洗
            return surveyService.createSurvey(userId, buildImportSurvey(backup).setGroupId(groupId));
        } catch (NullPointerException | ClassCastException | IllegalArgumentException ex) {
            log.warn("[importBackup][用户({}) 导入的备份结构不正确]", userId, ex);
            throw exception(IMPORT_FILE_INVALID, "内容结构不正确");
        }
    }

    // TODO @AI：这个功能，存疑？！
    /**
     * 解析问卷备份，并校验格式
     */
    private static SurveyBackupBO parseBackup(byte[] bytes) {
        SurveyBackupBO backup;
        try {
            backup = JsonUtils.parseObject(bytes, SurveyBackupBO.class);
        } catch (RuntimeException ex) {
            throw exception(IMPORT_FILE_INVALID, "不是有效的问卷备份");
        }
        if (backup == null || ObjUtil.notEqual(backup.getFormat(), SurveyBackupBO.FORMAT)) {
            throw exception(IMPORT_FILE_INVALID, "不是有效的问卷备份");
        }
        if (ObjUtil.notEqual(backup.getFormatVersion(), SurveyBackupBO.FORMAT_VERSION)) {
            throw exception(IMPORT_FILE_INVALID, "不支持该备份版本");
        }
        if (backup.getSurvey() == null || StrUtil.isBlank(backup.getSurvey().getTitle()) || backup.getContent() == null) {
            throw exception(IMPORT_FILE_INVALID, "缺少问卷标题或内容");
        }
        return backup;
    }

    // TODO @AI：这个功能，存疑？！
    /**
     * 构建导入的问卷；不合法的投放条件恢复默认，由发布检查再次把关
     */
    private static SurveyDO buildImportSurvey(SurveyBackupBO backup) {
        SurveyBackupBO.Info source = backup.getSurvey();
        Integer accessMode = ArrayUtil.contains(SurveyAccessModeEnum.ARRAYS, source.getAccessMode())
                ? source.getAccessMode() : SurveyAccessModeEnum.PUBLIC.getMode();
        Integer targetScope = null;
        if (SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode)) {
            targetScope = SurveyTargetScopeEnum.SPECIFIED.getScope().equals(source.getTargetScope())
                    ? SurveyTargetScopeEnum.SPECIFIED.getScope() : SurveyTargetScopeEnum.ALL.getScope();
        }
        boolean timeValid = source.getStartTime() == null || source.getEndTime() == null
                || source.getStartTime().isBefore(source.getEndTime());
        Set<String> tags = new LinkedHashSet<>();
        for (String tag : CollUtil.emptyIfNull(source.getTags())) {
            String value = StrUtil.subPre(StrUtil.trimToEmpty(tag).replace(StrUtil.COMMA, ""), TAG_MAX_LENGTH);
            if (!value.isEmpty() && tags.size() < MAX_TAG_COUNT) {
                tags.add(value);
            }
        }
        return new SurveyDO().setTitle(StrUtil.subPre(source.getTitle(), TITLE_MAX_LENGTH))
                .setDescription(StrUtil.subPre(source.getDescription(), DESCRIPTION_MAX_LENGTH))
                .setTags(new ArrayList<>(tags)).setAnonymous(source.getAnonymous())
                .setAccessMode(accessMode).setTargetScope(targetScope)
                .setPerTargetLimit(positiveOrNull(source.getPerTargetLimit()))
                .setMaxAnswerCount(positiveOrNull(source.getMaxAnswerCount()))
                .setStartTime(timeValid ? source.getStartTime() : null).setEndTime(timeValid ? source.getEndTime() : null)
                .setContent(backup.getContent()).setCollect(backup.getCollect())
                .setChannels(SurveySettingUtils.cleanChannels(backup.getChannels()));
    }

    // TODO @AI：是不是全局有方法覆盖了；
    /**
     * 非正数转为空，表示不限制
     */
    private static Integer positiveOrNull(Integer value) {
        return value != null && value > 0 ? value : null;
    }

    // TODO @AI：这个功能，存疑？！
    /**
     * 读取上传文件，并校验后缀与大小
     */
    private static byte[] readFile(MultipartFile file, String suffix, int maxBytes) {
        if (file.isEmpty() || !StrUtil.endWithIgnoreCase(file.getOriginalFilename(), suffix)) {
            throw exception(IMPORT_FILE_INVALID, "请上传 " + suffix + " 文件");
        }
        if (file.getSize() > maxBytes) {
            throw exception(IMPORT_FILE_INVALID, "不能超过 " + maxBytes / 1024 / 1024 + " MB");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw exception(IMPORT_FILE_INVALID, "读取失败，请重新上传");
        }
    }

    // ========== Excel 题目 ==========

    @Override
    public List<SurveyQuestionImportExcelVO> getQuestionImportTemplateList() {
        return Arrays.asList(
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.RADIO.getName())
                        .setTitle("您对本次服务是否满意？").setRequired("是").setOptions("非常满意\n满意\n一般\n不满意"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.SCALE.getName())
                        .setTitle("请为整体体验打分").setRequired("是").setMin("1").setMax("5"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.MATRIX_RADIO.getName())
                        .setTitle("请评价以下方面").setRequired("否").setOptions("好\n一般\n差").setRows("服务态度\n响应速度"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.INPUT_TEXTAREA.getName())
                        .setTitle("您还有哪些建议？").setDescription("选填").setRequired("否"));
    }

    // TODO @AI：导入的风格，是不是对齐噢；
    @Override
    public SurveyQuestionImportRespVO importQuestionList(Long userId, Long id, MultipartFile file) {
        // 1. 校验
        permissionService.validatePermission(id, userId, SurveyPermissionLevelEnum.WRITE);
        byte[] bytes = readFile(file, ".xlsx", MAX_EXCEL_BYTES);
        // 2. 读取第一个工作表
        QuestionImportListener listener = new QuestionImportListener(MAX_EXCEL_ROW_COUNT);
        try {
            // 指定类型，避免非 xlsx 内容被识别为 CSV
            FesodSheet.read(new ByteArrayInputStream(bytes), SurveyQuestionImportExcelVO.class, listener)
                    .excelType(ExcelTypeEnum.XLSX).sheet(0).doRead();
        } catch (RuntimeException ex) {
            log.warn("[importQuestionList][用户({}) 问卷({}) 解析 Excel 失败]", userId, id, ex);
            throw exception(IMPORT_FILE_INVALID, "无法解析，请使用下载的模板填写");
        }
        if (!listener.isHeadValid()) {
            throw exception(IMPORT_FILE_INVALID, "表头不正确，请使用下载的模板填写");
        }
        if (listener.isExceeded()) {
            throw exception(IMPORT_FILE_INVALID, "单次最多导入 " + MAX_EXCEL_ROW_COUNT + " 行");
        }
        if (listener.getRows().isEmpty()) {
            throw exception(IMPORT_FILE_INVALID, "没有可导入的题目");
        }
        // 3. 逐行转换
        List<SurveyQuestion> questions = new ArrayList<>();
        List<SurveyQuestionImportRespVO.RowError> errors = new ArrayList<>();
        listener.getRows().forEach((rowNo, row) -> {
            try {
                questions.add(SurveyContentUtils.buildQuestion(buildQuestionDraft(row)));
            } catch (IllegalArgumentException ex) {
                errors.add(new SurveyQuestionImportRespVO.RowError().setRow(rowNo).setMessage(ex.getMessage()));
            }
        });
        return new SurveyQuestionImportRespVO().setQuestions(questions).setErrors(errors);
    }

    /**
     * 根据 Excel 行构建题目内容
     */
    // TODO @AI：里面的一些，是不是已经覆盖了，枚举值这些；
    private static SurveyQuestionBuildReqBO buildQuestionDraft(SurveyQuestionImportExcelVO row) {
        String typeName = StrUtil.trimToEmpty(row.getTypeName());
        SurveyQuestionTypeEnum type = CollUtil.findOne(SurveyContentUtils.QUESTION_BUILD_TYPES,
                item -> item.getName().equals(typeName));
        if (type == null) {
            throw new IllegalArgumentException(typeName.isEmpty() ? "题型不能为空" : "题型不支持：" + typeName);
        }
        String required = StrUtil.trimToEmpty(row.getRequired());
        if (!required.isEmpty() && !"是".equals(required) && !"否".equals(required)) {
            throw new IllegalArgumentException("是否必填只能为「是」或「否」");
        }
        return new SurveyQuestionBuildReqBO().setType(type.getType()).setTitle(row.getTitle())
                .setDescription(row.getDescription()).setRequired("是".equals(required))
                .setOptions(StrUtil.splitTrim(row.getOptions(), '\n')).setRows(StrUtil.splitTrim(row.getRows(), '\n'))
                .setMin(parseNumber(row.getMin(), "最小值")).setMax(parseNumber(row.getMax(), "最大值"));
    }

    /**
     * 解析数字，空白时返回空
     */
    // TODO @AI：全局是不是覆盖了。。。
    private static BigDecimal parseNumber(String text, String name) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(name + "必须是数字");
        }
    }

}
