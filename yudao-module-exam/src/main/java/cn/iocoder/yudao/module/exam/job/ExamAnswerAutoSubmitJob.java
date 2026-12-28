package cn.iocoder.yudao.module.exam.job;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamResultService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 考试答卷自动收卷 Job
 *
 * 依次执行：超时未交卷的答卷自动收卷、已结束的考试公布成绩并颁发证书。
 * 每份答卷、每场考试独立处理，单个失败不影响其它；都可以重复执行，因此不记录执行进度
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class ExamAnswerAutoSubmitJob implements JobHandler {

    /**
     * 每次处理的答卷数量
     */
    private static final int BATCH_SIZE = 500;
    /**
     * 每批查询的已结束考试数量
     */
    private static final int EXAM_BATCH_SIZE = 100;
    /**
     * 每次执行最多查询的已结束考试批数，避免单次执行时间过长
     */
    // TODO @AI：我们一般通过 Short MAX；
    private static final int EXAM_MAX_ROUNDS = 10;

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamResultService resultService;

    @Override
    @TenantJob
    public String execute(String param) {
        int submitCount = submitTimeoutAnswers();
        int examCount = handleEndedExams();
        return StrUtil.format("自动收卷 {} 份，公布成绩 {} 场", submitCount, examCount);
    }

    /**
     * 超时未交卷的答卷自动收卷；每次最多处理 {@link #BATCH_SIZE} 份，剩余的由下次执行处理
     *
     * @return 收卷成功的答卷数
     */
    private int submitTimeoutAnswers() {
        int count = 0;
        List<Long> answerIds = answerService.getTimeoutAnswerIdList(BATCH_SIZE);
        for (Long answerId : answerIds) {
            try {
                if (answerService.submitAnswer(answerId, ExamSubmitTypeEnum.TIMEOUT.getType())) {
                    count++;
                }
            } catch (Exception ex) {
                log.error("[submitTimeoutAnswers][答卷({}) 自动收卷失败]", answerId, ex);
            }
        }
        return count;
    }

    /**
     * 已结束但未公布成绩的考试：公布成绩并颁发证书；按编号分批查询，最多处理 {@link #EXAM_MAX_ROUNDS} 批，剩余的由下次执行处理
     *
     * @return 处理成功的考试数
     */
    private int handleEndedExams() {
        int count = 0;
        Long lastId = 0L;
        for (int round = 0; round < EXAM_MAX_ROUNDS; round++) {
            List<ExamExaminationDO> exams = examService.getScoreUnpublishedEndedExamList(lastId, EXAM_BATCH_SIZE);
            for (ExamExaminationDO exam : exams) {
                lastId = exam.getId();
                try {
                    resultService.handleExamEnded(exam);
                    count++;
                } catch (Exception ex) {
                    log.error("[handleEndedExams][考试({}) 公布成绩失败]", exam.getId(), ex);
                }
            }
            if (exams.size() < EXAM_BATCH_SIZE) {
                break;
            }
        }
        return count;
    }

}
