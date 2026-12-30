package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeDocumentRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.favorite.ExamUserFavoriteService;
import cn.iocoder.yudao.module.exam.service.practice.ExamPracticeService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamBankDocumentUtils;
import cn.iocoder.yudao.module.exam.util.ExamPortalUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 刷题")
@RestController
@RequestMapping("/exam/portal/practice")
@Validated
public class ExamPortalPracticeController {

    @Resource
    private ExamPracticeService practiceService;
    @Resource
    private ExamUserQuestionService userQuestionService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamBankDocumentService bankDocumentService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamUserFavoriteService userFavoriteService;

    @GetMapping("/bank-list")
    @Operation(summary = "查询对本人开放刷题的题库列表")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<List<ExamPortalPracticeBankRespVO>> getPracticeBankList() {
        Long userId = getLoginUserId();
        List<ExamBankDO> banks = bankService.getPracticeBankList(userId);
        return success(buildPracticeBankList(banks, userId));
    }

    @GetMapping("/document-list")
    @Operation(summary = "查询题库的参考资料列表", description = "只返回启用的参考资料")
    @Parameter(name = "bankId", description = "题库编号", required = true, example = "1024")
    @Parameter(name = "keyword", description = "关键词，匹配标题或正文", example = "灭火器")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<List<ExamPortalPracticeDocumentRespVO>> getPracticeDocumentList(
            @RequestParam("bankId") Long bankId,
            @RequestParam(value = "keyword", required = false)
            @Size(max = 100, message = "关键词长度不能超过 100 个字符") String keyword) {
        List<ExamBankDocumentDO> documents = bankDocumentService.getPracticeDocumentList(
                bankId, keyword, getLoginUserId());
        return success(buildPracticeDocumentList(documents, keyword));
    }

    @PostMapping("/start")
    @Operation(summary = "开始刷题")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<ExamPortalPracticeStartRespVO> startPractice(@Valid @RequestBody ExamPortalPracticeStartReqVO startReqVO) {
        return success(practiceService.startPractice(startReqVO, getLoginUserId()));
    }

    @GetMapping("/get-question")
    @Operation(summary = "查询刷题的试题", description = "只有背题模式包含答案与解析")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @Parameter(name = "mode", description = "模式，参见 ExamPracticeModeEnum 枚举", required = true, example = "1")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<ExamPortalPracticeQuestionRespVO> getPracticeQuestion(
            @RequestParam("questionId") Long questionId, @RequestParam("mode") Integer mode) {
        return success(practiceService.getPracticeQuestion(questionId, mode, getLoginUserId()));
    }

    @PostMapping("/answer")
    @Operation(summary = "刷题作答", description = "返回判分结果、答案与解析")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<ExamPortalPracticeAnswerRespVO> answerPractice(
            @Valid @RequestBody ExamPortalPracticeAnswerReqVO answerReqVO) {
        return success(practiceService.answerPractice(answerReqVO, getLoginUserId()));
    }

    @PutMapping("/self-judge")
    @Operation(summary = "简答题自评")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<ExamPortalPracticeAnswerRespVO> selfJudgePractice(
            @Valid @RequestBody ExamPortalPracticeSelfJudgeReqVO judgeReqVO) {
        return success(practiceService.selfJudgePractice(judgeReqVO, getLoginUserId()));
    }

    // ========== VO 拼装 ==========

    private List<ExamPortalPracticeBankRespVO> buildPracticeBankList(List<ExamBankDO> banks, Long userId) {
        if (CollUtil.isEmpty(banks)) {
            return Collections.emptyList();
        }
        // 1. 查询题库的试题数，以及本人的刷题统计
        Set<Long> bankIds = convertSet(banks, ExamBankDO::getId);
        Map<Long, Map<Integer, Long>> typeCountMap = questionService.getEnableQuestionTypeCountMapByBankIds(bankIds);
        Map<Long, Long> practicedCountMap = practiceService.getPracticedQuestionCountMap(userId);
        Map<Long, Map<Integer, Long>> resultCountMap = practiceService.getPracticeResultCountMap(userId);
        Map<Long, Long> wrongCountMap = userQuestionService.getWrongCountMapByBankId(userId);
        Map<Long, Long> favoriteQuestionCountMap = userQuestionService.getFavoriteQuestionCountMap(userId);
        Map<Long, Long> documentCountMap = bankDocumentService.getEnableDocumentCountMapByBankIds(bankIds);
        List<ExamPortalPracticeBankRespVO> list = ExamPortalUtils.buildPracticeBankList(banks, typeCountMap,
                practicedCountMap, resultCountMap, wrongCountMap, favoriteQuestionCountMap, documentCountMap);

        // 2. 填充收藏与热度
        List<Long> favoriteBankIds = userFavoriteService.getFavoriteBizIds(
                userId, ExamFavoriteBizTypeEnum.BANK.getType());
        Map<Long, Long> practiceUserCountMap = practiceService.getPracticeUserCountMapByBankIds(bankIds);
        Map<Long, Long> favoriteCountMap = userFavoriteService.getFavoriteCountMap(
                ExamFavoriteBizTypeEnum.BANK.getType(), bankIds);
        ExamPortalUtils.fillPracticeBankHeat(list, favoriteBankIds, practiceUserCountMap, favoriteCountMap);
        return list;
    }

    private List<ExamPortalPracticeDocumentRespVO> buildPracticeDocumentList(List<ExamBankDocumentDO> documents,
                                                                             String keyword) {
        return BeanUtils.toBean(documents, ExamPortalPracticeDocumentRespVO.class, document -> document
                .setSummary(ExamBankDocumentUtils.buildSummary(document.getContent()))
                .setSnippets(ExamBankDocumentUtils.buildSnippets(document.getContent(), keyword)));
    }

}
