package cn.iocoder.yudao.module.report.framework.ajreport.core.web;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_TENANT_NOT_ALLOWED;

// TODO @AI：【租户相关】需要在设计下！CANCEL：待用户决定多租户方案，本轮不改。现状是单租户闸门：AJ 原表没有租户列，
// 只放行 allowed-tenant-id 这一个租户；要支持多租户需给 AJ 各表加租户列并迁移数据，同 AjReportProperties、AjReportConfiguration 里 @芋艿 的租户待办
// TODO @AI：是不是挪到 /Users/yunai/Java/yudao-agent-report-new/ruoyi-vue-pro/yudao-module-report/src/main/java/cn/iocoder/yudao/module/report/framework/ajreport/core/tenant 包？
/**
 * AJ-Report 的数据范围拦截器
 *
 * AJ-Report 的原表没有租户列，一期只对 yudao.report.ajreport.allowed-tenant-id 这一个租户开放：
 * 登录用户的租户不是它时，拒绝访问 /report/aj/** 的全部接口，避免不同租户共用同一份数据。
 * 匿名请求（分享访问）没有登录用户，这里不拦截，由分享接口按 allowed-tenant-id 执行
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class AjTenantScopeInterceptor implements HandlerInterceptor {

    private final AjReportProperties properties;
    /**
     * 宿主是否开启多租户
     */
    private final boolean tenantEnabled;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!tenantEnabled) {
            return true;
        }
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null) {
            return true;
        }
        if (!Objects.equals(loginUser.getTenantId(), properties.getAllowedTenantId())) {
            throw exception(AJ_TENANT_NOT_ALLOWED);
        }
        // 系统租户管理员带 visit-tenant-id 切换到其他租户时，宿主会把本次请求的租户换成被访问的租户，并跳过功能权限校验。
        // AJ 数据不分租户，切换后访问既看到的是允许租户的数据，写操作附带的操作日志、文件记录又会落到被访问的租户，所以一并拒绝。
        // 直接读请求头，不依赖与宿主 TenantVisitContextInterceptor 的执行先后
        Long visitTenantId = WebFrameworkUtils.getVisitTenantId(request);
        if (visitTenantId != null && !Objects.equals(visitTenantId, properties.getAllowedTenantId())) {
            throw exception(AJ_TENANT_NOT_ALLOWED);
        }
        return true;
    }

}
