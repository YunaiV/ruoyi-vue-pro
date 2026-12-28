package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.VERSION_NOT_EXISTS;

/**
 * 问卷发布版本 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyVersionServiceImpl implements SurveyVersionService {

    @Resource
    private SurveyVersionMapper versionMapper;

    @Override
    public SurveyVersionDO getVersion(Long surveyId, Integer version) {
        return version != null ? getSelf().getVersionFromCache(surveyId, version) : null;
    }

    @Override
    @Cacheable(cacheNames = "survey:version#24h", key = "#surveyId + ':' + #version", unless = "#result == null")
    public SurveyVersionDO getVersionFromCache(Long surveyId, Integer version) {
        return versionMapper.selectBySurveyIdAndVersion(surveyId, version);
    }

    @Override
    public SurveyVersionDO validateVersionExists(Long surveyId, Integer version) {
        SurveyVersionDO versionDO = getVersion(surveyId, version);
        if (versionDO == null) {
            throw exception(VERSION_NOT_EXISTS);
        }
        return versionDO;
    }

    @Override
    public SurveySchema getSchema(Long surveyId, Integer version) {
        return SurveySchemaUtils.copy(validateVersionExists(surveyId, version).getContent());
    }

    @Override
    public List<SurveyVersionDO> getVersionListBySurveyId(Long surveyId) {
        return versionMapper.selectListBySurveyId(surveyId);
    }

    @Override
    public List<SurveyVersionDO> getVersionList(Long surveyId, Collection<Integer> versions) {
        if (CollUtil.isEmpty(versions)) {
            return Collections.emptyList();
        }
        return versionMapper.selectListBySurveyIdAndVersions(surveyId, versions);
    }

    @Override
    public void createVersion(SurveyVersionDO version) {
        //  TODO @AI：versionMapper.selectListBySurveyId(version.getSurveyId())) 这个为什么不数据库直接查询噢？
        SurveyVersionDO lastVersion = CollUtil.getFirst(versionMapper.selectListBySurveyId(version.getSurveyId()));
        versionMapper.insert(version.setVersion(lastVersion != null ? lastVersion.getVersion() + 1 : 1));
    }

    /**
     * 获得自身的代理对象，解决缓存注解在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyVersionServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
