package co.yixiang.yshop.module.voucher.controller.vo;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import lombok.Data;
import java.time.LocalDateTime;
@Data public class VoucherPageReqVO extends PageParam { private String platform; private Long checkerId; private String tableCode; private LocalDateTime[] createTime; }
