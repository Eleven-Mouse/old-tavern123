package co.yixiang.yshop.module.order.service.dineorder;

import org.apache.ibatis.annotations.*;
import lombok.Data;

@Mapper
public interface StaffOfflineRequestMapper {
    @Insert("INSERT IGNORE INTO yshop_staff_offline_request(request_id,staff_id,status) VALUES(#{id},#{staff},'RESERVED')")
    int reserve(@Param("id") String id, @Param("staff") Long staff);
    @Select("SELECT request_id,staff_id,digest,status,order_no FROM yshop_staff_offline_request WHERE request_id=#{id} FOR UPDATE")
    Entry lock(String id);
    @Update("UPDATE yshop_staff_offline_request SET digest=#{digest},status='DELIVERED',order_no=#{order} WHERE request_id=#{id}")
    int delivered(@Param("id") String id, @Param("digest") String digest, @Param("order") String order);
    @Update("UPDATE yshop_staff_offline_request SET status='CANCELLED' WHERE request_id=#{id} AND status='RESERVED'")
    int cancel(String id);
    @Update("UPDATE yshop_staff_offline_request SET digest=#{digest} WHERE request_id=#{id} AND digest IS NULL")
    int fingerprint(@Param("id") String id, @Param("digest") String digest);
    @Data class Entry {
        private String requestId, digest, status, orderNo;
        private Long staffId;
    }
}
