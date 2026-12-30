package cn.iocoder.yudao.module.exam.controller.admin.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamPrePublishCheckRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationDisplayStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 考试场次")
@RestController
@RequestMapping("/exam/examination")
@Validated
public class ExamExaminationController {

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamCertificateTemplateService certificateTemplateService;

    @PostMapping("/create")
    @Operation(summary = "新增考试")
    @PreAuthorize("@ss.hasPermission('exam:examination:create')")
    @ApiAccessLog(requestEnable = false) // 请求包含考场口令，不记录日志
    public CommonResult<Long> createExam(@Valid @RequestBody ExamExaminationSaveReqVO createReqVO) {
        return success(examService.createExam(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新考试")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    @ApiAccessLog(requestEnable = false) // 请求包含考场口令，不记录日志
    public CommonResult<Boolean> updateExam(@Valid @RequestBody ExamExaminationSaveReqVO updateReqVO) {
        examService.updateExam(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:delete')")
    public CommonResult<Boolean> deleteExam(@RequestParam("id") Long id) {
        examService.deleteExam(id);
        return success(true);
    }

    @PutMapping("/publish")
    @Operation(summary = "发布考试", description = "按参考范围生成考生名单，返回考生人数")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:publish')")
    public CommonResult<Integer> publishExam(@RequestParam("id") Long id) {
        return success(examService.publishExam(id));
    }

    @GetMapping("/pre-publish-check")
    @Operation(summary = "查询考前体检结果", description = "只读检查，不修改数据；草稿、已发布的考试都可以查询")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:publish')")
    public CommonResult<ExamPrePublishCheckRespVO> getPrePublishCheck(@RequestParam("id") Long id) {
        return success(examService.getPrePublishCheck(id));
    }

    @PutMapping("/withdraw")
    @Operation(summary = "撤回考试", description = "只支持没有考生开考的考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:publish')")
    public CommonResult<Boolean> withdrawExam(@RequestParam("id") Long id) {
        examService.withdrawExam(id);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:create')")
    public CommonResult<Long> copyExam(@RequestParam("id") Long id) {
        return success(examService.copyExam(id));
    }

    @PutMapping("/archive")
    @Operation(summary = "归档考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:publish')")
    public CommonResult<Boolean> archiveExam(@RequestParam("id") Long id) {
        examService.archiveExam(id);
        return success(true);
    }

    @PutMapping("/pause")
    @Operation(summary = "暂停考试", description = "暂停期间锁定作答，且不会自动交卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> pauseExam(@RequestParam("id") Long id) {
        examService.pauseExam(id);
        return success(true);
    }

    @PutMapping("/resume")
    @Operation(summary = "恢复考试", description = "按暂停的时长，顺延答题中答卷的截止时间")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> resumeExam(@RequestParam("id") Long id) {
        examService.resumeExam(id);
        return success(true);
    }

    @PutMapping("/publish-score")
    @Operation(summary = "公布成绩", description = "只支持手动公布成绩的考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:publish')")
    public CommonResult<Boolean> publishExamScore(@RequestParam("id") Long id) {
        examService.publishExamScore(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询考试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamExaminationRespVO> getExam(@RequestParam("id") Long id) {
        ExamExaminationDO exam = examService.getExam(id);
        return success(buildExam(exam));
    }

    @GetMapping("/page")
    @Operation(summary = "查询考试分页")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<PageResult<ExamExaminationRespVO>> getExamPage(@Valid ExamExaminationPageReqVO pageReqVO) {
        PageResult<ExamExaminationDO> pageResult = examService.getExamPage(pageReqVO);
        return success(new PageResult<>(buildExamList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询考试精简列表", description = "只包含已发布、已归档的考试，主要用于前端下拉")
    public CommonResult<List<ExamExaminationRespVO>> getSimpleExamList() {
        List<ExamExaminationDO> exams = examService.getPublishedExamList();
        return success(convertList(exams, exam -> new ExamExaminationRespVO()
                .setId(exam.getId()).setName(exam.getName()).setStatus(exam.getStatus())
                .setCertificateTemplateId(exam.getCertificateTemplateId())));
    }

    // ========== VO 拼装 ==========

    private ExamExaminationRespVO buildExam(ExamExaminationDO exam) {
        if (exam == null) {
            return null;
        }
        return buildExamList(Collections.singletonList(exam)).get(0);
    }

    private List<ExamExaminationRespVO> buildExamList(List<ExamExaminationDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询关联数据
        Set<Long> examinationIds = convertSet(list, ExamExaminationDO::getId);
        Map<Long, ExamCategoryDO> categoryMap = categoryService.getCategoryMap(
                convertSet(list, ExamExaminationDO::getCategoryId));
        Map<Long, ExamPaperDO> paperMap = paperService.getPaperMap(convertSet(list, ExamExaminationDO::getPaperId));
        Map<Long, ExamCertificateTemplateDO> templateMap = certificateTemplateService.getCertificateTemplateMap(
                convertSet(list, ExamExaminationDO::getCertificateTemplateId));
        Map<Long, Long> candidateCountMap = candidateService.getCandidateCountMapByExaminationIds(examinationIds);
        Map<Long, Map<Integer, Long>> answerCountMap = answerService.getAnswerCountMapByExaminationIds(examinationIds);

        // 2. 拼接数据
        LocalDateTime now = LocalDateTime.now();
        return convertList(list, exam -> {
            ExamExaminationRespVO respVO = BeanUtils.toBean(exam, ExamExaminationRespVO.class);
            MapUtils.findAndThen(categoryMap, exam.getCategoryId(),
                    category -> respVO.setCategoryName(category.getName()));
            MapUtils.findAndThen(paperMap, exam.getPaperId(), paper -> respVO.setPaperName(paper.getName()));
            MapUtils.findAndThen(templateMap, exam.getCertificateTemplateId(),
                    template -> respVO.setCertificateTemplateName(template.getName()));
            Map<Integer, Long> countMap = answerCountMap.getOrDefault(exam.getId(), Collections.emptyMap());
            long answeringCount = countMap.getOrDefault(ExamAnswerStatusEnum.ANSWERING.getStatus(), 0L);
            long totalCount = countMap.values().stream().mapToLong(Long::longValue).sum();
            Integer displayStatus = ExamExaminationDisplayStatusEnum.valueOf(exam.getStatus(), exam.getStartTime(),
                    exam.getEndTime(), now).getStatus();
            respVO.setPasswordRequired(StrUtil.isNotEmpty(exam.getAccessPassword()))
                    .setMarkerUserIds(CollUtil.emptyIfNull(exam.getMarkerUserIds())).setDisplayStatus(displayStatus)
                    .setCandidateCount(candidateCountMap.getOrDefault(exam.getId(), 0L))
                    .setAnsweringCount(answeringCount).setSubmittedCount(totalCount - answeringCount)
                    .setMarkingCount(countMap.getOrDefault(ExamAnswerStatusEnum.MARKING.getStatus(), 0L));
            return respVO;
        });
    }

}
