package co.yixiang.yshop.module.voucher.service;

import org.apache.ibatis.annotations.*;
import lombok.Data;

@Mapper
public interface VoucherRegistrationMapper {
    @Insert("INSERT IGNORE INTO yshop_voucher_registration_request(request_id,operator_id,digest) VALUES(#{id},#{operator},#{digest})")
    int reserve(@Param("id") String id, @Param("operator") Long operator, @Param("digest") String digest);
    @Select("SELECT request_id,operator_id,digest,log_id FROM yshop_voucher_registration_request WHERE request_id=#{id} FOR UPDATE")
    Entry lock(String id);
    @Select("SELECT request_id,operator_id,digest,log_id FROM yshop_voucher_registration_request WHERE request_id=#{id}")
    Entry find(String id);
    @Insert("INSERT IGNORE INTO yshop_voucher_registration_mutex(code_hash) VALUES(#{hash})")
    int code(String hash);
    @Select("SELECT code_hash FROM yshop_voucher_registration_mutex WHERE code_hash=#{hash} FOR UPDATE")
    String lockCode(String hash);
    @Update("UPDATE yshop_voucher_registration_request SET log_id=#{log} WHERE request_id=#{id}")
    int complete(@Param("id") String id, @Param("log") Long log);
    @Select("SELECT shop_id FROM yshop_store_order WHERE id=#{id} AND dine_type=1 AND deleted=0")
    Long orderShop(Long id);
    @Select("SELECT server_id FROM yshop_store_order WHERE id=#{id} AND dine_type=1 AND deleted=0")
    Long orderServer(Long id);
    @Data class Entry { private String requestId, digest; private Long operatorId, logId; }
}
