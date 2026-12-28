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

    // TODO @AI：注释；
    private int submitTimeoutAnswers() {
        int count = 0;
        // TODO @AI： answerService.getTimeoutAnswerIdList(BATCH_SIZE)；get 到变量，在进行后续的 for；agents md 补充下；
        for (Long answerId : answerService.getTimeoutAnswerIdList(BATCH_SIZE)) {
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

    // TODO @AI：注释；
    private int handleEndedExams() {
        int count = 0;
        Long lastId = 0L;
        List<ExamExaminationDO> exams;
        // TODO @AI：不要死循环，for 到一个上限值；
        do {
            exams = examService.getScoreUnpublishedEndedExamList(lastId, EXAM_BATCH_SIZE);
            for (ExamExaminationDO exam : exams) {
                lastId = exam.getId();
                try {
                    resultService.handleExamEnded(exam);
                    count++;
                } catch (Exception ex) {
                    log.error("[handleEndedExams][考试({}) 公布成绩失败]", exam.getId(), ex);
                }
            }
        } while (exams.size() == EXAM_BATCH_SIZE);
        return count;
    }

}
