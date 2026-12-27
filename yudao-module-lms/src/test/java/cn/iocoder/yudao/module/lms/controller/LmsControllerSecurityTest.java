package cn.iocoder.yudao.module.lms.controller;

import cn.hutool.core.util.ClassUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.lms.controller.admin.cert.LmsCertificateController;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateVerifyRespVO;
import jakarta.annotation.security.PermitAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LMS Controller 的安全约定测试：权限注解、公开接口与请求字段
 *
 * @author 芋道源码
 */
public class LmsControllerSecurityTest {

    private static final String CONTROLLER_PACKAGE = "cn.iocoder.yudao.module.lms.controller";
    /**
     * 契约约定的接口数量
     */
    private static final int API_COUNT = 109;
    /**
     * 契约约定只要求登录的管理端接口：精简下拉列表
     */
    private static final Set<String> LOGIN_ONLY_METHODS = new HashSet<>(
            Arrays.asList("getSimpleCategoryList", "getSimpleLecturerList"));

    @Test
    public void testApi_countAndUnique() {
        Set<String> urls = new HashSet<>();
        for (Method method : getApiMethods()) {
            RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(method.getDeclaringClass(), RequestMapping.class);
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            assertNotNull(classMapping);
            assertNotNull(mapping);
            String url = mapping.method()[0] + " " + classMapping.value()[0] + mapping.value()[0];
            assertTrue(urls.add(url), "接口重复：" + url);
        }
        assertEquals(API_COUNT, urls.size());
    }

    @Test
    public void testApi_permission() {
        List<String> publicMethods = new ArrayList<>();
        for (Method method : getApiMethods()) {
            if (method.isAnnotationPresent(PermitAll.class)) {
                publicMethods.add(method.getName());
                continue;
            }
            // 学员端只要求登录，数据归属由 Service 按登录用户校验；除精简下拉外，其他接口都需要权限标识
            if (!isPortal(method.getDeclaringClass()) && !LOGIN_ONLY_METHODS.contains(method.getName())) {
                assertTrue(method.isAnnotationPresent(PreAuthorize.class), "缺少权限注解：" + method);
            }
            assertFalse(method.isAnnotationPresent(TenantIgnore.class), "不允许忽略租户：" + method);
        }
        // 只有证书验真允许匿名访问
        assertEquals(Collections.singletonList("verifyCertificate"), publicMethods);
    }

    @Test
    public void testVerifyCertificate_public() {
        Method method = ReflectUtil.getMethodByName(LmsCertificateController.class, "verifyCertificate");

        // 公开接口按 IP 限流，且忽略租户
        assertTrue(method.isAnnotationPresent(TenantIgnore.class));
        assertEquals(ClientIpRateLimiterKeyResolver.class, method.getAnnotation(RateLimiter.class).keyResolver());
        // 返回字段不包含编号、用户、部门等内部信息
        Set<String> fields = Arrays.stream(ReflectUtil.getFields(LmsCertificateVerifyRespVO.class))
                .map(Field::getName).collect(Collectors.toSet());
        for (String name : Arrays.asList("id", "userId", "deptId", "mobile", "tenantId", "sourceId", "revokeUserId")) {
            assertFalse(fields.contains(name), "公开接口不允许返回：" + name);
        }
    }

    @Test
    public void testReqVO_noOverrideField() {
        for (Class<?> clazz : ClassUtil.scanPackage(CONTROLLER_PACKAGE, item -> item.getSimpleName().endsWith("ReqVO"))) {
            Set<String> fields = Arrays.stream(ReflectUtil.getFields(clazz)).map(Field::getName).collect(Collectors.toSet());
            // 租户只能取自登录上下文
            assertFalse(fields.contains("tenantId"), "不允许传入租户：" + clazz);
            // 学员端的用户只能取自登录上下文
            if (isPortal(clazz)) {
                assertFalse(fields.contains("userId"), "学员端不允许传入用户：" + clazz);
            }
        }
        // 学员端接口的参数也不允许传入用户
        getApiMethods().stream().filter(method -> isPortal(method.getDeclaringClass())).forEach(method ->
                assertTrue(Arrays.stream(method.getParameters()).noneMatch(parameter -> "userId".equals(parameter.getName())),
                        "学员端不允许传入用户：" + method));
    }

    private static boolean isPortal(Class<?> clazz) {
        return ClassUtil.getPackage(clazz).startsWith(CONTROLLER_PACKAGE + ".admin.portal");
    }

    private static List<Method> getApiMethods() {
        return ClassUtil.scanPackageByAnnotation(CONTROLLER_PACKAGE, RestController.class).stream()
                .flatMap(clazz -> Arrays.stream(clazz.getDeclaredMethods()))
                .filter(method -> AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class))
                .collect(Collectors.toList());
    }

}
