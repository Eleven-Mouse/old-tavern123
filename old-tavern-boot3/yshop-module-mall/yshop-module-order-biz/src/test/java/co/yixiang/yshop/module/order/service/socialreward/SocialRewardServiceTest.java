package co.yixiang.yshop.module.order.service.socialreward;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.infra.api.file.FileApi;
import co.yixiang.yshop.module.order.controller.admin.socialreward.SocialRewardVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.*;
import co.yixiang.yshop.module.order.dal.mysql.socialreward.*;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SocialRewardServiceTest {
    private JdbcTemplate sql;
    private SocialRewardService service;
    private FileApi files;
    private final LocalDate day = new co.yixiang.yshop.module.store.api.setting.BusinessDayRule("06:00").dateOf(LocalDateTime.now());

    @BeforeEach void setup() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:social-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000"); sql = new JdbcTemplate(ds);
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var type : List.of(SocialRewardActivityMapper.class,SocialRewardEvidenceMapper.class,SocialRewardSubmissionMapper.class)) config.addMapper(type);
        for (var type : List.of(SocialRewardActivityDO.class,SocialRewardEvidenceDO.class,SocialRewardSubmissionDO.class)) createTable(type);
        var session = new SqlSessionTemplate(sf); files = mock(FileApi.class);
        when(files.createFile(anyString(),anyString(),any(byte[].class))).thenReturn("https://files.test/proof.png");
        var target = new SocialRewardService(session.getMapper(SocialRewardActivityMapper.class),session.getMapper(SocialRewardEvidenceMapper.class),session.getMapper(SocialRewardSubmissionMapper.class),files,mock(AdminUserApi.class),new StaffShopScope(mock(StoreShopApi.class)));
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource())); service = (SocialRewardService)proxy.getProxy();
        staff(3,1);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void submissionSnapshotsAmountAndRequirementsAndApprovalIsIdempotent() throws Exception {
        Long activity = activity("10.50"), proof = upload(1), submission = service.submit(new SubmitRequest(activity,proof,"已发布"));
        var original = service.activities(null,false).get(0);
        service.save(new ActivityRequest(activity,null,"新活动名称","新要求",new BigDecimal("99"),day.minusDays(1),day.plusDays(2),true,original.getVersion()));
        staff(4,1); service.review(submission,new ReviewRequest(null,true,"核对通过")); service.review(submission,new ReviewRequest(null,true,"重复点击"));
        var report = service.report(new Query()); assertEquals(1,report.employees().get(0).getApprovedCount()); money("10.50",report.employees().get(0).getRewardAmount());
        var row = report.lines().get(0); assertEquals("活动",row.getActivityTitle()); assertEquals("发布截图",row.getRequirements()); assertEquals(4L,row.getReviewerId()); assertEquals("核对通过",row.getReviewReason());
    }
    @Test void pendingAndApprovedOccupyOneDailySlotWhileRejectionAllowsResubmission() throws Exception {
        Long a = activity("10"), proof = upload(1), first = service.submit(new SubmitRequest(a,proof,null));
        assertThrows(ServiceException.class,()->service.submit(new SubmitRequest(a,proof,null)));
        staff(4,1); assertThrows(ServiceException.class,()->service.review(first,new ReviewRequest(null,false," ")));
        service.review(first,new ReviewRequest(null,false,"截图不完整"));
        staff(3,1); Long second = service.submit(new SubmitRequest(a,upload(2),"重新提交"));
        staff(4,1); service.review(second,new ReviewRequest(null,true,null));
        assertThrows(ServiceException.class,()->service.review(first,new ReviewRequest(null,true,null)));
        staff(3,1); assertThrows(ServiceException.class,()->service.submit(new SubmitRequest(a,proof,null)));
        var report = service.report(new Query()); assertEquals(1,report.employees().get(0).getRejectedCount()); assertEquals(1,report.employees().get(0).getApprovedCount()); money("10",report.employees().get(0).getRewardAmount());
    }
    @Test void selfReviewAndForeignEvidenceAreDenied() throws Exception {
        Long a = activity("10"), proof = upload(1), id = service.submit(new SubmitRequest(a,proof,null));
        assertThrows(ServiceException.class,()->service.review(id,new ReviewRequest(null,true,null)));
        staff(4,1); assertThrows(ServiceException.class,()->service.submit(new SubmitRequest(a,proof,null)));
        assertThrows(ServiceException.class,()->service.detail(id,null,true));
        assertEquals("https://files.test/proof.png",service.detail(id,null,false).fileUrl());
    }
    @Test void sameScreenshotCannotEarnOnAnotherDayOfSameActivity() throws Exception {
        Long a = activity("10"), proof = upload(1), id = service.submit(new SubmitRequest(a,proof,null));
        staff(4,1); service.review(id,new ReviewRequest(null,true,null)); sql.update("UPDATE yshop_social_reward_submission SET business_date=? WHERE id=?",day.minusDays(1),id);
        staff(3,1); assertThrows(ServiceException.class,()->service.submit(new SubmitRequest(a,proof,null)));
        service.submit(new SubmitRequest(a,upload(2),null)); assertEquals(2,service.list(new Query(),true).size());
    }
    @Test void disabledOrOutOfDateActivityCannotReceiveSubmissionButPendingCanStillBeReviewed() throws Exception {
        Long a = activity("10"), proof = upload(1), id = service.submit(new SubmitRequest(a,proof,null));
        var row = service.activities(null,false).get(0); service.save(new ActivityRequest(a,null,"活动","发布截图",new BigDecimal("10"),day.minusDays(1),day.plusDays(2),false,row.getVersion()));
        assertTrue(service.activities(null,true).isEmpty()); assertThrows(ServiceException.class,()->service.submit(new SubmitRequest(a,proof,null)));
        staff(4,1); service.review(id,new ReviewRequest(null,true,null)); money("10",service.report(new Query()).employees().get(0).getRewardAmount());
        assertThrows(ServiceException.class,()->service.save(new ActivityRequest(null,null,"活动","要求",BigDecimal.ONE,day.plusDays(1),day,true,null)));
    }
    @Test void activityVersionPreventsLostEditsAndClosedActivityIsHidden() {
        Long a = activity("10"); var request = new ActivityRequest(a,null,"活动","发布截图",new BigDecimal("20"),day,day,false,0);
        service.save(request); assertThrows(ServiceException.class,()->service.save(request)); assertTrue(service.activities(null,true).isEmpty());
    }
    @Test void anonymousMembersAndCrossShopAreDenied() throws Exception {
        Long a = activity("10"), id = service.submit(new SubmitRequest(a,upload(1),null));
        staff(4,2); assertThrows(ServiceException.class,()->service.detail(id,null,false)); assertThrows(ServiceException.class,()->service.review(id,new ReviewRequest(null,true,null)));
        var query = new Query(); query.setShopId(1L); assertThrows(ServiceException.class,()->service.report(query));
        staff(4,1); assertEquals(1,service.activities(null,false).size()); assertNotNull(service.detail(id,null,false));
        SecurityContextHolder.clearContext(); assertThrows(ServiceException.class,()->service.report(new Query()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(4L).setUserType(1).setShopId(1L),"",List.of())); assertThrows(ServiceException.class,()->service.activities(null,true));
    }
    @Test void pendingAndRejectedAmountsNeverBecomeRewardAndFiltersMatchSummary() throws Exception {
        Long a = activity("20"), first = service.submit(new SubmitRequest(a,upload(1),null)); staff(4,1);
        service.review(first,new ReviewRequest(null,false,"未通过")); staff(3,1); service.submit(new SubmitRequest(a,upload(2),null));
        var report = service.report(new Query()); money("0",report.employees().get(0).getRewardAmount()); assertEquals(1,report.employees().get(0).getPendingCount());
        var q = new Query(); q.setStatus(2); assertEquals(1,service.report(q).lines().size()); q.setEmployeeId(4L); assertThrows(ServiceException.class,()->service.list(q,true));
        q.setEmployeeId(3L); q.setStartDate(day.plusDays(1)); q.setEndDate(day); assertThrows(ServiceException.class,()->service.report(q));
    }
    @Test void validImagesAreOwnedAndReusedAndInvalidOrOversizedUploadsAreRejected() throws Exception {
        Long first = upload(1), second = upload(1); assertEquals(first,second); verify(files,times(1)).createFile(anyString(),anyString(),any(byte[].class));
        assertThrows(ServiceException.class,()->service.upload(null,new MockMultipartFile("file","proof.png","image/png","<svg/>".getBytes())));
        assertThrows(ServiceException.class,()->service.upload(null,new MockMultipartFile("file","proof.png","image/png",new byte[5*1024*1024+1])));
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_social_reward_evidence",Integer.class));
    }
    @Test void concurrentSubmissionsGetOnlyOneSlotAndConcurrentApprovalPaysOnce() throws Exception {
        Long a = activity("10"), proof = upload(1); var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            List<Future<Long>> futures = new ArrayList<>();
            for (int i=0;i<2;i++) futures.add(pool.submit(()->{ staff(3,1); start.await(); try { return service.submit(new SubmitRequest(a,proof,null)); } catch (ServiceException ex) { return null; } finally { clear(); } }));
            start.countDown(); List<Long> ids = new ArrayList<>(); for (var f:futures) { Long id=f.get(15,TimeUnit.SECONDS); if(id!=null)ids.add(id); } assertEquals(1,ids.size());
            var first=pool.submit(()->{staff(4,1);try{service.review(ids.get(0),new ReviewRequest(null,true,null));}finally{clear();}});
            var second=pool.submit(()->{staff(5,1);try{service.review(ids.get(0),new ReviewRequest(null,true,null));}finally{clear();}});
            first.get(15,TimeUnit.SECONDS);second.get(15,TimeUnit.SECONDS);money("10",service.report(new Query()).employees().get(0).getRewardAmount());
        } finally {pool.shutdownNow();}
    }
    @Test void beforeSixAndSixExactlyBelongToDifferentBusinessDays() {
        var rule=new co.yixiang.yshop.module.store.api.setting.BusinessDayRule("06:00");assertEquals(day.minusDays(1),rule.dateOf(day.atTime(5,59,59)));assertEquals(day,rule.dateOf(day.atTime(6,0)));
    }
    private Long activity(String amount) { return service.save(new ActivityRequest(null,null,"活动","发布截图",new BigDecimal(amount),day.minusDays(1),day.plusDays(2),true,null)); }
    private Long upload(int seed) throws Exception { var image = new BufferedImage(3,3,BufferedImage.TYPE_INT_RGB); image.setRGB(0,0,seed); var output = new ByteArrayOutputStream(); ImageIO.write(image,"png",output); return service.upload(null,new MockMultipartFile("file","proof.png","image/png",output.toByteArray())).id(); }
    private void staff(long id,long shop) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(2).setShopId(shop),"",List.of())); }
    private void money(String n,BigDecimal actual) { assertEquals(0,new BigDecimal(n).compareTo(actual)); }
    private void createTable(Class<?> type) {
        var info=TableInfoHelper.getTableInfo(type);var cols=new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for(var f:info.getFieldList()){var t=f.getPropertyType();cols.append(", ").append(f.getColumn()).append(" ").append(t==Long.class?"bigint":t==LocalDateTime.class?"timestamp":t==LocalDate.class?"date":t==Boolean.class?"boolean":t==Integer.class?"int":t==BigDecimal.class?"decimal(18,4)":"varchar(4096)");if(f.getProperty().equals("deleted"))cols.append(" DEFAULT false");}
        sql.execute("CREATE TABLE "+info.getTableName()+"("+cols+")");
    }
}
