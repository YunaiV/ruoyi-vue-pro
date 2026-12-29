package cn.iocoder.yudao.module.exam.service.mark;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 阅卷 Service 接口
 *
 * 阅卷人只能处理自己负责的考试；拥有“查看全部”权限的用户，不受阅卷人限制
 *
 * @author 芋道源码
 */
public interface ExamMarkService {

    /**
     * 查询可以阅卷的考试列表
     *
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 考试列表
     */
    List<ExamExaminationDO> getMarkExamList(Long userId, boolean queryAll);

    /**
     * 查询阅卷的答卷分页
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 答卷分页
     */
    PageResult<ExamMarkAnswerRespVO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Long userId, boolean queryAll);

    /**
     * 查询阅卷的答卷详情；匿名阅卷时，不返回考生信息
     *
     * @param answerId 答卷编号
     * @param userId 用户编号
     * @param queryAll 是否查看全部
     * @return 答卷详情
     */
    ExamAnswerDetailRespVO getMarkAnswerDetail(Long answerId, Long userId, boolean queryAll);

    /**
     * 查询管理员的答卷详情
     *
     * @param answerId 答卷编号
     * @return 答卷详情
     */
    ExamAnswerDetailRespVO getAnswerDetail(Long answerId);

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
