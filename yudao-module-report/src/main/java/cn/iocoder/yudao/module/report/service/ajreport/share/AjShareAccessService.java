package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import com.alibaba.fastjson.JSONObject;

import java.util.List;

// TODO @AI：方法注释；
/**
 * AJ 报表分享 Service 接口（匿名访问端）
 *
 * 匿名请求没有登录用户：调用方（Controller）负责用 allowed-tenant-id 切换租户；这里每次请求都重新查库校验
 *
 * @author 芋道源码
 */
public interface AjShareAccessService {

    /**
     * 获得分享的基本信息：报表类型、名称、是否需要分享码
     *
     * 分享不存在、禁用、过期，或其报表不存在、禁用，统一抛「链接已失效」
     */
    // TODO @AI：是不是 service 只返回某个？controller 做逻辑，更干净点？
    AjShareInfoRespVO getShareInfo(String code);

    /**
     * 校验分享码并签发访问令牌
     *
     * 输错计数放 Redis，达到上限后锁定，锁定期间即使分享码正确也拒绝；成功后清零。没有设分享码的分享不需要分享码
     */
    AjShareVerifyRespVO verify(AjShareVerifyReqVO reqVO);

    /**
     * 校验访问令牌，并重新查库校验分享和报表，供匿名访问接口调用（含 Excel 的匿名接口）
     *
     * 校验项：令牌签名与有效期；分享存在（未逻辑删除）、未过期、种子摘要一致；报表存在、启用、编号与令牌一致、类型与期望一致。
     * 任何一项不满足，统一抛「链接已失效」，不区分原因
     *
     * @param accessToken        访问令牌（请求头 Aj-Share-Token）
     * @param expectedReportType 期望的报表类型，见 AjReportTypeEnum：report_screen 或 report_excel
     * @return 分享记录；调用方据此取 reportCode，不得使用请求里的 reportCode
     */
    AjShareDO validateAccess(String accessToken, String expectedReportType);

    /**
     * 匿名访问大屏：形状同管理端的大屏详情
     */
    AjDashboardObjectVO getDashboard(String accessToken);

    /**
     * 匿名访问大屏取数：数据集编码必须在该报表已保存组件引用的数据集里，否则拒绝
     */
    List<JSONObject> getDashboardData(String accessToken, AjDashboardChartReqVO reqVO);

}
