package cn.iocoder.yudao.module.ai1.service.model;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderRemoteModelRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 模型供应商 Service 接口
 *
 * @author 芋道源码
 */
public interface AiModelProviderService {

    /**
     * 新增模型供应商
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createModelProvider(@Valid AiModelProviderSaveReqVO createReqVO);

    /**
     * 更新模型供应商
     *
     * @param updateReqVO 更新信息
     */
    void updateModelProvider(@Valid AiModelProviderSaveReqVO updateReqVO);

    /**
     * 删除模型供应商
     *
     * @param id 编号
     */
    void deleteModelProvider(Long id);

    /**
     * 查询模型供应商
     *
     * @param id 编号
     * @return 模型供应商
     */
    AiModelProviderDO getModelProvider(Long id);

    /**
     * 校验模型供应商存在且未禁用
     *
     * @param id 编号
     * @return 模型供应商
     */
    AiModelProviderDO validateModelProvider(Long id);

    /**
     * 查询模型供应商分页
     *
     * @param pageReqVO 分页查询
     * @return 模型供应商分页
     */
    PageResult<AiModelProviderDO> getModelProviderPage(AiModelProviderPageReqVO pageReqVO);

    /**
     * 查询全部模型供应商列表
     *
     * @return 模型供应商列表
     */
    List<AiModelProviderDO> getModelProviderList();

    /**
     * 按编号查询模型供应商列表
     *
     * @param ids 编号集合
     * @return 模型供应商列表
     */
    List<AiModelProviderDO> getModelProviderList(Collection<Long> ids);

    /**
     * 查询指定编号的模型供应商 Map
     *
     * @param ids 编号集合
     * @return 模型供应商 Map
     */
    default Map<Long, AiModelProviderDO> getModelProviderMap(Collection<Long> ids) {
        return convertMap(getModelProviderList(ids), AiModelProviderDO::getId);
    }

    /**
     * 查询指定平台、状态的默认模型供应商，不存在时抛出业务异常
     *
     * @param platform 平台
     * @param status 状态
     * @return 模型供应商
     */
    AiModelProviderDO getRequiredDefaultModelProvider(String platform, Integer status);


    // ========== 连通测试、远程模型 ==========

    /**
     * 测试供应商连通性：用供应商自己的密钥、地址、Header 创建对话客户端，真实调用一次。
     * 优先使用该供应商下启用的对话模型（按排序取第一个），没有时使用 SDK 默认模型
     *
     * @param id 编号
     * @return 测试结果
     */
    AiModelProviderConnectRespVO testModelProvider(Long id);

    /**
     * 查询供应商的远程模型列表：从供应商拉取模型标识，以及按供应商返回的元数据解析的上下文窗口、输出 Token 上限
     *
     * @param id 编号
     * @return 远程模型列表
     */
    List<AiModelProviderRemoteModelRespVO> getRemoteModelList(Long id);

    /**
     * 查询供应商下已导入的模型标识列表，含已停用的，用于导入弹窗标记已导入
     *
     * @param id 编号
     * @return 模型标识列表
     */
    List<String> getImportedModelList(Long id);

    /**
     * 导入远程模型为对话模型；已存在的模型标识跳过
     *
     * 每个模型都要带上下文窗口、输出 Token 上限，缺失或无效时拒绝；导入后为开启
     *
     * @param reqVO 导入信息
     * @return 导入数量
     */
    int importRemoteModelList(@Valid AiModelProviderImportModelsReqVO reqVO);

}
