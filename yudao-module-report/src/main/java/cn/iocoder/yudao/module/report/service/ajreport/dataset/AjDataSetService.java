package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetParamVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import com.alibaba.fastjson2.JSONObject;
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
     * 更新数据集：带乐观锁，编码不可修改；查询参数、数据转换按编号比对，新增、修改、逻辑删除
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
     * 复制数据集：连同查询参数、数据转换，version 按数据库默认值重置为 0；被复制的数据集含脚本时要求当前用户有脚本权限
     *
     * @param copyReqVO 被复制的编号、新编码、新名称
     * @return 新数据集编号
     */
    Long copyDataSet(@Valid AjDataSetCopyReqVO copyReqVO);

    /**
     * 测试预览：用请求里的未保存内容取数，参数值取示例项；请求里带脚本时要求当前用户有脚本权限。
     * 例外：修改已有数据集（请求带编号）时，脚本和库里一致即可，没有脚本权限也能测试非脚本字段的修改
     *
     * @param testReqVO 请求
     * @return 数据，同 {@link #getDataSetDataPage(String, Map)}；关系型数据源另带结果集的列名（查询 0 行时也有）
     */
    AjDataSetTestRespVO testDataSet(@Valid AjDataSetTestReqVO testReqVO);

    /**
     * 导出数据集定义：数据集管理的独立导出，格式同大屏 ZIP 里的 dataset.json（见 {@link #exportDataSetDefinitionList(Collection)}）
     *
     * @param ids 数据集编号；当前租户里不存在的跳过
     * @return 数据集定义
     */
    List<AjDataSetDefinitionBO> exportDataSetList(Collection<Long> ids);

    /**
     * 导入数据集定义：数据集管理的独立导入，文件格式同大屏 ZIP 里的 dataset.json；整批在一个事务里，任一定义不合法、
     * 引用的数据源在当前租户不存在时都不导入。已存在同编码的跳过（同 AJ-Report）；含 JS、Groovy 脚本时要求当前用户有脚本权限
     *
     * @param content 文件内容
     * @return 新建、跳过的数据集编码
     */
    AjDataSetImportRespVO importDataSetList(byte[] content);

    /**
     * 校验数据集参数：执行 JS 校验规则
     *
     * @param verifyReqVO 完整的参数行（含示例项与校验规则），作为校验脚本的入参
     * @return 布尔（是否通过）或字符串（替换后的值），同 AJ-Report
     */
    Object verifyDataSetParam(@Valid AjDataSetParamVerifyReqVO verifyReqVO);

    // ========== 供大屏、Excel、分享等模块使用 ==========

    /**
     * 按数据集编码取数：大屏组件取数、Excel 预览与导出、分享访问的唯一入口
     *
     * 不做权限判断（由调用方负责）。流程同 AJ-Report：JS 参数校验 → 参数替换（SQL 数据集为绑定值）→ 按数据源类型执行 → 数据转换；
     * 只读、超时、最大行数等限制默认关闭（同源），由 yudao.report.ajreport.sql 配置开启
     *
     * @param setCode     数据集编码
     * @param contextData 查询参数，可为 null（按空参数处理，同源 getOrDefault(参数名, "")）
     * @return 数据：list 为已经过数据转换的数据行；total 只有带分页参数（pageNo、pageSize）取数时才有值，否则为 0。
     *         数据集编码为空时返回空数据
     */
    PageResult<JSONObject> getDataSetDataPage(String setCode, Map<String, Object> contextData);

    /**
     * 按数据集编码分页取数，total 为数据源给出的真实总数：大屏表格分页使用（上游跟进 UP-F23）
     *
     * 不做权限判断（由调用方负责）。流程同 {@link #getDataSetDataPage(String, Map)}，另要求：
     * 1. 必须带分页参数 pageNo、pageSize（前置处理之后仍须同时存在），取值规则同上；缺少时报分页参数不合法，不按全部数据返回
     * 2. 只支持能给出总数的数据源：关系型（支持分页的类型）、MongoDB、Redis。HTTP 数据集、HTTP 数据源不支持分页；
     *    Elasticsearch SQL 分页时 total 恒为 0（同源），不采用。这些类型报不支持分页，不拉取全部数据再猜总数
     *
     * @param setCode     数据集编码
     * @param contextData 查询参数，含 pageNo、pageSize
     * @return 数据：list 为当页已经过数据转换的数据行，total 为数据转换前的总行数。数据集编码为空时返回空数据
     */
    PageResult<JSONObject> getDataSetDataPageWithTotal(String setCode, Map<String, Object> contextData);

    /**
     * 导出数据集定义，用于大屏导出 ZIP 时附带数据集
     *
     * 每个元素是一个数据集的完整定义（主体、查询参数、数据转换），字段同新表；
     * 不含编号、版本号、审计字段和数据源的连接配置；不存在的编码跳过
     *
     * @param setCodes 数据集编码
     * @return 数据集定义
     */
    List<AjDataSetDefinitionBO> exportDataSetDefinitionList(Collection<String> setCodes);

    /**
     * 导入数据集定义，用于大屏导入 ZIP 时附带的数据集；已存在同编码的数据集跳过（同 AJ-Report）
     *
     * 要新建的 SQL 数据集，引用的数据源必须在当前租户存在（同页面新增），否则整批不导入
     *
     * 调用方负责权限判断：需要数据集新增权限；定义里含 JS、Groovy 脚本时还需要脚本权限，见 {@link #containsDataSetDefinitionScript(List)}
     *
     * @param definitions {@link #exportDataSetDefinitionList(Collection)} 的结果
     */
    void importDataSetDefinitionList(List<AjDataSetDefinitionBO> definitions);

    /**
     * 判断数据集定义里是否含脚本，用于导入前判断是否需要脚本权限
     *
     * 与 {@link #importDataSetDefinitionList(List)} 用同一套转换、校验，调用方可在任何写入之前拦下不合法的定义
     *
     * @param definitions 数据集定义
     * @return 是否含 JS、Groovy 转换脚本或 JS 参数校验规则；定义不合法时抛出（不当成不含脚本）
     */
    boolean containsDataSetDefinitionScript(List<AjDataSetDefinitionBO> definitions);

}
