package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.favorite.ExamPortalFavoriteUpdateReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.favorite.ExamUserFavoriteService;
import cn.iocoder.yudao.module.exam.service.practice.ExamPracticeService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamPortalUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 我的收藏")
@RestController
@RequestMapping("/exam/portal/favorite")
@Validated
public class ExamPortalFavoriteController {

    @Resource
    private ExamUserFavoriteService userFavoriteService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamBankDocumentService bankDocumentService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamPracticeService practiceService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @PutMapping("/update")
    @Operation(summary = "更新考试或题库的收藏")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-favorite:query', 'exam:portal-exam:query', 'exam:portal-practice:query')")
    public CommonResult<Boolean> updateFavorite(@Valid @RequestBody ExamPortalFavoriteUpdateReqVO updateReqVO) {
        userFavoriteService.updateFavorite(getLoginUserId(), updateReqVO.getBizType(), updateReqVO.getBizId(),
                updateReqVO.getFavorite());
        return success(true);
    }

    @GetMapping("/exam-list")
    @Operation(summary = "查询我收藏的考试列表", description = "按收藏时间倒序；不包含已删除、草稿与本人已不是考生的考试")
    @PreAuthorize("@ss.hasPermission('exam:portal-favorite:query')")
    public CommonResult<List<ExamPortalExamRespVO>> getFavoriteExamList() {
        Long userId = getLoginUserId();
        List<Long> examinationIds = userFavoriteService.getFavoriteBizIds(
                userId, ExamFavoriteBizTypeEnum.EXAM.getType());
        return success(buildExamList(examinationIds, userId));
    }

    @GetMapping("/bank-list")
    @Operation(summary = "查询我收藏的题库列表", description = "按收藏时间倒序；不包含已停用、未开放与本人无权限的题库")
    @PreAuthorize("@ss.hasPermission('exam:portal-favorite:query')")
    public CommonResult<List<ExamPortalPracticeBankRespVO>> getFavoriteBankList() {
        Long userId = getLoginUserId();
        List<Long> favoriteBankIds = userFavoriteService.getFavoriteBizIds(
                userId, ExamFavoriteBizTypeEnum.BANK.getType());
        if (CollUtil.isEmpty(favoriteBankIds)) {
            return success(Collections.emptyList());
        }
        // 只保留对本人开放刷题的题库；不开放的题库，转换时会被过滤
        Map<Long, ExamBankDO> bankMap = convertMap(bankService.getPracticeBankList(userId), ExamBankDO::getId);
        List<ExamBankDO> banks = convertList(favoriteBankIds, bankMap::get);
        return success(buildPracticeBankList(banks, userId));
    }

    // ========== VO 拼装 ==========

    private List<ExamPortalExamRespVO> buildExamList(List<Long> examinationIds, Long userId) {
        if (CollUtil.isEmpty(examinationIds)) {
            return Collections.emptyList();
        }
        // 1. 查询考试，以及本人的考生、答卷
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(examinationIds);
        Map<Long, ExamCandidateDO> candidateMap = convertMap(candidateService.getCandidateListByUserId(userId),
                ExamCandidateDO::getExaminationId);
        Map<Long, List<ExamAnswerDO>> answerMap = answerService.getAnswerListMapByCandidateIds(
                convertSet(candidateMap.values(), ExamCandidateDO::getId));

        // 2. 按收藏顺序拼接数据
        List<ExamPortalExamRespVO> list = new ArrayList<>();
        for (Long examinationId : examinationIds) {
            ExamExaminationDO exam = examMap.get(examinationId);
            ExamCandidateDO candidate = candidateMap.get(examinationId);
            if (exam == null || candidate == null
                    || ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.DRAFT.getStatus())) {
                continue;
            }
            list.add(ExamPortalUtils.buildExam(new ExamPortalExamRespVO(), exam, candidate,
                    answerMap.getOrDefault(candidate.getId(), Collections.emptyList())));
        }

        // 3. 填充收藏与热度
        Map<Long, Long> attemptUserCountMap = answerService.getAttemptUserCountMapByExaminationIds(examinationIds);
        Map<Long, Long> favoriteCountMap = userFavoriteService.getFavoriteCountMap(
                ExamFavoriteBizTypeEnum.EXAM.getType(), examinationIds);
        ExamPortalUtils.fillExamHeat(list, examinationIds, attemptUserCountMap, favoriteCountMap);
        return list;
    }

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
        Map<Long, Long> practiceUserCountMap = practiceService.getPracticeUserCountMapByBankIds(bankIds);
        Map<Long, Long> favoriteCountMap = userFavoriteService.getFavoriteCountMap(
                ExamFavoriteBizTypeEnum.BANK.getType(), bankIds);
        ExamPortalUtils.fillPracticeBankHeat(list, bankIds, practiceUserCountMap, favoriteCountMap);
        return list;
    }

}
