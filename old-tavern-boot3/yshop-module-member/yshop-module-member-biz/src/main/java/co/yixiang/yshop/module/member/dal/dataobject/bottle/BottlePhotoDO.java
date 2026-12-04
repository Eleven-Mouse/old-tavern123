package co.yixiang.yshop.module.member.dal.dataobject.bottle;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
@Data @TableName("yshop_bottle_storage_photo")
public class BottlePhotoDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long storageId;
    private Integer position;
    private String photo;
}
