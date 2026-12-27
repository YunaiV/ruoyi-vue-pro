package cn.iocoder.yudao.module.lms.framework.datapermission.config;

import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRuleCustomizer;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * LMS 模块的数据权限 Configuration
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
