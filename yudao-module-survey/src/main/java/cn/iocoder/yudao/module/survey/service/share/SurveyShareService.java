package cn.iocoder.yudao.module.survey.service.share;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.*;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 问卷分享 Service 接口：公开填报、公开查询
 *
 * 无需登录，由短码或查询码定位问卷，切换到问卷所属租户后执行，并校验门禁；拒绝内部问卷
 *
 * @author 芋道源码
 */
public interface SurveyShareService {

    // ========== 公开填报 ==========

    /**
     * 获得公开问卷的状态与门禁，不含题目；同时累计浏览数
     *
     * @param code 问卷短码
     * @return 公开问卷
     */
    SurveyShareRespVO getSurvey(String code);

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
     * 提交答卷
     *
     * @param reqVO 门禁信息与答案
     * @param ip 用户 IP
     * @param userAgent 浏览器 UA
     * @return 提交结果
     */
    SurveySubmitRespVO submit(@Valid SurveyShareSubmitReqVO reqVO, String ip, String userAgent);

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

}
