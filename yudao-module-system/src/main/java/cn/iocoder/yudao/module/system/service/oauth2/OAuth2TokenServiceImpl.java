package cn.iocoder.yudao.module.system.service.oauth2;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.DateUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.system.controller.admin.oauth2.vo.token.OAuth2AccessTokenPageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2ClientDO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2CodeDO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2RefreshTokenDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.oauth2.OAuth2AccessTokenMapper;
import cn.iocoder.yudao.module.system.dal.mysql.oauth2.OAuth2CodeMapper;
import cn.iocoder.yudao.module.system.dal.mysql.oauth2.OAuth2RefreshTokenMapper;
import cn.iocoder.yudao.module.system.dal.redis.oauth2.OAuth2AccessTokenRedisDAO;
import cn.iocoder.yudao.module.system.enums.oauth2.OAuth2ClientConstants;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.system.util.oauth2.OAuth2Utils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * OAuth2.0 Token Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class OAuth2TokenServiceImpl implements OAuth2TokenService {

    /**
     * 批量移除后台用户令牌时，每批处理的数量
     */
    private static final int REMOVE_ADMIN_USER_TOKENS_BATCH_SIZE = 500;

    @Resource
    private OAuth2AccessTokenMapper oauth2AccessTokenMapper;
    @Resource
    private OAuth2RefreshTokenMapper oauth2RefreshTokenMapper;
    @Resource
    private OAuth2CodeMapper oauth2CodeMapper;

    @Resource
    private OAuth2AccessTokenRedisDAO oauth2AccessTokenRedisDAO;

    @Resource
    private OAuth2ClientService oauth2ClientService;
    @Resource
    @Lazy // 懒加载，避免循环依赖
    private AdminUserService adminUserService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OAuth2AccessTokenDO createAccessToken(Long userId, Integer userType, String clientId, List<String> scopes) {
        OAuth2ClientDO clientDO = oauth2ClientService.validateOAuth2ClientFromCache(clientId);
        // 创建刷新令牌
        OAuth2RefreshTokenDO refreshTokenDO = createOAuth2RefreshToken(userId, userType, clientDO, scopes);
        // 创建访问令牌
        return createOAuth2AccessToken(refreshTokenDO, clientDO);
    }

    @Override
    public OAuth2AccessTokenDO createClientAccessToken(String clientId, List<String> scopes) {
        OAuth2ClientDO clientDO = oauth2ClientService.validateOAuth2ClientFromCache(clientId);
        // 创建访问令牌
        // 注意：refreshToken 只是满足数据库非空的占位值，没有对应的刷新令牌，不能用于刷新
        OAuth2AccessTokenDO accessTokenDO = new OAuth2AccessTokenDO().setAccessToken(generateAccessToken())
                .setUserId(OAuth2ClientConstants.CLIENT_TOKEN_USER_ID).setUserType(OAuth2ClientConstants.CLIENT_TOKEN_USER_TYPE)
                .setUserInfo(Collections.emptyMap())
                .setClientId(clientDO.getClientId()).setScopes(scopes)
                .setRefreshToken(generateRefreshToken())
                .setExpiresTime(LocalDateTime.now().plusSeconds(clientDO.getAccessTokenValiditySeconds()));
        accessTokenDO.setTenantId(TenantContextHolder.getTenantId());
        oauth2AccessTokenMapper.insert(accessTokenDO);
        // 记录到 Redis 中
        oauth2AccessTokenRedisDAO.set(accessTokenDO);
        return accessTokenDO;
    }

    @Override
    @Transactional(noRollbackFor = ServiceException.class)
    public OAuth2AccessTokenDO refreshAccessToken(String refreshToken, String clientId) {
        // 查询刷新令牌
        OAuth2RefreshTokenDO refreshTokenDO = oauth2RefreshTokenMapper.selectByRefreshToken(refreshToken);
        if (refreshTokenDO == null) {
            throw exception0(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "无效的刷新令牌");
        }

        // 校验 Client 匹配
        OAuth2ClientDO clientDO = oauth2ClientService.validateOAuth2ClientFromCache(clientId);
        if (ObjUtil.notEqual(clientId, refreshTokenDO.getClientId())) {
            throw exception0(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "刷新令牌的客户端编号不正确");
        }

        // 已过期的情况下，删除刷新令牌及其访问令牌
        if (DateUtils.isExpired(refreshTokenDO.getExpiresTime())) {
            removeAccessTokenListByRefreshToken(refreshToken, null);
            oauth2RefreshTokenMapper.deleteById(refreshTokenDO.getId());
            throw exception0(GlobalErrorCodeConstants.UNAUTHORIZED.getCode(), "刷新令牌已过期");
        }

        // 历史上为客户端模式签发的刷新令牌，不代表用户，不允许继续换取访问令牌
        if (!OAuth2Utils.hasUser(refreshTokenDO.getUserId())) {
            throw exception0(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "无效的刷新令牌");
        }

        // 创建访问令牌
        // 注意：不删除该刷新令牌下的旧访问令牌，由其有效期自然结束，退出登录时再一并删除
        // 原因是：多个标签页共享同一个刷新令牌，若刷新时删除，会使其它标签页的访问令牌失效，导致互相刷新甚至被踢下线
        // 相关 issue：https://github.com/YunaiV/ruoyi-vue-pro/issues/1332
        return createOAuth2AccessToken(refreshTokenDO, clientDO);
    }

    @Override
    public OAuth2AccessTokenDO getAccessToken(String accessToken) {
        // 优先从 Redis 中获取
        OAuth2AccessTokenDO accessTokenDO = oauth2AccessTokenRedisDAO.get(accessToken);
        if (accessTokenDO != null) {
            return accessTokenDO;
        }

        // 获取不到，从 MySQL 中获取访问令牌
        accessTokenDO = oauth2AccessTokenMapper.selectByAccessToken(accessToken);
        if (accessTokenDO == null) {
            // 特殊：从 MySQL 中获取刷新令牌。原因：解决部分场景不方便刷新访问令牌场景
            // 例如说，积木报表只允许传递 token，不允许传递 refresh_token，导致无法刷新访问令牌
            // 再例如说，前端 WebSocket 的 token 直接跟在 url 上，无法传递 refresh_token
            OAuth2RefreshTokenDO refreshTokenDO = oauth2RefreshTokenMapper.selectByRefreshToken(accessToken);
            // 注意：只兼容用户的刷新令牌，历史上为客户端模式签发的刷新令牌除外
            if (refreshTokenDO != null && OAuth2Utils.hasUser(refreshTokenDO.getUserId())
                    && !DateUtils.isExpired(refreshTokenDO.getExpiresTime())) {
                accessTokenDO = convertToAccessToken(refreshTokenDO);
            }
        }

        // 如果在 MySQL 存在，则往 Redis 中写入
        if (accessTokenDO != null && !DateUtils.isExpired(accessTokenDO.getExpiresTime())) {
            oauth2AccessTokenRedisDAO.set(accessTokenDO);
        }
        return accessTokenDO;
    }

    @Override
    public OAuth2AccessTokenDO checkAccessToken(String accessToken) {
        OAuth2AccessTokenDO accessTokenDO = getAccessToken(accessToken);
        if (accessTokenDO == null) {
            throw exception0(GlobalErrorCodeConstants.UNAUTHORIZED.getCode(), "访问令牌不存在");
        }
        if (DateUtils.isExpired(accessTokenDO.getExpiresTime())) {
            throw exception0(GlobalErrorCodeConstants.UNAUTHORIZED.getCode(), "访问令牌已过期");
        }
        return accessTokenDO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OAuth2AccessTokenDO removeAccessToken(String accessToken) {
        // 删除访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2AccessTokenMapper.selectByAccessToken(accessToken);
        if (accessTokenDO == null) {
            return null;
        }
        // 删除同一刷新令牌下的所有访问令牌。原因是：刷新时保留了旧访问令牌，多个标签页可能各持有一个，需一并删除
        // 相关 issue：https://github.com/YunaiV/ruoyi-vue-pro/issues/1332
        removeAccessTokenListByRefreshToken(accessTokenDO.getRefreshToken(), accessTokenDO);
        // 删除刷新令牌
        oauth2RefreshTokenMapper.deleteByRefreshToken(accessTokenDO.getRefreshToken());
        oauth2AccessTokenRedisDAO.delete(accessTokenDO.getRefreshToken());
        return accessTokenDO;
    }

    @Override
    public void removeAccessToken(Long userId, Integer userType) {
        List<OAuth2AccessTokenDO> accessTokens = oauth2AccessTokenMapper.selectListByUserIdAndUserType(userId, userType);
        if (CollUtil.isEmpty(accessTokens)) {
            return;
        }
        accessTokens.forEach(accessToken -> {
            // 删除访问令牌
            oauth2AccessTokenMapper.deleteById(accessToken.getId());
            oauth2AccessTokenRedisDAO.delete(accessToken.getAccessToken());
            // 删除刷新令牌
            oauth2RefreshTokenMapper.deleteByRefreshToken(accessToken.getRefreshToken());
            oauth2AccessTokenRedisDAO.delete(accessToken.getRefreshToken());
        });
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void removeAdminUserTokens(Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return;
        }
        // 1. 删除后台用户凭证
        Integer userType = UserTypeEnum.ADMIN.getValue();
        Set<String> tokens = new HashSet<>();
        for (List<Long> batchIds : CollUtil.split(new LinkedHashSet<>(userIds), REMOVE_ADMIN_USER_TOKENS_BATCH_SIZE)) {
            // 1.1 分别查询凭证，覆盖没有关联访问令牌的刷新令牌
            List<OAuth2CodeDO> codes = oauth2CodeMapper.selectListByUserIdsAndUserType(batchIds, userType);
            List<OAuth2RefreshTokenDO> refreshTokens = oauth2RefreshTokenMapper.selectListByUserIdsAndUserType(batchIds, userType);
            List<OAuth2AccessTokenDO> accessTokens = oauth2AccessTokenMapper.selectListByUserIdsAndUserType(batchIds, userType);
            // 1.2 按查到的主键删除，避免无索引的用户条件扩大写锁范围
            CollUtil.split(convertList(codes, OAuth2CodeDO::getId), REMOVE_ADMIN_USER_TOKENS_BATCH_SIZE)
                    .forEach(oauth2CodeMapper::deleteByIds);
            deleteAccessTokens(accessTokens);
            CollUtil.split(convertList(refreshTokens, OAuth2RefreshTokenDO::getId), REMOVE_ADMIN_USER_TOKENS_BATCH_SIZE)
                    .forEach(oauth2RefreshTokenMapper::deleteByIds);
            // 1.3 收集对应的 Redis key。刷新令牌也可能作为访问令牌被缓存
            tokens.addAll(convertSet(accessTokens, OAuth2AccessTokenDO::getAccessToken));
            tokens.addAll(convertSet(accessTokens, OAuth2AccessTokenDO::getRefreshToken));
            tokens.addAll(convertSet(refreshTokens, OAuth2RefreshTokenDO::getRefreshToken));
        }
        if (CollUtil.isEmpty(tokens)) {
            return;
        }

        // 2. 提交后清理 Redis，回滚时保留原会话缓存
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                // 即使其他提交回调失败，也要清理令牌缓存
                if (status != STATUS_COMMITTED) {
                    return;
                }
                try {
                    oauth2AccessTokenRedisDAO.deleteList(tokens);
                } catch (RuntimeException ex) {
                    log.warn("[removeAdminUserTokens][userCount({}) 清理令牌缓存失败，重试一次]", userIds.size(), ex);
                    try {
                        oauth2AccessTokenRedisDAO.deleteList(tokens);
                    } catch (RuntimeException retryEx) {
                        log.error("[removeAdminUserTokens][userCount({}) 账号变更已提交，清理令牌缓存失败]", userIds.size(), retryEx);
                    }
                }
            }

        });
    }

    @Override
    public PageResult<OAuth2AccessTokenDO> getAccessTokenPage(OAuth2AccessTokenPageReqVO reqVO) {
        return oauth2AccessTokenMapper.selectPage(reqVO);
    }

    /**
     * 基于刷新令牌签发访问令牌，写入数据库后同步写入 Redis
     *
     * 用户、授权范围、租户都继承自刷新令牌；刷新令牌没有租户编号时，才回退到当前租户上下文
     *
     * @param refreshTokenDO 刷新令牌
     * @param clientDO 客户端，决定访问令牌的有效期
     * @return 访问令牌
     */
    private OAuth2AccessTokenDO createOAuth2AccessToken(OAuth2RefreshTokenDO refreshTokenDO, OAuth2ClientDO clientDO) {
        OAuth2AccessTokenDO accessTokenDO = new OAuth2AccessTokenDO().setAccessToken(generateAccessToken())
                .setUserId(refreshTokenDO.getUserId()).setUserType(refreshTokenDO.getUserType())
                .setUserInfo(buildUserInfo(refreshTokenDO.getUserId(), refreshTokenDO.getUserType()))
                .setClientId(clientDO.getClientId()).setScopes(refreshTokenDO.getScopes())
                .setRefreshToken(refreshTokenDO.getRefreshToken())
                .setExpiresTime(LocalDateTime.now().plusSeconds(clientDO.getAccessTokenValiditySeconds()));
        // 优先从 refreshToken 获取租户编号，避免 ThreadLocal 被污染时导致 tenantId 为 null
        // 可能关联的 issue：https://t.zsxq.com/JIi5G
        Long tenantId = refreshTokenDO.getTenantId();
        if (tenantId == null) {
            tenantId = TenantContextHolder.getTenantId();
        }
        accessTokenDO.setTenantId(tenantId);
        oauth2AccessTokenMapper.insert(accessTokenDO);
        // 记录到 Redis 中
        oauth2AccessTokenRedisDAO.set(accessTokenDO);
        return accessTokenDO;
    }

    /**
     * 签发刷新令牌并写入数据库，有效期取自客户端配置；刷新令牌不写 Redis
     */
    private OAuth2RefreshTokenDO createOAuth2RefreshToken(Long userId, Integer userType, OAuth2ClientDO clientDO, List<String> scopes) {
        OAuth2RefreshTokenDO refreshToken = new OAuth2RefreshTokenDO().setRefreshToken(generateRefreshToken())
                .setUserId(userId).setUserType(userType)
                .setClientId(clientDO.getClientId()).setScopes(scopes)
                .setExpiresTime(LocalDateTime.now().plusSeconds(clientDO.getRefreshTokenValiditySeconds()));
        oauth2RefreshTokenMapper.insert(refreshToken);
        return refreshToken;
    }

    /**
     * 删除刷新令牌下的所有访问令牌
     *
     * @param refreshToken 刷新令牌
     * @param accessTokenDO 登出时提供的访问令牌
     */
    private void removeAccessTokenListByRefreshToken(String refreshToken, OAuth2AccessTokenDO accessTokenDO) {
        List<OAuth2AccessTokenDO> accessTokenDOs = new ArrayList<>(oauth2AccessTokenMapper.selectListByRefreshToken(refreshToken));
        if (accessTokenDO != null && accessTokenDOs.stream().noneMatch(token -> token.getId().equals(accessTokenDO.getId()))) {
            accessTokenDOs.add(accessTokenDO);
        }
        if (CollUtil.isEmpty(accessTokenDOs)) {
            return;
        }
        deleteAccessTokens(accessTokenDOs);
        oauth2AccessTokenRedisDAO.deleteList(convertSet(accessTokenDOs, OAuth2AccessTokenDO::getAccessToken));
    }

    /**
     * 按主键升序逐条删除访问令牌，只删数据库记录，Redis 由调用方清理
     *
     * 统一的删除顺序让撤权、登出、过期刷新并发时按相同顺序加锁，避免死锁
     */
    private void deleteAccessTokens(List<OAuth2AccessTokenDO> accessTokens) {
        // 撤权、登出和过期刷新都先按主键顺序删除访问令牌，再删除刷新令牌
        accessTokens.stream().map(OAuth2AccessTokenDO::getId).sorted().forEach(oauth2AccessTokenMapper::deleteById);
    }

    /**
     * 把未过期的刷新令牌当作访问令牌使用，兼容只能传一个 token 的场景（见 {@link #getAccessToken(String)}）
     *
     * 访问令牌值就是刷新令牌值；用户信息在刷新令牌所属租户下加载，不依赖当前请求的租户上下文
     */
    private OAuth2AccessTokenDO convertToAccessToken(OAuth2RefreshTokenDO refreshTokenDO) {
        OAuth2AccessTokenDO accessTokenDO = BeanUtils.toBean(refreshTokenDO, OAuth2AccessTokenDO.class)
                .setAccessToken(refreshTokenDO.getRefreshToken());
        TenantUtils.execute(refreshTokenDO.getTenantId(),
                        () -> accessTokenDO.setUserInfo(buildUserInfo(refreshTokenDO.getUserId(), refreshTokenDO.getUserType())));
        return accessTokenDO;
    }

    /**
     * 加载用户信息，方便 {@link cn.iocoder.yudao.framework.security.core.LoginUser} 获取到昵称、部门等信息
     *
     * @param userId 用户编号
     * @param userType 用户类型
     * @return 用户信息
     */
    private Map<String, String> buildUserInfo(Long userId, Integer userType) {
        if (userId == null || userId <= 0) {
            return Collections.emptyMap();
        }
        if (userType.equals(UserTypeEnum.ADMIN.getValue())) {
            AdminUserDO user = adminUserService.getUser(userId);
            return MapUtil.builder(LoginUser.INFO_KEY_NICKNAME, user.getNickname())
                    .put(LoginUser.INFO_KEY_DEPT_ID, StrUtil.toStringOrNull(user.getDeptId())).build();
        } else if (userType.equals(UserTypeEnum.MEMBER.getValue())) {
            // 注意：目前 Member 暂时不读取，可以按需实现
            return Collections.emptyMap();
        }
        throw new IllegalArgumentException("未知用户类型：" + userType);
    }

    /**
     * 生成访问令牌的值
     */
    private static String generateAccessToken() {
        return IdUtil.fastSimpleUUID();
    }

    /**
     * 生成刷新令牌的值
     */
    private static String generateRefreshToken() {
        return IdUtil.fastSimpleUUID();
    }

    @Override
    public Integer cleanRefreshToken(Integer exceedDay, Integer deleteLimit) {
        int count = 0;
        LocalDateTime expireDate = LocalDateTime.now().minusDays(exceedDay);
        // 循环删除，直到没有满足条件的数据
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            int deleteCount = oauth2RefreshTokenMapper.deleteListByExpiresTimeLt(expireDate, deleteLimit);
            count += deleteCount;
            // 达到删除预期条数，说明到底了
            if (deleteCount < deleteLimit) {
                break;
            }
        }
        return count;
    }

    @Override
    public Integer cleanAccessToken(Integer exceedDay, Integer deleteLimit) {
        int count = 0;
        LocalDateTime expireDate = LocalDateTime.now().minusDays(exceedDay);
        // 循环删除，直到没有满足条件的数据
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            int deleteCount = oauth2AccessTokenMapper.deleteListByExpiresTimeLt(expireDate, deleteLimit);
            count += deleteCount;
            // 达到删除预期条数，说明到底了
            if (deleteCount < deleteLimit) {
                break;
            }
        }
        return count;
    }
}
