package cn.iocoder.yudao.module.survey.service.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.*;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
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
     * 获得公开问卷的状态与门禁，不含题目；同时累计浏览数，开启微信授权的问卷在授权成功后累计
     *
     * @param code 问卷短码
     * @param channelCode 渠道码，可为空；渠道已停用时抛出异常
     * @param ip 用户 IP
     * @param deviceId 设备标识
     * @return 公开问卷
     */
    SurveyShareRespVO getSurvey(String code, String channelCode, String ip, String deviceId);

    /**
     * 校验公开问卷的门禁并签发访问凭证；没有门禁的问卷同样需要先换取凭证
     *
     * @param reqVO 门禁信息
     * @param wechatToken 微信授权的访问凭证，由 {@link #verifyWechat} 签发；没有开启微信授权时可为空
     * @param ip 用户 IP
     * @param userAgent 浏览器 UA
     * @return 访问凭证，只能用于公开填报
     */
    SurveyShareVerifyRespVO verifySurvey(@Valid SurveyShareGateReqVO reqVO, String wechatToken, String ip, String userAgent);

    /**
     * 获得微信网页授权的跳转地址
     *
     * @param code 问卷短码
     * @param redirectUri 授权后的回调地址
     * @return 跳转地址
     */
    String getWechatAuthUrl(String code, String redirectUri);

    /**
     * 使用微信授权码识别填写人并签发访问凭证；该凭证只证明微信身份，还需要通过 {@link #verifySurvey} 换取公开填报的凭证
     *
     * @param reqVO 微信授权信息
     * @param userAgent 浏览器 UA
     * @return 访问凭证，只能用于校验门禁
     */
    SurveyShareVerifyRespVO verifyWechat(@Valid SurveyShareWechatVerifyReqVO reqVO, String userAgent);

    /**
     * 获得微信 JS-SDK 签名；公众号未配置或请求失败时抛出异常
     *
     * @param code 问卷短码
     * @param url 当前页面地址，忽略 # 及其后面部分
     * @return 微信 JS-SDK 签名
     */
    SurveyShareWechatJsapiRespVO getWechatJsapiSignature(String code, String url);

    /**
     * 获得填报表单；设置了答题限时或最短答题时长时，记录首次打开时间
     *
     * @param shareToken 访问凭证
     * @param userAgent 浏览器 UA
     * @param deviceId 识别后的设备标识，无法识别时为空
     * @return 填报表单
     */
    SurveyFormRespVO getForm(String shareToken, String userAgent, String deviceId);

    /**
     * 获得名额余量
     *
     * @param shareToken 访问凭证
     * @return 名额余量
     */
    SurveyFormQuotaRespVO getQuota(String shareToken);

    /**
     * 搜索选择题的选项
     *
     * @param shareToken 访问凭证
     * @param reqVO 搜索条件
     * @return 选项列表
     */
    List<SurveyOption> searchOptionList(String shareToken, SurveyShareOptionSearchReqVO reqVO);

    /**
     * 上传附件，按 IP 与问卷限制上传频率
     *
     * @param shareToken 访问凭证
     * @param reqVO 题目与文件
     * @param ip 用户 IP
     * @return 附件信息
     */
    SurveyUploadRespVO uploadFile(String shareToken, @Valid SurveyShareUploadReqVO reqVO, String ip);

    /**
     * 识别图片，用于回填答案；只支持已开启识图填表的题目，按 IP 限制识别频率
     *
     * @param shareToken 访问凭证
     * @param reqVO 题目与图片
     * @param ip 用户 IP
     * @param userAgent 浏览器 UA
     * @return 识别结果
     */
    SurveyOcrRecognizeRespVO recognizeOcr(String shareToken, @Valid SurveyShareOcrRecognizeReqVO reqVO, String ip,
                                          String userAgent);

    /**
     * 发送手机号题的短信验证码，按 IP 与问卷限制发送频率
     *
     * @param shareToken 访问凭证
     * @param reqVO 题目与手机号
     * @param ip 用户 IP
     */
    void sendSmsCode(String shareToken, @Valid SurveyShareSmsCodeSendReqVO reqVO, String ip);

    /**
     * 提交答卷
     *
     * @param shareToken 访问凭证
     * @param reqVO 答案
     * @param ip 用户 IP
     * @param userAgent 浏览器 UA
     * @param deviceId 识别后的设备标识，无法识别时为空；不直接使用 reqVO 中的值，它没有经过校验
     * @return 提交结果
     */
    SurveySubmitRespVO submit(String shareToken, @Valid SurveyShareSubmitReqVO reqVO, String ip, String userAgent,
                              String deviceId);

    /**
     * 云端暂存答卷草稿；仅外部白名单支持，其它访问模式无法识别填写人，抛出异常
     *
     * @param shareToken 访问凭证
     * @param reqVO 答案
     */
    void saveDraft(String shareToken, @Valid SurveyShareDraftSaveReqVO reqVO);

    /**
     * 删除云端暂存的答卷草稿
     *
     * @param shareToken 访问凭证
     */
    void deleteDraft(String shareToken);

    // ========== 草稿预览 ==========

    /**
     * 生成草稿预览码，要求问卷的可见权限
     *
     * @param id 问卷编号
     * @param userId 用户编号
     * @return 预览码，30 分钟内有效
     */
    String createPreviewCode(Long id, Long userId);

    /**
     * 获得草稿预览表单；不要求已发布，不累计浏览数，名额按设置的上限演示
     *
     * @param code 预览码
     * @return 填报表单；尚未发布时版本号为空
     */
    SurveyFormRespVO getPreviewForm(String code);

    // ========== 公开查询 ==========

    /**
     * 获得公开查询页
     *
     * @param queryCode 查询码
     * @return 公开查询页
     */
    SurveyShareQueryRespVO getQuery(String queryCode);

    /**
     * 验证公开查询页并签发访问凭证；密码不正确时同样签发，由后续查询返回与没有匹配的答卷相同的结果，避免试探密码
     *
     * @param reqVO 查询码与查询密码
     * @param ip 用户 IP
     * @return 访问凭证，只能用于该查询页
     */
    SurveyShareVerifyRespVO verifyQuery(@Valid SurveyShareQueryVerifyReqVO reqVO, String ip);

    /**
     * 按条件精确查询有效答卷，只返回可见题目；没有匹配时计入失败次数
     *
     * @param shareToken 访问凭证
     * @param reqVO 查询条件
     * @param ip 用户 IP
     * @return 匹配的答卷，最多 20 份；没有匹配或密码不正确时为空列表
     */
    List<SurveyShareQueryAnswerRespVO> getQueryAnswerList(String shareToken, @Valid SurveyShareQueryReqVO reqVO,
                                                          String ip);

    /**
     * 获得待修改的答卷详情，包含字段权限与名额余量；重新校验查询条件，不允许修改时抛出异常
     *
     * @param shareToken 访问凭证
     * @param reqVO 查询条件与答卷编号
     * @param ip 用户 IP
     * @return 答卷详情
     */
    SurveyShareQueryAnswerDetailRespVO getQueryAnswer(String shareToken, @Valid SurveyShareQueryAnswerReqVO reqVO,
                                                      String ip);

    /**
     * 修改查询到的答卷；重新校验查询条件，只能修改权限为可修改的题目，且不能影响其它题目
     *
     * @param shareToken 访问凭证
     * @param reqVO 查询条件、答卷编号与答案
     * @param ip 用户 IP
     */
    void updateQueryAnswer(String shareToken, @Valid SurveyShareQueryUpdateReqVO reqVO, String ip);

    // ========== 公开统计报表 ==========

    /**
     * 获得公开统计报表的基本信息，不含统计数据；未开启时抛出异常
     *
     * @param code 问卷短码
     * @return 公开统计报表
     */
    SurveyShareReportRespVO getReport(String code);

    /**
     * 校验公开统计报表的访问密码并签发访问凭证；密码不正确时抛出异常，并计入失败次数
     *
     * @param reqVO 短码与访问密码
     * @param ip 用户 IP
     * @return 访问凭证，只能用于公开统计报表
     */
    SurveyShareVerifyRespVO verifyReport(@Valid SurveyShareReportVerifyReqVO reqVO, String ip);

    /**
     * 获得公开统计报表的聚合数据，不含任何单份答卷的作答内容；未开启时抛出异常
     *
     * @param shareToken 访问凭证
     * @return 聚合数据
     */
    SurveyShareReportDataRespVO getReportData(String shareToken);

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
