package co.yixiang.yshop.module.order.dal.mysql.attribution;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface MemberPerformanceQueryMapper {
    record Row(Long operationId, Long sourceOperationId, Long memberId, Long employeeId, String employeeName,
               BigDecimal amount, @JsonFormat(pattern = "yyyy-MM-dd") LocalDate businessDate,
               @JsonFormat(pattern = "yyyy-MM-dd") LocalDate sourceDate) {}

    @Select("<script>SELECT p.operation_id, p.source_operation_id, p.member_id, p.employee_id, p.employee_name, p.amount, p.business_date, s.business_date AS source_date "
            + "FROM yshop_member_performance p JOIN yshop_member_performance s ON s.operation_id=p.source_operation_id "
            + "WHERE p.shop_id=#{shop} AND p.employee_id IS NOT NULL AND p.business_date BETWEEN #{start} AND #{end} "
            + "<if test='employee != null'> AND p.employee_id=#{employee}</if> ORDER BY p.business_date DESC,p.id DESC</script>")
    List<Row> list(@Param("shop") Long shop, @Param("employee") Long employee,
                   @Param("start") LocalDate start, @Param("end") LocalDate end);
}
