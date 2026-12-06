package cn.iocoder.yudao.module.crm.service.contact;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactBusiness2ReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactBusinessReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactBusinessDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.dal.mysql.contact.CrmContactBusinessMapper;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.BUSINESS_NOT_EXISTS;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CONTACT_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmContactBusinessServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmContactBusinessServiceImplTest extends BaseMockitoUnitTest {

    private static final Long CONTACT_ID = 30L;
    private static final Long BUSINESS_ID = 40L;

    @InjectMocks
    private CrmContactBusinessServiceImpl contactBusinessService;

    @Mock
    private CrmContactBusinessMapper contactBusinessMapper;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private CrmContactService contactService;

    @Test
    public void testCreateContactBusinessList_skipExists() {
        // 准备参数：联系人关联两个商机
        CrmContactBusinessReqVO reqVO = new CrmContactBusinessReqVO().setContactId(CONTACT_ID)
                .setBusinessIds(Arrays.asList(BUSINESS_ID, 41L));
        // mock 方法（联系人、两个商机都存在；第一个商机已经关联过）
        when(contactService.getContact(CONTACT_ID)).thenReturn(new CrmContactDO().setId(CONTACT_ID));
        when(businessService.getBusiness(BUSINESS_ID)).thenReturn(new CrmBusinessDO().setId(BUSINESS_ID));
        when(businessService.getBusiness(41L)).thenReturn(new CrmBusinessDO().setId(41L));
        when(contactBusinessMapper.selectByContactIdAndBusinessId(CONTACT_ID, BUSINESS_ID))
                .thenReturn(new CrmContactBusinessDO(1L, CONTACT_ID, BUSINESS_ID));

        // 调用
        contactBusinessService.createContactBusinessList(reqVO);
        // 断言：已关联的跳过，只新增第二个
        verify(contactBusinessMapper).insertBatch(argThat((Collection<CrmContactBusinessDO> contactBusinesses) ->
                contactBusinesses.size() == 1 && contactBusinesses.stream().allMatch(contactBusiness ->
                        Objects.equals(contactBusiness.getContactId(), CONTACT_ID)
                                && Objects.equals(contactBusiness.getBusinessId(), 41L))));
    }

    @Test
    public void testCreateContactBusinessList_businessNotExists() {
        // 准备参数
        CrmContactBusinessReqVO reqVO = new CrmContactBusinessReqVO().setContactId(CONTACT_ID)
                .setBusinessIds(Collections.singletonList(BUSINESS_ID));
        // mock 方法（联系人存在，商机不存在）
        when(contactService.getContact(CONTACT_ID)).thenReturn(new CrmContactDO().setId(CONTACT_ID));

        // 调用，并断言异常
        assertServiceException(() -> contactBusinessService.createContactBusinessList(reqVO), BUSINESS_NOT_EXISTS);
        // 断言：未新增
        verify(contactBusinessMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testCreateContactBusinessList2_contactNotExists() {
        // 准备参数：商机关联联系人
        CrmContactBusiness2ReqVO reqVO = new CrmContactBusiness2ReqVO().setBusinessId(BUSINESS_ID)
                .setContactIds(Collections.singletonList(CONTACT_ID));
        // mock 方法（商机存在，联系人不存在）
        when(businessService.getBusiness(BUSINESS_ID)).thenReturn(new CrmBusinessDO().setId(BUSINESS_ID));

        // 调用，并断言异常
        assertServiceException(() -> contactBusinessService.createContactBusinessList2(reqVO), CONTACT_NOT_EXISTS);
        // 断言：未新增
        verify(contactBusinessMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testDeleteContactBusinessList_success() {
        // 准备参数
        CrmContactBusinessReqVO reqVO = new CrmContactBusinessReqVO().setContactId(CONTACT_ID)
                .setBusinessIds(Collections.singletonList(BUSINESS_ID));
        // mock 方法（联系人存在）
        when(contactService.getContact(CONTACT_ID)).thenReturn(new CrmContactDO().setId(CONTACT_ID));

        // 调用
        contactBusinessService.deleteContactBusinessList(reqVO);
        // 断言
        verify(contactBusinessMapper).deleteListByContactIdAndBusinessIds(CONTACT_ID, Collections.singletonList(BUSINESS_ID));
    }

    @Test
    public void testDeleteContactBusinessList2_businessNotExists() {
        // 准备参数
        CrmContactBusiness2ReqVO reqVO = new CrmContactBusiness2ReqVO().setBusinessId(BUSINESS_ID)
                .setContactIds(Collections.singletonList(CONTACT_ID));

        // 调用，并断言异常
        assertServiceException(() -> contactBusinessService.deleteContactBusinessList2(reqVO), BUSINESS_NOT_EXISTS);
        // 断言：未删除
        verifyNoInteractions(contactBusinessMapper);
    }

}
