package cn.iocoder.yudao.module.ai.dal.dataobject.sandbox;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxSshAuthTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

/**
 * AI 沙箱配置 DO：管理员维护的受管理沙箱，Agent 通过 sandbox_config_id 直接引用
 *
 * @author 芋道源码
 */
@TableName(value = "ai_sandbox_config", autoResultMap = true)
@KeySequence("ai_sandbox_config_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSandboxConfigDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 配置名称，唯一
     */
    private String name;
    /**
     * 执行后端
     *
     * 枚举 {@link AiSandboxBackendTypeEnum}；创建后不能修改。Runner 需要部署配置 yudao.ai.sandbox.runner-enabled 开启
     */
    private Integer backendType;
    /**
     * 后端参数：Docker 的镜像与资源限制，由容器供应层在 docker run 时应用；远程 Runner 的 SSH 连接；本机 Runner 为空
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private BackendConfig backendConfig;
    /**
     * 会话工作区的根目录：执行 worker 上可访问的绝对路径（远程 Runner 也是本机的持久目录）；独立实例的目录为「根目录/租户编号/实例编号」，
     * 共享实例的目录为「根目录/租户编号/shared/实例编号」，其下每个会话一个子目录
     *
     * 修改只影响之后新分配的工作区，已有实例的目录快照记在 {@link AiSandboxInstanceDO#getWorkspacePath()}
     */
    private String workspaceRoot;
    /**
     * 闲置回收时间，单位：秒；以实例最后活跃时间加该秒数判断闲置
     */
    private Integer idleTimeoutSeconds;
    /**
     * 是否跨会话复用容器
     *
     * 开启时，同一用户在同一 Agent 下使用本配置的新会话，复用已有会话的共享实例（同一容器），每个会话使用各自的子目录；
     * 同一容器内的会话之间不做隔离（Shell 可以访问其它会话的子目录）。关闭时每个新会话使用独立实例。
     * 修改只影响之后首次使用沙箱的会话，已关联实例的会话继续使用原实例
     */
    private Boolean reuseEnabled;
    /**
     * 允许使用的用户编号：同时限制 Agent 编辑人能否绑定、会话的实际用户能否使用；为空表示不授权任何用户
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> userIds;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；新增默认关闭
     */
    private Integer status;
    /**
     * 是否提供命令执行工具（Bash、BashOutput、KillShell）；关闭后技能说明里不再引导用 Bash 运行脚本
     */
    private Boolean shellEnabled;
    /**
     * 是否提供文件读取工具（Read）；关闭后技能改由 read_skill 从数据库读取
     */
    private Boolean readEnabled;
    /**
     * 是否提供文件写入工具（Write、Edit）；关闭后是只读沙箱
     */
    private Boolean writeEnabled;
    /**
     * 允许执行的命令名列表，例如说 python3、node、ls；为空表示不限制。
     * 非空时逐段校验命令行（管道、&&、|| 、; 分隔的每一段）的命令名，并拒绝命令替换
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> allowedShellCommands;

    /**
     * 后端参数
     *
     * Docker 只用容器字段，远程 Runner 只用 SSH 字段。密码、私钥只在服务端使用：不返回前端，不进入 toString、日志与异常
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BackendConfig {

        /**
         * 容器镜像：Docker 必填，镜像需要 POSIX shell 与 sleep；改镜像只影响之后新建的容器
         */
        private String image;
        /**
         * CPU 上限，对应 docker run --cpus；为空时使用默认值
         */
        private Double cpus;
        /**
         * 内存上限，单位：MB，对应 docker run --memory；为空时使用默认值
         */
        private Integer memoryMb;
        /**
         * 进程数上限，对应 docker run --pids-limit；为空时使用默认值
         */
        private Integer pidsLimit;
        /**
         * 是否允许外网：默认禁止（--network none）
         */
        private Boolean networkEnabled;

        /**
         * 远程主机：远程 Runner 必填，主机名或 IP
         */
        private String host;
        /**
         * SSH 端口：远程 Runner 使用，默认 22
         */
        private Integer port;
        /**
         * 登录用户名：远程 Runner 必填
         */
        private String username;
        /**
         * 认证方式：远程 Runner 必填
         *
         * 枚举 {@link AiSandboxSshAuthTypeEnum}
         */
        private String authType;
        /**
         * 登录密码：认证方式为密码时使用
         */
        @ToString.Exclude
        private String password;
        /**
         * 私钥（OpenSSH 或 PEM 格式的全文）：认证方式为私钥时使用
         */
        @ToString.Exclude
        private String privateKey;
        /**
         * 主机公钥指纹：远程 Runner 必填，OpenSSH 的 SHA256 指纹（如 SHA256:xxx），连接时校验，不匹配即拒绝
         */
        private String hostKeyFingerprint;

    }

}
