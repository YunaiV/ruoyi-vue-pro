package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config.AiSandboxConfigTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AI 沙箱配置 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSandboxConfigService {

    /**
     * 创建沙箱配置
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createSandboxConfig(@Valid AiSandboxConfigSaveReqVO createReqVO);

    /**
     * 更新沙箱配置：镜像、工作目录根的修改只影响之后新建的容器与工作区；
     * 远程 Runner 的主机、端口、用户名、认证方式、主机指纹都未变时，密码、私钥留空沿用已保存的
     *
     * @param updateReqVO 更新信息
     */
    void updateSandboxConfig(@Valid AiSandboxConfigSaveReqVO updateReqVO);

    /**
     * 开启、停用沙箱配置：停用后不再出现在下拉，执行时不挂沙箱工具，闲置的容器由回收 Job 随即回收
     *
     * @param id     编号
     * @param status 状态
     */
    void updateSandboxConfigStatus(Long id, Integer status);

    /**
     * 删除沙箱配置：仍被 Agent 绑定，或仍有未回收的容器时禁止删除
     *
     * @param id 编号
     */
    void deleteSandboxConfig(Long id);

    /**
     * 获得沙箱配置
     *
     * @param id 编号
     * @return 沙箱配置
     */
    AiSandboxConfigDO getSandboxConfig(Long id);

    /**
     * 获得沙箱配置分页
     *
     * @param pageReqVO 分页查询
     * @return 沙箱配置分页
     */
    PageResult<AiSandboxConfigDO> getSandboxConfigPage(AiSandboxConfigPageReqVO pageReqVO);

    /**
     * 获得全部沙箱配置，用于管理端筛选
     *
     * @return 沙箱配置列表
     */
    List<AiSandboxConfigDO> getSandboxConfigList();

    /**
     * 获得指定用户可绑定的沙箱配置：已开启、已接入，且用户在可用用户内
     *
     * @param userId 用户编号
     * @return 沙箱配置列表
     */
    List<AiSandboxConfigDO> getUsableSandboxConfigList(Long userId);

    /**
     * 校验沙箱配置对指定用户可用：已开启、已接入，且用户在可用用户内
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 沙箱配置
     */
    AiSandboxConfigDO validateSandboxConfigUsable(Long id, Long userId);

    /**
     * 获得沙箱配置对指定用户不可用的原因
     *
     * @param config 沙箱配置，可为空
     * @param userId 用户编号
     * @return 不可用的原因；可用时为 null
     */
    String getSandboxConfigUnusableReason(AiSandboxConfigDO config, Long userId);

    /**
     * 获得工作目录根不可用的原因：须是部署配置 yudao.ai1.sandbox.workspace-base 下直属的真实目录（不是符号链接）；
     * 未配置基准时沙箱一律不可用
     *
     * @param workspaceRoot 工作目录根
     * @return 不可用的原因；可用时为 null
     */
    String getWorkspaceRootUnusableReason(String workspaceRoot);

    /**
     * 按表单测试沙箱配置：校验工作目录根存在且可写；Docker 用临时容器验证镜像可启动、/workspace 可读写，
     * 远程 Runner 按主机指纹连接远程主机；不保存配置
     *
     * @param reqVO 表单；带编号时，远程 Runner 按更新的规则沿用已保存的密码、私钥
     * @return 测试结果
     */
    AiSandboxConfigTestRespVO testSandboxConfig(@Valid AiSandboxConfigSaveReqVO reqVO);

}
