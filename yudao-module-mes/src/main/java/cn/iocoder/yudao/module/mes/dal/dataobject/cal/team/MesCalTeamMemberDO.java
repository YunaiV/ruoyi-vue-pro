package cn.iocoder.yudao.module.mes.dal.dataobject.cal.team;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MES 班组成员 DO
 *
 * @author 芋道源码
 */
@TableName("mes_cal_team_member")
@KeySequence("mes_cal_team_member_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesCalTeamMemberDO extends BaseDO {

    /**
     * 班组成员编号
     */
    @TableId
    private Long id;
    /**
     * 班组编号
     *
     * 关联 {@link MesCalTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 备注
     */
    private String remark;

}
