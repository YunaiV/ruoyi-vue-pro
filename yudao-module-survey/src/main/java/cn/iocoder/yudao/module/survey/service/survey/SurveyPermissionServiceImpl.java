package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷权限 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyPermissionServiceImpl implements SurveyPermissionService {

    // TODO @AI：跨模块不要这么搞噢。
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;

    @Resource
    private SurveyMessageService messageService;

    @Resource
    private PermissionApi permissionApi;
    @Resource
    private AdminUserApi adminUserApi;

    // ========== 协作者 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    // TODO @AI：别的模块，也是有批量搞么？
    public void createPermissionList(SurveyPermissionCreateListReqVO createReqVO, Long userId) {
        // 1.1 锁定问卷，避免并发添加时重复，或与转交、删除并发
        if (surveyMapper.updateForExists(createReqVO.getSurveyId()) == 0) {
            throw exception(SURVEY_NOT_EXISTS);
        }
        // 1.2 校验权限
        SurveyDO survey = validatePermission(createReqVO.getSurveyId(), userId, SurveyPermissionLevelEnum.OWNER);
        // 1.3 校验用户
        Set<Long> userIds = createReqVO.getUserIds();
        if (userIds.contains(survey.getOwnerId())) {
            throw exception(PERMISSION_USER_IS_OWNER);
        }
        adminUserApi.validateUserList(userIds);
        // TODO @AI：是不是这里单独写噢？
        // TODO @AI：这种我们一般这么写么？？？
        Set<Long> existUserIds = convertSet(permissionMapper.selectListBySurveyId(survey.getId()),
                SurveyPermissionDO::getUserId);
        existUserIds.retainAll(userIds);
        if (CollUtil.isNotEmpty(existUserIds)) {
            throw exception(PERMISSION_EXISTS, getUserNicknames(existUserIds));
        }

        // 2. 插入
        // TODO@AI：beanutil 拷贝可以么？
        permissionMapper.insertBatch(convertList(userIds, permissionUserId -> new SurveyPermissionDO()
                .setSurveyId(survey.getId()).setUserId(permissionUserId).setLevel(createReqVO.getLevel())));

        // 3. 通知协作者
        messageService.sendCollaboratorAddMessage(userIds, userId, survey.getTitle());
    }

    /**
     * 修改协作者前，确认问卷未删除且负责人未变化
     *
     * 命中后问卷行在事务结束前不会被转交或删除；转交、删除同样先更新问卷再处理协作者，顺序一致
     */
    private void updateSurveyForPermission(SurveyDO survey) {
        if (surveyMapper.updateForPermission(survey.getId(), survey.getOwnerId()) == 0) {
            throw exception(SURVEY_STATUS_ERROR);
        }
    }

    /**
     * 获得用户昵称，多个昵称以顿号分隔
     */
    private String getUserNicknames(Set<Long> userIds) {
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        return CollUtil.join(convertList(userMap.values(), AdminUserRespDTO::getNickname), "、");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePermission(SurveyPermissionUpdateReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveyPermissionDO permission = validatePermissionExists(updateReqVO.getId());
        SurveyDO survey = validatePermission(permission.getSurveyId(), userId, SurveyPermissionLevelEnum.OWNER);

        // TODO @AI：是不是过度了，别的模块也这么写么？
        // 2.1 确认负责人未变化
        updateSurveyForPermission(survey);
        // 2.2 更新；期间已被移除时影响 0 行
        if (permissionMapper.updateById(new SurveyPermissionDO().setId(permission.getId())
                .setLevel(updateReqVO.getLevel())) == 0) {
            throw exception(PERMISSION_NOT_EXISTS);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePermission(Long id, Long userId) {
        // 1. 校验
        SurveyPermissionDO permission = validatePermissionExists(id);
        SurveyDO survey = validatePermission(permission.getSurveyId(), userId, SurveyPermissionLevelEnum.OWNER);

        // 2.1 确认负责人未变化
        // TODO @AI：是不是过度了，别的模块也这么写么？
        updateSurveyForPermission(survey);
        // 2.2 删除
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
    public List<SurveyPermissionDO> getPermissionList(Long surveyId, Long userId) {
        validatePermission(surveyId, userId, SurveyPermissionLevelEnum.OWNER);
        return permissionMapper.selectListBySurveyId(surveyId);
    }

    // ========== 权限校验 ==========

    @Override
    public SurveyDO validatePermission(Long surveyId, Long userId, SurveyPermissionLevelEnum level) {
        SurveyDO survey = surveyMapper.selectByIdAndNotRecycled(surveyId);
        if (survey == null) {
            throw exception(SURVEY_NOT_EXISTS);
        }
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
        // 负责人无需再查询角色与协作者
        if (ObjUtil.equal(survey.getOwnerId(), userId) || isAdmin(userId)) {
            return SurveyPermissionLevelEnum.OWNER.getLevel();
        }
        // TODO @AI：注释；
        SurveyPermissionDO permission = permissionMapper.selectBySurveyIdAndUserId(survey.getId(), userId);
        return permission != null ? permission.getLevel() : null;
    }

    @Override
    public Map<Long, Integer> getPermissionLevelMap(Collection<SurveyDO> surveys, Long userId) {
        if (CollUtil.isEmpty(surveys) || userId == null) {
            return Collections.emptyMap();
        }
        // 1. 管理员视为全部问卷的负责人
        if (isAdmin(userId)) {
            return convertMap(surveys, SurveyDO::getId, survey -> SurveyPermissionLevelEnum.OWNER.getLevel());
        }
        // 2. 协作的问卷取协作者的级别，负责的问卷为负责人
        // TODO @AI：先查询后转换；
        Map<Long, Integer> levelMap = convertMap(permissionMapper.selectListBySurveyIdsAndUserId(
                convertList(surveys, SurveyDO::getId), userId), SurveyPermissionDO::getSurveyId, SurveyPermissionDO::getLevel);
        surveys.forEach(survey -> {
            if (ObjUtil.equal(survey.getOwnerId(), userId)) {
                levelMap.put(survey.getId(), SurveyPermissionLevelEnum.OWNER.getLevel());
            }
        });
        return levelMap;
    }

    // TODO @AI：bpm 里做了 admin 是所有的么？如果没做，这里我们要不也不做？！有哪个模块做了么？
    @Override
    public boolean isAdmin(Long userId) {
        return userId != null && permissionApi.hasAnyRoles(userId,
                RoleCodeEnum.SUPER_ADMIN.getCode(), RoleCodeEnum.TENANT_ADMIN.getCode());
    }

}
