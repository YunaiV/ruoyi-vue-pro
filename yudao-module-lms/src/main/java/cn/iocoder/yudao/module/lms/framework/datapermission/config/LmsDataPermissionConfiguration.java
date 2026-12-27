package cn.iocoder.yudao.module.lms.framework.datapermission.config;

import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRuleCustomizer;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// TODO @AI：还是不用这个特性，逻辑里查询，不要这么搞。对齐别的模块噢；
/**
 * lms 模块的数据权限 Configuration
 *
 * 部门数据权限只用于管理端的分页和导出，LMS 的 Service 默认关闭，由分页方法单独开启
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
public class LmsDataPermissionConfiguration {

    @Bean
    public DeptDataPermissionRuleCustomizer lmsDeptDataPermissionRuleCustomizer() {
        return rule -> {
            // dept
            rule.addDeptColumn(LmsPlanDO.class);
            rule.addDeptColumn(LmsPlanUserDO.class);
            rule.addDeptColumn(LmsEnrollmentDO.class);
            rule.addDeptColumn(LmsCreditRecordDO.class);
            rule.addDeptColumn(LmsCertificateDO.class);
            // user
            rule.addUserColumn(LmsPlanDO.class, "owner_user_id");
            rule.addUserColumn(LmsPlanUserDO.class);
            rule.addUserColumn(LmsEnrollmentDO.class);
            rule.addUserColumn(LmsCreditRecordDO.class);
            rule.addUserColumn(LmsCertificateDO.class);
        };
    }

}
