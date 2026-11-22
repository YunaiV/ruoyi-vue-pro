package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetParamVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import com.alibaba.fastjson.JSONObject;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * AJ 数据集 Service 接口
 *
 * @author 芋道源码
 */
public interface AjDataSetService {

    // ========== 管理端 ==========

    /**
     * 创建数据集（连同查询参数、数据转换）
     *
     * 编码唯一；结果案例只保留一行；转换顺序号按提交顺序从 1 起；含脚本时要求当前用户有脚本权限
     *
     * @param createReqVO 数据集信息
     * @return 编号
     */
    Long createDataSet(@Valid AjDataSetSaveReqVO createReqVO);

    /**
     * 更新数据集：带乐观锁，编码不可修改；查询参数、数据转换先逻辑删除再插入
     *
     * 没有脚本权限的用户修改时，提交的脚本内容必须和库里逐条一致
     *
     * @param updateReqVO 数据集信息
     */
    void updateDataSet(@Valid AjDataSetSaveReqVO updateReqVO);

    /**
     * 删除数据集（逻辑删除）：连带逻辑删除查询参数、数据转换
     *
     * @param id 编号
     */
    void deleteDataSet(Long id);

    /**
     * 批量删除数据集
     *
     * @param ids 编号数组
     */
    void deleteDataSetList(List<Long> ids);

    /**
     * 获得数据集详情，连同查询参数、数据转换
     *
     * @param id 编号
     * @return 数据集；不存在返回 null
     */
    AjDataSetRespVO getDataSetDetail(Long id);

    /**
     * 获得数据集分页
     *
     * @param pageReqVO 分页条件
     * @return 分页
     */
    PageResult<AjDataSetDO> getDataSetPage(AjDataSetPageReqVO pageReqVO);

    /**
     * 获得指定状态的数据集列表
     *
     * @param status 状态，参见 CommonStatusEnum 枚举
     * @return 数据集列表
     */
    List<AjDataSetDO> getDataSetListByStatus(Integer status);

    /**
     * 按编码获得数据集，最少披露：不含 query、sourceCode、脚本、sampleResult
     *
     * @param setCode 数据集编码
     * @return 数据集；不存在返回 null
     */
    AjDataSetCodeRespVO getDataSetByCode(String setCode);

    /**
     * 复制数据集：连同查询参数、数据转换，version 重置为 1；被复制的数据集含脚本时要求当前用户有脚本权限
     *
     * @param copyReqVO 被复制的编号、新编码、新名称
     * @return 新数据集编号
     */
    Long copyDataSet(@Valid AjDataSetCopyReqVO copyReqVO);

    /**
     * 测试预览：用请求里的未保存内容取数，参数值取示例项；请求里带脚本时要求当前用户有脚本权限
     *
     * @param testReqVO 请求
     * @return 数据，同 {@link #getData(String, Map)}
     */
    PageResult<JSONObject> testDataSet(@Valid AjDataSetTestReqVO testReqVO);

    /**
     * 校验参数：执行 JS 校验规则
     *
     * @param verifyReqVO 完整的参数行（含示例项与校验规则），作为校验脚本的入参
     * @return 布尔（是否通过）或字符串（替换后的值），同 AJ-Report
     */
    // TODO @AI：verfy 啥 param，保持方法名完整；
    Object verifyParam(@Valid AjDataSetParamVerifyReqVO verifyReqVO);

    // ========== 供大屏、Excel、分享等模块使用 ==========

    // TODO @AI：contextData 参数命名，需要优化么？
    /**
     * 按数据集编码取数：大屏组件取数、Excel 预览与导出、分享访问的唯一入口
     *
     * 不做权限判断（由调用方负责）。流程同 AJ-Report：JS 参数校验 → 参数文本替换 → 按数据源类型执行 → 数据转换；
     * 只读、超时、最大行数等限制默认关闭（同源），由 yudao.report.ajreport.sql 配置开启
     *
     * @param setCode     数据集编码
     * @param contextData 查询参数，可为 null
     * @return 数据：list 为已经过数据转换的数据行；total 只有带分页参数（pageNumber、pageSize）取数时才有值，否则为 0。
     *         数据集编码为空时返回空数据
     */
    // TODO @AI：get啥 Data，保持方法名完整；
    PageResult<JSONObject> getData(String setCode, Map<String, Object> contextData);

    /**
     * 导出数据集定义，用于大屏导出 ZIP 时附带数据集
     *
     * 每个元素是一个数据集的完整定义（主体、查询参数、数据转换），不含数据源的连接配置；不存在的编码跳过
     *
     * @param setCodes 数据集编码
     * @return 数据集定义
     */
    // TODO @AI：我们的项目，s 需要改成 List；方法名；其它地方也看看噢；
    List<JSONObject> exportDataSetDefinitions(Collection<String> setCodes);

    // TODO @AI：definitions 参数命名，需要优化么？需要定义成具体的类么？
    /**
     * 导入数据集定义，用于大屏导入 ZIP 时附带的数据集；已存在同编码的数据集跳过（同 AJ-Report）
     *
     * 调用方负责权限判断：需要数据集新增权限；定义里含 JS、Groovy 脚本时还需要脚本权限，见 {@link #containsScript(List)}
     *
     * @param definitions {@link #exportDataSetDefinitions(Collection)} 的结果
     */
    // TODO @AI：我们的项目，s 需要改成 List；方法名；其它地方也看看噢；
    void importDataSetDefinitions(List<JSONObject> definitions);

    // TODO @AI：definitions 参数命名，需要优化么？需要定义成具体的类么？
    // TODO @AI：方法注释，是不是少了方法注释噢？第一行？
    /**
     * @param definitions 数据集定义
     * @return 是否含 JS、Groovy 转换脚本或 JS 参数校验规则
     */
    // TODO @AI：contains什么Script？
    boolean containsScript(List<JSONObject> definitions);

}
