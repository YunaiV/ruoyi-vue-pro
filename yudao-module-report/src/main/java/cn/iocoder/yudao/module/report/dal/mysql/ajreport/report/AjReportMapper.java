package cn.iocoder.yudao.module.report.dal.mysql.ajreport.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;

/**
 * AJ 报表 Mapper
 *
 * 约定：
 * 1. 按编号、编码的读写都带类型条件（types 是调用方所属功能域允许的类型），打印接口碰不到报表行，反过来也一样
 * 2. 列表、元数据查询不读 content 列，只有 selectWithContent 开头的方法读
 * 3. 版本号用显式条件更新；Service 不直接调用 updateById、deleteById
 *
 * @author 芋道源码
 */
@Mapper
public interface AjReportMapper extends BaseMapperX<AjReportDO> {

    /**
     * 元数据查询（详情）不读的属性：设计内容
     */
    Set<String> META_EXCLUDE_PROPERTIES = Collections.singleton("content");
    /**
     * 列表不读的属性：除设计内容外，再排除默认参数、可见范围及名单（AjReportRespVO 有名单字段，列表不能因共用而返回）
     */
    Set<String> PAGE_EXCLUDE_PROPERTIES = Collections.unmodifiableSet(
            SetUtils.asSet("content", "setParam", "viewScope", "viewUserIds", "viewRoleIds"));

    /**
     * 报表列表：大屏、文档、打印模板共用，types 为调用方所属功能域允许的类型
     *
     * 查询列见 {@link #PAGE_EXCLUDE_PROPERTIES}，含关联的数据集编码 setCodes；按更新时间、编号倒序
     */
    default PageResult<AjReportDO> selectPage(AjReportPageReqVO reqVO, Collection<String> types) {
        return selectPage(reqVO, metaQuery(new LambdaQueryWrapperX<AjReportDO>(), PAGE_EXCLUDE_PROPERTIES)
                .likeIfPresent(AjReportDO::getName, reqVO.getName())
                .likeIfPresent(AjReportDO::getCode, reqVO.getCode())
                .likeIfPresent(AjReportDO::getAuthor, reqVO.getAuthor())
                .in(AjReportDO::getType, types)
                .eqIfPresent(AjReportDO::getType, reqVO.getType())
                .orderByDesc(AjReportDO::getUpdateTime)
                .orderByDesc(AjReportDO::getId));
    }

    /**
     * 按编号查元数据，带类型条件：除 content 以外的全部列，见 {@link #META_EXCLUDE_PROPERTIES}
     */
    default AjReportDO selectMetaById(Long id, Collection<String> types) {
        return selectOne(metaQuery(new LambdaQueryWrapperX<AjReportDO>()).eq(AjReportDO::getId, id).in(AjReportDO::getType, types));
    }

    /**
     * 按编码查元数据，不限类型：只给看表入口、分享定位、编码查重用
     */
    default AjReportDO selectMetaByCode(String code) {
        return selectOne(metaQuery(new LambdaQueryWrapperX<AjReportDO>()).eq(AjReportDO::getCode, code));
    }

    default AjReportDO selectWithContentById(Long id, Collection<String> types) {
        return selectOne(new LambdaQueryWrapperX<AjReportDO>().eq(AjReportDO::getId, id).in(AjReportDO::getType, types));
    }

    default AjReportDO selectWithContentByCode(String code, Collection<String> types) {
        return selectOne(new LambdaQueryWrapperX<AjReportDO>().eq(AjReportDO::getCode, code).in(AjReportDO::getType, types));
    }

    /**
     * 按版本号条件更新，并把版本号加一：修改基本信息、保存设计内容、修改打印模板都走这里，同一张报表共用一个版本号
     *
     * @param id        报表编号
     * @param types     允许的报表类型，类型不符时不更新
     * @param version   调用方打开页面时拿到的版本号
     * @param updateObj 只带要改的列；编号、编码、类型、版本号必须为 null
     * @return 影响行数，0 表示报表不存在（已删除、类型不符）或版本号不一致
     */
    default int updateByIdAndTypesAndVersion(Long id, Collection<String> types, Integer version, AjReportDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AjReportDO>()
                .eq(AjReportDO::getId, id).in(AjReportDO::getType, types)
                .eq(AjReportDO::getVersion, version)
                .setIncrBy(AjReportDO::getVersion, 1));
    }

    /**
     * 逻辑删除，带类型条件；删除后同编码可以重新创建（唯一索引建在只对未删除行有值的生成列上）
     */
    default int deleteByIdAndTypes(Long id, Collection<String> types) {
        return delete(new LambdaQueryWrapperX<AjReportDO>().eq(AjReportDO::getId, id).in(AjReportDO::getType, types));
    }

    /**
     * 下载次数加一；update_time 原样写回，避免 MySQL 的 ON UPDATE CURRENT_TIMESTAMP 让列表因下载重排。不动版本号
     */
    default int updateDownloadCountIncrByCodeAndTypes(String code, Collection<String> types) {
        return update(null, new LambdaUpdateWrapper<AjReportDO>()
                .eq(AjReportDO::getCode, code).in(AjReportDO::getType, types)
                .setIncrBy(AjReportDO::getDownloadCount, 1)
                .setSql("update_time = update_time"));
    }

    /**
     * 元数据查询：除 content 以外的全部列
     */
    default LambdaQueryWrapperX<AjReportDO> metaQuery(LambdaQueryWrapperX<AjReportDO> wrapper) {
        return metaQuery(wrapper, META_EXCLUDE_PROPERTIES);
    }

    /**
     * 查询除 excludeProperties 以外的全部列（主键总会查）
     */
    default LambdaQueryWrapperX<AjReportDO> metaQuery(LambdaQueryWrapperX<AjReportDO> wrapper, Set<String> excludeProperties) {
        wrapper.select(AjReportDO.class, field -> !excludeProperties.contains(field.getProperty()));
        return wrapper;
    }

}
