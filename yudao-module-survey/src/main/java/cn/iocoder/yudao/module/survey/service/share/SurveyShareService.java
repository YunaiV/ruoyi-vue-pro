package cn.iocoder.yudao.module.survey.service.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.*;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 问卷分享 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyShareService {

    // ========== 公开填报 ==========

    /**
     * 获得公开问卷的状态与门禁，不含题目；同时累计浏览数
     *
     * @param code 问卷短码
     * @param channelCode 渠道码，可为空；渠道已停用时抛出异常
     * @param ip 用户 IP
     * @param deviceId 设备标识
     * @return 公开问卷
     */
    SurveyShareRespVO getSurvey(String code, String channelCode, String ip, String deviceId);

    /**
     * 通过门禁后获得填报表单
     *
     * @param reqVO 门禁信息
     * @param ip 用户 IP
     * @return 填报表单
     */
    SurveyFormRespVO getForm(@Valid SurveyShareGateReqVO reqVO, String ip);

    /**
     * 通过门禁后获得名额余量
     *
     * @param reqVO 门禁信息
     * @param ip 用户 IP
     * @return 名额余量
     */
    SurveyFormQuotaRespVO getQuota(@Valid SurveyShareGateReqVO reqVO, String ip);

    /**
     * 通过门禁后上传附件
     *
     * @param reqVO 门禁信息与文件
     * @param ip 用户 IP
     * @return 附件信息
     */
    SurveyUploadRespVO uploadFile(@Valid SurveyShareUploadReqVO reqVO, String ip);

    /**
     * 通过门禁后发送手机号题的短信验证码，按 IP 与问卷限制发送频率
     *
     * @param reqVO 门禁信息、题目与手机号
     * @param ip 用户 IP
     */
    void sendSmsCode(@Valid SurveyShareSmsCodeSendReqVO reqVO, String ip);

    /**
     * 提交答卷
     *
     * @param reqVO 门禁信息与答案
     * @param ip 用户 IP
     * @param userAgent 浏览器 UA
     * @param deviceId 识别后的设备标识，无法识别时为空；不直接使用 reqVO 中的值，它没有经过校验
     * @return 提交结果
     */
    SurveySubmitRespVO submit(@Valid SurveyShareSubmitReqVO reqVO, String ip, String userAgent, String deviceId);

    /**
     * 通过门禁后云端暂存答卷草稿；仅外部白名单支持，其它访问模式无法识别填写人，抛出异常
     *
     * @param reqVO 门禁信息与答案
     * @param ip 用户 IP
     */
    void saveDraft(@Valid SurveyShareDraftSaveReqVO reqVO, String ip);

    /**
     * 通过门禁后删除云端暂存的答卷草稿
     *
     * @param reqVO 门禁信息
     * @param ip 用户 IP
     */
    void deleteDraft(@Valid SurveyShareGateReqVO reqVO, String ip);

    // ========== 草稿预览 ==========

    /**
     * 生成草稿预览令牌，要求问卷的可见权限
     *
     * @param id 问卷编号
     * @param userId 用户编号
     * @return 预览令牌，30 分钟内有效
     */
    String createPreviewToken(Long id, Long userId);

    /**
     * 获得草稿预览表单；不要求已发布，不累计浏览数，名额按设置的上限演示
     *
     * @param token 预览令牌
     * @return 填报表单；尚未发布时版本号为空
     */
    SurveyFormRespVO getPreviewForm(String token);

    // ========== 公开查询 ==========

    /**
     * 获得公开查询页
     *
     * @param queryCode 查询码
     * @return 公开查询页
     */
    SurveyShareQueryRespVO getQuery(String queryCode);

    /**
     * 按条件精确查询有效答卷，只返回可见题目；没有匹配时计入失败次数
     *
     * @param reqVO 查询条件
     * @param ip 用户 IP
     * @return 匹配的答卷，最多 20 份；没有匹配或密码不正确时为空列表
     */
    List<SurveyShareQueryAnswerRespVO> getQueryAnswerList(@Valid SurveyShareQueryReqVO reqVO, String ip);

    /**
     * 获得待修改的答卷详情，包含字段权限与名额余量；重新校验密码与查询条件，不允许修改时抛出异常
     *
     * @param reqVO 查询条件与答卷编号
     * @param ip 用户 IP
     * @return 答卷详情
     */
    SurveyShareQueryAnswerDetailRespVO getQueryAnswer(@Valid SurveyShareQueryAnswerReqVO reqVO, String ip);

    /**
     * 修改查询到的答卷；重新校验密码与查询条件，只能修改权限为可修改的题目，且不能影响其它题目
     *
     * @param reqVO 查询条件、答卷编号与答案
     * @param ip 用户 IP
     */
    void updateQueryAnswer(@Valid SurveyShareQueryUpdateReqVO reqVO, String ip);

    // ========== 公开统计报表 ==========

    /**
     * 获得公开统计报表的基本信息，不含统计数据；未开启时抛出异常
     *
     * @param code 问卷短码
     * @return 公开统计报表
     */
    SurveyShareReportRespVO getReport(String code);

    /**
     * 获得公开统计报表的聚合数据，不含任何单份答卷的作答内容；未开启、密码不正确时抛出异常，后者计入失败次数
     *
     * @param reqVO 短码与访问密码
     * @param ip 用户 IP
     * @return 聚合数据
     */
    SurveyShareReportDataRespVO getReportData(@Valid SurveyShareReportDataReqVO reqVO, String ip);

    // ========== 开放数据同步 ==========

    /**
     * 获得题目字段，覆盖历史版本已删除的题目；未开启或密钥不正确时抛出异常，并计入失败次数
     *
     * @param code 问卷短码
     * @param apiKey 密钥
     * @param ip 用户 IP
     * @return 题目字段；尚未发布时字段为空列表
     */
    SurveyOpenSyncFieldsRespVO getSyncFields(String code, String apiKey, String ip);

    /**
     * 获得有效答卷分页，匿名答卷已隐藏身份；未开启或密钥不正确时抛出异常，并计入失败次数
     *
     * @param reqVO 分页查询
     * @param apiKey 密钥
     * @param ip 用户 IP
     * @return 答卷分页
     */
    PageResult<SurveyOpenSyncAnswerRespVO> getSyncAnswerPage(@Valid SurveyOpenSyncAnswerPageReqVO reqVO,
                                                             String apiKey, String ip);

}
