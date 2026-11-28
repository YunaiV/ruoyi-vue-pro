package cn.iocoder.yudao.module.ai1.dal.mysql.skill;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.Ai1SkillDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI1 SKILL Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface Ai1SkillMapper extends BaseMapperX<Ai1SkillDO> {

    default Ai1SkillDO selectByName(String name) {
        return selectOne(Ai1SkillDO::getName, name);
    }

}
