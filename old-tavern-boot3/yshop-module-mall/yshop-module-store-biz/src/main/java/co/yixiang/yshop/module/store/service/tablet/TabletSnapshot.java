package co.yixiang.yshop.module.store.service.tablet;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class TabletSnapshot {
    private String revision;
    private Long shopId;
    private long generatedAt;
    private int timeoutMinutes;
    private List<Table> tables;

    @Data public static class Table {
        private Long id;
        private String tableCode;
        private String areaName;
        private Integer status;
        private List<Order> orders = new ArrayList<>();
    }
    @Data public static class Order {
        private Long id;
        private Long tableId;
        private Integer orderState;
        private Integer dineModel;
        private Integer stateVersion;
        private String mark;
        private LocalDateTime createTime;
        private boolean timeout;
        private List<Item> items = new ArrayList<>();
        private List<Voucher> vouchers = new ArrayList<>();
        private List<Gift> gifts = new ArrayList<>();
        private List<Gift> coupons = new ArrayList<>();
    }
    @Data public static class Item {
        private String serviceTags;
        private Long id;
        private Long orderId;
        private Long batchId;
        private Integer batchState;
        private String title;
        private String spec;
        private Integer number;
        private String image;
        private String ingredients;
        @JsonIgnore private String ingredientPics;
        @JsonIgnore private String makePics;
        @JsonIgnore private String cartInfo;
        private String remark;
        private List<String> ingredientImages;
        private List<String> processImages;
        private String processSteps;
        private Integer making;
        private Integer ready;
    }
    @Data public static class Voucher {
        private Long id;
        private Long orderId;
        private String platform;
        private BigDecimal usedAmount;
        private Integer status;
        private Integer verifyStatus;
        private Integer action;
    }
    @Data public static class Gift {
        private Long id;
        private Long orderId;
        private BigDecimal remainAmount;
        private LocalDateTime expireTime;
        private long days;
    }
}
