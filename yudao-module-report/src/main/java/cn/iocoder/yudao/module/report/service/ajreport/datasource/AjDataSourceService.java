package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.fastjson2.JSONObject;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * AJ 数据源 Service 接口
 *
 * @author 芋道源码
 */
public interface AjDataSourceService {

    /**
     * 新增数据源
     *
     * @param createReqVO 数据源信息
     * @return 编号
     */
    Long createDataSource(@Valid AjDataSourceSaveReqVO createReqVO);

    /**
     * 更新数据源：带乐观锁，编码、类型不可修改，成功后销毁旧连接池
     *
     * @param updateReqVO 数据源信息
     */
    void updateDataSource(@Valid AjDataSourceSaveReqVO updateReqVO);

    /**
     * 删除数据源：逻辑删除，不做引用检查（同 AJ-Report），销毁连接池
     *
     * @param id 编号
     */
    void deleteDataSource(Long id);

    /**
     * 批量删除数据源
     *
     * @param ids 编号数组
     */
    void deleteDataSourceList(List<Long> ids);

    /**
     * 查询数据源
     *
     * @param id 编号
     * @return 数据源
     */
    AjDataSourceDO getDataSource(Long id);

    /**
     * 查询数据源分页
     *
     * @param pageReqVO 分页条件
     * @return 分页
     */
    PageResult<AjDataSourceDO> getDataSourcePage(AjDataSourcePageReqVO pageReqVO);

    /**
     * 查询指定状态、且类型在指定范围内的数据源列表
     *
     * @param status 状态，参见 CommonStatusEnum 枚举
     * @param types 类型编码，一般为 {@link #getDataSourceTypeList()} 里可用的类型；为空时返回空列表
     * @return 数据源列表
     */
    List<AjDataSourceDO> getDataSourceList(Integer status, Collection<String> types);

    /**
     * 测试数据源连接；失败抛出业务异常
     *
     * @param reqVO 类型与连接配置；同源，只按提交的值测试，不读已保存的数据源和口令
     */
    void testDataSourceConnection(@Valid AjDataSourceTestReqVO reqVO);

    /**
     * 查询可用的数据源类型列表，按字典顺序排列
     *
     * 取宿主字典 report_aj_data_source_type 的启用项，名称、顺序取字典；字典值不是 {@link AjDataSourceTypeEnum} 合法值的忽略。
     * 字典为空或读取失败时返回空列表
     *
     * @return 类型列表：key 为类型，value 为显示名称
     */
    List<KeyValue<AjDataSourceTypeEnum, String>> getDataSourceTypeList();

    /**
     * 按编码查询数据源，不存在则抛出业务异常
     *
     * @param code 数据源编码
     * @return 数据源
     */
    AjDataSourceDO getRequiredDataSourceByCode(String code);

    /**
     * 按数据源取数：按类型交给对应的执行器，连接配置取已保存的配置
     *
     * 类型须在 {@link AjDataSourceTypeEnum} 里、且在宿主字典中启用，否则抛出业务异常；
     * 连接配置含口令，只交给执行器，不返回前端
     *
     * @param dataSource 数据源
     * @param query      取数请求
     * @return 数据
     */
    PageResult<JSONObject> query(AjDataSourceDO dataSource, AjDataSourceQuery query);

    /**
     * 校验数据源可以取数，同 {@link #query(AjDataSourceDO, AjDataSourceQuery)} 的第 1 步：类型在 {@link AjDataSourceTypeEnum} 里、
     * 且在宿主字典中启用，否则抛出业务异常。用于不经过 query 返回结果的路径（如数据集结果缓存命中），保持字典停用类型的语义；
     * 不校验数据源自身的状态（同 query）
     *
     * @param dataSource 数据源
     * @return 数据源类型
     */
    AjDataSourceTypeEnum validateDataSourceQueryable(AjDataSourceDO dataSource);

    /**
     * 按给定的连接配置取数：用于 HTTP 数据集，请求信息在数据集自身，没有已保存的数据源，同源不校验字典
     *
     * @param type   数据源类型
     * @param config 连接配置
     * @param query  取数请求
     * @return 数据
     */
    PageResult<JSONObject> query(AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query);

}
