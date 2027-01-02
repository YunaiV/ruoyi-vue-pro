package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerAuditReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerBatchRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportExcelRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import jakarta.validation.Valid;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 答卷【写】Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyAnswerUpdateService {

    // ========== 答卷管理 ==========

    /**
     * 后台补录答卷，按当前线上版本校验与计分
     * <p>
     * 不限制收集状态、截止时间与填写次数，不要求短信验证码；仍占用名额与回收总量，并校验答案不可重复。
     * 不能处于事务中
     *
     * @param createReqVO 补录信息
     * @param userId 用户编号
     * @return 答卷编号
     */
    Long createAnswer(@Valid SurveyAnswerCreateReqVO createReqVO, Long userId);

    /**
     * 后台编辑有效答卷，按答卷所属版本重新校验与计分，同步更新名额并写入投递日志
     *
     * @param updateReqVO 编辑信息
     * @param userId 用户编号
     */
    void updateAnswer(@Valid SurveyAnswerUpdateReqVO updateReqVO, Long userId);

    /**
     * 后台补录或编辑答卷时，上传附件
     *
     * @param uploadReqVO 上传信息
     * @param userId 用户编号
     * @return 附件信息；匿名问卷不返回原始文件名
     */
    SurveyUploadRespVO uploadFile(@Valid SurveyAnswerUploadReqVO uploadReqVO, Long userId);

    /**
     * 后台补录或编辑答卷时，识别图片用于回填答案；只支持已开启识图填表的题目，按用户限制识别频率
     *
     * @param reqVO 题目与图片
     * @param userId 用户编号
     * @return 识别结果
     */
    SurveyOcrRecognizeRespVO recognizeOcr(@Valid SurveyAnswerOcrRecognizeReqVO reqVO, Long userId);

    /**
     * 获得答卷导入模板，按当前线上版本中支持导入的题目生成
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 文件名、表头与填写说明
     */
    SurveyExportExcelRespBO getImportTemplate(Long surveyId, Long userId);

    /**
     * 从 Excel 批量导入答卷；每行独立事务，单行失败不影响其它
     *
     * @param surveyId 问卷编号
     * @param file Excel 文件
     * @param userId 用户编号
     * @return 导入结果
     */
    SurveyAnswerImportRespVO importAnswerList(Long surveyId, MultipartFile file, Long userId);

    /**
     * 批量作废或恢复答卷；每份独立事务，单份失败不影响其它
     *
     * @param updateReqVO 答卷编号与目标状态
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerUpdateStatusRespVO updateAnswerStatusList(@Valid SurveyAnswerUpdateStatusReqVO updateReqVO, Long userId);

    /**
     * 批量审核答卷；只能审核有效答卷，可以重复审核，单份失败不影响其它
     *
     * @param auditReqVO 答卷编号与审核结果
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerBatchRespVO auditAnswerList(@Valid SurveyAnswerAuditReqVO auditReqVO, Long userId);

    /**
     * 核销答卷；已经核销时抛出异常，并提示核销时间
     *
     * @param checkInReqVO 问卷编号，以及核销码或答卷编号
     * @param userId 用户编号
     * @return 核销结果
     */
    SurveyAnswerCheckInRespVO checkInAnswer(@Valid SurveyAnswerCheckInReqVO checkInReqVO, Long userId);

    /**
     * 删除答卷，移入回收站，仅负责人或管理员可操作
     *
     * @param id 答卷编号
     * @param userId 用户编号
     */
    void deleteAnswer(Long id, Long userId);

    /**
     * 从回收站恢复答卷，仅负责人或管理员可操作；有效答卷重新占用填报次数、名额与回收总量，不足时抛出异常
     *
     * @param id 答卷编号
     * @param userId 用户编号
     */
    void restoreRecycledAnswer(Long id, Long userId);

    /**
     * 从回收站批量恢复答卷；每份独立事务，单份失败不影响其它
     *
     * @param ids 答卷编号列表
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerBatchRespVO restoreRecycledAnswerList(Collection<Long> ids, Long userId);

    /**
     * 彻底删除回收站中的答卷，不能恢复，仅负责人或管理员可操作
     *
     * @param id 答卷编号
     * @param userId 用户编号
     */
    void purgeRecycledAnswer(Long id, Long userId);

    /**
     * 批量彻底删除回收站中的答卷；每份独立事务，单份失败不影响其它
     *
     * @param ids 答卷编号列表
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerBatchRespVO purgeRecycledAnswerList(Collection<Long> ids, Long userId);

    /**
     * 删除问卷的全部答卷
     *
     * @param surveyId 问卷编号
     */
    void deleteAnswerListBySurveyId(Long surveyId);

    // ========== 填报 ==========

    /**
     * 打开填报表单时，记录填写人的首次打开时间，提交时据此确认作答用时；重复打开不会重新计时，提交成功后清除
     * <p>
     * 调用前需完成身份校验
     *
     * @param submitBO 填写信息，只使用问卷与身份；身份须与提交时一致
     * @return 从首次打开开始计算的已用时，单位：秒；没有设置答题限时与最短答题时长，或无法识别填写人时返回空
     */
    Integer openAnswerForm(SurveySubmitReqBO submitBO);

    /**
     * 打开填报表单时抽题；填写人此前抽过的，继续使用原来的结果，提交成功后清除
     * <p>
     * 调用前需完成身份校验
     *
     * @param submitBO 填写信息，只使用问卷与身份；身份须与提交时一致
     * @return 抽中的题目 Key，按题序；没有开启卷内随机抽题时返回空
     */
    List<String> drawQuestionList(SurveySubmitReqBO submitBO);

    /**
     * 上传附件；调用前需完成身份校验，累计大小超过单个问卷的上限时抛出异常
     *
     * @param survey 问卷
     * @param version 打开表单时的版本号；为空时按当前线上版本校验
     * @param questionKey 题目 Key
     * @param file 文件
     * @return 附件信息；匿名问卷不返回原始文件名
     */
    SurveyUploadRespVO uploadFile(SurveyDO survey, Integer version, String questionKey, MultipartFile file);

    /**
     * 识别图片用于回填答案；调用前需完成身份校验
     *
     * @param survey 问卷
     * @param version 打开表单时的版本号；为空时按当前线上版本校验
     * @param questionKey 题目 Key
     * @param file 图片
     * @param rateLimitKey 限频对象，例如 ip:127.0.0.1、user:1
     * @param surveyMaxCount 单个问卷每分钟的最大识别次数；为空时不限制
     * @return 识别结果
     */
    SurveyOcrRecognizeRespVO recognizeOcr(SurveyDO survey, Integer version, String questionKey, MultipartFile file,
                                          String rateLimitKey, Integer surveyMaxCount);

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
     * @param wechatOpenid 微信 openid，问卷没有开启微信授权时为空
     */
    void deleteAnswerDraft(Long surveyId, SurveyRespondentDO respondent, Long userId, String wechatOpenid);

    /**
     * 修改有效答卷的答案，同步更新名额并写入投递日志；自助修改与后台编辑共用
     *
     * @param surveyId 问卷编号
     * @param id 答卷编号
     * @param function 修改逻辑；入参为最新的答卷，返回需要更新的答案与得分
     */
    void updateAnswer(Long surveyId, Long id, Function<SurveyAnswerDO, SurveyAnswerDO> function);

    /**
     * 为可见、且还没有编号的随机编号题生成编号，直接写入传入的答案；用于修改答卷后才显示的题目
     * <p>
     * 须在 {@link #updateAnswer(Long, Long, Function)} 的修改逻辑中调用，此时问卷已锁定，并发时不会生成相同编号
     *
     * @param surveyId 问卷编号
     * @param schema 答卷所属版本的内容
     * @param result 修改后的逻辑计算结果
     * @param answers 修改后的答案
     */
    void fillRandomNumbers(Long surveyId, SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> answers);

}
