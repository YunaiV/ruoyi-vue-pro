package cn.iocoder.yudao.module.exam.service.practice;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 个人题本 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamUserQuestionService {

    /**
     * 同步答卷的错题；在答卷出分时调用一次，重复调用会重复累加错误次数
     *
     * @param answer 答卷
     * @param wrongQuestions 答错或部分正确的试题列表；为 null 时，按答卷查询
     */
    void createWrongQuestionListByAnswer(ExamAnswerDO answer, List<ExamAnswerQuestionDO> wrongQuestions);

    /**
     * 记录答错的试题
     *
     * @param userId 用户编号
     * @param question 试题
     * @param sourceType 来源类型，参见 ExamWrongSourceTypeEnum 枚举
     * @param sourceId 来源编号
     */
    void createWrongQuestion(Long userId, ExamQuestionDO question, Integer sourceType, Long sourceId);

    /**
     * 错题重练答对后，增加连对次数；连对次数达到 {@link #getWrongRemoveRightStreak()} 时移出错题
     *
     * @param questionId 试题编号
     * @param userId 用户编号
     */
    void updateWrongQuestionRight(Long questionId, Long userId);

    /**
     * 查询错题重练连对多少次后，移出错题
     *
     * @return 连对次数
     */
    Integer getWrongRemoveRightStreak();

    /**
     * 改分、勘误后答对的试题，移出由该答卷产生的错题
     *
     * @param userId 用户编号
     * @param questionId 试题编号
     * @param answerId 答卷编号
     */
    void removeWrongQuestionByAnswer(Long userId, Long questionId, Long answerId);

    /**
     * 移出错题；收藏不受影响
     *
     * @param questionId 试题编号
     * @param userId 用户编号
     */
    void removeWrongQuestion(Long questionId, Long userId);

    /**
     * 更新收藏
     *
     * @param questionId 试题编号
     * @param favorite 是否收藏
     * @param userId 用户编号
     */
    void updateFavorite(Long questionId, Boolean favorite, Long userId);

    /**
     * 更新个人题本中试题冗余的题库与题型
     *
     * @param questionId 试题编号
     * @param bankId 新题库编号
     * @param questionType 新题型
     */
    void updateQuestionBankAndType(Long questionId, Long bankId, Integer questionType);

    /**
     * 批量更新个人题本中试题冗余的题库
     *
     * @param questionIds 试题编号集合
     * @param bankId 新题库编号
     */
    void updateQuestionBankList(Collection<Long> questionIds, Long bankId);

    /**
     * 查询个人题本
     *
     * @param questionId 试题编号
     * @param userId 用户编号
     * @return 个人题本；不存在时返回 null
     */
    ExamUserQuestionDO getUserQuestion(Long questionId, Long userId);

    /**
     * 判断个人题本的答案与解析是否可见：最近答错来源为考试时，需要该考试的答案已可见
     *
     * @param userQuestion 个人题本，允许为空
     * @return 是否可见
     */
    boolean isAnswerVisible(ExamUserQuestionDO userQuestion);

    /**
     * 批量判断个人题本的答案与解析是否可见，规则同 {@link #isAnswerVisible(ExamUserQuestionDO)}
     *
     * @param userQuestions 个人题本列表
     * @return 个人题本编号与是否可见的映射
     */
    Map<Long, Boolean> getAnswerVisibleMap(List<ExamUserQuestionDO> userQuestions);

    /**
     * 查询个人题本分页
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 个人题本分页
     */
    PageResult<ExamUserQuestionDO> getUserQuestionPage(ExamPortalUserQuestionPageReqVO pageReqVO, Long userId);

    /**
     * 查询错题的试题编号，最近答错的排在前面
     *
     * @param bankId 题库编号，为空表示全部
     * @param userId 用户编号
     * @return 试题编号列表
     */
    List<Long> getWrongQuestionIdList(Long bankId, Long userId);

    /**
     * 查询本人收藏且启用的试题编号，最近收藏的排在前面
     *
     * @param bankId 题库编号，为空表示全部
     * @param userId 用户编号
     * @return 试题编号列表
     */
    List<Long> getFavoriteQuestionIdList(Long bankId, Long userId);

    /**
     * 查询用户在每个题库收藏的启用试题数
     *
     * @param userId 用户编号
     * @return 题库编号与试题数的映射；没有收藏的不返回
     */
    Map<Long, Long> getFavoriteQuestionCountMap(Long userId);

    /**
     * 查询用户在每个题库的错题数
     *
     * @param userId 用户编号
     * @return 题库编号与错题数的映射
     */
    Map<Long, Long> getWrongCountMapByBankId(Long userId);

    /**
     * 查询试题在多少人的错题本中
     *
     * @param questionId 试题编号
     * @return 人数
     */
    Long getWrongUserCountByQuestionId(Long questionId);

}
