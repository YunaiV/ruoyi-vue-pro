package cn.iocoder.yudao.module.exam.controller.admin.question;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.*;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.QUESTION_IMPORT_FILE_INVALID;

@Tag(name = "管理后台 - EXAM 考试试题")
@RestController
@RequestMapping("/exam/question")
@Validated
@Slf4j
public class ExamQuestionController {

    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @PostMapping("/create")
    @Operation(summary = "新增试题")
    @PreAuthorize("@ss.hasPermission('exam:question:create')")
    public CommonResult<Long> createQuestion(@Valid @RequestBody ExamQuestionSaveReqVO createReqVO) {
        return success(questionService.createQuestion(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新试题")
    @PreAuthorize("@ss.hasPermission('exam:question:update')")
    public CommonResult<Boolean> updateQuestion(@Valid @RequestBody ExamQuestionSaveReqVO updateReqVO) {
        questionService.updateQuestion(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status-list")
    @Operation(summary = "批量更新试题状态")
    @PreAuthorize("@ss.hasPermission('exam:question:update')")
    public CommonResult<Boolean> updateQuestionStatusList(@Valid @RequestBody ExamQuestionUpdateStatusReqVO reqVO) {
        questionService.updateQuestionStatusList(reqVO.getIds(), reqVO.getStatus());
        return success(true);
    }

    @PutMapping("/update-bank-list")
    @Operation(summary = "批量移动试题到其它题库")
    @PreAuthorize("@ss.hasPermission('exam:question:update')")
    public CommonResult<Boolean> updateQuestionBankList(@Valid @RequestBody ExamQuestionUpdateBankReqVO updateReqVO) {
        questionService.updateQuestionBankList(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除试题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:question:delete')")
    public CommonResult<Boolean> deleteQuestion(@RequestParam("id") Long id) {
        questionService.deleteQuestion(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询试题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:question:query')")
    public CommonResult<ExamQuestionRespVO> getQuestion(@RequestParam("id") Long id) {
        ExamQuestionDO question = questionService.getQuestion(id);
        return success(buildQuestion(question));
    }

    @GetMapping("/get-stat")
    @Operation(summary = "查询试题的使用与作答统计")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:question:query')")
    public CommonResult<ExamQuestionStatRespVO> getQuestionStat(@RequestParam("id") Long id) {
        return success(buildQuestionStat(id));
    }

    @GetMapping("/page")
    @Operation(summary = "查询试题分页")
    @PreAuthorize("@ss.hasPermission('exam:question:query')")
    public CommonResult<PageResult<ExamQuestionRespVO>> getQuestionPage(@Valid ExamQuestionPageReqVO pageReqVO) {
        PageResult<ExamQuestionDO> pageResult = questionService.getQuestionPage(pageReqVO);
        return success(new PageResult<>(buildQuestionSimpleList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出试题 Excel")
    @PreAuthorize("@ss.hasPermission('exam:question:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportQuestionExcel(@Valid ExamQuestionPageReqVO pageReqVO,
                                    HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ExamQuestionDO> list = questionService.getQuestionPage(pageReqVO).getList();
        ExcelUtils.write(response, "试题.xls", "数据", ExamQuestionRespVO.class, buildQuestionSimpleList(list));
    }

    // ========== 导入 ==========

    @PostMapping("/parse-text")
    @Operation(summary = "预检文本中的试题", description = "只解析与校验，不写入数据")
    @PreAuthorize("@ss.hasPermission('exam:question:import')")
    @ApiAccessLog(requestEnable = false)
    public CommonResult<ExamQuestionImportRespVO> parseQuestionText(
            @Valid @RequestBody ExamQuestionTextImportReqVO importReqVO) {
        return success(questionService.parseQuestionText(importReqVO));
    }

    @PostMapping("/import-text")
    @Operation(summary = "导入文本中的试题", description = "只导入预检通过的试题")
    @PreAuthorize("@ss.hasPermission('exam:question:import')")
    @ApiAccessLog(requestEnable = false)
    public CommonResult<ExamQuestionImportRespVO> importQuestionText(
            @Valid @RequestBody ExamQuestionTextImportReqVO importReqVO) {
        return success(questionService.importQuestionText(importReqVO));
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "查询试题导入模板")
    @PreAuthorize("@ss.hasPermission('exam:question:import')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "试题导入模板.xls", "试题列表", ExamQuestionImportExcelVO.class,
                questionService.getImportTemplateList());
    }

    @PostMapping("/parse-excel")
    @Operation(summary = "预检 Excel 中的试题", description = "只解析与校验，不写入数据")
    @Parameter(name = "file", description = "Excel 文件", required = true)
    @Parameter(name = "bankId", description = "题库编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:question:import')")
    public CommonResult<ExamQuestionImportRespVO> parseQuestionExcel(@RequestParam("file") MultipartFile file,
                                                                     @RequestParam("bankId") Long bankId) {
        List<ExamQuestionImportExcelVO> rows = readQuestionExcel(file);
        return success(questionService.parseQuestionExcel(bankId, rows));
    }

    @PostMapping("/import")
    @Operation(summary = "导入 Excel 中的试题", description = "只导入预检通过的试题")
    @Parameter(name = "file", description = "Excel 文件", required = true)
    @Parameter(name = "bankId", description = "题库编号", required = true, example = "1024")
    @Parameter(name = "skipDuplicate", description = "是否跳过疑似重复的试题", example = "true")
    @PreAuthorize("@ss.hasPermission('exam:question:import')")
    public CommonResult<ExamQuestionImportRespVO> importExcel(
            @RequestParam("file") MultipartFile file, @RequestParam("bankId") Long bankId,
            @RequestParam(value = "skipDuplicate", required = false, defaultValue = "true") Boolean skipDuplicate) {
        List<ExamQuestionImportExcelVO> rows = readQuestionExcel(file);
        return success(questionService.importQuestionExcel(bankId, rows, skipDuplicate));
    }

    /**
     * 读取 Excel 中的试题行；多读 1 行，交给 Service 判断是否超过上限
     */
    private List<ExamQuestionImportExcelVO> readQuestionExcel(MultipartFile file) {
        try {
            return ExcelUtils.read(file, ExamQuestionImportExcelVO.class, ExamQuestionDO.EXCEL_IMPORT_MAX_COUNT + 1);
        } catch (Exception ex) {
            log.warn("[readQuestionExcel][文件({}) 解析失败]", file.getOriginalFilename(), ex);
            throw exception(QUESTION_IMPORT_FILE_INVALID);
        }
    }

    // ========== AI 生成 ==========

    @GetMapping("/ai-enabled")
    @Operation(summary = "查询 AI 生成是否可用")
    @PreAuthorize("@ss.hasAnyPermissions('exam:question:create', 'exam:question:update', 'exam:question:import')")
    public CommonResult<Boolean> isAiEnabled() {
        return success(questionService.isAiEnabled());
    }

    @PostMapping(value = "/ai-generate-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "AI 出题（流式）", description = "返回极速录题格式的增量文本，不写入数据")
    @PreAuthorize("@ss.hasAnyPermissions('exam:question:create', 'exam:question:import')")
    public Flux<CommonResult<String>> streamAiGenerateQuestions(
            @Valid @RequestBody ExamQuestionAiGenerateReqVO generateReqVO) {
        return questionService.streamAiGenerateQuestions(generateReqVO);
    }

    @PostMapping(value = "/ai-analysis-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "AI 生成答案解析（流式）", description = "返回解析的增量文本，不写入数据")
    @PreAuthorize("@ss.hasAnyPermissions('exam:question:create', 'exam:question:update')")
    public Flux<CommonResult<String>> streamAiGenerateAnalysis(
            @Valid @RequestBody ExamQuestionAiAnalysisReqVO analysisReqVO) {
        return questionService.streamAiGenerateAnalysis(analysisReqVO);
    }

    // ========== VO 拼装 ==========

    private ExamQuestionRespVO buildQuestion(ExamQuestionDO question) {
        if (question == null) {
            return null;
        }
        return buildQuestionList(Collections.singletonList(question)).get(0);
    }

    /**
     * 构建试题列表：包含题干、选项、答案、解析等完整字段
     */
    private List<ExamQuestionRespVO> buildQuestionList(List<ExamQuestionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(convertSet(list, ExamQuestionDO::getBankId));
        Map<Long, ExamCategoryDO> knowledgeMap = categoryService.getCategoryMap(convertSet(list,
                ExamQuestionDO::getKnowledgeId, question -> ObjUtil.defaultIfNull(question.getKnowledgeId(), 0L) > 0));
        return BeanUtils.toBean(list, ExamQuestionRespVO.class, question -> {
            MapUtils.findAndThen(bankMap, question.getBankId(), bank -> question.setBankName(bank.getName()));
            MapUtils.findAndThen(knowledgeMap, question.getKnowledgeId(),
                    knowledge -> question.setKnowledgeName(knowledge.getName()));
            question.setStemText(ExamHtmlUtils.toSummary(question.getStem()))
                    .setAutoMark(ExamQuestionUtils.isAutoMark(question.getType(), question.getScoreRule()));
        });
    }

    /**
     * 构建试题精简列表：用于分页与导出，不返回题干、选项、答案、解析等大字段
     */
    private List<ExamQuestionRespVO> buildQuestionSimpleList(List<ExamQuestionDO> list) {
        List<ExamQuestionRespVO> result = buildQuestionList(list);
        result.forEach(question -> question.setStem(null).setOptions(null).setStandardAnswer(null).setAnalysis(null));
        return result;
    }

    /**
     * 构建试题的使用与作答统计：汇总引用试卷数、判分结果数与答错人数
     */
    private ExamQuestionStatRespVO buildQuestionStat(Long id) {
        // 1. 查询统计数据
        Long paperCount = paperService.getPaperCountByQuestionId(id);
        Map<Integer, Long> resultCountMap = answerService.getAnswerQuestionResultCountMapByQuestionId(id);
        Long wrongUserCount = userQuestionService.getWrongUserCountByQuestionId(id);

        // 2. 拼接数据
        Long rightCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.RIGHT.getResult(), 0L);
        Long partialCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.PARTIAL.getResult(), 0L);
        Long wrongCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.WRONG.getResult(), 0L);
        return new ExamQuestionStatRespVO().setPaperCount(paperCount)
                .setAnswerCount(rightCount + partialCount + wrongCount)
                .setRightCount(rightCount).setPartialCount(partialCount).setWrongUserCount(wrongUserCount);
    }

}
