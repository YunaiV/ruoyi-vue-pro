package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;

import java.util.List;
import java.util.Map;

/**
 * AJ 报表分享 Service 接口（匿名访问端）
 *
 * 匿名请求没有可信的租户：调用方（Controller）先用 {@link #getTenantIdByShareCode(String)} 或 {@link #getTenantIdByAccessToken(String)}
 * 按库里的分享记录定位租户，再切换到该租户调用其它方法；这里每次请求都重新查库校验
 *
 * @author 芋道源码
 */
public interface AjShareAccessService {

    /**
     * 获得分享的基本信息：报表类型、名称、是否需要分享码
     *
     * 分享不存在、禁用、过期，或其报表不存在、禁用，统一抛「链接已失效」
     *
     * @param code 分享编码
     * @return 分享基本信息，不含分享码和令牌
     */
    AjShareInfoRespVO getShareInfo(String code);

    /**
     * 校验分享码并签发访问令牌
     *
     * 输错计数放 Redis，达到上限后锁定，锁定期间即使分享码正确也拒绝；成功后清零。没有设分享码的分享不需要分享码
     *
     * @param reqVO 分享编码、分享码
     * @return 访问令牌及其有效期
     */
    AjShareVerifyRespVO verify(AjShareVerifyReqVO reqVO);

    /**
     * 校验访问令牌，并重新查库校验分享和报表，供匿名访问接口调用
     *
     * 校验项：令牌签名与有效期；分享存在（未逻辑删除）、未过期、种子摘要一致；报表存在、启用、编号与令牌一致、类型与期望一致。
     * 任何一项不满足，统一抛「链接已失效」，不区分原因
     *
     * 下游读取内容、取数都按返回的这一行的编号进行，不再按编码查：令牌校验通过之后报表被删除、
     * 同编码重建，已经开始的请求也读不到新报表
     *
     * @param accessToken        访问令牌（请求头 Aj-Share-Token）
     * @param expectedReportType 期望的报表类型，见 AjReportTypeEnum
     * @return 报表的元数据（不含设计内容）
     */
    AjReportDO validateAccess(String accessToken, String expectedReportType);

    /**
     * 校验访问令牌对应一个有效的数据报表（Excel、Word、PDF）分享，校验项同 {@link #validateAccess(String, String)}
     *
     * 数据报表的匿名接口不区分 Excel、Word、PDF：下游按返回的这一行的编号和类型取内容、分派处理
     *
     * @param accessToken 访问令牌
     * @return 报表的元数据（不含设计内容）
     */
    AjReportDO validateDocumentAccess(String accessToken);

    /**
     * 匿名访问大屏：形状同管理端的大屏详情
     *
     * @param accessToken 访问令牌
     * @return 大屏详情
     */
    AjDashboardDesignRespVO getDashboard(String accessToken);

    /**
     * 匿名访问大屏取数：数据集编码必须在该报表已保存组件引用的数据集里，否则拒绝
     *
     * @param accessToken 访问令牌
     * @param reqVO       取数请求
     * @return 数据行：列名 -> 值
     */
    List<Map<String, Object>> getDashboardData(String accessToken, AjDashboardGetDataReqVO reqVO);

    /**
     * 匿名访问大屏表格组件分页取数（上游跟进 UP-F23）：令牌、数据集范围的校验同 {@link #getDashboardData}
     *
     * @param accessToken 访问令牌
     * @param reqVO       取数请求，contextData 带 pageNo、pageSize
     * @return 当页数据行和总数
     */
    PageResult<Map<String, Object>> getDashboardDataPage(String accessToken, AjDashboardGetDataReqVO reqVO);

    // ========== 多租户 ==========

    /**
     * 按分享编码获得分享所属的租户编号，并校验租户可用（未禁用、未过期）
     *
     * 只用这一次查询忽略租户，不采用请求头里的租户编号；分享不存在、已删除，或租户不可用，统一抛「链接已失效」
     *
     * @param shareCode 分享编码
     * @return 租户编号
     */
    // DONE @AI：getTenantIdByShareCode？还是 Code 这样更统一点；已统一为 getTenantIdByShareCode(String shareCode)
    Long getTenantIdByShareCode(String shareCode);

    /**
     * 按访问令牌获得分享所属的租户编号，同 {@link #getTenantIdByShareCode(String)}
     *
     * 这里只校验令牌的签名和有效期，切换租户后仍须调用 {@link #validateAccess(String, String)} 完整校验
     *
     * @param accessToken 访问令牌
     * @return 租户编号
     */
    // DONE @AI：getTenantIdByAccessToken
    Long getTenantIdByAccessToken(String accessToken);

}
