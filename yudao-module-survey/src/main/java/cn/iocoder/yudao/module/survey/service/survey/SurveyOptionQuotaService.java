package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷名额 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyOptionQuotaService {

    // ========== 管理 ==========

    /**
     * 获得名额列表
     *
     * @param surveyId 问卷编号
     * @param questionKey 题目 Key，可为空
     * @param userId 用户编号
     * @return 名额列表
     */
    List<SurveyOptionQuotaRespVO> getQuotaList(Long surveyId, String questionKey, Long userId);

    /**
     * 批量新增选项、矩阵格名额；已占用数按现有答卷初始化
     *
     * @param createReqVO 新增信息
     * @param userId 用户编号
     */
    void createQuotaList(@Valid SurveyOptionQuotaCreateListReqVO createReqVO, Long userId);

    /**
     * 批量生成预约时段；已开始的时段不生成，计入跳过数量
     *
     * @param createReqVO 生成规则
     * @param userId 用户编号
     * @return 生成结果
     */
    SurveyOptionQuotaCreateBookingListRespVO createBookingQuotaList(
            @Valid SurveyOptionQuotaCreateBookingListReqVO createReqVO, Long userId);

    /**
     * 批量更新名额上限与满额策略；已占用数大于新上限的不更新，在结果中返回
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     * @return 更新结果
     */
    SurveyOptionQuotaUpdateListRespVO updateQuotaList(@Valid SurveyOptionQuotaUpdateListReqVO updateReqVO, Long userId);

    /**
     * 批量删除名额；任一名额已被占用时全部不删除
     *
     * @param surveyId 问卷编号
     * @param ids 名额编号列表
     * @param userId 用户编号
     */
    void deleteQuotaList(Long surveyId, Collection<Long> ids, Long userId);

    /**
     * 按有效答卷校准已占用数；收集中的问卷不允许校准
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 有变化的名额
     */
    List<SurveyOptionQuotaReconcileRespVO> reconcileQuotaList(Long surveyId, Long userId);

    /**
     * 获得问卷的全部名额
     *
     * @param surveyId 问卷编号
     * @return 名额列表
     */
    List<SurveyOptionQuotaDO> getQuotaListBySurveyId(Long surveyId);

    /**
     * 复制问卷的名额到新问卷，已占用数从 0 开始
     *
     * @param sourceSurveyId 原问卷编号
     * @param targetSurveyId 新问卷编号
     */
    void copyQuotaList(Long sourceSurveyId, Long targetSurveyId);

    /**
     * 删除问卷的全部名额
     *
     * @param surveyId 问卷编号
     */
    void deleteQuotaListBySurveyId(Long surveyId);

    // ========== 填报 ==========

    /**
     * 获得填报页的名额余量
     *
     * @param surveyId 问卷编号
     * @param schema 问卷内容
     * @return 名额余量列表
     */
    List<SurveyQuotaRespVO> getPublicQuotaList(Long surveyId, SurveySchema schema);

    /**
     * 获得草稿预览的名额，按设置的上限演示，不使用真实占用
     *
     * @param surveyId 问卷编号
     * @param schema 草稿内容
     * @return 名额余量列表
     */
    List<SurveyQuotaRespVO> getPreviewQuotaList(Long surveyId, SurveySchema schema);

    /**
     * 是否有「满额停收」的名额已满
     *
     * @param surveyId 问卷编号
     * @param schema 问卷内容；已从问卷移除的名额不参与判断
     * @return 是否停收
     */
    boolean isCollectStopped(Long surveyId, SurveySchema schema);

    /**
     * 校验预约时段未截止
     *
     * @param schema 问卷内容
     * @param answers 清洗后的答案，用于生成提示中的题号
     * @param slots 槽位列表
     */
    void validateBookingNotExpired(SurveySchema schema, Map<String, Object> answers, Collection<SurveySlot> slots);

    /**
     * 更新名额占用；释放与占用合并后按题目 Key、名额项 Key 升序逐行更新，任一槽位占用失败时抛出异常
     * <p>
     * 须在答卷事务内调用
     *
     * @param surveyId 问卷编号
     * @param schema 问卷内容，用于生成名额已满的提示
     * @param answers 清洗后的答案，用于生成提示中的题号
     * @param releaseSlots 释放的槽位列表
     * @param occupySlots 占用的槽位列表
     */
    void updateQuotaUsedCount(Long surveyId, SurveySchema schema, Map<String, Object> answers,
                              Collection<SurveySlot> releaseSlots, Collection<SurveySlot> occupySlots);

}
