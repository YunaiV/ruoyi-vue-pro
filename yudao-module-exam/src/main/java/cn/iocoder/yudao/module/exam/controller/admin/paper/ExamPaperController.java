package cn.iocoder.yudao.module.exam.controller.admin.paper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.*;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 考试试卷")
@RestController
@RequestMapping("/exam/paper")
@Validated
public class ExamPaperController {

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamExaminationService examService;

    @PostMapping("/create")
    @Operation(summary = "新增试卷")
    @PreAuthorize("@ss.hasPermission('exam:paper:create')")
    public CommonResult<Long> createPaper(@Valid @RequestBody ExamPaperSaveReqVO createReqVO) {
        return success(paperService.createPaper(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新试卷")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Boolean> updatePaper(@Valid @RequestBody ExamPaperSaveReqVO updateReqVO) {
        paperService.updatePaper(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-compose")
    @Operation(summary = "更新试卷的大题、抽题规则与固定试题")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Boolean> updatePaperCompose(@Valid @RequestBody ExamPaperComposeSaveReqVO updateReqVO) {
        paperService.updatePaperCompose(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新试卷状态", description = "只支持已发布与已停用之间的切换")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Boolean> updatePaperStatus(@Valid @RequestBody ExamPaperUpdateStatusReqVO reqVO) {
        paperService.updatePaperStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @PutMapping("/publish")
    @Operation(summary = "发布试卷", description = "发布后冻结固定试题的快照，不能再修改")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:publish')")
    public CommonResult<Boolean> publishPaper(@RequestParam("id") Long id) {
        paperService.publishPaper(id);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制试卷", description = "复制成新的草稿，使用题库中最新的试题内容")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:copy')")
    public CommonResult<Long> copyPaper(@RequestParam("id") Long id) {
        return success(paperService.copyPaper(id));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除试卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:delete')")
    public CommonResult<Boolean> deletePaper(@RequestParam("id") Long id) {
        paperService.deletePaper(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询试卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperRespVO> getPaper(@RequestParam("id") Long id) {
        ExamPaperDO paper = paperService.getPaper(id);
        return success(buildPaper(paper));
    }

    @GetMapping("/get-compose")
    @Operation(summary = "查询试卷的大题、抽题规则与固定试题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperComposeRespVO> getPaperCompose(@RequestParam("id") Long id) {
        ExamPaperComposeRespVO compose = paperService.getPaperCompose(id);
        fillPaperComposeRules(compose);
        return success(compose);
    }

    @GetMapping("/page")
    @Operation(summary = "查询试卷分页")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<PageResult<ExamPaperRespVO>> getPaperPage(@Valid ExamPaperPageReqVO pageReqVO) {
        PageResult<ExamPaperDO> pageResult = paperService.getPaperPage(pageReqVO);
        return success(new PageResult<>(buildPaperList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询试卷精简列表", description = "包含已发布、已停用的试卷，主要用于前端下拉；已停用的试卷仅用于回显")
    public CommonResult<List<ExamPaperRespVO>> getSimplePaperList() {
        List<ExamPaperDO> list = paperService.getPaperListByStatuses(ExamPaperStatusEnum.RELEASED_STATUSES);
        return success(convertList(list, paper -> new ExamPaperRespVO().setId(paper.getId()).setName(paper.getName())
                .setStatus(paper.getStatus()).setTotalScore(paper.getTotalScore()).setObjectiveScore(paper.getObjectiveScore())
                .setQuestionCount(paper.getQuestionCount()).setSuggestMinutes(paper.getSuggestMinutes())));
    }

    @PostMapping("/rule-stock-list")
    @Operation(summary = "查询抽题规则的可用余量", description = "只用于提示，以发布时的校验为准")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<List<ExamPaperRuleStockRespVO>> getPaperRuleStockList(
            @Valid @RequestBody ExamPaperRuleStockReqVO reqVO) {
        return success(paperService.getPaperRuleStockList(reqVO));
    }

    @GetMapping("/get-preview")
    @Operation(summary = "查询试卷预览", description = "包含答案与解析，打印空白卷时由前端隐藏；随机大题每次随机抽题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperPreviewRespVO> getPaperPreview(@RequestParam("id") Long id) {
        return success(paperService.getPaperPreview(id));
    }

    // ========== VO 拼装 ==========

    /**
     * 拼接单个试卷的分类名称与被考试使用的次数
     *
     * @param paper 试卷
     * @return 试卷响应；试卷为空时返回 null
     */
    private ExamPaperRespVO buildPaper(ExamPaperDO paper) {
        if (paper == null) {
            return null;
        }
        return buildPaperList(Collections.singletonList(paper)).get(0);
    }

    /**
     * 批量拼接试卷的分类名称与被考试使用的次数
     *
     * @param list 试卷列表
     * @return 试卷响应列表
     */
    private List<ExamPaperRespVO> buildPaperList(List<ExamPaperDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamCategoryDO> categoryMap = categoryService.getCategoryMap(
                convertSet(list, ExamPaperDO::getCategoryId));
        Map<Long, Long> examCountMap = examService.getExamCountMapByPaperIds(convertList(list, ExamPaperDO::getId));
        return BeanUtils.toBean(list, ExamPaperRespVO.class, paper -> {
            MapUtils.findAndThen(categoryMap, paper.getCategoryId(),
                    category -> paper.setCategoryName(category.getName()));
            paper.setExamCount(examCountMap.getOrDefault(paper.getId(), 0L));
        });
    }

    /**
     * 填充抽题规则的题库名称与知识点名称
     *
     * @param compose 组卷信息；试卷不存在时为空
     */
    private void fillPaperComposeRules(ExamPaperComposeRespVO compose) {
        if (compose == null || CollUtil.isEmpty(compose.getRules())) {
            return;
        }
        List<ExamPaperComposeRespVO.Rule> rules = compose.getRules();
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(
                convertSet(rules, ExamPaperComposeRespVO.Rule::getBankId));
        Map<Long, ExamCategoryDO> knowledgeMap = categoryService.getCategoryMap(
                convertSet(rules, ExamPaperComposeRespVO.Rule::getKnowledgeId));
        rules.forEach(rule -> {
            MapUtils.findAndThen(bankMap, rule.getBankId(), bank -> rule.setBankName(bank.getName()));
            MapUtils.findAndThen(knowledgeMap, rule.getKnowledgeId(),
                    knowledge -> rule.setKnowledgeName(knowledge.getName()));
        });
    }

}
