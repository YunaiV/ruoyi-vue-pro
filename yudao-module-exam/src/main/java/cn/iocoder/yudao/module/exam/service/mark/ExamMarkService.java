package cn.iocoder.yudao.module.exam.service.mark;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkClaimReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkReturnReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 阅卷 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamMarkService {

    /**
     * 查询可以阅卷的考试列表
     *
     * @param queryAll 是否查看全部
     * @param userId 用户编号
     * @return 考试列表
     */
    List<ExamExaminationDO> getMarkExamList(boolean queryAll, Long userId);

    /**
     * 查询阅卷的答卷分页
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 答卷分页
     */
    PageResult<ExamAnswerDO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Long userId, boolean queryAll);

    /**
     * 获得阅卷的答卷，并校验查看权限
     *
     * @param answerId 答卷编号
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 答卷
     */
    ExamAnswerDO getMarkAnswer(Long answerId, Long userId, boolean queryAll);

    /**
     * 判断用户当前是否可以批改答卷：待阅卷、没有被其他阅卷人领取，且在阅卷时间内
     *
     * @param exam 考试
     * @param answer 答卷
     * @param userId 用户编号
     * @param queryAll 是否查看全部；为是时，不受领取人与阅卷时间限制
     * @return 是否可以批改
     */
    boolean isAnswerEditable(ExamExaminationDO exam, ExamAnswerDO answer, Long userId, boolean queryAll);

    /**
     * 领取答卷：指定答卷时领取该答卷，否则按交卷时间，从公共待领卷池领取 1 份
     *
     * @param claimReqVO 领取信息
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 领取的答卷编号
     */
    Long claimAnswer(@Valid ExamMarkClaimReqVO claimReqVO, Long userId, boolean queryAll);

    /**
     * 将已领取、待阅卷的答卷退回公共待领卷池；只有领取人、拥有“查看全部”权限的用户可以操作
     *
     * @param answerId 答卷编号
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     */
    void releaseAnswer(Long answerId, Long userId, boolean queryAll);

    /**
     * 单题打分
     *
     * @param scoreReqVO 打分信息
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     */
    void scoreQuestion(@Valid ExamMarkScoreReqVO scoreReqVO, Long userId, boolean queryAll);

    /**
     * 完成阅卷：需要全部试题已打分
     *
     * @param answerId 答卷编号
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     */
    void finishAnswer(Long answerId, Long userId, boolean queryAll);

    /**
     * 对已完成的答卷改分，并记录流水；改分后及格的，自动颁发证书
     *
     * @param adjustReqVO 改分信息
     * @param userId 用户编号
     * @return 改分结果，包含证书是否受影响
     */
    ExamMarkAdjustRespVO adjustScore(@Valid ExamMarkAdjustReqVO adjustReqVO, Long userId);

    /**
     * 将人工阅卷完成的答卷退回重阅，并记录流水；保留原得分与评语，供阅卷人参考修改
     *
     * @param returnReqVO 退回信息
     * @param userId 用户编号
     */
    void returnRemark(@Valid ExamMarkReturnReqVO returnReqVO, Long userId);

    /**
     * 单份公布已完成答卷的成绩；考生及格的，自动颁发证书。可以重复调用
     *
     * @param answerId 答卷编号
     */
    void publishAnswerScore(Long answerId);

    /**
     * 执行试题勘误：对已交卷的答卷重新判分，答题中的答卷在交卷时按新答案判分
     *
     * 只影响当前考试，不修改题库原题与试卷；人工定分的试题不受影响。
     * 每份答卷使用独立事务，可以重复执行，不会重复计分；改分流水记录在阅卷流水中
     *
     * @param reqVO 勘误信息
     * @param userId 操作人编号
     * @return 影响
     */
    ExamCorrectionResultRespVO createCorrection(@Valid ExamCorrectionSaveReqVO reqVO, Long userId);

    /**
     * 查询答卷的阅卷流水列表，按时间倒序；流水不可变，因此没有更新、删除方法
     *
     * @param answerId 答卷编号
     * @return 阅卷流水列表
     */
    List<ExamMarkRecordDO> getMarkRecordListByAnswerId(Long answerId);

}
