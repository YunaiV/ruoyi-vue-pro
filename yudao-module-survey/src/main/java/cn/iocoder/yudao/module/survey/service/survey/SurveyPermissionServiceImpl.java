package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷权限 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyPermissionServiceImpl implements SurveyPermissionService {

    @Resource
    private SurveyPermissionMapper permissionMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyService surveyService;

    @Resource
    private PermissionApi permissionApi;
    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createPermissionList(SurveyPermissionCreateListReqVO createReqVO, Long userId) {
        // 1.1 校验问卷负责人
        SurveyDO survey = validateSurveyOwner(createReqVO.getSurveyId(), userId);
        // 1.2 校验用户
        Set<Long> userIds = createReqVO.getUserIds();
        if (userIds.contains(survey.getOwnerId())) {
            throw exception(PERMISSION_USER_IS_OWNER);
        }
        adminUserApi.validateUserList(userIds);
        // 1.3 校验协作者不存在
        validatePermissionNotExists(survey.getId(), userIds);

        // 2. 插入
        List<SurveyPermissionDO> permissions = convertList(userIds, collaboratorId ->
                BeanUtils.toBean(createReqVO, SurveyPermissionDO.class).setUserId(collaboratorId));
        permissionMapper.insertBatch(permissions);
    }

    @VisibleForTesting
    void validatePermissionNotExists(Long surveyId, Collection<Long> userIds) {
        if (permissionMapper.selectCountBySurveyIdAndUserIds(surveyId, userIds) > 0) {
            throw exception(PERMISSION_EXISTS);
        }
    }

    @Override
    public void updatePermission(SurveyPermissionUpdateReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveyPermissionDO permission = validatePermissionExists(updateReqVO.getId());
        validateSurveyOwner(permission.getSurveyId(), userId);

        // 2. 更新
        permissionMapper.updateById(BeanUtils.toBean(updateReqVO, SurveyPermissionDO.class));
    }

    @Override
    public void deletePermission(Long id, Long userId) {
        // 1. 校验
        SurveyPermissionDO permission = validatePermissionExists(id);
        validateSurveyOwner(permission.getSurveyId(), userId);

        // 2. 删除
        permissionMapper.deleteById(id);
    }

    @VisibleForTesting
    SurveyPermissionDO validatePermissionExists(Long id) {
        SurveyPermissionDO permission = permissionMapper.selectById(id);
        if (permission == null) {
            throw exception(PERMISSION_NOT_EXISTS);
        }
        return permission;
    }

    @Override
    public List<SurveyPermissionDO> getPermissionListBySurveyId(Long surveyId, Long userId) {
        validateSurveyOwner(surveyId, userId);
        return permissionMapper.selectListBySurveyId(surveyId);
    }

    @Override
    public List<SurveyPermissionDO> getPermissionListByUserId(Long userId) {
        return permissionMapper.selectListByUserId(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePermissionListByTransfer(Long surveyId, Long oldOwnerId, Long newOwnerId, Boolean keepCollaborator) {
        // 1. 新负责人不再是协作者
        permissionMapper.deleteBySurveyIdAndUserId(surveyId, newOwnerId);

        // 2. 原负责人保留为读写协作者
        if (Boolean.TRUE.equals(keepCollaborator)) {
            permissionMapper.insert(new SurveyPermissionDO().setSurveyId(surveyId).setUserId(oldOwnerId)
                    .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        }
    }

    @Override
    public void deletePermissionListBySurveyId(Long surveyId) {
        permissionMapper.deleteListBySurveyId(surveyId);
    }

    @Override
    public SurveyDO validateSurveyReadable(Long surveyId, Long userId) {
        return validatePermission(surveyId, SurveyPermissionLevelEnum.READ, userId);
    }

    @Override
    public SurveyDO validateSurveyWritable(Long surveyId, Long userId) {
        return validatePermission(surveyId, SurveyPermissionLevelEnum.WRITE, userId);
    }

    @Override
    public SurveyDO validateSurveyOwner(Long surveyId, Long userId) {
        return validatePermission(surveyId, SurveyPermissionLevelEnum.OWNER, userId);
    }

    @Override
    public SurveyDO validatePermission(Long surveyId, SurveyPermissionLevelEnum level, Long userId) {
        // 1. 校验问卷存在
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);

        // 2. 校验权限级别
        if (!hasPermission(getPermissionLevel(survey, userId), level)) {
            throw exception(SURVEY_NO_PERMISSION);
        }
        return survey;
    }

    /**
     * 判断用户的权限级别是否满足要求
     */
    private static boolean hasPermission(Integer userLevel, SurveyPermissionLevelEnum level) {
        switch (level) {
            case OWNER:
                return SurveyPermissionLevelEnum.isOwner(userLevel);
            case WRITE:
                return SurveyPermissionLevelEnum.canWrite(userLevel);
            default:
                return SurveyPermissionLevelEnum.canRead(userLevel);
        }
    }

    @Override
    public Integer getPermissionLevel(SurveyDO survey, Long userId) {
        if (userId == null) {
            return null;
        }
        // 1. 负责人与超级管理员：拥有全部权限；负责人无需再查询角色与协作者
        if (ObjUtil.equal(survey.getOwnerId(), userId) || isAdmin(userId)) {
            return SurveyPermissionLevelEnum.OWNER.getLevel();
        }

        // 2. 协作者：取协作记录的权限级别，没有记录时表示无权限
        SurveyPermissionDO permission = permissionMapper.selectBySurveyIdAndUserId(survey.getId(), userId);
        return permission != null ? permission.getLevel() : null;
    }

    @Override
    public Map<Long, Integer> getPermissionLevelMap(Collection<SurveyDO> surveys, Long userId) {
        if (CollUtil.isEmpty(surveys) || userId == null) {
            return Collections.emptyMap();
        }
        // 1. 超级管理员：视为全部问卷的负责人
        if (isAdmin(userId)) {
            return convertMap(surveys, SurveyDO::getId, survey -> SurveyPermissionLevelEnum.OWNER.getLevel());
        }

        // 2.1 协作的问卷：取协作者的级别
        List<SurveyPermissionDO> permissions = permissionMapper.selectListBySurveyIdsAndUserId(
                convertList(surveys, SurveyDO::getId), userId);
        Map<Long, Integer> levelMap = convertMap(permissions, SurveyPermissionDO::getSurveyId, SurveyPermissionDO::getLevel);
        // 2.2 负责的问卷：为负责人
        surveys.forEach(survey -> {
            if (ObjUtil.equal(survey.getOwnerId(), userId)) {
                levelMap.put(survey.getId(), SurveyPermissionLevelEnum.OWNER.getLevel());
            }
        });
        return levelMap;
    }

    @Override
    public boolean isAdmin(Long userId) {
        return userId != null && permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode());
    }

}
