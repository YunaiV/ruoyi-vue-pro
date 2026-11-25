package cn.iocoder.yudao.module.report.framework.ajreport;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.Map;

/**
 * AJ-Report 单元测试的公共工具
 *
 * 宿主的 AssertUtils#assertServiceException 要求完整的提示文案；这里的 {@link #assertCode} 只比较错误码，
 * 返回异常，提示里带数据库驱动、脚本引擎等运行时信息时再断言其中的片段
 *
 * @author 芋道源码
 */
public class AjTestSupport {

    /**
     * 以指定用户登录（写入 SecurityContext）；用户名放进 info，供审计字段、操作日志取用
     */
    public static LoginUser login(Long userId, String username, Long tenantId) {
        LoginUser loginUser = new LoginUser().setId(userId).setTenantId(tenantId);
        Map<String, String> info = new HashMap<>();
        if (username != null) {
            info.put("username", username);
        }
        loginUser.setInfo(info);
        SecurityFrameworkUtils.setLoginUser(loginUser, new MockHttpServletRequest());
        return loginUser;
    }

    public static void logout() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 执行并断言抛出指定错误码的业务异常（只比较错误码，不比较提示）；参数顺序同宿主的 assertServiceException
     *
     * @return 业务异常，用于继续断言提示
     */
    public static ServiceException assertCode(Executable executable, ErrorCode errorCode) {
        ServiceException ex = Assertions.assertThrows(ServiceException.class, executable);
        Assertions.assertEquals(errorCode.getCode(), ex.getCode(), "错误码不匹配，实际提示：" + ex.getMessage());
        return ex;
    }

}
