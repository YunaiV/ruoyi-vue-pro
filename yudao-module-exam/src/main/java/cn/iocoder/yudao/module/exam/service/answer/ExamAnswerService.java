package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamQuestionScoreStatRespBO;
import jakarta.validation.Valid;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考生答卷 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamAnswerService {

    // ========== 考生作答 ==========

    /**
     * 开考；已有答题中的答卷时，直接返回它的编号
     *
     * @param startReqVO 开考信息
     * @param userIp 用户 IP
     * @param userId 用户编号
     * @return 答卷编号
     */
    Long startAnswer(@Valid ExamPortalAnswerStartReqVO startReqVO, String userIp, Long userId);

    /**
     * 进入考场，返回试题与已保存的作答；单设备作答时生成新的会话令牌，原设备被踢下线
     *
     * @param enterReqVO 进入信息
     * @param userId 用户编号
     * @return 考场信息
     */
    ExamPortalAnswerEnterRespVO enterAnswer(@Valid ExamPortalAnswerEnterReqVO enterReqVO, Long userId);

    /**
     * 保存作答
     *
     * @param saveReqVO 作答信息
     * @param userId 用户编号
     * @return 考场状态
     */
    ExamPortalAnswerStateRespVO saveAnswerList(@Valid ExamPortalAnswerSaveReqVO saveReqVO, Long userId);

    /**
     * 心跳，返回最新的截止时间与监考通知；切屏达到上限时自动收卷
     *
     * @param reqVO 请求信息
     * @param userId 用户编号
     * @return 考场状态
     */
    ExamPortalAnswerStateRespVO heartbeat(@Valid ExamPortalAnswerBaseReqVO reqVO, Long userId);

    /**
     * 上报切屏；达到上限时自动收卷
     *
     * @param reqVO 请求信息
     * @param userIp 用户 IP
     * @param userId 用户编号
     * @return 考场状态
     */
    ExamPortalAnswerStateRespVO reportSwitch(@Valid ExamPortalAnswerBaseReqVO reqVO, String userIp, Long userId);

    /**
     * 播放听力音频，记录 1 次播放；达到播放上限时抛出异常
     *
     * @param reqVO 请求信息
     * @param userId 用户编号
     * @return 播放次数
     */
    ExamPortalAnswerPlayAudioRespVO playAudio(@Valid ExamPortalAnswerPlayAudioReqVO reqVO, Long userId);

    /**
     * 考生主动交卷
     *
     * @param reqVO 请求信息；交卷前，前端需要先保存全部作答
     * @param userId 用户编号
     * @return 考场状态
     */
    ExamPortalAnswerStateRespVO submitAnswer(@Valid ExamPortalAnswerBaseReqVO reqVO, Long userId);

    // ========== 收卷与判分 ==========

    /**
     * 收卷，并在同一事务内自动判分；答卷不在答题中时直接返回，因此可以重复调用
     *
     * @param id 编号
     * @param submitType 交卷方式
     * @return 是否由本次调用收卷
     */
    boolean submitAnswer(Long id, Integer submitType);

    /**
     * 按答卷试题的得分，重新计算答卷的分数。需要在事务中，先锁定答卷再调用
     *
     * @param exam 考试
     * @param id 编号
     * @return 更新后的分数信息
     */
    ExamAnswerDO refreshAnswerScore(ExamExaminationDO exam, Long id);

    /**
     * 答卷出分后，同步错题；如果成绩已公布，则颁发证书
     *
     * @param answerId 答卷编号
     */
    void handleAnswerFinished(Long answerId);

    /**
     * 答卷出分后，同步错题；如果成绩已公布，则颁发证书
     *
     * @param exam 考试
     * @param answer 答卷
     * @param wrongQuestions 需要加入错题本的试题列表；为 null 时，按答卷中答错、部分正确的试题同步
     */
    void handleAnswerFinished(ExamExaminationDO exam, ExamAnswerDO answer, List<ExamAnswerQuestionDO> wrongQuestions);

    // ========== 监考处置 ==========

    /**
     * 发送监考警告
     *
     * @param id 编号
     * @param message 警告内容
     * @param operatorUserId 操作人编号
     */
    void warnAnswer(Long id, String message, Long operatorUserId);

    /**
     * 补时，同时更新考生的个人加时
     *
     * @param id 编号
     * @param minutes 补时，单位：分钟
     * @param reason 原因
     * @param operatorUserId 操作人编号
     */
    void extendAnswer(Long id, Integer minutes, String reason, Long operatorUserId);

    /**
     * 监考强制收卷，按已保存的答案正常判分
     *
     * @param id 编号
     * @param operatorUserId 操作人编号
     */
    void forceSubmitAnswer(Long id, Long operatorUserId);

    /**
     * 违纪作废：答卷作废，考生的成绩锁定为违纪，并吊销已颁发的证书
     *
     * @param id 编号
     * @param reason 原因
     * @param operatorUserId 操作人编号
     */
    void violateAnswer(Long id, String reason, Long operatorUserId);

    /**
     * 解除违纪时，恢复考生作废的答卷；需要在调用方的事务内，且已锁定考生
     *
     * @param candidateId 考生编号
     */
    void restoreInvalidAnswerList(Long candidateId);

    /**
     * 更新考生答题中答卷的截止时间。需要在事务中，先锁定考生再调用
     *
     * @param exam 考试
     * @param candidate 考生
     */
    void updateAnswerDeadline(ExamExaminationDO exam, ExamCandidateDO candidate);

    /**
     * 更新考试中全部答题中答卷的截止时间
     *
     * @param examinationId 考试编号
     */
    void updateAnswerDeadlineByExaminationId(Long examinationId);

    /**
     * 顺延考试中全部答题中答卷的截止时间，用于恢复考试时补回暂停的时长
     *
     * @param examinationId 考试编号
     * @param duration 顺延的时长
     */
    void delayAnswerDeadlineByExaminationId(Long examinationId, Duration duration);

    // ========== 阅卷 ==========

    /**
     * 完成阅卷：答卷流转为已完成，并记录阅卷人
     *
     * @param id 编号
     * @param markerUserId 阅卷人编号
     */
    void updateAnswerMarkFinished(Long id, Long markerUserId);

    /**
     * 领取待阅卷的答卷；只有未被领取时才会更新，因此多人同时领取时，只有一人成功
     *
     * @param id 编号
     * @param markerUserId 阅卷人编号
     * @return 是否领取成功
     */
    boolean claimAnswer(Long id, Long markerUserId);

    /**
     * 将待阅卷的答卷退回公共待领卷池
     *
     * @param id 编号
     * @param markerUserId 当前的领取人编号；领取人已变化时不更新
     * @return 是否退回成功
     */
    boolean releaseAnswer(Long id, Long markerUserId);

    /**
     * 将已完成的答卷退回重阅：答卷与指定的试题恢复为待阅，保留原得分与评语，并取消单份公布。需要在事务中，先锁定答卷再调用
     *
     * @param id 编号
     * @param answerQuestionIds 需要重阅的答卷试题编号集合
     * @param releaseMarker 是否同时退回公共待领卷池
     */
    void returnAnswer(Long id, Collection<Long> answerQuestionIds, boolean releaseMarker);

    /**
     * 单份公布已完成答卷的成绩
     *
     * @param id 编号
     * @return 是否更新；答卷未完成时返回 false
     */
    boolean updateAnswerScorePublished(Long id);

    /**
     * 查询考试的公共待领卷池中，最早交卷的答卷
     *
     * @param examinationId 考试编号
     * @return 答卷；没有时返回 null
     */
    ExamAnswerDO getFirstUnclaimedAnswer(Long examinationId);

    /**
     * 更新答卷试题的判分结果，用于人工打分、改分与勘误
     *
     * @param updateObj 更新信息
     */
    void updateAnswerQuestion(ExamAnswerQuestionDO updateObj);

    /**
     * 查询阅卷的答卷分页
     *
     * @param pageReqVO 分页查询
     * @param examinationIds 考试编号集合；为 null 时不过滤
     * @param userId 当前用户编号
     * @param queryAll 是否查看全部；为否时，已完成的答卷只查询本人批阅的
     * @return 答卷分页
     */
    PageResult<ExamAnswerDO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Set<Long> examinationIds,
                                               Long userId, boolean queryAll);

    /**
     * 查询答卷试题的阅卷状态数量
     *
     * @param answerIds 答卷编号数组
     * @return 答卷编号与（阅卷状态与数量的映射）的映射
     */
    Map<Long, Map<Integer, Long>> getAnswerQuestionMarkStatusCountMap(Collection<Long> answerIds);

    // ========== 校验 ==========

    /**
     * 校验答卷存在
     *
     * @param id 编号
     * @return 答卷
     */
    ExamAnswerDO validateAnswerExists(Long id);

    /**
     * 校验本人的答卷存在，且已出分、成绩已公布
     *
     * @param id 编号
     * @param userId 用户编号
     * @return 答卷
     */
    ExamAnswerDO validateAnswerVisible(Long id, Long userId);

    // ========== 答卷查询 ==========

    /**
     * 查询答卷
     *
     * @param id 编号
     * @return 答卷
     */
    ExamAnswerDO getAnswer(Long id);

    /**
     * 查询答卷，并锁定
     *
     * @param id 编号
     * @return 答卷
     */
    ExamAnswerDO getAnswerForUpdate(Long id);

    /**
     * 查询本人的答卷
     *
     * @param id 编号
     * @param userId 用户编号
     * @return 答卷；不存在或不是本人时返回 null
     */
    ExamAnswerDO getAnswerByIdAndUserId(Long id, Long userId);

    /**
     * 查询答卷列表
     *
     * @param ids 编号数组
     * @return 答卷列表
     */
    List<ExamAnswerDO> getAnswerList(Collection<Long> ids);

    /**
     * 查询答卷 Map
     *
     * @param ids 编号数组
     * @return 答卷 Map
     */
    default Map<Long, ExamAnswerDO> getAnswerMap(Collection<Long> ids) {
        return convertMap(getAnswerList(ids), ExamAnswerDO::getId);
    }

    /**
     * 查询考生的答卷列表，按作答次数正序
     *
     * @param candidateId 考生编号
     * @return 答卷列表
     */
    List<ExamAnswerDO> getAnswerListByCandidateId(Long candidateId);

    /**
     * 查询考生的答卷列表
     *
     * @param candidateIds 考生编号数组
     * @return 考生编号与答卷列表的映射，按作答次数正序
     */
    Map<Long, List<ExamAnswerDO>> getAnswerListMapByCandidateIds(Collection<Long> candidateIds);

    /**
     * 查询考试的全部答卷列表，包含答题中、已作废
     *
     * @param examinationId 考试编号
     * @return 答卷列表
     */
    List<ExamAnswerDO> getAnswerListByExaminationId(Long examinationId);

    /**
     * 按交卷时间，查询已完成的答卷列表
     *
     * @param examinationId 考试编号；为空时查询全部考试
     * @param submitTime 交卷时间范围
     * @return 答卷列表
     */
    List<ExamAnswerDO> getFinishedAnswerListBySubmitTime(Long examinationId, LocalDateTime[] submitTime);

    /**
     * 查询本人的已交卷答卷分页
     *
     * @param pageParam 分页参数
     * @param userId 用户编号
     * @return 答卷分页
     */
    PageResult<ExamAnswerDO> getSubmittedAnswerPage(PageParam pageParam, Long userId);

    /**
     * 查询监控的答卷分页
     *
     * @param pageReqVO 分页查询
     * @return 答卷分页
     */
    PageResult<ExamAnswerDO> getMonitorAnswerPage(ExamMonitorAnswerPageReqVO pageReqVO);

    /**
     * 查询超时未交卷的答卷编号；不包含暂停中的考试
     *
     * @param limit 数量
     * @return 答卷编号列表
     */
    List<Long> getTimeoutAnswerIdList(int limit);

    /**
     * 查询考试中，答题中答卷的最晚截止时间
     *
     * @param examinationId 考试编号
     * @return 截止时间；没有答题中的答卷时返回 null
     */
    LocalDateTime getMaxAnsweringDeadlineTime(Long examinationId);

    /**
     * 查询考试中未完成的答卷数，包含答题中、待阅卷
     *
     * @param examinationId 考试编号
     * @return 数量
     */
    Long getUnfinishedAnswerCountByExaminationId(Long examinationId);

    /**
     * 查询考试中指定状态的答卷数
     *
     * @param examinationId 考试编号
     * @param status 状态
     * @param lastHeartbeatTime 最后心跳时间晚于该时间；为空时不过滤
     * @param switchCount 切屏次数不少于该次数；为空时不过滤
     * @return 数量
     */
    Long getAnswerCountByExaminationIdAndStatus(Long examinationId, Integer status,
                                                LocalDateTime lastHeartbeatTime, Integer switchCount);

    /**
     * 查询考试的答卷数
     *
     * @param examinationIds 考试编号数组
     * @return 考试编号与（答卷状态与数量的映射）的映射
     */
    Map<Long, Map<Integer, Long>> getAnswerCountMapByExaminationIds(Collection<Long> examinationIds);

    /**
     * 查询指定考试的参考人数；同一考生多次作答只计 1 人
     *
     * @param examinationIds 考试编号数组
     * @return 考试编号与参考人数的映射；没有人参考的不返回
     */
    Map<Long, Long> getAttemptUserCountMapByExaminationIds(Collection<Long> examinationIds);

    /**
     * 查询全部考试的参考人数；同一考生多次作答只计 1 人
     *
     * @return 考试编号与参考人数的映射；没有人参考的不返回
     */
    Map<Long, Long> getAttemptUserCountMap();

    /**
     * 查询指定状态的答卷数
     *
     * @param status 状态
     * @return 数量
     */
    Long getAnswerCountByStatus(Integer status);

    /**
     * 查询每场考试的待阅卷统计；考试名称由调用方填充
     *
     * @return 统计列表
     */
    List<ExamHomeRespVO.MarkingExam> getMarkingStatList();

    /**
     * 按交卷日期，统计参考人次、已出分人次与及格率
     *
     * @param beginTime 开始时间，包含
     * @param endTime 结束时间，不包含
     * @return key：交卷日期；没有交卷的日期不返回
     */
    Map<LocalDate, ExamHomeRespVO.Trend> getAnswerTrendMap(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询本人已完成、且包含指定试题的答卷列表
     *
     * @param userId 用户编号
     * @param questionId 试题编号
     * @return 答卷列表
     */
    List<ExamAnswerDO> getFinishedAnswerListByUserIdAndQuestionId(Long userId, Long questionId);

    /**
     * 查询答卷的已答题数
     *
     * @param ids 答卷编号数组
     * @return 答卷编号与已答题数的映射
     */
    Map<Long, Long> getAnsweredCountMap(Collection<Long> ids);

    // ========== 答卷试题查询 ==========

    /**
     * 查询答卷试题
     *
     * @param id 答卷试题编号
     * @return 答卷试题
     */
    ExamAnswerQuestionDO getAnswerQuestion(Long id);

    /**
     * 查询答卷的试题列表，包含快照
     *
     * @param answerId 答卷编号
     * @return 试题列表
     */
    List<ExamAnswerQuestionDO> getAnswerQuestionList(Long answerId);

    /**
     * 查询考试中，指定试题在已交卷答卷中的作答列表
     *
     * @param examinationId 考试编号
     * @param questionId 试题编号
     * @param statuses 答卷状态数组
     * @return 作答列表
     */
    List<ExamAnswerQuestionDO> getAnswerQuestionListByExaminationIdAndQuestionId(Long examinationId, Long questionId,
                                                                            Collection<Integer> statuses);

    /**
     * 查询考试中，指定试题在任一份答卷中的作答；随机试题只存在于答卷中，用于获取它的快照
     *
     * @param examinationId 考试编号
     * @param questionId 试题编号
     * @return 作答；没有考生抽到该试题时，返回 null
     */
    ExamAnswerQuestionDO getAnswerQuestionByExaminationIdAndQuestionId(Long examinationId, Long questionId);

    /**
     * 查询考试中已作答的答卷试题列表，只包含答卷编号与更新时间
     *
     * @param examinationId 考试编号
     * @return 答卷试题列表
     */
    List<ExamAnswerQuestionDO> getAnsweredQuestionListByExaminationId(Long examinationId);

    /**
     * 查询考试的单题得分统计
     *
     * @param examinationId 考试编号
     * @return 统计列表
     */
    List<ExamQuestionScoreStatRespBO> getQuestionScoreStatList(Long examinationId);

    /**
     * 查询试题在全部考试中的判分结果数量
     *
     * @param questionId 试题编号
     * @return 判分结果与数量的映射
     */
    Map<Integer, Long> getAnswerQuestionResultCountMapByQuestionId(Long questionId);

    // ========== 答卷事件 ==========

    /**
     * 查询答卷的事件列表，按时间倒序
     *
     * @param answerId 答卷编号
     * @return 事件列表
     */
    List<ExamAnswerEventDO> getAnswerEventList(Long answerId);

    /**
     * 查询作弊与违纪的事件分页，按发生时间倒序
     *
     * @param pageReqVO 分页查询
     * @return 事件分页
     */
    PageResult<ExamAnswerEventDO> getCheatEventPage(ExamCheatEventPageReqVO pageReqVO);

    /**
     * 查询考试的事件数量
     *
     * @param examinationId 考试编号
     * @return 事件类型与数量的映射；没有发生的类型不返回
     */
    Map<Integer, Long> getAnswerEventCountMap(Long examinationId);

}
