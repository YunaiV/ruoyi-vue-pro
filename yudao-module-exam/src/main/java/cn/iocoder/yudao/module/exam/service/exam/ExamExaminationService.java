package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamPrePublishCheckRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试场次 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamExaminationService {

    /**
     * 新增考试草稿
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createExam(@Valid ExamExaminationSaveReqVO createReqVO);

    /**
     * 更新考试；发布后只允许修改部分字段
     *
     * @param updateReqVO 更新信息
     */
    void updateExam(@Valid ExamExaminationSaveReqVO updateReqVO);

    /**
     * 删除考试，只支持草稿
     *
     * @param id 编号
     */
    void deleteExam(Long id);

    /**
     * 发布考试，并按参考范围生成考生名单
     *
     * @param id 编号
     * @return 考生人数
     */
    Integer publishExam(Long id);

    /**
     * 查询考前体检结果：检查试卷、抽题余量、分值、时间、参考人员、阅卷人与证书模板；只读，不修改数据
     *
     * @param id 编号
     * @return 体检结果
     */
    ExamPrePublishCheckRespVO getPrePublishCheck(Long id);

    /**
     * 撤回考试为草稿，只支持没有考生开考的考试
     *
     * @param id 编号
     */
    void withdrawExam(Long id);

    /**
     * 复制考试，生成新的草稿；不复制口令、名单与勘误
     *
     * @param id 编号
     * @return 新的编号
     */
    Long copyExam(Long id);

    /**
     * 归档考试；归档后只读
     *
     * @param id 编号
     */
    void archiveExam(Long id);

    /**
     * 暂停考试：暂停期间不能开考、作答与交卷，也不会自动交卷
     *
     * @param id 编号
     */
    void pauseExam(Long id);

    /**
     * 恢复考试：按暂停的时长，顺延全部答题中答卷的截止时间
     *
     * @param id 编号
     */
    void resumeExam(Long id);

    /**
     * 手动公布成绩
     *
     * @param id 编号
     */
    void publishExamScore(Long id);

    /**
     * 更新成绩公布时间；已公布时不更新
     *
     * @param id 编号
     * @param scorePublishTime 成绩公布时间
     * @return 是否更新
     */
    boolean updateExamScorePublishTime(Long id, LocalDateTime scorePublishTime);

    /**
     * 保存勘误；同一道题勘误多次时，覆盖原来的勘误
     *
     * @param id 编号
     * @param correction 勘误
     */
    void createExamCorrection(Long id, ExamExaminationDO.Correction correction);

    /**
     * 校验考试存在
     *
     * @param id 编号
     * @return 考试
     */
    ExamExaminationDO validateExamExists(Long id);

    /**
     * 校验考试存在，且已发布
     *
     * @param id 编号
     * @return 考试
     */
    ExamExaminationDO validateExamPublished(Long id);

    /**
     * 校验考试存在，且已发布或已归档；用于归档后仍可查看的场景，如成绩排名
     *
     * @param id 编号
     * @return 考试
     */
    ExamExaminationDO validateExamReleased(Long id);

    /**
     * 查询考试的有效结束时间 = max(考试截止时间, 正常考生的个人截止时间, 答题中答卷的截止时间)
     *
     * @param exam 考试
     * @return 有效结束时间
     */
    LocalDateTime getExamEffectiveEndTime(ExamExaminationDO exam);

    /**
     * 判断考试的答案与解析是否对考生可见；成绩未公布时，答案也不可见
     *
     * @param exam 考试
     * @return 是否可见
     */
    boolean isAnswerVisible(ExamExaminationDO exam);

    /**
     * 判断答卷的答案与解析是否对考生可见；整场成绩未公布时，已单份公布的答卷也视为成绩已公布
     *
     * @param exam 考试
     * @param answer 答卷
     * @return 是否可见
     */
    boolean isAnswerVisible(ExamExaminationDO exam, ExamAnswerDO answer);

    /**
     * 判断考试是否已到公布答案与解析的时机；只按答案公布策略判断，不判断成绩是否已公布
     *
     * @param exam 考试
     * @return 是否已到公布时机
     */
    boolean isStandardAnswerReleased(ExamExaminationDO exam);

    /**
     * 考试结束后，公布“考试结束后显示”的成绩，并颁发证书；可以重复调用
     *
     * @param exam 考试
     * @return 是否由本次调用公布成绩
     */
    boolean handleExamEnded(ExamExaminationDO exam);

    /**
     * 查询考试
     *
     * @param id 编号
     * @return 考试
     */
    ExamExaminationDO getExam(Long id);

    /**
     * 查询考试分页
     *
     * @param pageReqVO 分页查询
     * @return 考试分页
     */
    PageResult<ExamExaminationDO> getExamPage(ExamExaminationPageReqVO pageReqVO);

    /**
     * 查询已发布、已归档的考试列表
     *
     * @return 考试列表
     */
    List<ExamExaminationDO> getPublishedExamList();

    /**
     * 查询指定展示状态的考试列表，按截止时间正序
     *
     * @param displayStatus 展示状态
     * @return 考试列表
     */
    List<ExamExaminationDO> getExamListByDisplayStatus(Integer displayStatus);

    /**
     * 按编号升序，分批查询已截止、且考试结束后公布成绩但还未公布的考试列表
     *
     * @param lastId 上一批的最大编号；首批传 0
     * @param limit 数量
     * @return 考试列表
     */
    List<ExamExaminationDO> getScoreUnpublishedEndedExamList(Long lastId, int limit);

    /**
     * 查询暂停中的考试编号
     *
     * @return 考试编号集合
     */
    Set<Long> getPausedExaminationIds();

    /**
     * 查询考试列表
     *
     * @param ids 编号数组
     * @return 考试列表
     */
    List<ExamExaminationDO> getExamList(Collection<Long> ids);

    /**
     * 查询考试 Map
     *
     * @param ids 编号数组
     * @return 考试 Map
     */
    default Map<Long, ExamExaminationDO> getExamMap(Collection<Long> ids) {
        return convertMap(getExamList(ids), ExamExaminationDO::getId);
    }

    /**
     * 查询考试的阅卷人编号
     *
     * @param id 编号
     * @return 用户编号集合
     */
    Set<Long> getExamMarkerUserIds(Long id);

    /**
     * 查询用户负责阅卷的考试编号
     *
     * @param userId 用户编号
     * @return 考试编号集合
     */
    Set<Long> getExaminationIdsByMarkerUserId(Long userId);

    /**
     * 查询使用证书模板的考试数量
     *
     * @param certificateTemplateId 证书模板编号
     * @return 数量
     */
    Long getExamCountByCertificateTemplateId(Long certificateTemplateId);

    /**
     * 查询使用试卷的考试数量
     *
     * @param paperId 试卷编号
     * @return 数量
     */
    Long getExamCountByPaperId(Long paperId);

    /**
     * 查询使用试卷的考试数量
     *
     * @param paperIds 试卷编号数组
     * @return 试卷编号与考试数量的映射
     */
    Map<Long, Long> getExamCountMapByPaperIds(Collection<Long> paperIds);

    /**
     * 查询分类下的考试数量
     *
     * @param categoryIds 分类编号数组
     * @return 分类编号与考试数量的映射
     */
    Map<Long, Long> getExamCountMapByCategoryIds(Collection<Long> categoryIds);

}
