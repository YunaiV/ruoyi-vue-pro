package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import jakarta.validation.Valid;
import org.springframework.web.multipart.MultipartFile;

import java.util.function.Function;

/**
 * 答卷【写】Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyAnswerUpdateService {

    // ========== 答卷管理 ==========

    /**
     * 批量作废或恢复答卷；每份独立事务，单份失败不影响其它
     *
     * @param updateReqVO 答卷编号与目标状态
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerUpdateStatusRespVO updateAnswerStatusList(@Valid SurveyAnswerUpdateStatusReqVO updateReqVO, Long userId);

    /**
     * 删除答卷，仅负责人或管理员可操作
     *
     * @param id 答卷编号
     * @param userId 用户编号
     */
    void deleteAnswer(Long id, Long userId);

    /**
     * 删除问卷的全部答卷
     *
     * @param surveyId 问卷编号
     */
    void deleteAnswerListBySurveyId(Long surveyId);

    // ========== 填报 ==========

    /**
     * 上传附件；调用前需完成身份校验
     *
     * @param survey 问卷
     * @param version 打开表单时的版本号；为空时按当前线上版本校验
     * @param questionKey 题目 Key
     * @param file 文件
     * @return 附件信息；匿名问卷不返回原始文件名
     */
    SurveyUploadRespVO uploadFile(SurveyDO survey, Integer version, String questionKey, MultipartFile file);

    /**
     * 向手机号题填写的手机号发送短信验证码；调用前需完成身份校验、收集状态与发送频率校验
     *
     * @param survey 问卷
     * @param questionKey 题目 Key，须为当前线上版本中开启短信验证码校验的手机号题
     * @param mobile 手机号
     * @param userIp 用户 IP
     */
    void sendSmsCode(SurveyDO survey, String questionKey, String mobile, String userIp);

    /**
     * 提交答卷：依次完成幂等判断、状态与限次校验、服务端重算、IP 限次、落库
     * <p>
     * 调用前需完成身份校验，且不能处于事务中
     *
     * @param submitBO 提交请求
     * @return 提交结果；重复提交时只返回重复标识，不返回得分
     */
    SurveySubmitRespVO submit(SurveySubmitReqBO submitBO);

    /**
     * 云端暂存答卷草稿，覆盖该填写人原有的草稿；不校验答案，不计入答卷
     * <p>
     * 调用前需完成身份校验；没有稳定身份或问卷未开启暂存时，抛出异常
     *
     * @param submitBO 填写内容，只使用问卷、身份、版本号、答案与作答用时
     */
    void saveAnswerDraft(SurveySubmitReqBO submitBO);

    /**
     * 删除填写人在云端暂存的答卷草稿；没有稳定身份时不处理
     *
     * @param surveyId 问卷编号
     * @param respondent 填报对象，可为空
     * @param userId 内部员工编号，公开填报为空
     */
    void deleteAnswerDraft(Long surveyId, SurveyRespondentDO respondent, Long userId);

    /**
     * 自助修改有效答卷的答案，同步更新名额并写入投递日志
     *
     * @param surveyId 问卷编号
     * @param id 答卷编号
     * @param function 修改逻辑；入参为最新的答卷，返回需要更新的答案与得分
     */
    void updateAnswer(Long surveyId, Long id, Function<SurveyAnswerDO, SurveyAnswerDO> function);

}
