package cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotAbstractDataSinkConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDatabaseConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDeviceConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkHttpConfig;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTopicConfig;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link IotDataSinkSaveReqVO} 的参数校验单元测试
 *
 * @author 芋道源码
 */
public class IotDataSinkSaveReqVOTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    public void testValidate_databaseTableNameValid() {
        for (String tableName : Arrays.asList("iot_device_message", "iot_data.device_message")) {
            // 准备参数
            IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.DATABASE.getType(), buildDatabaseConfig(tableName));

            // 调用，并断言
            assertTrue(validator.validate(reqVO).isEmpty(), tableName);
        }
    }

    @Test
    public void testValidate_databaseTableNameInvalid() {
        for (String tableName : Arrays.asList(null, "", "1message", "message; DROP TABLE system_users",
                "message -- ", "message/**/", "`message`", "a.b.c", "message(id)")) {
            // 准备参数
            IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.DATABASE.getType(), buildDatabaseConfig(tableName));

            // 调用
            Set<ConstraintViolation<IotDataSinkSaveReqVO>> violations = validator.validate(reqVO);
            // 断言：通过 @Valid 级联校验到配置的表名
            assertTrue(!violations.isEmpty(), String.valueOf(tableName));
            violations.forEach(violation -> assertEquals("config.tableName", violation.getPropertyPath().toString()));
        }
    }

    @Test
    public void testValidate_otherConfigNotAffected() {
        // 准备参数：其它类型的配置，没有新增的校验约束
        IotDataSinkHttpConfig config = new IotDataSinkHttpConfig();
        config.setUrl("https://www.iocoder.cn");
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.HTTP.getType(), config);

        // 调用，并断言
        assertTrue(validator.validate(reqVO).isEmpty());
    }

    @Test
    public void testValidate_deviceConfig() {
        // 准备参数
        IotDataSinkDeviceConfig config = new IotDataSinkDeviceConfig();
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.DEVICE.getType(), config);

        // 调用，并断言：产品、设备必填
        assertEquals(asSet("config.productId", "config.deviceId"),
                convertSet(validator.validate(reqVO), violation -> violation.getPropertyPath().toString()));
        config.setProductId(1L);
        config.setDeviceId(2L);
        assertTrue(validator.validate(reqVO).isEmpty());
    }

    @Test
    public void testValidate_topicSuffix() {
        // 准备参数
        IotDataSinkTopicConfig config = new IotDataSinkTopicConfig();
        config.setProductId(1L);
        IotDataSinkSaveReqVO reqVO = buildReqVO(IotDataSinkTypeEnum.TOPIC.getType(), config);

        for (String topicSuffix : Arrays.asList("alarm", "alarm/high_1.v2-a")) {
            config.setTopicSuffix(topicSuffix);
            // 调用，并断言：格式正确
            assertTrue(validator.validate(reqVO).isEmpty(), topicSuffix);
        }
        for (String topicSuffix : Arrays.asList(null, "", "/alarm", "alarm/", "a//b", "+", "alarm/#", "告警", "a b",
                StrUtil.repeat('a', 129))) {
            config.setTopicSuffix(topicSuffix);
            // 调用，并断言：格式不正确
            assertEquals(asSet("config.topicSuffix"),
                    convertSet(validator.validate(reqVO), violation -> violation.getPropertyPath().toString()), topicSuffix);
        }
    }

    @Test
    public void testValidate_configTypeMatch() {
        for (IotDataSinkTypeEnum type : IotDataSinkTypeEnum.values()) {
            // 准备参数：和前端一样，按 JSON 提交，配置的 type 为字符串
            IotDataSinkSaveReqVO reqVO = parseReqVO(type, type);

            // 调用，并断言：所有类型都没有「类型不一致」的错误
            assertFalse(getViolationPaths(reqVO).contains("configTypeValid"), type.getName());
        }
    }

    @Test
    public void testValidate_configTypeNotMatch() {
        IotDataSinkTypeEnum[][] types = {
                {IotDataSinkTypeEnum.DEVICE, IotDataSinkTypeEnum.MQTT},
                {IotDataSinkTypeEnum.TOPIC, IotDataSinkTypeEnum.DEVICE},
                {IotDataSinkTypeEnum.MQTT, IotDataSinkTypeEnum.TOPIC}};
        for (IotDataSinkTypeEnum[] item : types) {
            // 准备参数：外层类型和配置类型不一致
            IotDataSinkSaveReqVO reqVO = parseReqVO(item[0], item[1]);

            // 调用，并断言
            assertTrue(getViolationPaths(reqVO).contains("configTypeValid"), item[0].getName());
        }
    }

    private Set<String> getViolationPaths(IotDataSinkSaveReqVO reqVO) {
        return convertSet(validator.validate(reqVO), violation -> violation.getPropertyPath().toString());
    }

    private static IotDataSinkSaveReqVO parseReqVO(IotDataSinkTypeEnum type, IotDataSinkTypeEnum configType) {
        String json = StrUtil.format("{\"name\":\"数据目的\",\"status\":0,\"type\":{},\"config\":{\"type\":\"{}\"}}",
                type.getType(), configType.getType());
        return JsonUtils.parseObject(json, IotDataSinkSaveReqVO.class);
    }

    private static IotDataSinkSaveReqVO buildReqVO(Integer type, IotAbstractDataSinkConfig config) {
        config.setType(String.valueOf(type));
        IotDataSinkSaveReqVO reqVO = new IotDataSinkSaveReqVO();
        reqVO.setName("数据目的");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setType(type);
        reqVO.setConfig(config);
        return reqVO;
    }

    private static IotDataSinkDatabaseConfig buildDatabaseConfig(String tableName) {
        IotDataSinkDatabaseConfig config = new IotDataSinkDatabaseConfig();
        config.setJdbcUrl("jdbc:mysql://127.0.0.1:3306/iot_data");
        config.setTableName(tableName);
        return config;
    }

}
